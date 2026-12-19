package com.example.smartsplit.domain.invite

import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.ExpenseItem
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.ExpenseSplit
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SyncStatus
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.Inflater

data class InviteMemberPayload(
    val userId: String,
    val displayName: String,
    val role: MemberRole = MemberRole.MEMBER,
    val upiId: String? = null
)

data class InvitePayload(
    val groupId: String,
    val groupName: String,
    val baseCurrency: String,
    val budgetMinor: Long?,
    val inviteCode: String,
    val createdBy: String,
    val members: List<InviteMemberPayload>
)

data class GroupSyncPayload(
    val invite: InvitePayload,
    val expenses: List<Expense>,
    val settlements: List<Settlement>,
    val contributions: List<PoolContribution>
)

sealed interface ParsedInvite {
    data class FullInvite(val payload: InvitePayload) : ParsedInvite
    data class FullSync(val payload: GroupSyncPayload) : ParsedInvite
    data class CodeOnly(val inviteCode: String) : ParsedInvite
    data object Invalid : ParsedInvite
}

/**
 * Pure Kotlin cross-device invite & group-sync codec (API 24+, zero external dependencies).
 *
 * - `SS1-...`: Compact group invite (metadata + members).
 * - `SS2-...`: Full group sync snapshot (metadata + members + expenses + settlements + Trip Pool contributions),
 *   merged automatically by ID + `updatedAt` last-write-wins so every member sees new expenses without approval.
 */
object InviteCodec {

    const val TOKEN_PREFIX = "SS1-"
    const val SYNC_PREFIX = "SS2-"
    private const val MAX_TOKEN_CHARS = 65_536
    private const val MAX_DECOMPRESSED_BYTES = 262_144
    private const val MAX_MEMBERS = 50
    private const val MAX_RECORDS = 300
    private const val MAX_NAME_LEN = 120

    private val SYNC_REGEX = Regex("SS2-[A-Za-z0-9_-]{8,65532}")
    private val TOKEN_REGEX = Regex("SS1-[A-Za-z0-9_-]{8,16380}")
    private val SHORT_CODE_REGEX = Regex("^[A-Za-z0-9]{4,10}$")
    private val LABELED_CODE_REGEX = Regex("invite\\s*code\\s*[:=-]?\\s*([A-Za-z0-9]{4,10})", RegexOption.IGNORE_CASE)
    private val DEEP_LINK_CODE_REGEX = Regex("smartsplit://join/([A-Za-z0-9]{4,10})", RegexOption.IGNORE_CASE)
    private val CURRENCY_REGEX = Regex("^[A-Z]{3}$")

    fun encode(group: Group, members: List<GroupMember>): String {
        val activeMembers = members
            .filter { it.isActive && !it.isDeleted }
            .take(MAX_MEMBERS)

        val json = buildString {
            append('{')
            appendGroupHeader(group, activeMembers, version = 1)
            append('}')
        }
        return TOKEN_PREFIX + base64UrlEncode(deflate(json.toByteArray(StandardCharsets.UTF_8)))
    }

