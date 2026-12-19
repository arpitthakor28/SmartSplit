package com.example.smartsplit.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.smartsplit.data.local.entity.ActivityLogEntity
import com.example.smartsplit.data.local.entity.CommentEntity
import com.example.smartsplit.data.local.entity.ExpenseEntity
import com.example.smartsplit.data.local.entity.ExpenseItemAssigneeEntity
import com.example.smartsplit.data.local.entity.ExpenseItemEntity
import com.example.smartsplit.data.local.entity.ExpensePayerEntity
import com.example.smartsplit.data.local.entity.ExpenseSplitEntity
import com.example.smartsplit.data.local.entity.ExpenseWithDetails
import com.example.smartsplit.data.local.entity.FriendEntity
import com.example.smartsplit.data.local.entity.GroupEntity
import com.example.smartsplit.data.local.entity.GroupMemberEntity
import com.example.smartsplit.data.local.entity.PoolContributionEntity
import com.example.smartsplit.data.local.entity.SettlementEntity
import com.example.smartsplit.data.local.entity.UserEntity
import com.example.smartsplit.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE isDeleted = 0 LIMIT 1")
    fun observeCurrentUser(): Flow<UserEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserEntity)

    @Query("DELETE FROM users")
    suspend fun clearAll()
}

@Dao
interface FriendDao {
    @Query("SELECT * FROM friends WHERE isDeleted = 0 ORDER BY displayName ASC")
    fun observeAllActive(): Flow<List<FriendEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(friend: FriendEntity)

    @Query("UPDATE friends SET isDeleted = 1, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :friendId")
    suspend fun softDelete(friendId: String, updatedAt: Long, syncStatus: SyncStatus)

    @Query("DELETE FROM friends")
    suspend fun clearAll()
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeGroups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groups WHERE id = :groupId AND isDeleted = 0 LIMIT 1")
    fun observeGroup(groupId: String): Flow<GroupEntity?>

    @Query("SELECT * FROM groups WHERE UPPER(inviteCode) = UPPER(:inviteCode) AND isDeleted = 0 LIMIT 1")
    suspend fun findByInviteCode(inviteCode: String): GroupEntity?

    @Query("SELECT * FROM groups WHERE isDeleted = 0")
    suspend fun getAllActiveGroups(): List<GroupEntity>

    @Query("SELECT * FROM groups WHERE id = :groupId LIMIT 1")
    suspend fun getGroupById(groupId: String): GroupEntity?

    @Query("SELECT * FROM groups WHERE syncStatus != :synced")
    suspend fun getPendingGroups(synced: SyncStatus = SyncStatus.SYNCED): List<GroupEntity>

    @Query("UPDATE groups SET syncStatus = :synced WHERE id = :groupId AND updatedAt = :updatedAt")
    suspend fun markGroupSynced(groupId: String, updatedAt: Long, synced: SyncStatus = SyncStatus.SYNCED)

    @Query("SELECT * FROM group_members WHERE groupId = :groupId AND syncStatus != :synced")
    suspend fun getPendingMembers(groupId: String, synced: SyncStatus = SyncStatus.SYNCED): List<GroupMemberEntity>

    @Query("SELECT * FROM group_members WHERE syncStatus != :synced")
    suspend fun getAllPendingMembers(synced: SyncStatus = SyncStatus.SYNCED): List<GroupMemberEntity>

    @Query("SELECT * FROM group_members WHERE groupId = :groupId AND userId = :userId LIMIT 1")
    suspend fun getMember(groupId: String, userId: String): GroupMemberEntity?

    @Query("SELECT * FROM group_members WHERE groupId = :groupId AND isDeleted = 0")
    suspend fun getMembersSync(groupId: String): List<GroupMemberEntity>

    @Query("UPDATE group_members SET syncStatus = :synced WHERE groupId = :groupId AND userId = :userId AND updatedAt = :updatedAt")
    suspend fun markMemberSynced(groupId: String, userId: String, updatedAt: Long, synced: SyncStatus = SyncStatus.SYNCED)

