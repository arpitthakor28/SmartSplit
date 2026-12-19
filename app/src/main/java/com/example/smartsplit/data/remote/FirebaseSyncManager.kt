package com.example.smartsplit.data.remote

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.smartsplit.data.local.SmartSplitDatabase
import com.example.smartsplit.data.local.entity.ActivityLogEntity
import com.example.smartsplit.data.local.entity.ExpenseEntity
import com.example.smartsplit.data.local.entity.ExpenseItemAssigneeEntity
import com.example.smartsplit.data.local.entity.ExpenseItemEntity
import com.example.smartsplit.data.local.entity.ExpensePayerEntity
import com.example.smartsplit.data.local.entity.ExpenseSplitEntity
import com.example.smartsplit.data.local.entity.GroupEntity
import com.example.smartsplit.data.local.entity.GroupMemberEntity
import com.example.smartsplit.data.local.entity.PoolContributionEntity
import com.example.smartsplit.data.local.entity.SettlementEntity
import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SyncStatus
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val TAG = "SmartSplitSync"
private const val LOCAL_ID = "local_me"

sealed interface CloudSyncState {
    data object NotConfigured : CloudSyncState
    data object Connecting : CloudSyncState
    data class Syncing(val uid: String) : CloudSyncState
    data class Live(val uid: String, val lastSyncedMillis: Long) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

sealed interface JoinInviteResult {
    data class Joined(val groupId: String, val groupName: String) : JoinInviteResult
    data object NotFound : JoinInviteResult
    data class Error(val message: String) : JoinInviteResult
}

/**
 * Offline-first Cloud Firestore real-time sync engine.
 *
 * Uses the real Firebase Auth UID canonically across Room and Firestore so balances,
 * `memberIds`, `adminIds`, and `firestore.rules` always agree across every device.
 */
@Singleton
class FirebaseSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: SmartSplitDatabase
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _syncState = MutableStateFlow<CloudSyncState>(CloudSyncState.NotConfigured)
    val syncState: StateFlow<CloudSyncState> = _syncState.asStateFlow()

    private val pushRunning = AtomicBoolean(false)
    private var groupsListener: ListenerRegistration? = null
    private val groupSubListeners = ConcurrentHashMap<String, List<ListenerRegistration>>()
    @Volatile private var activeUid: String? = null

    val isConfigured: Boolean
        get() = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

    val currentUid: String?
        get() = activeUid ?: auth()?.currentUser?.uid

    private fun auth(): FirebaseAuth? = if (isConfigured) FirebaseAuth.getInstance() else null
    private fun firestore(): FirebaseFirestore? = if (isConfigured) FirebaseFirestore.getInstance() else null

    suspend fun ensureSignedIn(): String? {
        val firebaseAuth = auth() ?: return null
        return runCatching {
            val current = firebaseAuth.currentUser ?: firebaseAuth.signInAnonymously().await().user
            current?.uid.also { activeUid = it }
        }.onFailure { err ->
            Log.e(TAG, "Firebase Auth failed", err)
            _syncState.value = CloudSyncState.Error("Auth failed: ${err.message ?: "Enable Anonymous Sign-In in Firebase"}")
        }.getOrNull()
    }

    fun triggerImmediatePush() {
        if (!isConfigured) return
        scope.launch {
            pushPendingChanges()
        }
    }