    fun encodeSync(
        group: Group,
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution>
    ): String {
        val activeMembers = members.filter { !it.isDeleted }.take(MAX_MEMBERS)
        val json = buildString {
            append('{')
            appendGroupHeader(group, activeMembers, version = 2)

            append(",\"e\":[")
            expenses.take(MAX_RECORDS).forEachIndexed { idx, e ->
                if (idx > 0) append(',')
                append('{')
                append("\"id\":").append(jsonStr(e.id.take(64))).append(',')
                append("\"t\":").append(jsonStr(sanitizeText(e.title, MAX_NAME_LEN))).append(',')
                append("\"a\":").append(e.amountMinor).append(',')
                append("\"c\":").append(jsonStr(safeCurrency(e.currency))).append(',')
                append("\"r\":").append(jsonStr(e.exchangeRateToBase.take(16))).append(',')
                append("\"d\":").append(e.dateMillis).append(',')
                append("\"cat\":").append(jsonStr(e.category.name)).append(',')
                append("\"st\":").append(jsonStr(e.splitType.name)).append(',')
                if (!e.notes.isNullOrBlank()) append("\"nt\":").append(jsonStr(sanitizeText(e.notes, 300))).append(',')
                if (e.taxMinor > 0L) append("\"tx\":").append(e.taxMinor).append(',')
                if (e.tipMinor > 0L) append("\"tp\":").append(e.tipMinor).append(',')
                if (e.serviceChargeMinor > 0L) append("\"sv\":").append(e.serviceChargeMinor).append(',')
                append("\"cb\":").append(jsonStr(e.createdBy.take(64))).append(',')
                append("\"u\":").append(e.updatedAt).append(',')
                append("\"del\":").append(e.isDeleted).append(',')

                append("\"p\":[")
                e.payers.forEachIndexed { pi, p ->
                    if (pi > 0) append(',')
                    append("{\"i\":").append(jsonStr(p.userId.take(64))).append(",\"a\":").append(p.paidMinor).append('}')
                }
                append("],\"s\":[")
                e.splits.forEachIndexed { si, s ->
                    if (si > 0) append(',')
                    append("{\"i\":").append(jsonStr(s.userId.take(64))).append(",\"a\":").append(s.owedMinor)
                    s.shareValue?.let { sv ->
                        append(",\"v\":").append(jsonStr(sv.stripTrailingZeros().toPlainString().take(16)))
                    }
                    append('}')
                }
                append("],\"it\":[")
                e.items.forEachIndexed { ii, item ->
                    if (ii > 0) append(',')
                    append("{\"id\":").append(jsonStr(item.id.take(64)))
                        .append(",\"n\":").append(jsonStr(sanitizeText(item.name, 80)))
                        .append(",\"a\":").append(item.amountMinor)
                        .append(",\"as\":[")
                    item.assigneeUserIds.forEachIndexed { ai, uid ->
                        if (ai > 0) append(',')
                        append(jsonStr(uid.take(64)))
                    }
                    append("]}")
                }
                append("]}")
            }
            append("],\"st\":[")
            settlements.take(MAX_RECORDS).forEachIndexed { idx, s ->
                if (idx > 0) append(',')
                append("{\"id\":").append(jsonStr(s.id.take(64)))
                    .append(",\"f\":").append(jsonStr(s.fromUserId.take(64)))
                    .append(",\"t\":").append(jsonStr(s.toUserId.take(64)))
                    .append(",\"a\":").append(s.amountMinor)
                    .append(",\"c\":").append(jsonStr(safeCurrency(s.currency)))
                    .append(",\"m\":").append(jsonStr(s.method.name))
                if (!s.referenceNote.isNullOrBlank()) {
                    append(",\"nt\":").append(jsonStr(sanitizeText(s.referenceNote, 160)))
                }
                append(",\"d\":").append(s.dateMillis)
                    .append(",\"cb\":").append(jsonStr(s.createdBy.take(64)))
                    .append(",\"u\":").append(s.updatedAt)
                    .append(",\"del\":").append(s.isDeleted)
                    .append('}')
            }
            append("],\"pc\":[")
            contributions.take(MAX_RECORDS).forEachIndexed { idx, pc ->
                if (idx > 0) append(',')
                append("{\"id\":").append(jsonStr(pc.id.take(64)))
                    .append(",\"i\":").append(jsonStr(pc.userId.take(64)))
                    .append(",\"a\":").append(pc.amountMinor)
                    .append(",\"c\":").append(jsonStr(safeCurrency(pc.currency)))
                if (!pc.note.isNullOrBlank()) {
                    append(",\"nt\":").append(jsonStr(sanitizeText(pc.note, 160)))
                }
                append(",\"d\":").append(pc.dateMillis)
                    .append(",\"cb\":").append(jsonStr(pc.createdBy.take(64)))
                    .append(",\"u\":").append(pc.updatedAt)
                    .append(",\"del\":").append(pc.isDeleted)
                    .append('}')
            }
            append("]}")
        }
        return SYNC_PREFIX + base64UrlEncode(deflate(json.toByteArray(StandardCharsets.UTF_8)))
    }

