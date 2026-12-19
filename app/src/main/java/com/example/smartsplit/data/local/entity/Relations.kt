package com.example.smartsplit.data.local.entity

import androidx.room.Embedded
import androidx.room.Relation
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseItem

data class ExpenseItemWithAssignees(
    @Embedded val item: ExpenseItemEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "itemId"
    )
    val assignees: List<ExpenseItemAssigneeEntity>
) {
    fun toDomain(): ExpenseItem = ExpenseItem(
        id = item.id,
        expenseId = item.expenseId,
        name = item.name,
        amountMinor = item.amountMinor,
        assigneeUserIds = assignees.filter { !it.isDeleted }.map { it.userId }
    )
}

data class ExpenseWithDetails(
    @Embedded val expense: ExpenseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "expenseId"
    )
    val payers: List<ExpensePayerEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "expenseId"
    )
    val splits: List<ExpenseSplitEntity>,
    @Relation(
        entity = ExpenseItemEntity::class,
        parentColumn = "id",
        entityColumn = "expenseId"
    )
    val items: List<ExpenseItemWithAssignees>
) {
    fun toDomain(): Expense = Expense(
        id = expense.id,
        groupId = expense.groupId,
        title = expense.title,
        amountMinor = expense.amountMinor,
        currency = expense.currency,
        exchangeRateToBase = expense.exchangeRateToBase,
        dateMillis = expense.dateMillis,
        category = expense.category,
        splitType = expense.splitType,
        notes = expense.notes,
        receiptPhotoUri = expense.receiptPhotoUri,
        taxMinor = expense.taxMinor,
        tipMinor = expense.tipMinor,
        serviceChargeMinor = expense.serviceChargeMinor,
        createdBy = expense.createdBy,
        updatedAt = expense.updatedAt,
        isDeleted = expense.isDeleted,
        syncStatus = expense.syncStatus,
        payers = payers.filter { !it.isDeleted }.map { it.toDomain() },
        splits = splits.filter { !it.isDeleted }.map { it.toDomain() },
        items = items.filter { !it.item.isDeleted }.map { it.toDomain() }
    )
}
