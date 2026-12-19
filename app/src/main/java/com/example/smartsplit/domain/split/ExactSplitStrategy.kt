package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import java.math.BigDecimal

/**
 * Exact amounts split: each participant's minor-unit amount must be >= 0 and sum strictly to totalMinor.
 */
class ExactSplitStrategy : SplitStrategy {
    override val type: SplitType = SplitType.EXACT

    override fun validate(input: SplitInput): ValidationResult {
        validateBaseParticipants(input)?.let { return ValidationResult.Invalid(it) }
        var sum = 0L
        for (userId in input.participants) {
            val amount = input.exactAmountsMinor[userId] ?: 0L
            if (amount < 0L) return ValidationResult.Invalid(SplitValidationError.NegativeResult(userId))
            sum += amount
        }
        val remaining = input.totalMinor - sum
        if (remaining != 0L) {
            return ValidationResult.Invalid(SplitValidationError.ExactMismatch(remaining))
        }
        return ValidationResult.Valid
    }

    override fun calculate(input: SplitInput): List<SplitShare> {
        return input.participants.sorted().map { userId ->
            val exact = input.exactAmountsMinor[userId] ?: 0L
            SplitShare(
                userId = userId,
                owedMinor = exact,
                shareValue = BigDecimal.valueOf(exact, 2)
            )
        }
    }
}