    @Query("SELECT * FROM group_members WHERE groupId = :groupId AND isDeleted = 0 ORDER BY displayName ASC")
    fun observeMembers(groupId: String): Flow<List<GroupMemberEntity>>

    @Query("SELECT * FROM group_members WHERE isDeleted = 0")
    fun observeAllMembers(): Flow<List<GroupMemberEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: GroupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMembers(members: List<GroupMemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMember(member: GroupMemberEntity)

    @Query("UPDATE group_members SET isActive = 0, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE groupId = :groupId AND userId = :userId")
    suspend fun deactivateMember(groupId: String, userId: String, updatedAt: Long, syncStatus: SyncStatus)

    @Query("UPDATE groups SET isDeleted = 1, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :groupId")
    suspend fun softDeleteGroup(groupId: String, updatedAt: Long, syncStatus: SyncStatus)

    @Transaction
    suspend fun upsertGroupWithMembers(group: GroupEntity, members: List<GroupMemberEntity>) {
        upsertGroup(group)
        if (members.isNotEmpty()) upsertMembers(members)
    }

    @Query("DELETE FROM groups")
    suspend fun clearAll()
}

@Dao
interface ExpenseDao {
    @Transaction
    @Query("SELECT * FROM expenses WHERE groupId = :groupId AND isDeleted = 0 ORDER BY dateMillis DESC")
    fun observeExpensesWithDetails(groupId: String): Flow<List<ExpenseWithDetails>>

    @Transaction
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY dateMillis DESC")
    fun observeAllExpensesWithDetails(): Flow<List<ExpenseWithDetails>>

    @Transaction
    @Query("SELECT * FROM expenses WHERE id = :expenseId AND isDeleted = 0 LIMIT 1")
    fun observeExpenseWithDetails(expenseId: String): Flow<ExpenseWithDetails?>

    @Query("SELECT * FROM expenses WHERE id = :expenseId LIMIT 1")
    suspend fun getExpenseById(expenseId: String): ExpenseEntity?

    @Transaction
    @Query("SELECT * FROM expenses WHERE syncStatus != :synced")
    suspend fun getPendingExpensesWithDetails(synced: SyncStatus = SyncStatus.SYNCED): List<ExpenseWithDetails>

    @Query("UPDATE expenses SET syncStatus = :synced WHERE id = :expenseId AND updatedAt = :updatedAt")
    suspend fun markExpenseSynced(expenseId: String, updatedAt: Long, synced: SyncStatus = SyncStatus.SYNCED)

