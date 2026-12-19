package com.example.smartsplit.domain.repository

import com.example.smartsplit.domain.model.ActivityLog
import com.example.smartsplit.domain.model.Comment
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.User
import kotlinx.coroutines.flow.Flow

interface SmartSplitRepository {
    fun observeCurrentUser(): Flow<User?>
    fun observeGroups(): Flow<List<Group>>
    fun observeGroup(groupId: String): Flow<Group?>
    fun observeGroupMembers(groupId: String): Flow<List<GroupMember>>
    fun observeAllMembers(): Flow<List<GroupMember>>
    fun observeExpenses(groupId: String): Flow<List<Expense>>
    fun observeAllExpenses(): Flow<List<Expense>>
    fun observeExpense(expenseId: String): Flow<Expense?>
    fun observeSettlements(groupId: String): Flow<List<Settlement>>
    fun observeAllSettlements(): Flow<List<Settlement>>
    fun observePoolContributions(groupId: String): Flow<List<PoolContribution>>
    fun observeAllPoolContributions(): Flow<List<PoolContribution>>
    fun observeActivityLogs(groupId: String): Flow<List<ActivityLog>>
    fun observeAllActivityLogs(): Flow<List<ActivityLog>>
    fun observeComments(expenseId: String): Flow<List<Comment>>
    fun observeFriends(): Flow<List<Friend>>
    fun observePendingSyncCount(): Flow<Int>

    suspend fun upsertUser(user: User)
    suspend fun findGroupByInviteCode(inviteCode: String): Group?
    suspend fun upsertFriend(friend: Friend)
    suspend fun softDeleteFriend(friendId: String)
    suspend fun createGroup(group: Group, members: List<GroupMember>, activityLog: ActivityLog)
    suspend fun addGroupMember(member: GroupMember, activityLog: ActivityLog)
    suspend fun removeGroupMember(groupId: String, userId: String, actorUserId: String)
    suspend fun softDeleteGroup(groupId: String)
    suspend fun saveExpense(expense: Expense, activityLog: ActivityLog)
    suspend fun softDeleteExpense(expenseId: String, actorUserId: String, timestampMillis: Long)
    suspend fun restoreExpense(expenseId: String, actorUserId: String, timestampMillis: Long)
    suspend fun saveSettlement(settlement: Settlement, activityLog: ActivityLog)
    suspend fun savePoolContributions(contributions: List<PoolContribution>, activityLog: ActivityLog)
    suspend fun softDeletePoolContribution(contributionId: String, actorUserId: String, timestampMillis: Long)
    suspend fun mergeGroupSyncSnapshot(
        group: Group,
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution>,
        activityLog: ActivityLog
    ): Int
    suspend fun addComment(comment: Comment)
    suspend fun clearAllLocalData()
}
