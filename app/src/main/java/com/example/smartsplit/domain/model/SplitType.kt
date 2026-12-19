package com.example.smartsplit.domain.model

/**
 * The 5 core, practical expense-splitting strategies.
 * Add a new entry + implement [com.example.smartsplit.domain.split.SplitStrategy]
 * + register in [com.example.smartsplit.domain.split.SplitEngine] to extend.
 */
enum class SplitType {
    EQUAL,
    EXACT,
    PERCENTAGE,
    SHARES,
    ITEMIZED
}

enum class MemberRole {
    ADMIN,
    MEMBER
}

enum class SyncStatus {
    SYNCED,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE
}

enum class ExpenseCategory {
    FOOD,
    TRAVEL,
    STAY,
    ENTERTAINMENT,
    SHOPPING,
    UTILITIES,
    RENT,
    GROCERIES,
    HEALTH,
    OTHER
}

enum class PaymentMethod {
    CASH,
    UPI,
    BANK_TRANSFER,
    OTHER
}

enum class ActivityAction {
    GROUP_CREATED,
    MEMBER_JOINED,
    MEMBER_REMOVED,
    EXPENSE_ADDED,
    EXPENSE_UPDATED,
    EXPENSE_DELETED,
    EXPENSE_RESTORED,
    SETTLEMENT_RECORDED,
    COMMENT_ADDED,
    POOL_CONTRIBUTION_ADDED,
    POOL_CONTRIBUTION_DELETED
}
