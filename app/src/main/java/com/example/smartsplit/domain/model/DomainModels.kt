package com.example.smartsplit.domain.model

import java.math.BigDecimal

/**
 * Reserved payer ID representing the shared pre-trip pool ("kitty") funded by member contributions.
 */
const val TRIP_POOL_USER_ID = "__trip_pool__"

data class PoolContribution(
    val id: String,
    val groupId: String,
    val userId: String,
    val amountMinor: Long,
    val currency: String = "INR",
    val note: String? = null,
    val dateMillis: Long = System.currentTimeMillis(),
    val createdBy: String = userId,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class PoolSummary(
    val totalContributedMinor: Long,
    val totalSpentFromPoolMinor: Long,
    val remainingMinor: Long,
    val contributionCount: Int
)

data class User(
    val id: String,
    val name: String,
    val email: String? = null,
    val phone: String? = null,
    val photoUrl: String? = null,
    val upiId: String? = null,
    val defaultCurrency: String = "INR",
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

data class Friend(
    val id: String,
    val ownerUserId: String,
    val friendUserId: String,
    val displayName: String,
    val phone: String? = null,
    val email: String? = null,
    val upiId: String? = null,
    val netBalanceMinor: Long = 0L,
    val currency: String = "INR",
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class Group(
    val id: String,
    val name: String,
    val coverImageUrl: String? = null,
    val baseCurrency: String = "INR",
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    val budgetMinor: Long? = null,
    val inviteCode: String,
    val createdBy: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class GroupMember(
    val groupId: String,
    val userId: String,
    val displayName: String,
    val role: MemberRole = MemberRole.MEMBER,
    val upiId: String? = null,
    val photoUrl: String? = null,
    val isActive: Boolean = true,
    val joinedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class ExpensePayer(
    val expenseId: String = "",
    val userId: String,
    val paidMinor: Long
)

data class ExpenseSplit(
    val expenseId: String = "",
    val userId: String,
    val owedMinor: Long,
    val shareValue: BigDecimal? = null
)

data class ExpenseItem(
    val id: String,
    val expenseId: String = "",
    val name: String,
    val amountMinor: Long,
    val assigneeUserIds: List<String>
)

data class Expense(
    val id: String,
    val groupId: String,
    val title: String,
    val amountMinor: Long,
    val currency: String = "INR",
    /** Exact decimal multiplier to convert expense [currency] to the group's base currency. */
    val exchangeRateToBase: String = "1.0",
    val dateMillis: Long,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val splitType: SplitType = SplitType.EQUAL,
    val notes: String? = null,
    val receiptPhotoUri: String? = null,
    val taxMinor: Long = 0L,
    val tipMinor: Long = 0L,
    val serviceChargeMinor: Long = 0L,
    val createdBy: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE,
    val payers: List<ExpensePayer> = emptyList(),
    val splits: List<ExpenseSplit> = emptyList(),
    val items: List<ExpenseItem> = emptyList()
)

data class Settlement(
    val id: String,
    val groupId: String,
    val fromUserId: String,
    val toUserId: String,
    val amountMinor: Long,
    val currency: String = "INR",
    val method: PaymentMethod = PaymentMethod.CASH,
    val referenceNote: String? = null,
    val dateMillis: Long = System.currentTimeMillis(),
    val createdBy: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class ActivityLog(
    val id: String,
    val groupId: String,
    val entityId: String,
    val actorUserId: String,
    val action: ActivityAction,
    val summary: String,
    val previousSnapshotJson: String? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class Comment(
    val id: String,
    val groupId: String,
    val expenseId: String,
    val authorUserId: String,
    val body: String,
    val reactionEmoji: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
)

data class BalanceEntry(
    val userId: String,
    val displayName: String,
    /** Positive = others owe this user; negative = this user owes others. */
    val netBalanceMinor: Long
)

data class DebtTransfer(
    val fromUserId: String,
    val fromName: String,
    val toUserId: String,
    val toName: String,
    val amountMinor: Long,
    val currency: String = "INR"
)

data class GroupSummary(
    val totalSpentMinor: Long,
    val yourPaidMinor: Long,
    val yourShareMinor: Long,
    val yourNetBalanceMinor: Long,
    val pendingSyncCount: Int
)