    private fun StringBuilder.appendGroupHeader(group: Group, members: List<GroupMember>, version: Int) {
        append("\"v\":").append(version).append(',')
        append("\"g\":").append(jsonStr(group.id.take(64))).append(',')
        append("\"n\":").append(jsonStr(sanitizeText(group.name, MAX_NAME_LEN))).append(',')
        append("\"c\":").append(jsonStr(safeCurrency(group.baseCurrency))).append(',')
        if (group.budgetMinor != null && group.budgetMinor > 0L) {
            append("\"b\":").append(group.budgetMinor).append(',')
        }
        append("\"k\":").append(jsonStr(group.inviteCode.uppercase().take(10))).append(',')
        append("\"o\":").append(jsonStr(group.createdBy.take(64))).append(',')
        append("\"m\":[")
        members.forEachIndexed { idx, m ->
            if (idx > 0) append(',')
            append('{')
            append("\"i\":").append(jsonStr(m.userId.take(64))).append(',')
            append("\"n\":").append(jsonStr(sanitizeText(m.displayName, MAX_NAME_LEN))).append(',')
            append("\"r\":").append(jsonStr(if (m.role == MemberRole.ADMIN) "A" else "M"))
            if (!m.upiId.isNullOrBlank()) {
                append(",\"u\":").append(jsonStr(sanitizeText(m.upiId, 80)))
            }
            append('}')
        }
        append(']')
    }

    fun buildShareMessage(group: Group, members: List<GroupMember>): String {
        val token = encode(group, members)
        return buildString {
            append("Join my SmartSplit group \"${group.name}\"\n")
            append("Invite code: ${group.inviteCode}\n")
            append("Link: smartsplit://join/${group.inviteCode}?d=$token\n\n")
            append("Paste this invite in SmartSplit → Groups → Join Code:\n")
            append(token)
        }
    }

    fun buildSyncMessage(
        group: Group,
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution>
    ): String {
        val token = encodeSync(group, members, expenses, settlements, contributions)
        return buildString {
            append("SmartSplit expense sync for \"${group.name}\" (${expenses.count { !it.isDeleted }} expenses)\n")
            append("Link: smartsplit://join/${group.inviteCode}?d=$token\n\n")
            append("Paste in SmartSplit → Groups → Join Code to merge automatically:\n")
            append(token)
        }
    }

    fun parse(rawInput: String): ParsedInvite {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ParsedInvite.Invalid

        // 1. Check for full SS2-... sync snapshot first
        SYNC_REGEX.find(trimmed)?.value?.let { syncToken ->
            decodeSyncToken(syncToken)?.let { return ParsedInvite.FullSync(it) }
            return ParsedInvite.Invalid
        }

        // 2. Check for SS1-... invite token
        TOKEN_REGEX.find(trimmed)?.value?.let { tokenMatch ->
            decodeToken(tokenMatch)?.let { return ParsedInvite.FullInvite(it) }
            return ParsedInvite.Invalid
        }

        // 3. Check for deep-link short code
        DEEP_LINK_CODE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { code ->
            return ParsedInvite.CodeOnly(code.uppercase())
        }

        // 4. Labeled invite code inside a pasted message (e.g. "Invite code: ABC123")
        LABELED_CODE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { code ->
            return ParsedInvite.CodeOnly(code.uppercase())
        }

        // 5. Plain short alphanumeric invite code
        if (SHORT_CODE_REGEX.matches(trimmed)) {
            return ParsedInvite.CodeOnly(trimmed.uppercase())
        }

        return ParsedInvite.Invalid
    }

