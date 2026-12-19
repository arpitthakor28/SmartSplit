package com.example.smartsplit.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.smartsplit.data.local.SmartSplitDatabase
import com.example.smartsplit.data.remote.FirebaseSyncManager
import com.example.smartsplit.data.sync.SyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Provider
import com.example.smartsplit.data.local.entity.ActivityLogEntity
import com.example.smartsplit.data.local.entity.CommentEntity
import com.example.smartsplit.data.local.entity.ExpenseEntity
import com.example.smartsplit.data.local.entity.ExpenseItemAssigneeEntity
import com.example.smartsplit.data.local.entity.ExpenseItemEntity
import com.example.smartsplit.data.local.entity.ExpensePayerEntity
import com.example.smartsplit.data.local.entity.ExpenseSplitEntity
import com.example.smartsplit.data.local.entity.FriendEntity
import com.example.smartsplit.data.local.entity.GroupEntity
import com.example.smartsplit.data.local.entity.GroupMemberEntity
import com.example.smartsplit.data.local.entity.PoolContributionEntity
import com.example.smartsplit.data.local.entity.SettlementEntity
import com.example.smartsplit.data.local.entity.UserEntity
import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ActivityLog
import com.example.smartsplit.domain.model.Comment
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.model.User
import com.example.smartsplit.domain.repository.SmartSplitRepository
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class SmartSplitRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: SmartSplitDatabase,
    private val syncManagerProvider: Provider<FirebaseSyncManager>
) : SmartSplitRepository {

    private fun scheduleSync() {
        runCatching { syncManagerProvider.get().triggerImmediatePush() }
        runCatching { SyncWorker.enqueueImmediate(context) }
    }

    private val userDao = database.userDao()
    private val friendDao = database.friendDao()
    private val groupDao = database.groupDao()
    private val expenseDao = database.expenseDao()
    private val settlementDao = database.settlementDao()
    private val poolContributionDao = database.poolContributionDao()
    private val activityDao = database.activityDao()

    override fun observeCurrentUser(): Flow<User?> =
        userDao.observeCurrentUser().map { it?.toDomain() }

    override fun observeGroups(): Flow<List<Group>> =
        groupDao.observeGroups().map { list -> list.map { it.toDomain() } }

    override fun observeGroup(groupId: String): Flow<Group?> =
        groupDao.observeGroup(groupId).map { it?.toDomain() }

    override fun observeGroupMembers(groupId: String): Flow<List<GroupMember>> =
        groupDao.observeMembers(groupId).map { list -> list.map { it.toDomain() } }

    override fun observeAllMembers(): Flow<List<GroupMember>> =
        groupDao.observeAllMembers().map { list -> list.map { it.toDomain() } }

    override fun observeExpenses(groupId: String): Flow<List<Expense>> =
        expenseDao.observeExpensesWithDetails(groupId).map { list -> list.map { it.toDomain() } }

    override fun observeAllExpenses(): Flow<List<Expense>> =
        expenseDao.observeAllExpensesWithDetails().map { list -> list.map { it.toDomain() } }

    override fun observeExpense(expenseId: String): Flow<Expense?> =
        expenseDao.observeExpenseWithDetails(expenseId).map { it?.toDomain() }

    override fun observeSettlements(groupId: String): Flow<List<Settlement>> =
        settlementDao.observeSettlements(groupId).map { list -> list.map { it.toDomain() } }

    override fun observeAllSettlements(): Flow<List<Settlement>> =
        settlementDao.observeAllSettlements().map { list -> list.map { it.toDomain() } }

    override fun observePoolContributions(groupId: String): Flow<List<PoolContribution>> =
        poolContributionDao.observeContributions(groupId).map { list -> list.map { it.toDomain() } }

    override fun observeAllPoolContributions(): Flow<List<PoolContribution>> =
        poolContributionDao.observeAllContributions().map { list -> list.map { it.toDomain() } }

    override fun observeActivityLogs(groupId: String): Flow<List<ActivityLog>> =
        activityDao.observeLogs(groupId).map { list -> list.map { it.toDomain() } }

    override fun observeAllActivityLogs(): Flow<List<ActivityLog>> =
        activityDao.observeAllLogs().map { list -> list.map { it.toDomain() } }

    override fun observeComments(expenseId: String): Flow<List<Comment>> =
        activityDao.observeComments(expenseId).map { list -> list.map { it.toDomain() } }

    override fun observeFriends(): Flow<List<Friend>> =
        friendDao.observeAllActive().map { list -> list.map { it.toDomain() } }

    override fun observePendingSyncCount(): Flow<Int> = combine(
        expenseDao.observePendingExpensesCount(),
        settlementDao.observePendingSettlementsCount(),
        poolContributionDao.observePendingCount()
    ) { pendingExpenses, pendingSettlements, pendingPool ->
        pendingExpenses + pendingSettlements + pendingPool
    }

    override suspend fun upsertUser(user: User) {
        userDao.upsert(UserEntity.fromDomain(user))
    }

    override suspend fun findGroupByInviteCode(inviteCode: String): Group? =
        groupDao.findByInviteCode(inviteCode.trim())?.toDomain()

    override suspend fun upsertFriend(friend: Friend) {
        friendDao.upsert(FriendEntity.fromDomain(friend))
    }

    override suspend fun softDeleteFriend(friendId: String) {
        friendDao.softDelete(friendId, System.currentTimeMillis(), SyncStatus.PENDING_DELETE)
    }

    override suspend fun createGroup(group: Group, members: List<GroupMember>, activityLog: ActivityLog) {
        database.withTransaction {
            groupDao.upsertGroupWithMembers(
                GroupEntity.fromDomain(group),
                members.map { GroupMemberEntity.fromDomain(it) }
            )
            activityDao.upsertLog(ActivityLogEntity.fromDomain(activityLog))
        }
        scheduleSync()
    }

    override suspend fun addGroupMember(member: GroupMember, activityLog: ActivityLog) {
        database.withTransaction {
            groupDao.upsertMember(GroupMemberEntity.fromDomain(member))
            activityDao.upsertLog(ActivityLogEntity.fromDomain(activityLog))
        }
        scheduleSync()
    }

    override suspend fun removeGroupMember(groupId: String, userId: String, actorUserId: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            groupDao.deactivateMember(groupId, userId, now, SyncStatus.PENDING_UPDATE)
            activityDao.upsertLog(
                ActivityLogEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = groupId,
                    entityId = userId,
                    actorUserId = actorUserId,
                    action = ActivityAction.MEMBER_REMOVED,
                    summary = "Removed member from group",
                    previousSnapshotJson = null,
                    timestampMillis = now,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
        }
        scheduleSync()
    }

    override suspend fun softDeleteGroup(groupId: String) {
        groupDao.softDeleteGroup(groupId, System.currentTimeMillis(), SyncStatus.PENDING_DELETE)
    }

    override suspend fun saveExpense(expense: Expense, activityLog: ActivityLog) {
        database.withTransaction {
            upsertExpenseGraph(expense)
            activityDao.upsertLog(ActivityLogEntity.fromDomain(activityLog))
        }
        scheduleSync()
    }

    override suspend fun softDeleteExpense(expenseId: String, actorUserId: String, timestampMillis: Long) {
        database.withTransaction {
            val existing = expenseDao.getExpenseById(expenseId) ?: return@withTransaction
            expenseDao.updateSoftDelete(expenseId, deleted = true, updatedAt = timestampMillis, syncStatus = SyncStatus.PENDING_DELETE)
            activityDao.upsertLog(
                ActivityLogEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = existing.groupId,
                    entityId = expenseId,
                    actorUserId = actorUserId,
                    action = ActivityAction.EXPENSE_DELETED,
                    summary = "Deleted \"${existing.title}\"",
                    previousSnapshotJson = null,
                    timestampMillis = timestampMillis,
                    updatedAt = timestampMillis,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
        }
        scheduleSync()
    }

    override suspend fun restoreExpense(expenseId: String, actorUserId: String, timestampMillis: Long) {
        database.withTransaction {
            val existing = expenseDao.getExpenseById(expenseId) ?: return@withTransaction
            expenseDao.updateSoftDelete(expenseId, deleted = false, updatedAt = timestampMillis, syncStatus = SyncStatus.PENDING_UPDATE)
            activityDao.upsertLog(
                ActivityLogEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = existing.groupId,
                    entityId = expenseId,
                    actorUserId = actorUserId,
                    action = ActivityAction.EXPENSE_RESTORED,
                    summary = "Restored \"${existing.title}\"",
                    previousSnapshotJson = null,
                    timestampMillis = timestampMillis,
                    updatedAt = timestampMillis,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
        }
        scheduleSync()
    }

    override suspend fun saveSettlement(settlement: Settlement, activityLog: ActivityLog) {
        database.withTransaction {
            settlementDao.upsert(SettlementEntity.fromDomain(settlement))
            activityDao.upsertLog(ActivityLogEntity.fromDomain(activityLog))
        }
        scheduleSync()
    }

    override suspend fun savePoolContributions(contributions: List<PoolContribution>, activityLog: ActivityLog) {
        database.withTransaction {
            poolContributionDao.upsertAll(contributions.map { PoolContributionEntity.fromDomain(it) })
            activityDao.upsertLog(ActivityLogEntity.fromDomain(activityLog))
        }
        scheduleSync()
    }

    override suspend fun softDeletePoolContribution(contributionId: String, actorUserId: String, timestampMillis: Long) {
        database.withTransaction {
            val existing = poolContributionDao.getById(contributionId) ?: return@withTransaction
            poolContributionDao.softDelete(contributionId, timestampMillis, SyncStatus.PENDING_DELETE)
            activityDao.upsertLog(
                ActivityLogEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = existing.groupId,
                    entityId = contributionId,
                    actorUserId = actorUserId,
                    action = ActivityAction.POOL_CONTRIBUTION_DELETED,
                    summary = "Removed a trip pool contribution",
                    previousSnapshotJson = null,
                    timestampMillis = timestampMillis,
                    updatedAt = timestampMillis,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
            )
        }
        scheduleSync()
    }

    override suspend fun mergeGroupSyncSnapshot(
        group: Group,
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution>,
        activityLog: ActivityLog
    ): Int {
        var mergedCount = 0
        database.withTransaction {
            groupDao.upsertGroupWithMembers(
                GroupEntity.fromDomain(group),
                members.map { GroupMemberEntity.fromDomain(it) }
            )
            expenses.forEach { expense ->
                val local = expenseDao.getExpenseById(expense.id)
                if (local == null || expense.updatedAt >= local.updatedAt) {
                    upsertExpenseGraph(expense)
                    mergedCount++
                }
            }
            settlements.forEach { settlement ->
                val local = settlementDao.getById(settlement.id)
                if (local == null || settlement.updatedAt >= local.updatedAt) {
                    settlementDao.upsert(SettlementEntity.fromDomain(settlement))
                    mergedCount++
                }
            }
            contributions.forEach { contribution ->
                val local = poolContributionDao.getById(contribution.id)
                if (local == null || contribution.updatedAt >= local.updatedAt) {
                    poolContributionDao.upsertAll(listOf(PoolContributionEntity.fromDomain(contribution)))
                    mergedCount++
                }
            }
            activityDao.upsertLog(ActivityLogEntity.fromDomain(activityLog))
        }
        scheduleSync()
        return mergedCount
    }

    override suspend fun addComment(comment: Comment) {
        activityDao.upsertComment(CommentEntity.fromDomain(comment))
    }

    override suspend fun clearAllLocalData() {
        database.withTransaction {
            activityDao.clearLogs()
            groupDao.clearAll()
            friendDao.clearAll()
            userDao.clearAll()
        }
    }

    private suspend fun upsertExpenseGraph(expense: Expense) {
        val itemEntities = expense.items.map { item ->
            ExpenseItemEntity(item.id, expense.id, item.name, item.amountMinor, expense.updatedAt, false)
        }
        val assigneeEntities = expense.items.flatMap { item ->
            item.assigneeUserIds.distinct().map { userId ->
                ExpenseItemAssigneeEntity(item.id, userId, expense.updatedAt, false)
            }
        }
        expenseDao.replaceExpenseWithDetails(
            expense = ExpenseEntity.fromDomain(expense),
            payers = expense.payers.map { ExpensePayerEntity.fromDomain(expense.id, it, expense.updatedAt) },
            splits = expense.splits.map { ExpenseSplitEntity.fromDomain(expense.id, it, expense.updatedAt) },
            items = itemEntities,
            assignees = assigneeEntities
        )
    }
}