    fun startRealtimeSync() {
        if (!isConfigured) {
            _syncState.value = CloudSyncState.NotConfigured
            return
        }
        scope.launch {
            _syncState.value = CloudSyncState.Connecting
            val uid = ensureSignedIn() ?: return@launch
            val db = firestore() ?: return@launch

            groupsListener?.remove()
            groupsListener = db.collection("groups")
                .whereArrayContains("memberIds", uid)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.e(TAG, "Groups listener error", error)
                        _syncState.value = CloudSyncState.Error("Sync error: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    scope.launch {
                        val activeGroupIds = mutableSetOf<String>()
                        snapshot.documents.forEach { doc ->
                            val entity = doc.toGroupEntity() ?: return@forEach
                            activeGroupIds += entity.id
                            upsertRemoteGroup(entity)
                            attachGroupSubListeners(db, entity.id)
                        }
                        groupSubListeners.keys.toList().forEach { gid ->
                            if (gid !in activeGroupIds) {
                                groupSubListeners.remove(gid)?.forEach { it.remove() }
                            }
                        }
                        _syncState.value = CloudSyncState.Live(uid, System.currentTimeMillis())
                    }
                }

            pushPendingChanges()
        }
    }

    fun stopRealtimeSync() {
        groupsListener?.remove()
        groupsListener = null
        groupSubListeners.values.flatten().forEach { it.remove() }
        groupSubListeners.clear()
    }

    /**
     * Joins a remote group using its 6-letter invite code via `invites/{code}`
     * and atomically registers this device's Firebase UID as a `MEMBER`.
     */
    suspend fun joinByRemoteInviteCode(code: String, displayName: String, upiId: String?): JoinInviteResult {
        val db = firestore() ?: return JoinInviteResult.Error("Firebase not configured on this device")
        val uid = ensureSignedIn()
            ?: return JoinInviteResult.Error("Sign-in failed. Enable Anonymous Sign-In in Firebase Console.")
        val cleanCode = code.trim().uppercase()

        return try {
            val inviteSnap = db.collection("invites").document(cleanCode).get().await()
            if (!inviteSnap.exists()) {
                return JoinInviteResult.NotFound
            }
            val groupId = inviteSnap.getString("groupId") ?: return JoinInviteResult.NotFound
            val groupName = inviteSnap.getString("groupName") ?: "Group"
            val now = System.currentTimeMillis()

            val groupRef = db.collection("groups").document(groupId)
            val memberDoc = hashMapOf<String, Any?>(
                "groupId" to groupId,
                "userId" to uid,
                "displayName" to displayName.trim().ifEmpty { "Member" }.take(100),
                "role" to MemberRole.MEMBER.name,
                "upiId" to upiId?.trim()?.takeIf { it.length >= 3 },
                "isActive" to true,
                "joinedAt" to now,
                "updatedAt" to now,
                "isDeleted" to false,
                "syncStatus" to SyncStatus.SYNCED.name
            )

            // Atomic batch so Firestore getAfter() self-join rules pass cleanly.
            val batch = db.batch()
            batch.update(
                groupRef,
                mapOf(
                    "memberIds" to FieldValue.arrayUnion(uid),
                    "updatedAt" to now,
                    "syncStatus" to SyncStatus.SYNCED.name
                )
            )
            batch.set(groupRef.collection("members").document(uid), memberDoc, SetOptions.merge())
            batch.commit().await()

            // Immediately refresh listeners AND download group + subcollections so caller sees data right away.
            runCatching {
                val gSnap = groupRef.get().await()
                gSnap.toGroupEntity()?.let { upsertRemoteGroup(it) }
                attachGroupSubListeners(db, groupId)
            }
            startRealtimeSync()
            JoinInviteResult.Joined(groupId, groupName)
        } catch (err: Exception) {
            Log.e(TAG, "joinByRemoteInviteCode failed for $cleanCode", err)
            val msg = err.message ?: "Failed to join group"
            _syncState.value = CloudSyncState.Error("Join failed: $msg")
            JoinInviteResult.Error(msg)
        }
    }

    /**
     * Uploads every locally modified record (`syncStatus != SYNCED`) to Firestore.
     * Guarded against overlapping concurrent runs.
     */
    suspend fun pushPendingChanges(): Boolean {
        val db = firestore() ?: return true
        val uid = ensureSignedIn() ?: return false
        if (!pushRunning.compareAndSet(false, true)) return true
        _syncState.value = CloudSyncState.Syncing(uid)

        fun String.toRemote() = if (this == LOCAL_ID) uid else this
        fun creatorOf(id: String) = if (id.isBlank() || id == LOCAL_ID) uid else id

        var allOk = true
        var firstError: String? = null
        fun fail(what: String, t: Throwable) {
            allOk = false
            if (firstError == null) firstError = "$what: ${t.message}"
            Log.e(TAG, "Push failed for $what", t)
        }

        try {
            val groupDao = database.groupDao()
            val expenseDao = database.expenseDao()
            val settlementDao = database.settlementDao()
            val poolDao = database.poolContributionDao()
            val activityDao = database.activityDao()

            // 1. Pending groups (+ invite lookup doc + pending members inside one atomic batch)
            val pushedMemberKeys = mutableSetOf<String>()
            runCatching { groupDao.getPendingGroups() }
                .onFailure { fail("read pending groups", it) }
                .getOrDefault(emptyList())
                .forEach { g ->
                    runCatching {
                        val members = groupDao.getMembersSync(g.id)
                        val creator = creatorOf(g.createdBy)
                        val memberIds = buildSet {
                            add(uid)
                            add(creator)
                            members.filter { it.isActive }.forEach { add(it.userId.toRemote()) }
                        }.toList()
                        val adminIds = buildSet {
                            members.filter { it.role == MemberRole.ADMIN && it.isActive }
                                .forEach { add(it.userId.toRemote()) }
                            if (isEmpty()) add(uid)
                        }.toList()

                        val groupRef = db.collection("groups").document(g.id)
                        val iAmAdmin = creator == uid || adminIds.contains(uid)
                        val batch = db.batch()
                        var opCount = 0

                        if (iAmAdmin) {
                            val data = hashMapOf<String, Any?>(
                                "id" to g.id,
                                "name" to g.name.take(100),
                                "baseCurrency" to g.baseCurrency,
                                "budgetMinor" to g.budgetMinor,
                                "startDateMillis" to g.startDateMillis,
                                "endDateMillis" to g.endDateMillis,
                                "inviteCode" to g.inviteCode,
                                "createdBy" to creator,
                                "memberIds" to memberIds,
                                "adminIds" to adminIds,
                                "updatedAt" to g.updatedAt,
                                "isDeleted" to g.isDeleted,
                                "syncStatus" to SyncStatus.SYNCED.name
                            )
                            batch.set(groupRef, data, SetOptions.merge())
                            opCount++

                            if (!g.isDeleted && g.inviteCode.isNotBlank()) {
                                val code = g.inviteCode.uppercase()
                                batch.set(
                                    db.collection("invites").document(code),
                                    mapOf(
                                        "inviteCode" to code,
                                        "groupId" to g.id,
                                        "groupName" to g.name.take(100),
                                        "createdBy" to creator,
                                        "updatedAt" to g.updatedAt
                                    ),
                                    SetOptions.merge()
                                )
                                opCount++
                            }
                        }

                        val pendingMembers = groupDao.getPendingMembers(g.id)
                            .filter { iAmAdmin || it.userId.toRemote() == uid }
                        for (m in pendingMembers) {
                            val rid = m.userId.toRemote()
                            val mData = hashMapOf<String, Any?>(
                                "groupId" to g.id,
                                "userId" to rid,
                                "displayName" to m.displayName.take(100).ifBlank { "Member" },
                                "role" to m.role.name,
                                "upiId" to m.upiId?.trim()?.takeIf { it.length >= 3 },
                                "isActive" to m.isActive,
                                "joinedAt" to m.joinedAt,
                                "updatedAt" to m.updatedAt,
                                "isDeleted" to m.isDeleted,
                                "syncStatus" to SyncStatus.SYNCED.name
                            )
                            batch.set(groupRef.collection("members").document(rid), mData, SetOptions.merge())
                            opCount++
                        }

                        if (opCount > 0) {
                            batch.commit().await()
                            pendingMembers.forEach { m ->
                                groupDao.markMemberSynced(g.id, m.userId, m.updatedAt)
                                pushedMemberKeys += "${g.id}:${m.userId}"
                            }
                            if (iAmAdmin) groupDao.markGroupSynced(g.id, g.updatedAt)
                        }
                    }.onFailure { fail("group ${g.id}", it) }
                }

            // 1b. Standalone pending members (e.g. member added to an already-SYNCED group!)
            runCatching { groupDao.getAllPendingMembers() }
                .onFailure { fail("read pending members", it) }
                .getOrDefault(emptyList())
                .filter { "${it.groupId}:${it.userId}" !in pushedMemberKeys }
                .forEach { m ->
                    runCatching {
                        val rid = m.userId.toRemote()
                        val mData = hashMapOf<String, Any?>(
                            "groupId" to m.groupId,
                            "userId" to rid,
                            "displayName" to m.displayName.take(100).ifBlank { "Member" },
                            "role" to m.role.name,
                            "upiId" to m.upiId?.trim()?.takeIf { it.length >= 3 },
                            "isActive" to m.isActive,
                            "joinedAt" to m.joinedAt,
                            "updatedAt" to m.updatedAt,
                            "isDeleted" to m.isDeleted,
                            "syncStatus" to SyncStatus.SYNCED.name
                        )
                        db.collection("groups").document(m.groupId)
                            .collection("members").document(rid)
                            .set(mData, SetOptions.merge()).await()
                        groupDao.markMemberSynced(m.groupId, m.userId, m.updatedAt)
                    }.onFailure { fail("member ${m.userId}", it) }
                }

            // 2. Expenses (atomic document with embedded payers, splits, items arrays)
            runCatching { expenseDao.getPendingExpensesWithDetails() }
                .onFailure { fail("read pending expenses", it) }
                .getOrDefault(emptyList())
                .forEach { ewd ->
                    val e = ewd.expense
                    runCatching {
                        val data = hashMapOf<String, Any?>(
                            "id" to e.id,
                            "groupId" to e.groupId,
                            "title" to e.title.take(200),
                            "amountMinor" to e.amountMinor,
                            "currency" to e.currency,
                            "exchangeRateToBase" to e.exchangeRateToBase,
                            "dateMillis" to e.dateMillis,
                            "category" to e.category.name,
                            "splitType" to e.splitType.name,
                            "notes" to e.notes,
                            "taxMinor" to e.taxMinor,
                            "tipMinor" to e.tipMinor,
                            "serviceChargeMinor" to e.serviceChargeMinor,
                            "createdBy" to creatorOf(e.createdBy),
                            "updatedAt" to e.updatedAt,
                            "isDeleted" to e.isDeleted,
                            "syncStatus" to SyncStatus.SYNCED.name,
                            "payers" to ewd.payers.filter { !it.isDeleted }.map {
                                mapOf("userId" to it.userId.toRemote(), "paidMinor" to it.paidMinor)
                            },
                            "splits" to ewd.splits.filter { !it.isDeleted }.map {
                                mapOf("userId" to it.userId.toRemote(), "owedMinor" to it.owedMinor, "shareValue" to it.shareValue)
                            },
                            "items" to ewd.items.filter { !it.item.isDeleted }.map { iw ->
                                mapOf(
                                    "id" to iw.item.id,
                                    "name" to iw.item.name,
                                    "amountMinor" to iw.item.amountMinor,
                                    "assigneeUserIds" to iw.assignees.filter { !it.isDeleted }.map { it.userId.toRemote() }
                                )
                            }
                        )
                        db.collection("groups").document(e.groupId)
                            .collection("expenses").document(e.id)
                            .set(data, SetOptions.merge()).await()
                        expenseDao.markExpenseSynced(e.id, e.updatedAt)
                    }.onFailure { fail("expense ${e.id}", it) }
                }

            // 3. Settlements
            runCatching { settlementDao.getPendingSettlements() }
                .onFailure { fail("read pending settlements", it) }
                .getOrDefault(emptyList())
                .forEach { s ->
                    runCatching {
                        val data = hashMapOf<String, Any?>(
                            "id" to s.id,
                            "groupId" to s.groupId,
                            "fromUserId" to s.fromUserId.toRemote(),
                            "toUserId" to s.toUserId.toRemote(),
                            "amountMinor" to s.amountMinor,
                            "currency" to s.currency,
                            "method" to s.method.name,
                            "referenceNote" to s.referenceNote,
                            "dateMillis" to s.dateMillis,
                            "createdBy" to creatorOf(s.createdBy),
                            "updatedAt" to s.updatedAt,
                            "isDeleted" to s.isDeleted,
                            "syncStatus" to SyncStatus.SYNCED.name
                        )
                        db.collection("groups").document(s.groupId)
                            .collection("settlements").document(s.id)
                            .set(data, SetOptions.merge()).await()
                        settlementDao.markSettlementSynced(s.id, s.updatedAt)
                    }.onFailure { fail("settlement ${s.id}", it) }
                }

            // 4. Trip pool contributions
            runCatching { poolDao.getPendingContributions() }
                .onFailure { fail("read pending contributions", it) }
                .getOrDefault(emptyList())
                .forEach { pc ->
                    runCatching {
                        val data = hashMapOf<String, Any?>(
                            "id" to pc.id,
                            "groupId" to pc.groupId,
                            "userId" to pc.userId.toRemote(),
                            "amountMinor" to pc.amountMinor,
                            "currency" to pc.currency,
                            "note" to pc.note,
                            "dateMillis" to pc.dateMillis,
                            "createdBy" to creatorOf(pc.createdBy),
                            "updatedAt" to pc.updatedAt,
                            "isDeleted" to pc.isDeleted,
                            "syncStatus" to SyncStatus.SYNCED.name
                        )
                        db.collection("groups").document(pc.groupId)
                            .collection("poolContributions").document(pc.id)
                            .set(data, SetOptions.merge()).await()
                        poolDao.markContributionSynced(pc.id, pc.updatedAt)
                    }.onFailure { fail("contribution ${pc.id}", it) }
                }

            // 5. Activity logs (append-only)
            runCatching { activityDao.getPendingLogs() }
                .onFailure { fail("read pending logs", it) }
                .getOrDefault(emptyList())
                .forEach { log ->
                    runCatching {
                        val data = hashMapOf<String, Any?>(
                            "id" to log.id,
                            "groupId" to log.groupId,
                            "entityId" to log.entityId.ifBlank { log.groupId },
                            "actorUserId" to uid,
                            "action" to log.action.name,
                            "summary" to log.summary.take(500).ifBlank { log.action.name },
                            "timestampMillis" to log.timestampMillis,
                            "updatedAt" to log.updatedAt,
                            "isDeleted" to false,
                            "syncStatus" to SyncStatus.SYNCED.name
                        )
                        db.collection("groups").document(log.groupId)
                            .collection("activityLogs").document(log.id)
                            .set(data).await()
                        activityDao.markLogSynced(log.id, log.updatedAt)
                    }.onFailure { fail("log ${log.id}", it) }
                }

            _syncState.value = if (allOk) CloudSyncState.Live(uid, System.currentTimeMillis())
            else CloudSyncState.Error(firstError ?: "Sync failed")
            return allOk
        } finally {
            pushRunning.set(false)
        }
    }

    private fun attachGroupSubListeners(db: FirebaseFirestore, groupId: String) {
        if (groupSubListeners.containsKey(groupId)) return
        val groupRef = db.collection("groups").document(groupId)
        val regs = listOf(
            groupRef.collection("members").addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TAG, "members listener error ($groupId)", err)
                    _syncState.value = CloudSyncState.Error("Members sync: ${err.message}")
                }
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        doc.toMemberEntity(groupId)?.let { upsertRemoteMember(it) }
                    }
                }
            },
            groupRef.collection("expenses").addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.e(TAG, "expenses listener error ($groupId)", err)
                    _syncState.value = CloudSyncState.Error("Expenses sync: ${err.message}")
                }
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc -> upsertRemoteExpense(doc, groupId) }
                }
            },
            groupRef.collection("settlements").addSnapshotListener { snap, err ->
                if (err != null) Log.e(TAG, "settlements listener error ($groupId)", err)
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        doc.toSettlementEntity(groupId)?.let { upsertRemoteSettlement(it) }
                    }
                }
            },
            groupRef.collection("poolContributions").addSnapshotListener { snap, err ->
                if (err != null) Log.e(TAG, "pool listener error ($groupId)", err)
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        doc.toPoolContributionEntity(groupId)?.let { upsertRemoteContribution(it) }
                    }
                }
            },
            groupRef.collection("activityLogs").addSnapshotListener { snap, err ->
                if (err != null) Log.e(TAG, "logs listener error ($groupId)", err)
                snap ?: return@addSnapshotListener
                scope.launch {
                    snap.documents.forEach { doc ->
                        doc.toActivityLogEntity(groupId)?.let { upsertRemoteLog(it) }
                    }
                }
            }
        )
        groupSubListeners[groupId] = regs
    }

    private suspend fun upsertRemoteGroup(remote: GroupEntity) {
        val local = database.groupDao().getGroupById(remote.id)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            database.groupDao().upsertGroup(remote)
        }
    }

    private suspend fun upsertRemoteMember(remote: GroupMemberEntity) {
        val local = database.groupDao().getMember(remote.groupId, remote.userId)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            database.groupDao().upsertMember(remote)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun upsertRemoteExpense(doc: DocumentSnapshot, groupId: String) {
        val id = doc.getString("id") ?: return
        val updatedAt = doc.getLong("updatedAt") ?: 0L
        val local = database.expenseDao().getExpenseById(id)
        if (local != null && updatedAt < local.updatedAt) return

        val entity = ExpenseEntity(
            id = id,
            groupId = groupId,
            title = doc.getString("title") ?: return,
            amountMinor = doc.getLong("amountMinor") ?: 0L,
            currency = doc.getString("currency") ?: "INR",
            exchangeRateToBase = doc.getString("exchangeRateToBase") ?: "1.0",
            dateMillis = doc.getLong("dateMillis") ?: updatedAt,
            category = runCatching { ExpenseCategory.valueOf(doc.getString("category") ?: "OTHER") }.getOrDefault(ExpenseCategory.OTHER),
            splitType = runCatching { SplitType.valueOf(doc.getString("splitType") ?: "EQUAL") }.getOrDefault(SplitType.EQUAL),
            notes = doc.getString("notes"),
            receiptPhotoUri = doc.getString("receiptPhotoUri"),
            taxMinor = doc.getLong("taxMinor") ?: 0L,
            tipMinor = doc.getLong("tipMinor") ?: 0L,
            serviceChargeMinor = doc.getLong("serviceChargeMinor") ?: 0L,
            createdBy = doc.getString("createdBy") ?: "",
            updatedAt = updatedAt,
            isDeleted = doc.getBoolean("isDeleted") ?: false,
            syncStatus = SyncStatus.SYNCED
        )
        val payers = (doc.get("payers") as? List<Map<String, Any?>>).orEmpty().mapNotNull { m ->
            val uid = m["userId"] as? String
            val paid = (m["paidMinor"] as? Number)?.toLong()
            if (uid != null && paid != null) ExpensePayerEntity(id, uid, paid, updatedAt, false) else null
        }
        val splits = (doc.get("splits") as? List<Map<String, Any?>>).orEmpty().mapNotNull { m ->
            val uid = m["userId"] as? String
            val owed = (m["owedMinor"] as? Number)?.toLong()
            if (uid != null && owed != null) ExpenseSplitEntity(id, uid, owed, m["shareValue"] as? String, updatedAt, false) else null
        }
        val rawItems = (doc.get("items") as? List<Map<String, Any?>>).orEmpty()
        val items = mutableListOf<ExpenseItemEntity>()
        val assignees = mutableListOf<ExpenseItemAssigneeEntity>()
        rawItems.forEach { m ->
            val itemId = m["id"] as? String ?: return@forEach
            val name = m["name"] as? String ?: "Item"
            val amt = (m["amountMinor"] as? Number)?.toLong() ?: 0L
            items += ExpenseItemEntity(itemId, id, name, amt, updatedAt, false)
            (m["assigneeUserIds"] as? List<String>).orEmpty().distinct().forEach { uid ->
                assignees += ExpenseItemAssigneeEntity(itemId, uid, updatedAt, false)
            }
        }
        database.withTransaction {
            database.expenseDao().replaceExpenseWithDetails(entity, payers, splits, items, assignees)
        }
    }

    private suspend fun upsertRemoteSettlement(remote: SettlementEntity) {
        val local = database.settlementDao().getById(remote.id)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            database.settlementDao().upsert(remote)
        }
    }

    private suspend fun upsertRemoteContribution(remote: PoolContributionEntity) {
        val local = database.poolContributionDao().getById(remote.id)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            database.poolContributionDao().upsertAll(listOf(remote))
        }
    }

    private suspend fun upsertRemoteLog(remote: ActivityLogEntity) {
        val local = database.activityDao().getLogById(remote.id)
        if (local == null) {
            database.activityDao().upsertLog(remote)
        }
    }

    private fun DocumentSnapshot.toGroupEntity(): GroupEntity? {
        return GroupEntity(
            id = getString("id") ?: return null,
            name = getString("name") ?: return null,
            coverImageUrl = getString("coverImageUrl"),
            baseCurrency = getString("baseCurrency") ?: "INR",
            startDateMillis = getLong("startDateMillis"),
            endDateMillis = getLong("endDateMillis"),
            budgetMinor = getLong("budgetMinor"),
            inviteCode = getString("inviteCode") ?: return null,
            createdBy = getString("createdBy") ?: "",
            updatedAt = getLong("updatedAt") ?: 0L,
            isDeleted = getBoolean("isDeleted") ?: false,
            syncStatus = SyncStatus.SYNCED
        )
    }

    private fun DocumentSnapshot.toMemberEntity(groupId: String): GroupMemberEntity? {
        return GroupMemberEntity(
            groupId = groupId,
            userId = getString("userId") ?: return null,
            displayName = getString("displayName") ?: return null,
            role = runCatching { MemberRole.valueOf(getString("role") ?: "MEMBER") }.getOrDefault(MemberRole.MEMBER),
            upiId = getString("upiId"),
            photoUrl = getString("photoUrl"),
            isActive = getBoolean("isActive") ?: true,
            joinedAt = getLong("joinedAt") ?: 0L,
            updatedAt = getLong("updatedAt") ?: 0L,
            isDeleted = getBoolean("isDeleted") ?: false,
            syncStatus = SyncStatus.SYNCED
        )
    }

    private fun DocumentSnapshot.toSettlementEntity(groupId: String): SettlementEntity? {
        return SettlementEntity(
            id = getString("id") ?: return null,
            groupId = groupId,
            fromUserId = getString("fromUserId") ?: return null,
            toUserId = getString("toUserId") ?: return null,
            amountMinor = getLong("amountMinor") ?: return null,
            currency = getString("currency") ?: "INR",
            method = runCatching { PaymentMethod.valueOf(getString("method") ?: "CASH") }.getOrDefault(PaymentMethod.CASH),
            referenceNote = getString("referenceNote"),
            dateMillis = getLong("dateMillis") ?: 0L,
            createdBy = getString("createdBy") ?: "",
            updatedAt = getLong("updatedAt") ?: 0L,
            isDeleted = getBoolean("isDeleted") ?: false,
            syncStatus = SyncStatus.SYNCED
        )
    }

    private fun DocumentSnapshot.toPoolContributionEntity(groupId: String): PoolContributionEntity? {
        return PoolContributionEntity(
            id = getString("id") ?: return null,
            groupId = groupId,
            userId = getString("userId") ?: return null,
            amountMinor = getLong("amountMinor") ?: return null,
            currency = getString("currency") ?: "INR",
            note = getString("note"),
            dateMillis = getLong("dateMillis") ?: 0L,
            createdBy = getString("createdBy") ?: "",
            updatedAt = getLong("updatedAt") ?: 0L,
            isDeleted = getBoolean("isDeleted") ?: false,
            syncStatus = SyncStatus.SYNCED
        )
    }

    private fun DocumentSnapshot.toActivityLogEntity(groupId: String): ActivityLogEntity? {
        return ActivityLogEntity(
            id = getString("id") ?: return null,
            groupId = groupId,
            entityId = getString("entityId") ?: "",
            actorUserId = getString("actorUserId") ?: "",
            action = runCatching { ActivityAction.valueOf(getString("action") ?: "EXPENSE_ADDED") }.getOrDefault(ActivityAction.EXPENSE_ADDED),
            summary = getString("summary") ?: "",
            previousSnapshotJson = getString("previousSnapshotJson"),
            timestampMillis = getLong("timestampMillis") ?: 0L,
            updatedAt = getLong("updatedAt") ?: 0L,
            isDeleted = getBoolean("isDeleted") ?: false,
            syncStatus = SyncStatus.SYNCED
        )
    }
}
