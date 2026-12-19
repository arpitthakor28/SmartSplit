package com.example.smartsplit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartsplit.data.remote.CloudSyncState
import com.example.smartsplit.data.remote.FirebaseSyncManager
import com.example.smartsplit.data.remote.JoinInviteResult
import com.example.smartsplit.domain.invite.InviteCodec
import com.example.smartsplit.domain.invite.ParsedInvite
import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ActivityLog
import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.BalanceEntry
import com.example.smartsplit.domain.model.DebtTransfer
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.GroupSummary
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.PoolSummary
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.model.User
import com.example.smartsplit.domain.repository.SmartSplitRepository
import com.example.smartsplit.domain.usecase.AddExpenseUseCase
import com.example.smartsplit.domain.usecase.CalculateSplitUseCase
import com.example.smartsplit.domain.usecase.ComputeBalancesUseCase
import com.example.smartsplit.domain.usecase.SettleUpUseCase
import com.example.smartsplit.domain.usecase.SimplifyDebtsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val LOCAL_SELF_ID = "local_me"

data class GroupCardUi(
    val group: Group,
    val memberCount: Int,
    val yourNetMinor: Long,
    val totalSpentMinor: Long
)

data class FriendCardUi(
    val friend: Friend,
    val netBalanceMinor: Long
)

data class AppUiState(
    val isLoading: Boolean = true,
    val currentUser: User = User(id = LOCAL_SELF_ID, name = "You", defaultCurrency = "INR"),
    val groupCards: List<GroupCardUi> = emptyList(),
    val groups: List<Group> = emptyList(),
    val allMembers: List<GroupMember> = emptyList(),
    val allExpenses: List<Expense> = emptyList(),
    val allSettlements: List<com.example.smartsplit.domain.model.Settlement> = emptyList(),
    val allPoolContributions: List<PoolContribution> = emptyList(),
    val friendCards: List<FriendCardUi> = emptyList(),
    val friends: List<Friend> = emptyList(),
    val activityLogs: List<ActivityLog> = emptyList(),
    val pendingSyncCount: Int = 0,
    val cloudSyncState: CloudSyncState = CloudSyncState.NotConfigured,
    val simplifyDebts: Boolean = true,
    val isBusy: Boolean = false
) {
    fun membersFor(groupId: String): List<GroupMember> = allMembers.filter { it.groupId == groupId }
    fun expensesFor(groupId: String): List<Expense> = allExpenses.filter { it.groupId == groupId }
    fun settlementsFor(groupId: String): List<com.example.smartsplit.domain.model.Settlement> =
        allSettlements.filter { it.groupId == groupId }
    fun contributionsFor(groupId: String): List<PoolContribution> =
        allPoolContributions.filter { it.groupId == groupId }
}

sealed interface AppEvent {
    data class Toast(val message: String) : AppEvent
    data class ExpenseDeleted(val expenseId: String, val title: String) : AppEvent
    data class GroupCreated(val groupId: String) : AppEvent
}

