package com.example.smartsplit.domain.invite

import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MemberRole
import java.io.ByteArrayOutputStream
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

sealed interface ParsedInvite {
    data class FullInvite(val payload: InvitePayload) : ParsedInvite
    data class CodeOnly(val inviteCode: String) : ParsedInvite
    data object Invalid : ParsedInvite
}

/**
 * Pure Kotlin cross-device invite codec (works on API 24+ and JVM unit tests with zero extra deps).
 *
 * Encodes a group snapshot as compact JSON -> Deflate -> Base64URL prefixed with `SS1-`.
 * Also extracts either a full `SS1-...` token or a short 6-letter code from pasted WhatsApp text
 * or `smartsplit://join/<CODE>?d=<TOKEN>` deep links.
 */
object InviteCodec {

    const val TOKEN_PREFIX = "SS1-"
    private const val MAX_TOKEN_CHARS = 16_384
    private const val MAX_DECOMPRESSED_BYTES = 32_768
    private const val MAX_MEMBERS = 50
    private const val MAX_NAME_LEN = 80

    private val TOKEN_REGEX = Regex("SS1-[A-Za-z0-9_-]{8,16380}")
    private val SHORT_CODE_REGEX = Regex("^[A-Za-z0-9]{4,10}$")
    private val DEEP_LINK_CODE_REGEX = Regex("smartsplit://join/([A-Za-z0-9]{4,10})", RegexOption.IGNORE_CASE)
    private val CURRENCY_REGEX = Regex("^[A-Z]{3}$")

    fun encode(group: Group, members: List<GroupMember>): String {
        val activeMembers = members
            .filter { it.isActive && !it.isDeleted }
            .take(MAX_MEMBERS)

        val json = buildString {
            append('{')
            append("\"v\":1,")
            append("\"g\":").append(jsonStr(group.id.take(64))).append(',')
            append("\"n\":").append(jsonStr(sanitizeText(group.name, MAX_NAME_LEN))).append(',')
            val curr = group.baseCurrency.uppercase().takeIf { CURRENCY_REGEX.matches(it) } ?: "INR"
            append("\"c\":").append(jsonStr(curr)).append(',')
            if (group.budgetMinor != null && group.budgetMinor > 0L) {
                append("\"b\":").append(group.budgetMinor).append(',')
            }
            append("\"k\":").append(jsonStr(group.inviteCode.uppercase().take(10))).append(',')
            append("\"o\":").append(jsonStr(group.createdBy.take(64))).append(',')
            append("\"m\":[")
            activeMembers.forEachIndexed { idx, m ->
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
            append("]}")
        }

        val compressed = deflate(json.toByteArray(StandardCharsets.UTF_8))
        return TOKEN_PREFIX + base64UrlEncode(compressed)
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

    fun parse(rawInput: String): ParsedInvite {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ParsedInvite.Invalid

        // 1. Check for embedded full SS1-... token anywhere in pasted text or URL
        val tokenMatch = TOKEN_REGEX.find(trimmed)?.value
        if (tokenMatch != null) {
            decodeToken(tokenMatch)?.let { return ParsedInvite.FullInvite(it) }
            return ParsedInvite.Invalid
        }

        // 2. Check for deep-link short code
        val deepLinkMatch = DEEP_LINK_CODE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        if (deepLinkMatch != null) {
            return ParsedInvite.CodeOnly(deepLinkMatch.uppercase())
        }

        // 3. Check for plain short alphanumeric invite code
        if (SHORT_CODE_REGEX.matches(trimmed)) {
            return ParsedInvite.CodeOnly(trimmed.uppercase())
        }

        return ParsedInvite.Invalid
    }

    fun decodeToken(token: String): InvitePayload? {
        if (!token.startsWith(TOKEN_PREFIX) || token.length > MAX_TOKEN_CHARS) return null
        val encodedBody = token.removePrefix(TOKEN_PREFIX)
        val compressed = base64UrlDecode(encodedBody) ?: return null
        val bytes = inflateBounded(compressed, MAX_DECOMPRESSED_BYTES) ?: return null
        val jsonText = String(bytes, StandardCharsets.UTF_8)
        return parseInviteJson(jsonText)
    }

    private fun parseInviteJson(json: String): InvitePayload? = runCatching {
        val root = JsonReader(json).readObject()
        val version = (root["v"] as? Number)?.toInt() ?: return null
        if (version != 1) return null

        val groupId = (root["g"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val groupName = (root["n"] as? String)?.let { sanitizeText(it, MAX_NAME_LEN) }?.takeIf { it.isNotEmpty() } ?: return null
        val currency = (root["c"] as? String)?.uppercase()?.takeIf { CURRENCY_REGEX.matches(it) } ?: "INR"
        val budgetMinor = (root["b"] as? Number)?.toLong()?.takeIf { it > 0L }
        val inviteCode = (root["k"] as? String)?.uppercase()?.filter { it.isLetterOrDigit() }?.takeIf { it.length in 4..10 } ?: return null
        val createdBy = (root["o"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: "creator"

        @Suppress("UNCHECKED_CAST")
        val rawMembers = root["m"] as? List<Map<String, Any?>> ?: emptyList()
        val members = rawMembers.take(MAX_MEMBERS).mapNotNull { m ->
            val uid = (m["i"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = (m["n"] as? String)?.let { sanitizeText(it, MAX_NAME_LEN) }?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val role = if (m["r"] == "A") MemberRole.ADMIN else MemberRole.MEMBER
            val upi = (m["u"] as? String)?.let { sanitizeText(it, 80) }?.takeIf { it.isNotEmpty() }
            InviteMemberPayload(uid, name, role, upi)
        }
        if (members.isEmpty()) return null

        InvitePayload(
            groupId = groupId.take(64),
            groupName = groupName,
            baseCurrency = currency,
            budgetMinor = budgetMinor,
            inviteCode = inviteCode,
            createdBy = createdBy.take(64),
            members = members
        )
    }.getOrNull()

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
                if (total > maxBytes) return null // zip-bomb guard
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

    /** Minimal strict recursive-descent JSON reader (pure Kotlin, zero Android/external dependencies). */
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