    fun decodeToken(token: String): InvitePayload? {
        if (!token.startsWith(TOKEN_PREFIX) || token.length > MAX_TOKEN_CHARS) return null
        val jsonText = inflateToken(token.removePrefix(TOKEN_PREFIX)) ?: return null
        return runCatching {
            val root = JsonReader(jsonText).readObject()
            if ((root["v"] as? Number)?.toInt() != 1) return null
            parseHeader(root)
        }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    fun decodeSyncToken(token: String): GroupSyncPayload? {
        if (!token.startsWith(SYNC_PREFIX) || token.length > MAX_TOKEN_CHARS) return null
        val jsonText = inflateToken(token.removePrefix(SYNC_PREFIX)) ?: return null
        return runCatching {
            val root = JsonReader(jsonText).readObject()
            if ((root["v"] as? Number)?.toInt() != 2) return null
            val header = parseHeader(root) ?: return null
            val groupId = header.groupId

            val expenses = (root["e"] as? List<Map<String, Any?>>).orEmpty().take(MAX_RECORDS).mapNotNull { m ->
                val id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = (m["t"] as? String)?.let { sanitizeText(it, MAX_NAME_LEN) }?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val amount = (m["a"] as? Number)?.toLong()?.takeIf { it >= 0L } ?: return@mapNotNull null
                val curr = safeCurrency(m["c"] as? String)
                val rate = (m["r"] as? String)?.takeIf { it.isNotBlank() } ?: "1.0"
                val date = (m["d"] as? Number)?.toLong() ?: 0L
                val cat = runCatching { ExpenseCategory.valueOf(m["cat"] as? String ?: "OTHER") }.getOrDefault(ExpenseCategory.OTHER)
                val splitType = runCatching { SplitType.valueOf(m["st"] as? String ?: "EQUAL") }.getOrDefault(SplitType.EQUAL)
                val notes = (m["nt"] as? String)?.let { sanitizeText(it, 300) }?.takeIf { it.isNotEmpty() }
                val tax = (m["tx"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val tip = (m["tp"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val svc = (m["sv"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val createdBy = (m["cb"] as? String)?.takeIf { it.isNotBlank() } ?: header.createdBy
                val updatedAt = (m["u"] as? Number)?.toLong() ?: date
                val isDeleted = m["del"] as? Boolean ?: false

                val payers = (m["p"] as? List<Map<String, Any?>>).orEmpty().mapNotNull { p ->
                    val uid = (p["i"] as? String)?.takeIf { it.isNotBlank() }
                    val paid = (p["a"] as? Number)?.toLong()?.takeIf { it >= 0L }
                    if (uid != null && paid != null) ExpensePayer(id, uid, paid) else null
                }
                val splits = (m["s"] as? List<Map<String, Any?>>).orEmpty().mapNotNull { s ->
                    val uid = (s["i"] as? String)?.takeIf { it.isNotBlank() }
                    val owed = (s["a"] as? Number)?.toLong()?.takeIf { it >= 0L }
                    val sv = (s["v"] as? String)?.let { runCatching { BigDecimal(it) }.getOrNull() }
                    if (uid != null && owed != null) ExpenseSplit(id, uid, owed, sv) else null
                }
                val items = (m["it"] as? List<Map<String, Any?>>).orEmpty().mapNotNull { itMap ->
                    val itemId = (itMap["id"] as? String)?.takeIf { it.isNotBlank() }
                    val name = (itMap["n"] as? String)?.let { sanitizeText(it, 80) }?.takeIf { it.isNotEmpty() }
                    val itemAmt = (itMap["a"] as? Number)?.toLong()?.takeIf { it >= 0L }
                    val assignees = (itMap["as"] as? List<String>).orEmpty()
                    if (itemId != null && name != null && itemAmt != null) {
                        ExpenseItem(itemId, id, name, itemAmt, assignees)
                    } else null
                }

                Expense(
                    id = id,
                    groupId = groupId,
                    title = title,
                    amountMinor = amount,
                    currency = curr,
                    exchangeRateToBase = rate,
                    dateMillis = date,
                    category = cat,
                    splitType = splitType,
                    notes = notes,
                    taxMinor = tax,
                    tipMinor = tip,
                    serviceChargeMinor = svc,
                    createdBy = createdBy,
                    updatedAt = updatedAt,
                    isDeleted = isDeleted,
                    syncStatus = SyncStatus.PENDING_UPDATE,
                    payers = payers,
                    splits = splits,
                    items = items
                )
            }

            val settlements = (root["st"] as? List<Map<String, Any?>>).orEmpty().take(MAX_RECORDS).mapNotNull { s ->
                val id = (s["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val from = (s["f"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val to = (s["t"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val amount = (s["a"] as? Number)?.toLong()?.takeIf { it > 0L } ?: return@mapNotNull null
                val method = runCatching { PaymentMethod.valueOf(s["m"] as? String ?: "CASH") }.getOrDefault(PaymentMethod.CASH)
                Settlement(
                    id = id,
                    groupId = groupId,
                    fromUserId = from,
                    toUserId = to,
                    amountMinor = amount,
                    currency = safeCurrency(s["c"] as? String),
                    method = method,
                    referenceNote = (s["nt"] as? String)?.let { sanitizeText(it, 160) }?.takeIf { it.isNotEmpty() },
                    dateMillis = (s["d"] as? Number)?.toLong() ?: 0L,
                    createdBy = (s["cb"] as? String)?.takeIf { it.isNotBlank() } ?: from,
                    updatedAt = (s["u"] as? Number)?.toLong() ?: 0L,
                    isDeleted = s["del"] as? Boolean ?: false,
                    syncStatus = SyncStatus.PENDING_UPDATE
                )
            }

            val contributions = (root["pc"] as? List<Map<String, Any?>>).orEmpty().take(MAX_RECORDS).mapNotNull { pc ->
                val id = (pc["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val uid = (pc["i"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val amount = (pc["a"] as? Number)?.toLong()?.takeIf { it > 0L } ?: return@mapNotNull null
                PoolContribution(
                    id = id,
                    groupId = groupId,
                    userId = uid,
                    amountMinor = amount,
                    currency = safeCurrency(pc["c"] as? String),
                    note = (pc["nt"] as? String)?.let { sanitizeText(it, 160) }?.takeIf { it.isNotEmpty() },
                    dateMillis = (pc["d"] as? Number)?.toLong() ?: 0L,
                    createdBy = (pc["cb"] as? String)?.takeIf { it.isNotBlank() } ?: uid,
                    updatedAt = (pc["u"] as? Number)?.toLong() ?: 0L,
                    isDeleted = pc["del"] as? Boolean ?: false,
                    syncStatus = SyncStatus.PENDING_UPDATE
                )
            }

            GroupSyncPayload(header, expenses, settlements, contributions)
        }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseHeader(root: Map<String, Any?>): InvitePayload? {
        val groupId = (root["g"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val groupName = (root["n"] as? String)?.let { sanitizeText(it, MAX_NAME_LEN) }?.takeIf { it.isNotEmpty() } ?: return null
        val currency = safeCurrency(root["c"] as? String)
        val budgetMinor = (root["b"] as? Number)?.toLong()?.takeIf { it > 0L }
        val inviteCode = (root["k"] as? String)?.uppercase()?.filter { it.isLetterOrDigit() }?.takeIf { it.length in 4..10 } ?: return null
        val createdBy = (root["o"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "creator"

        val rawMembers = root["m"] as? List<Map<String, Any?>> ?: emptyList()
        val members = rawMembers.take(MAX_MEMBERS).mapNotNull { m ->
            val uid = (m["i"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = (m["n"] as? String)?.let { sanitizeText(it, MAX_NAME_LEN) }?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val role = if (m["r"] == "A") MemberRole.ADMIN else MemberRole.MEMBER
            val upi = (m["u"] as? String)?.let { sanitizeText(it, 80) }?.takeIf { it.isNotEmpty() }
            InviteMemberPayload(uid, name, role, upi)
        }
        if (members.isEmpty()) return null

        return InvitePayload(
            groupId = groupId.take(64),
            groupName = groupName,
            baseCurrency = currency,
            budgetMinor = budgetMinor,
            inviteCode = inviteCode,
            createdBy = createdBy.take(64),
            members = members
        )
    }

    private fun inflateToken(encodedBody: String): String? {
        val compressed = base64UrlDecode(encodedBody) ?: return null
        val bytes = inflateBounded(compressed, MAX_DECOMPRESSED_BYTES) ?: return null
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun safeCurrency(raw: String?): String =
        raw?.uppercase()?.takeIf { CURRENCY_REGEX.matches(it) } ?: "INR"

    private fun sanitizeText(input: String, maxLen: Int): String =
        input.filter { !it.isISOControl() }.trim().take(maxLen)

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buffer = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflateBounded(input: ByteArray, maxBytes: Int): ByteArray? {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(1024)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && inflater.needsInput()) break
                total += count
                if (total > maxBytes) return null
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64UrlEncode(data: ByteArray): String {
        val out = StringBuilder((data.size * 4 + 2) / 3)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            if (hasB1) out.append(B64_ALPHABET[(triple ushr 6) and 0x3F])
            if (hasB2) out.append(B64_ALPHABET[triple and 0x3F])
            i += 3
        }
        return out.toString()
    }

    private fun base64UrlDecode(text: String): ByteArray? {
        val clean = text.trimEnd('=')
        val len = clean.length
        if (len == 0 || len % 4 == 1) return null
        val out = ByteArrayOutputStream((len * 3) / 4)
        var i = 0
        while (i < len) {
            val c0 = b64Val(clean[i]); if (c0 < 0) return null
            val c1 = if (i + 1 < len) b64Val(clean[i + 1]) else -1; if (c1 < 0) return null
            val hasC2 = i + 2 < len
            val hasC3 = i + 3 < len
            val c2 = if (hasC2) b64Val(clean[i + 2]) else 0; if (hasC2 && c2 < 0) return null
            val c3 = if (hasC3) b64Val(clean[i + 3]) else 0; if (hasC3 && c3 < 0) return null
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.write((triple ushr 16) and 0xFF)
            if (hasC2) out.write((triple ushr 8) and 0xFF)
            if (hasC3) out.write(triple and 0xFF)
            i += 4
        }
        return out.toByteArray()
    }

    private fun b64Val(ch: Char): Int = when (ch) {
        in 'A'..'Z' -> ch - 'A'
        in 'a'..'z' -> ch - 'a' + 26
        in '0'..'9' -> ch - '0' + 52
        '-' -> 62
        '_' -> 63
        else -> -1
    }

    private fun jsonStr(value: String): String = buildString {
        append('"')
        for (c in value) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }

    private class JsonReader(private val s: String) {
        private var pos = 0

        fun readObject(): Map<String, Any?> {
            skipWs()
            expect('{')
            val map = mutableMapOf<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = readString()
                skipWs()
                expect(':')
                skipWs()
                map[key] = readValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun readArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                skipWs()
                list.add(readValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun readValue(): Any? = when (peek()) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> { expectLiteral("true"); true }
            'f' -> { expectLiteral("false"); false }
            'n' -> { expectLiteral("null"); null }
            else -> readNumber()
        }

        private fun readString(): String {
            expect('"')
            val out = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                if (c == '"') return out.toString()
                if (c == '\\') {
                    val esc = s[pos++]
                    when (esc) {
                        '"', '\\', '/' -> out.append(esc)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000c')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            val hex = s.substring(pos, pos + 4)
                            out.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> error("Invalid escape \\$esc")
                    }
                } else {
                    out.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun readNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            val token = s.substring(start, pos)
            return if ('.' in token) token.toDouble() else token.toLong()
        }

        private fun expect(ch: Char) {
            if (pos >= s.length || s[pos] != ch) error("Expected '$ch' at $pos")
            pos++
        }

        private fun expectLiteral(lit: String) {
            if (!s.startsWith(lit, pos)) error("Expected '$lit' at $pos")
            pos += lit.length
        }

        private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }
    }
}
