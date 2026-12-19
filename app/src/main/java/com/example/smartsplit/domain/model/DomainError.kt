package com.example.smartsplit.domain.model

sealed class SplitValidationError(open val message: String) {
    data class NegativeAmount(override val message: String = "Amount cannot be negative") : SplitValidationError(message)
    data class NoParticipants(override val message: String = "Select at least one participant") : SplitValidationError(message)
    data class RemovedMember(val userId: String, override val message: String = "Removed member cannot be included: $userId") : SplitValidationError(message)
    data class DuplicateParticipant(val userId: String, override val message: String = "Duplicate participant: $userId") : SplitValidationError(message)
    data class ExactMismatch(val remainingMinor: Long, override val message: String = "Exact amounts must equal the total") : SplitValidationError(message)
    data class PercentageMismatch(val remainingPercent: String, override val message: String = "Percentages must total 100%") : SplitValidationError(message)
    data class InvalidShares(override val message: String = "Total shares must be greater than zero") : SplitValidationError(message)
    data class NegativeResult(val userId: String, override val message: String = "Amount cannot be negative for $userId") : SplitValidationError(message)
    data class MissingItems(override val message: String = "Add at least one line item") : SplitValidationError(message)
    data class ItemMissingAssignee(val itemName: String, override val message: String = "Assign '$itemName' to at least one person") : SplitValidationError(message)
    data class ItemTotalMismatch(val remainingMinor: Long, override val message: String = "Items + tax/tip/service must equal total") : SplitValidationError(message)
    data class InvalidPercentageRange(override val message: String = "Percentage must be between 0 and 100") : SplitValidationError(message)
    data class PayerMismatch(val remainingMinor: Long, override val message: String = "Payer amounts must equal the total") : SplitValidationError(message)
    data class InvalidSettlement(override val message: String = "Settlement must be positive and between different people") : SplitValidationError(message)
    data class BlankTitle(override val message: String = "Title cannot be empty") : SplitValidationError(message)
    data class UnsupportedSplitType(override val message: String = "Unsupported split type") : SplitValidationError(message)
}

sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Failure(val error: SplitValidationError) : AppResult<Nothing>
}
