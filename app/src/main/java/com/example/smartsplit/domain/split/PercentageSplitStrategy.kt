package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import java.math.BigDecimal

/**
 * Percentage split: each participant's percentage must be >= 0 and sum to 100%.
 * Leftover paise are distributed via largest-remainder with deterministic userId tie-breaking.
 */
class PercentageSplitStrategy : SplitStrategy {
    override val type: SplitType = SplitType.PERCENTAGE

    override fun validate(input: SplitInput): ValidationResult {
        validateBaseParticipants(input)?.let { return ValidationResult.Invalid(it) }
        var sum = BigDecimal.ZERO
        for (userId in input.participants) {
            val pct = input.percentages[userId] ?: BigDecimal.ZERO
            if (pct.signum() < 0) return ValidationResult.Invalid(SplitValidationError.InvalidPercentageRange())
            if (pct > HUNDRED) return ValidationResult.Invalid(SplitValidationError.InvalidPercentageRange())
            sum = sum.add(pct)
        }
        val remaining = HUNDRED.subtract(sum)
        if (remaining.abs() > TOLERANCE) {
            return ValidationResult.Invalid(
                SplitValidationError.PercentageMismatch(remaining.stripTrailingZeros().toPlainString())
            )
        }
        return ValidationResult.Valid
    }

    override fun calculate(input: SplitInput): List<SplitShare> {
        val weights = input.participants.associateWith { input.percentages[it] ?: BigDecimal.ZERO }
        val allocations = SplitDistributor.distributeByWeights(input.totalMinor, weights)
        return input.participants.sorted().map { userId ->
            SplitShare(
                userId = userId,
                owedMinor = allocations.getValue(userId),
                shareValue = weights.getValue(userId)
            )
        }
    }

    companion object {
        private val HUNDRED = BigDecimal("100")
        private val TOLERANCE = BigDecimal("0.001")
    }
}
