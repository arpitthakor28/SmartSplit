package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import java.math.BigDecimal

/**
 * Shares / units split: e.g. 2 shares for an adult, 1 share for a child.
 */
class SharesSplitStrategy : SplitStrategy {
    override val type: SplitType = SplitType.SHARES

    override fun validate(input: SplitInput): ValidationResult {
        validateBaseParticipants(input)?.let { return ValidationResult.Invalid(it) }
        var totalShares = BigDecimal.ZERO
        for (userId in input.participants) {
            val weight = input.shares[userId] ?: BigDecimal.ZERO
            if (weight.signum() < 0) return ValidationResult.Invalid(SplitValidationError.InvalidShares())
            totalShares = totalShares.add(weight)
        }
        if (input.totalMinor > 0L && totalShares.signum() <= 0) {
            return ValidationResult.Invalid(SplitValidationError.InvalidShares())
        }
        return ValidationResult.Valid
    }

    override fun calculate(input: SplitInput): List<SplitShare> {
        val weights = input.participants.associateWith { input.shares[it] ?: BigDecimal.ZERO }
        val allocations = SplitDistributor.distributeByWeights(input.totalMinor, weights)
        return input.participants.sorted().map { userId ->
            SplitShare(
                userId = userId,
                owedMinor = allocations.getValue(userId),
                shareValue = weights.getValue(userId)
            )
        }
    }
}
