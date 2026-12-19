package com.example.smartsplit.domain.usecase

import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ActivityLog
import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.ExpenseItem
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.ExpenseSplit
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.repository.SmartSplitRepository
import com.example.smartsplit.domain.split.SplitInput
import java.util.UUID
import javax.inject.Inject

class AddExpenseUseCase @Inject constructor(
    private val calculateSplitUseCase: CalculateSplitUseCase,
    private val repository: SmartSplitRepository
) {
    data class Params(
        val id: String = UUID.randomUUID().toString(),
        val groupId: String,
        val title: String,
        val amountMinor: Long,
        val currency: String = "INR",
        val exchangeRateToBase: String = "1.0",
        val dateMillis: Long = System.currentTimeMillis(),
        val category: ExpenseCategory = ExpenseCategory.OTHER,
        val splitType: SplitType,
        val notes: String? = null,
        val receiptPhotoUri: String? = null,
        val createdBy: String,
        val splitInput: SplitInput,
        val isEdit: Boolean = false
    )

    suspend operator fun invoke(params: Params): AppResult<Expense> {
        val trimmedTitle = params.title.trim()
        if (trimmedTitle.isEmpty()) {
            return AppResult.Failure(SplitValidationError.BlankTitle())
        }
        if (params.amountMinor < 0L) {
            return AppResult.Failure(SplitValidationError.NegativeAmount())
        }
        val payers = params.splitInput.payers
        if (payers.any { it.paidMinor < 0L }) {
            return AppResult.Failure(SplitValidationError.NegativeAmount("Payer amount cannot be negative"))
        }
        val payerSum = payers.sumOf { it.paidMinor }
        val payerDiff = params.amountMinor - payerSum
        if (payerDiff != 0L) {
            return AppResult.Failure(SplitValidationError.PayerMismatch(payerDiff))
        }

        val splitResult = calculateSplitUseCase(params.splitType, params.splitInput)
        val shares = when (splitResult) {
            is AppResult.Failure -> return splitResult
            is AppResult.Success -> splitResult.data
        }

        val now = System.currentTimeMillis()
        val expense = Expense(
            id = params.id,
            groupId = params.groupId,
            title = trimmedTitle,
            amountMinor = params.amountMinor,
            currency = params.currency,
            exchangeRateToBase = params.exchangeRateToBase,
            dateMillis = params.dateMillis,
            category = params.category,
            splitType = params.splitType,
            notes = params.notes?.trim()?.takeIf { it.isNotEmpty() },
            receiptPhotoUri = params.receiptPhotoUri,
            taxMinor = params.splitInput.taxMinor,
            tipMinor = params.splitInput.tipMinor,
            serviceChargeMinor = params.splitInput.serviceChargeMinor,
            createdBy = params.createdBy,
            updatedAt = now,
            isDeleted = false,
            syncStatus = if (params.isEdit) SyncStatus.PENDING_UPDATE else SyncStatus.PENDING_CREATE,
            payers = payers.map { ExpensePayer(params.id, it.userId, it.paidMinor) },
            splits = shares.map { ExpenseSplit(params.id, it.userId, it.owedMinor, it.shareValue) },
            items = params.splitInput.items.map {
                ExpenseItem(
                    id = it.id,
                    expenseId = params.id,
                    name = it.name,
                    amountMinor = it.amountMinor,
                    assigneeUserIds = it.assigneeUserIds
                )
            }
        )

        val log = ActivityLog(
            id = UUID.randomUUID().toString(),
            groupId = params.groupId,
            entityId = expense.id,
            actorUserId = params.createdBy,
            action = if (params.isEdit) ActivityAction.EXPENSE_UPDATED else ActivityAction.EXPENSE_ADDED,
            summary = if (params.isEdit) {
                "Updated \"$trimmedTitle\" (${MoneyFormatter.format(params.amountMinor, params.currency)})"
            } else {
                "Added \"$trimmedTitle\" (${MoneyFormatter.format(params.amountMinor, params.currency)})"
            },
            timestampMillis = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_CREATE
        )

        repository.saveExpense(expense, log)
        return AppResult.Success(expense)
    }
}
