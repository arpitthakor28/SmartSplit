package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.SplitType

/**
 * Equal split: divides total evenly among active participants.
 * Leftover paise are distributed +1 each deterministically by sorted `userId`.
 */
class EqualSplitStrategy : SplitStrategy {
    override val type: SplitType = SplitType.EQUAL

    override fun validate(input: SplitInput): ValidationResult {
        validateBaseParticipants(input)?.let { return ValidationResult.Invalid(it) }
        return ValidationResult.Valid
    }

    override fun calculate(input: SplitInput): List<SplitShare> {
        val allocations = SplitDistributor.distributeEqual(input.totalMinor, input.participants)
        return input.participants.sorted().map { userId ->
            SplitShare(userId = userId, owedMinor = allocations.getValue(userId))
        }
    }
}
