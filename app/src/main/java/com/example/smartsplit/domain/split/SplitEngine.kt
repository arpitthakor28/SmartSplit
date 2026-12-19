package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Central registry dispatching to the matching [SplitStrategy] for a [SplitType].
 */
@Singleton
class SplitEngine(
    strategies: List<SplitStrategy>
) {
    @Inject
    constructor() : this(defaultStrategies())

    private val strategyMap: Map<SplitType, SplitStrategy> = strategies.associateBy { it.type }

    fun strategyFor(type: SplitType): SplitStrategy? = strategyMap[type]

    fun supportedTypes(): List<SplitType> = strategyMap.keys.toList()

    fun validate(type: SplitType, input: SplitInput): ValidationResult {
        val strategy = strategyMap[type]
            ?: return ValidationResult.Invalid(SplitValidationError.UnsupportedSplitType())
        return strategy.validate(input)
    }

    fun calculate(type: SplitType, input: SplitInput): AppResult<List<SplitShare>> {
        val strategy = strategyMap[type]
            ?: return AppResult.Failure(SplitValidationError.UnsupportedSplitType())
        return when (val validation = strategy.validate(input)) {
            is ValidationResult.Invalid -> AppResult.Failure(validation.error)
            ValidationResult.Valid -> AppResult.Success(strategy.calculate(input))
        }
    }

    companion object {
        fun defaultStrategies(): List<SplitStrategy> = listOf(
            EqualSplitStrategy(),
            ExactSplitStrategy(),
            PercentageSplitStrategy(),
            SharesSplitStrategy(),
            ItemizedSplitStrategy()
        )
    }
}