    @Query("SELECT COUNT(*) FROM expenses WHERE syncStatus != :synced")
    fun observePendingExpensesCount(synced: SyncStatus = SyncStatus.SYNCED): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayers(payers: List<ExpensePayerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSplits(splits: List<ExpenseSplitEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<ExpenseItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItemAssignees(assignees: List<ExpenseItemAssigneeEntity>)

    @Query("DELETE FROM expense_payers WHERE expenseId = :expenseId")
    suspend fun deletePayersForExpense(expenseId: String)

    @Query("DELETE FROM expense_splits WHERE expenseId = :expenseId")
    suspend fun deleteSplitsForExpense(expenseId: String)

    @Query("DELETE FROM expense_items WHERE expenseId = :expenseId")
    suspend fun deleteItemsForExpense(expenseId: String)

    @Query("UPDATE expenses SET isDeleted = :deleted, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :expenseId")
    suspend fun updateSoftDelete(expenseId: String, deleted: Boolean, updatedAt: Long, syncStatus: SyncStatus)

    @Transaction
    suspend fun replaceExpenseWithDetails(
        expense: ExpenseEntity,
        payers: List<ExpensePayerEntity>,
        splits: List<ExpenseSplitEntity>,
        items: List<ExpenseItemEntity>,
        assignees: List<ExpenseItemAssigneeEntity>
    ) {
        upsertExpense(expense)
        deletePayersForExpense(expense.id)
        deleteSplitsForExpense(expense.id)
        deleteItemsForExpense(expense.id)
        if (payers.isNotEmpty()) upsertPayers(payers)
        if (splits.isNotEmpty()) upsertSplits(splits)
        if (items.isNotEmpty()) upsertItems(items)
        if (assignees.isNotEmpty()) upsertItemAssignees(assignees)
    }
}

@Dao
interface SettlementDao {
    @Query("SELECT * FROM settlements WHERE groupId = :groupId AND isDeleted = 0 ORDER BY dateMillis DESC")
    fun observeSettlements(groupId: String): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlements WHERE isDeleted = 0 ORDER BY dateMillis DESC")
    fun observeAllSettlements(): Flow<List<SettlementEntity>>

    @Query("SELECT COUNT(*) FROM settlements WHERE syncStatus != :synced")
    fun observePendingSettlementsCount(synced: SyncStatus = SyncStatus.SYNCED): Flow<Int>

    @Query("SELECT * FROM settlements WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SettlementEntity?

    @Query("SELECT * FROM settlements WHERE syncStatus != :synced")
    suspend fun getPendingSettlements(synced: SyncStatus = SyncStatus.SYNCED): List<SettlementEntity>

    @Query("UPDATE settlements SET syncStatus = :synced WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSettlementSynced(id: String, updatedAt: Long, synced: SyncStatus = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settlement: SettlementEntity)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_logs WHERE groupId = :groupId AND isDeleted = 0 ORDER BY timestampMillis DESC")
    fun observeLogs(groupId: String): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_logs WHERE isDeleted = 0 ORDER BY timestampMillis DESC")
    fun observeAllLogs(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM comments WHERE expenseId = :expenseId AND isDeleted = 0 ORDER BY createdAt ASC")
    fun observeComments(expenseId: String): Flow<List<CommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: ActivityLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertComment(comment: CommentEntity)

    @Query("DELETE FROM activity_logs")
    suspend fun clearLogs()

    @Query("SELECT * FROM activity_logs WHERE syncStatus != :synced")
    suspend fun getPendingLogs(synced: SyncStatus = SyncStatus.SYNCED): List<ActivityLogEntity>

    @Query("SELECT * FROM activity_logs WHERE id = :id LIMIT 1")
    suspend fun getLogById(id: String): ActivityLogEntity?

    @Query("UPDATE activity_logs SET syncStatus = :synced WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markLogSynced(id: String, updatedAt: Long, synced: SyncStatus = SyncStatus.SYNCED)
}

@Dao
interface PoolContributionDao {
    @Query("SELECT * FROM pool_contributions WHERE groupId = :groupId AND isDeleted = 0 ORDER BY dateMillis DESC")
    fun observeContributions(groupId: String): Flow<List<PoolContributionEntity>>

    @Query("SELECT * FROM pool_contributions WHERE isDeleted = 0 ORDER BY dateMillis DESC")
    fun observeAllContributions(): Flow<List<PoolContributionEntity>>

    @Query("SELECT * FROM pool_contributions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PoolContributionEntity?

    @Query("SELECT * FROM pool_contributions WHERE syncStatus != :synced")
    suspend fun getPendingContributions(synced: SyncStatus = SyncStatus.SYNCED): List<PoolContributionEntity>

    @Query("UPDATE pool_contributions SET syncStatus = :synced WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markContributionSynced(id: String, updatedAt: Long, synced: SyncStatus = SyncStatus.SYNCED)

    @Query("SELECT * FROM pool_contributions WHERE syncStatus != :synced LIMIT 1")
    suspend fun hasPending(synced: SyncStatus = SyncStatus.SYNCED): PoolContributionEntity?

    @Query("SELECT COUNT(*) FROM pool_contributions WHERE syncStatus != :synced")
    fun observePendingCount(synced: SyncStatus = SyncStatus.SYNCED): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(contributions: List<PoolContributionEntity>)

    @Query("UPDATE pool_contributions SET isDeleted = 1, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long, syncStatus: SyncStatus)
}
