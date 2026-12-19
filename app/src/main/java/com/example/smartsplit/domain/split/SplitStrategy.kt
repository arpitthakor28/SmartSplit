package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import java.math.BigDecimal

/** Immutable line-item definition used by [ItemizedSplitStrategy]. */
data class LineItemInput(
    val id: String,
    val name: String,
    val amountMinor: Long,
    val assigneeUserIds: List<String>
)

/** Unified input accepted by every [SplitStrategy]. */
data class SplitInput(
    val totalMinor: Long,
    val participants: List<String>,
    val payers: List<ExpensePayer> = emptyList(),
    /** User IDs who are no longer active in the group (rejected during validation). */
    val removedMemberIds: Set<String> = emptySet(),
    /** Used by [ExactSplitStrategy]: userId -> exact minor units. */
    val exactAmountsMinor: Map<String, Long> = emptyMap(),
    /** Used by [PercentageSplitStrategy]: userId -> percentage (0..100). */
    val percentages: Map<String, BigDecimal> = emptyMap(),
    /** Used by [SharesSplitStrategy]: userId -> share weight (>= 0). */
    val shares: Map<String, BigDecimal> = emptyMap(),
    /** Used by [ItemizedSplitStrategy]. */
    val items: List<LineItemInput> = emptyList(),
    val taxMinor: Long = 0L,
    val tipMinor: Long = 0L,
    val serviceChargeMinor: Long = 0L
)

data class SplitShare(
    val userId: String,
    val owedMinor: Long,
    val shareValue: BigDecimal? = null
)

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val error: SplitValidationError) : ValidationResult
}

/**
 * Strategy interface for calculating expense splits.
 * Adding a new split type requires only:
 * 1. Add an entry to [SplitType].
 * 2. Implement [SplitStrategy].
 * 3. Register the implementation in [SplitEngine].
 */
interface SplitStrategy {
    val type: SplitType
    fun validate(input: SplitInput): ValidationResult
    fun calculate(input: SplitInput): List<SplitShare>
}

internal fun validateBaseParticipants(input: SplitInput): SplitValidationError? {
    if (input.totalMinor < 0L) return SplitValidationError.NegativeAmount()
    if (input.participants.isEmpty()) return SplitValidationError.NoParticipants()

    val seen = mutableSetOf<String>()
    for (id in input.participants) {
        if (!seen.add(id)) return SplitValidationError.DuplicateParticipant(id)
        if (id in input.removedMemberIds) return SplitValidationError.RemovedMember(id)
    }
    for (payer in input.payers) {
        if (payer.userId in input.removedMemberIds) return SplitValidationError.RemovedMember(payer.userId)
    }
    return null
}