@HiltViewModel
class SmartSplitViewModel @Inject constructor(
    private val repository: SmartSplitRepository,
    private val syncManager: FirebaseSyncManager,
    val calculateSplitUseCase: CalculateSplitUseCase,
    private val addExpenseUseCase: AddExpenseUseCase,
    private val computeBalancesUseCase: ComputeBalancesUseCase,
    private val simplifyDebtsUseCase: SimplifyDebtsUseCase,
    private val settleUpUseCase: SettleUpUseCase
) : ViewModel() {

    private val simplifyDebts = MutableStateFlow(true)
    private val isBusy = MutableStateFlow(false)

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<AppEvent> = _events.asSharedFlow()

    val uiState: StateFlow<AppUiState> = combine(
        combine(
            repository.observeCurrentUser(),
            repository.observeGroups(),
            repository.observeAllMembers(),
            repository.observeAllExpenses(),
            repository.observeAllSettlements()
        ) { user, groups, members, expenses, settlements ->
            LedgerSnapshot(user, groups, members, expenses, settlements)
        },
        combine(
            repository.observeFriends(),
            repository.observeAllActivityLogs(),
            repository.observePendingSyncCount(),
            repository.observeAllPoolContributions()
        ) { friends, logs, pending, contributions ->
            MetaSnapshot(friends, logs, pending, contributions)
        },
        combine(simplifyDebts, isBusy, syncManager.syncState) { simp, busy, cloud ->
            Triple(simp, busy, cloud)
        }
    ) { ledger, meta, (simp, busy, cloud) ->
        val cloudUid = when (cloud) {
            is CloudSyncState.Live -> cloud.uid
            is CloudSyncState.Syncing -> cloud.uid
            else -> null
        }
        val baseUser = ledger.user ?: User(id = cloudUid ?: LOCAL_SELF_ID, name = "You", defaultCurrency = "INR")
        val me = if (cloudUid != null && baseUser.id == LOCAL_SELF_ID) baseUser.copy(id = cloudUid) else baseUser

        val groupCards = ledger.groups.map { group ->
            val members = ledger.members.filter { it.groupId == group.id }
            val expenses = ledger.expenses.filter { it.groupId == group.id }
            val settlements = ledger.settlements.filter { it.groupId == group.id }
            val contributions = meta.contributions.filter { it.groupId == group.id }
            val summary = computeBalancesUseCase.summarize(me.id, members, expenses, settlements, contributions)
            GroupCardUi(
                group = group,
                memberCount = members.count { it.isActive && !it.isDeleted },
                yourNetMinor = summary.yourNetBalanceMinor,
                totalSpentMinor = summary.totalSpentMinor
            )
        }

        // Compute net balance per friend across all groups
        val friendCards = meta.friends.map { friend ->
            var net = 0L
            ledger.groups.forEach { group ->
                val members = ledger.members.filter { it.groupId == group.id }
                val hasMe = members.any { it.userId == me.id }
                val hasFriend = members.any { it.userId == friend.friendUserId }
                if (hasMe && hasFriend) {
                    val expenses = ledger.expenses.filter { it.groupId == group.id }
                    val settlements = ledger.settlements.filter { it.groupId == group.id }
                    val contributions = meta.contributions.filter { it.groupId == group.id }
                    val pairwise = simplifyDebtsUseCase.directPairwise(members, expenses, settlements, group.baseCurrency, contributions)
                    pairwise.forEach { transfer ->
                        if (transfer.fromUserId == friend.friendUserId && transfer.toUserId == me.id) net += transfer.amountMinor
                        if (transfer.fromUserId == me.id && transfer.toUserId == friend.friendUserId) net -= transfer.amountMinor
                    }
                }
            }
            FriendCardUi(friend = friend, netBalanceMinor = net)
        }

        AppUiState(
            isLoading = false,
            currentUser = me,
            groupCards = groupCards,
            groups = ledger.groups,
            allMembers = ledger.members,
            allExpenses = ledger.expenses,
            allSettlements = ledger.settlements,
            allPoolContributions = meta.contributions,
            friendCards = friendCards,
            friends = meta.friends,
            activityLogs = meta.logs,
            pendingSyncCount = meta.pending,
            cloudSyncState = cloud,
            simplifyDebts = simp,
            isBusy = busy
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(isLoading = true)
    )

    private data class LedgerSnapshot(
        val user: User?,
        val groups: List<Group>,
        val members: List<GroupMember>,
        val expenses: List<Expense>,
        val settlements: List<com.example.smartsplit.domain.model.Settlement>
    )

    private data class MetaSnapshot(
        val friends: List<Friend>,
        val logs: List<ActivityLog>,
        val pending: Int,
        val contributions: List<PoolContribution>
    )

    fun groupSummary(groupId: String): GroupSummary {
        val s = uiState.value
        return computeBalancesUseCase.summarize(
            currentUserId = s.currentUser.id,
            members = s.membersFor(groupId),
            expenses = s.expensesFor(groupId),
            settlements = s.settlementsFor(groupId),
            contributions = s.contributionsFor(groupId)
        )
    }

    fun groupPoolSummary(groupId: String): PoolSummary {
        val s = uiState.value
        return computeBalancesUseCase.computePoolSummary(
            expenses = s.expensesFor(groupId),
            contributions = s.contributionsFor(groupId)
        )
    }

    fun groupBalances(groupId: String): List<BalanceEntry> {
        val s = uiState.value
        return computeBalancesUseCase(
            members = s.membersFor(groupId),
            expenses = s.expensesFor(groupId),
            settlements = s.settlementsFor(groupId),
            contributions = s.contributionsFor(groupId)
        )
    }

    fun groupTransfers(groupId: String, simplified: Boolean, currency: String): List<DebtTransfer> {
        val s = uiState.value
        return if (simplified) {
            simplifyDebtsUseCase(groupBalances(groupId), currency)
        } else {
            simplifyDebtsUseCase.directPairwise(
                s.membersFor(groupId),
                s.expensesFor(groupId),
                s.settlementsFor(groupId),
                currency,
                s.contributionsFor(groupId)
            )
        }
    }

    /**
     * Strictly Direct / Other Payments balances (excludes Trip Pool contributions and pool-paid expenses).
     */
    fun groupDirectBalances(groupId: String): List<BalanceEntry> {
        val s = uiState.value
        return computeBalancesUseCase.computeDirectBalances(
            members = s.membersFor(groupId),
            expenses = s.expensesFor(groupId),
            settlements = s.settlementsFor(groupId)
        )
    }

    /**
     * Strictly Direct / Other Payments transfers ("who owes whom" for out-of-pocket payments).
     */
    fun groupDirectTransfers(groupId: String, simplified: Boolean, currency: String): List<DebtTransfer> {
        val s = uiState.value
        return if (simplified) {
            simplifyDebtsUseCase(groupDirectBalances(groupId), currency)
        } else {
            val directExpenses = s.expensesFor(groupId).filter { !computeBalancesUseCase.isPoolExpense(it) }
            simplifyDebtsUseCase.directPairwise(
                s.membersFor(groupId),
                directExpenses,
                s.settlementsFor(groupId),
                currency,
                emptyList()
            )
        }
    }

    /**
     * Strictly Trip Pool balances and refund/shortfall transfers (kept separate from Other Payments).
     */
    fun groupPoolBalances(groupId: String): List<BalanceEntry> {
        val s = uiState.value
        return computeBalancesUseCase.computePoolBalances(
            members = s.membersFor(groupId),
            expenses = s.expensesFor(groupId),
            settlements = s.settlementsFor(groupId),
            contributions = s.contributionsFor(groupId)
        )
    }

    fun groupPoolTransfers(groupId: String, currency: String): List<DebtTransfer> {
        return simplifyDebtsUseCase(groupPoolBalances(groupId), currency)
    }

    fun isPoolExpense(expense: Expense): Boolean = computeBalancesUseCase.isPoolExpense(expense)

    fun observeComments(expenseId: String) = repository.observeComments(expenseId)

    fun addComment(groupId: String, expenseId: String, body: String) {
        val clean = body.trim()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val me = uiState.value.currentUser
        viewModelScope.launch {
            repository.addComment(
                com.example.smartsplit.domain.model.Comment(
                    id = "c_${UUID.randomUUID().toString().take(8)}",
                    groupId = groupId,
                    expenseId = expenseId,
                    authorUserId = me.id,
                    body = clean,
                    createdAt = now,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
        }
    }

    fun buildInviteShareMessage(group: Group, members: List<GroupMember>): String =
        "Join my SmartSplit group \"${group.name}\"\nInvite code: ${group.inviteCode}"

    fun buildSyncShareMessage(groupId: String): String? {
        val s = uiState.value
        val group = s.groups.firstOrNull { it.id == groupId } ?: return null
        return InviteCodec.buildSyncMessage(
            group = group,
            members = s.membersFor(groupId),
            expenses = s.expensesFor(groupId),
            settlements = s.settlementsFor(groupId),
            contributions = s.contributionsFor(groupId)
        )
    }

    fun buildInviteToken(group: Group, members: List<GroupMember>): String =
        InviteCodec.encode(group, members)

    fun joinGroupByInviteCode(rawInput: String) {
        val parsed = InviteCodec.parse(rawInput)
        viewModelScope.launch {
            when (parsed) {
                is ParsedInvite.Invalid -> {
                    _events.tryEmit(
                        AppEvent.Toast("Invalid invite. Paste the full invite or sync message from your friend.")
                    )
                }
                is ParsedInvite.CodeOnly -> {
                    joinExistingLocalGroupByCode(parsed.inviteCode)
                }
                is ParsedInvite.FullSync -> {
                    val sync = parsed.payload
                    val header = sync.invite
                    val me = uiState.value.currentUser
                    val existing = repository.findGroupByInviteCode(header.inviteCode)
                    val targetGroupId = existing?.id ?: header.groupId
                    val now = System.currentTimeMillis()

                    // Map remote members safely; keep existing local IDs intact so balances stay linked.
                    val existingMembers = existing?.let { uiState.value.membersFor(it.id) }.orEmpty()
                    val nameToExistingId = existingMembers.associate { it.displayName.lowercase() to it.userId }
                    val idRemap = mutableMapOf<String, String>()
                    val mergedMembers = existingMembers.associateBy { it.userId }.toMutableMap()

                    header.members.forEachIndexed { idx, remote ->
                        val matchedLocalId = nameToExistingId[remote.displayName.lowercase()]
                        val resolvedId = when {
                            matchedLocalId != null -> matchedLocalId
                            remote.userId == me.id -> "peer_${targetGroupId.take(6)}_$idx"
                            else -> remote.userId
                        }
                        idRemap[remote.userId] = resolvedId
                        if (resolvedId !in mergedMembers) {
                            mergedMembers[resolvedId] = GroupMember(
                                groupId = targetGroupId,
                                userId = resolvedId,
                                displayName = remote.displayName,
                                role = remote.role,
                                upiId = remote.upiId,
                                isActive = true,
                                joinedAt = now,
                                updatedAt = now,
                                syncStatus = SyncStatus.PENDING_CREATE
                            )
                        }
                    }

                    if (mergedMembers.none { it.key == me.id }) {
                        mergedMembers[me.id] = GroupMember(
                            groupId = targetGroupId,
                            userId = me.id,
                            displayName = me.name,
                            role = MemberRole.MEMBER,
                            upiId = me.upiId,
                            isActive = true,
                            joinedAt = now,
                            updatedAt = now,
                            syncStatus = SyncStatus.PENDING_CREATE
                        )
                    }

                    fun mapUid(uid: String): String =
                        if (uid == com.example.smartsplit.domain.model.TRIP_POOL_USER_ID) uid
                        else idRemap[uid] ?: uid

                    val remappedExpenses = sync.expenses.map { e ->
                        e.copy(
                            groupId = targetGroupId,
                            createdBy = mapUid(e.createdBy),
                            payers = e.payers.map { it.copy(userId = mapUid(it.userId)) },
                            splits = e.splits.map { it.copy(userId = mapUid(it.userId)) },
                            items = e.items.map { it.copy(assigneeUserIds = it.assigneeUserIds.map(::mapUid)) }
                        )
                    }
                    val remappedSettlements = sync.settlements.map { s ->
                        s.copy(
                            groupId = targetGroupId,
                            fromUserId = mapUid(s.fromUserId),
                            toUserId = mapUid(s.toUserId),
                            createdBy = mapUid(s.createdBy)
                        )
                    }
                    val remappedContributions = sync.contributions.map { pc ->
                        pc.copy(
                            groupId = targetGroupId,
                            userId = mapUid(pc.userId),
                            createdBy = mapUid(pc.createdBy)
                        )
                    }

                    val group = existing ?: Group(
                        id = targetGroupId,
                        name = header.groupName,
                        baseCurrency = header.baseCurrency,
                        startDateMillis = now,
                        budgetMinor = header.budgetMinor,
                        inviteCode = header.inviteCode,
                        createdBy = mapUid(header.createdBy),
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                    val log = ActivityLog(
                        id = UUID.randomUUID().toString(),
                        groupId = targetGroupId,
                        entityId = targetGroupId,
                        actorUserId = me.id,
                        action = ActivityAction.EXPENSE_UPDATED,
                        summary = "Synced updates for \"${group.name}\" directly",
                        timestampMillis = now,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )

                    repository.upsertUser(me)
                    val count = repository.mergeGroupSyncSnapshot(
                        group = group,
                        members = mergedMembers.values.toList(),
                        expenses = remappedExpenses,
                        settlements = remappedSettlements,
                        contributions = remappedContributions,
                        activityLog = log
                    )
                    _events.tryEmit(AppEvent.Toast("Synced $count update(s) into ${group.name}"))
                    _events.tryEmit(AppEvent.GroupCreated(targetGroupId))
                }
                is ParsedInvite.FullInvite -> {
                    val payload = parsed.payload
                    // Prefer real Firestore join when Firebase is configured so we never overwrite the creator's group!
                    if (syncManager.isConfigured) {
                        val me = uiState.value.currentUser
                        when (val remote = syncManager.joinByRemoteInviteCode(payload.inviteCode, me.name, me.upiId)) {
                            is JoinInviteResult.Joined -> {
                                _events.tryEmit(AppEvent.Toast("Joined ${remote.groupName} — syncing live!"))
                                _events.tryEmit(AppEvent.GroupCreated(remote.groupId))
                                return@launch
                            }
                            is JoinInviteResult.Error -> {
                                _events.tryEmit(AppEvent.Toast("Cloud join failed: ${remote.message}"))
                                return@launch
                            }
                            JoinInviteResult.NotFound -> Unit // fall back to local invite import below
                        }
                    }
                    val existing = repository.findGroupByInviteCode(payload.inviteCode)
                    if (existing != null) {
                        joinExistingLocalGroupByCode(existing.inviteCode)
                        return@launch
                    }

                    val now = System.currentTimeMillis()
                    val me = uiState.value.currentUser
                    val importedGroupId = payload.groupId.ifBlank { "g_${UUID.randomUUID().toString().take(8)}" }

                    // Prevent ID collision when both phones use the default local user ID ("local_me").
                    val creatorRemap = mutableMapOf<String, String>()
                    val importedMembers = payload.members.mapIndexed { idx, m ->
                        val resolvedId = if (m.userId == me.id) {
                            val remapped = "peer_${importedGroupId.take(6)}_$idx"
                            creatorRemap[m.userId] = remapped
                            remapped
                        } else {
                            m.userId
                        }
                        GroupMember(
                            groupId = importedGroupId,
                            userId = resolvedId,
                            displayName = m.displayName,
                            role = m.role,
                            upiId = m.upiId,
                            isActive = true,
                            joinedAt = now,
                            updatedAt = now,
                            syncStatus = SyncStatus.PENDING_CREATE
                        )
                    }.toMutableList()

                    // Add the joining user if they are not already listed under their own ID.
                    val meMatchesExistingName = importedMembers.any {
                        it.displayName.equals(me.name, ignoreCase = true) && it.role != MemberRole.ADMIN
                    }
                    if (!meMatchesExistingName && importedMembers.none { it.userId == me.id }) {
                        importedMembers.add(
                            GroupMember(
                                groupId = importedGroupId,
                                userId = me.id,
                                displayName = me.name,
                                role = MemberRole.MEMBER,
                                upiId = me.upiId,
                                isActive = true,
                                joinedAt = now,
                                updatedAt = now,
                                syncStatus = SyncStatus.PENDING_CREATE
                            )
                        )
                    } else if (meMatchesExistingName) {
                        // Claim the matching non-admin placeholder member with this phone's user ID
                        // so future balances map cleanly to "You".
                        val matchIdx = importedMembers.indexOfFirst {
                            it.displayName.equals(me.name, ignoreCase = true) && it.role != MemberRole.ADMIN
                        }
                        if (matchIdx >= 0) {
                            val existingMember = importedMembers[matchIdx]
                            importedMembers[matchIdx] = existingMember.copy(
                                userId = me.id,
                                upiId = me.upiId ?: existingMember.upiId
                            )
                        }
                    }

                    val group = Group(
                        id = importedGroupId,
                        name = payload.groupName,
                        baseCurrency = payload.baseCurrency,
                        startDateMillis = now,
                        budgetMinor = payload.budgetMinor,
                        inviteCode = payload.inviteCode,
                        createdBy = creatorRemap[payload.createdBy] ?: payload.createdBy,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                    val log = ActivityLog(
                        id = UUID.randomUUID().toString(),
                        groupId = importedGroupId,
                        entityId = me.id,
                        actorUserId = me.id,
                        action = ActivityAction.MEMBER_JOINED,
                        summary = "${me.name} joined \"${payload.groupName}\" via invite",
                        timestampMillis = now,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )

                    repository.upsertUser(me)
                    repository.createGroup(group, importedMembers, log)
                    _events.tryEmit(AppEvent.Toast("Joined ${payload.groupName}"))
                    _events.tryEmit(AppEvent.GroupCreated(importedGroupId))
                }
            }
        }
    }

    fun triggerSyncNow() {
        if (!syncManager.isConfigured) {
            _events.tryEmit(AppEvent.Toast("Add app/google-services.json to enable live cloud sync."))
            return
        }
        viewModelScope.launch {
            syncManager.startRealtimeSync()
            val ok = syncManager.pushPendingChanges()
            _events.tryEmit(AppEvent.Toast(if (ok) "Synced with cloud" else "Sync failed, will retry automatically"))
        }
    }

    private suspend fun joinExistingLocalGroupByCode(code: String) {
        val localGroup = repository.findGroupByInviteCode(code)
        if (localGroup == null) {
            if (syncManager.isConfigured) {
                val me = uiState.value.currentUser
                when (val result = syncManager.joinByRemoteInviteCode(code, me.name, me.upiId)) {
                    is JoinInviteResult.Joined -> {
                        _events.tryEmit(AppEvent.Toast("Joined ${result.groupName} — syncing live!"))
                        _events.tryEmit(AppEvent.GroupCreated(result.groupId))
                        return
                    }
                    is JoinInviteResult.NotFound -> {
                        _events.tryEmit(
                            AppEvent.Toast("Group code $code not found in cloud. Ask your friend to open the group and tap Sync Now.")
                        )
                        return
                    }
                    is JoinInviteResult.Error -> {
                        _events.tryEmit(
                            AppEvent.Toast("Sync error: ${result.message}")
                        )
                        return
                    }
                }
            }
            _events.tryEmit(
                AppEvent.Toast("Group $code not found. Add Firebase google-services.json for 6-letter sync, or paste the SS1- invite message.")
            )
            return
        }
        val group = localGroup
        val me = uiState.value.currentUser
        val alreadyMember = uiState.value.membersFor(group.id).any { it.userId == me.id && it.isActive && !it.isDeleted }
        if (alreadyMember) {
            _events.tryEmit(AppEvent.Toast("You are already in ${group.name}"))
            _events.tryEmit(AppEvent.GroupCreated(group.id))
        } else {
            val now = System.currentTimeMillis()
            repository.addGroupMember(
                GroupMember(
                    groupId = group.id,
                    userId = me.id,
                    displayName = me.name,
                    role = MemberRole.MEMBER,
                    upiId = me.upiId,
                    isActive = true,
                    joinedAt = now,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                ),
                ActivityLog(
                    id = UUID.randomUUID().toString(),
                    groupId = group.id,
                    entityId = me.id,
                    actorUserId = me.id,
                    action = ActivityAction.MEMBER_JOINED,
                    summary = "${me.name} joined using invite code $code",
                    timestampMillis = now,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
            _events.tryEmit(AppEvent.Toast("Joined ${group.name}"))
            _events.tryEmit(AppEvent.GroupCreated(group.id))
        }
    }

    fun toggleSimplifyDebts(enabled: Boolean) {
        simplifyDebts.value = enabled
    }

    fun saveProfile(name: String, phone: String?, email: String?, upiId: String?, defaultCurrency: String) {
        val cleanName = name.trim().ifEmpty { "You" }
        val current = uiState.value.currentUser
        viewModelScope.launch {
            repository.upsertUser(
                current.copy(
                    name = cleanName,
                    phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                    email = email?.trim()?.takeIf { it.isNotEmpty() },
                    upiId = upiId?.trim()?.takeIf { it.isNotEmpty() },
                    defaultCurrency = defaultCurrency.uppercase(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            _events.tryEmit(AppEvent.Toast("Profile updated"))
        }
    }

    fun addFriend(name: String, phone: String?, email: String?, upiId: String?) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val now = System.currentTimeMillis()
        val me = uiState.value.currentUser
        val friendId = "f_${UUID.randomUUID().toString().take(8)}"
        viewModelScope.launch {
            repository.upsertFriend(
                Friend(
                    id = friendId,
                    ownerUserId = me.id,
                    friendUserId = "u_${UUID.randomUUID().toString().take(8)}",
                    displayName = cleanName,
                    phone = phone?.trim()?.takeIf { it.isNotEmpty() },
                    email = email?.trim()?.takeIf { it.isNotEmpty() },
                    upiId = upiId?.trim()?.takeIf { it.isNotEmpty() },
                    currency = me.defaultCurrency,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
            _events.tryEmit(AppEvent.Toast("Added $cleanName"))
        }
    }

    fun deleteFriend(friendId: String) {
        viewModelScope.launch {
            repository.softDeleteFriend(friendId)
        }
    }

    fun createGroup(
        name: String,
        baseCurrency: String,
        budgetText: String,
        selectedFriends: List<Friend>,
        extraMemberNames: List<String>
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || isBusy.value) return
        val now = System.currentTimeMillis()
        val me = uiState.value.currentUser
        val groupId = "g_${UUID.randomUUID().toString().take(8)}"
        val inviteCode = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
        val budgetMinor = MoneyFormatter.parseMajorToMinor(budgetText)?.takeIf { it > 0L }

        val group = Group(
            id = groupId,
            name = cleanName,
            baseCurrency = baseCurrency.uppercase(),
            startDateMillis = now,
            budgetMinor = budgetMinor,
            inviteCode = inviteCode,
            createdBy = me.id,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_CREATE
        )

        val members = buildList {
            add(
                GroupMember(
                    groupId = groupId,
                    userId = me.id,
                    displayName = me.name,
                    role = MemberRole.ADMIN,
                    upiId = me.upiId,
                    isActive = true,
                    joinedAt = now,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
            selectedFriends.forEach { friend ->
                add(
                    GroupMember(
                        groupId = groupId,
                        userId = friend.friendUserId,
                        displayName = friend.displayName,
                        role = MemberRole.MEMBER,
                        upiId = friend.upiId,
                        isActive = true,
                        joinedAt = now,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                )
            }
            extraMemberNames
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { rawName ->
                    add(
                        GroupMember(
                            groupId = groupId,
                            userId = "u_${UUID.randomUUID().toString().take(8)}",
                            displayName = rawName,
                            role = MemberRole.MEMBER,
                            isActive = true,
                            joinedAt = now,
                            updatedAt = now,
                            syncStatus = SyncStatus.PENDING_CREATE
                        )
                    )
                }
        }

        val log = ActivityLog(
            id = UUID.randomUUID().toString(),
            groupId = groupId,
            entityId = groupId,
            actorUserId = me.id,
            action = ActivityAction.GROUP_CREATED,
            summary = "${me.name} created \"$cleanName\"",
            timestampMillis = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_CREATE
        )

        viewModelScope.launch {
            isBusy.value = true
            try {
                // Ensure current user record exists locally as well
                repository.upsertUser(me)
                repository.createGroup(group, members, log)
                runCatching { syncManager.pushPendingChanges() }
                _events.tryEmit(AppEvent.GroupCreated(groupId))
            } finally {
                isBusy.value = false
            }
        }
    }

    fun addMemberToGroup(groupId: String, name: String, upiId: String?, friendUserId: String? = null) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val now = System.currentTimeMillis()
        val me = uiState.value.currentUser
        val userId = friendUserId ?: "u_${UUID.randomUUID().toString().take(8)}"
        viewModelScope.launch {
            val member = GroupMember(
                groupId = groupId,
                userId = userId,
                displayName = cleanName,
                role = MemberRole.MEMBER,
                upiId = upiId?.trim()?.takeIf { it.isNotEmpty() },
                isActive = true,
                joinedAt = now,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_CREATE
            )
            val log = ActivityLog(
                id = UUID.randomUUID().toString(),
                groupId = groupId,
                entityId = userId,
                actorUserId = me.id,
                action = ActivityAction.MEMBER_JOINED,
                summary = "$cleanName joined the group",
                timestampMillis = now,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_CREATE
            )
            repository.addGroupMember(member, log)
            _events.tryEmit(AppEvent.Toast("Added $cleanName"))
        }
    }

    fun removeMemberFromGroup(groupId: String, userId: String) {
        viewModelScope.launch {
            repository.removeGroupMember(groupId, userId, uiState.value.currentUser.id)
        }
    }

    fun deleteGroup(groupId: String) {
        viewModelScope.launch {
            repository.softDeleteGroup(groupId)
            _events.tryEmit(AppEvent.Toast("Group removed"))
        }
    }

    fun saveExpense(params: AddExpenseUseCase.Params, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            try {
                when (val result = addExpenseUseCase(params)) {
                    is AppResult.Success -> {
                        _events.tryEmit(AppEvent.Toast("Expense saved"))
                        runCatching { syncManager.pushPendingChanges() }
                        onSuccess()
                    }
                    is AppResult.Failure -> onError(result.error.message)
                }
            } finally {
                isBusy.value = false
            }
        }
    }

    fun deleteExpense(expense: Expense) {
        viewModelScope.launch {
            repository.softDeleteExpense(expense.id, uiState.value.currentUser.id, System.currentTimeMillis())
            _events.tryEmit(AppEvent.ExpenseDeleted(expense.id, expense.title))
        }
    }

    fun undoDeleteExpense(expenseId: String) {
        viewModelScope.launch {
            repository.restoreExpense(expenseId, uiState.value.currentUser.id, System.currentTimeMillis())
        }
    }

    fun recordSettlement(
        groupId: String,
        fromUserId: String,
        fromName: String,
        toUserId: String,
        toName: String,
        amountMinor: Long,
        currency: String,
        method: PaymentMethod,
        note: String?
    ) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            try {
                when (
                    val result = settleUpUseCase(
                        SettleUpUseCase.Params(
                            groupId = groupId,
                            fromUserId = fromUserId,
                            fromName = fromName,
                            toUserId = toUserId,
                            toName = toName,
                            amountMinor = amountMinor,
                            currency = currency,
                            method = method,
                            referenceNote = note,
                            createdBy = uiState.value.currentUser.id
                        )
                    )
                ) {
                    is AppResult.Success -> {
                        runCatching { syncManager.pushPendingChanges() }
                        _events.tryEmit(
                            AppEvent.Toast("Settled ${MoneyFormatter.format(amountMinor, currency)}")
                        )
                    }
                    is AppResult.Failure -> _events.tryEmit(AppEvent.Toast(result.error.message))
                }
            } finally {
                isBusy.value = false
            }
        }
    }

    fun addPoolContribution(
        groupId: String,
        contributors: List<GroupMember>,
        amountMinorEach: Long,
        currency: String,
        note: String?
    ) {
        if (contributors.isEmpty() || amountMinorEach <= 0L || isBusy.value) return
        val now = System.currentTimeMillis()
        val me = uiState.value.currentUser
        val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
        val entries = contributors.map { member ->
            PoolContribution(
                id = "pc_${UUID.randomUUID().toString().take(8)}",
                groupId = groupId,
                userId = member.userId,
                amountMinor = amountMinorEach,
                currency = currency,
                note = cleanNote,
                dateMillis = now,
                createdBy = me.id,
                updatedAt = now,
                isDeleted = false,
                syncStatus = SyncStatus.PENDING_CREATE
            )
        }
        val summaryText = if (contributors.size == 1) {
            "${contributors.first().displayName} contributed ${MoneyFormatter.format(amountMinorEach, currency)} to Trip Pool"
        } else {
            "${contributors.size} members each contributed ${MoneyFormatter.format(amountMinorEach, currency)} to Trip Pool"
        }
        val log = ActivityLog(
            id = UUID.randomUUID().toString(),
            groupId = groupId,
            entityId = entries.first().id,
            actorUserId = me.id,
            action = ActivityAction.POOL_CONTRIBUTION_ADDED,
            summary = summaryText,
            timestampMillis = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_CREATE
        )
        viewModelScope.launch {
            isBusy.value = true
            try {
                repository.savePoolContributions(entries, log)
                runCatching { syncManager.pushPendingChanges() }
                _events.tryEmit(AppEvent.Toast(summaryText))
            } finally {
                isBusy.value = false
            }
        }
    }

    fun deletePoolContribution(contributionId: String) {
        viewModelScope.launch {
            repository.softDeletePoolContribution(
                contributionId = contributionId,
                actorUserId = uiState.value.currentUser.id,
                timestampMillis = System.currentTimeMillis()
            )
            _events.tryEmit(AppEvent.Toast("Contribution removed"))
        }
    }

    fun emitToast(message: String) {
        _events.tryEmit(AppEvent.Toast(message))
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
            _events.tryEmit(AppEvent.Toast("All local data cleared"))
        }
    }
}
