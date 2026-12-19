package com.example.smartsplit.domain.usecase

import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.split.SplitEngine
import com.example.smartsplit.domain.split.SplitInput
import com.example.smartsplit.domain.split.SplitShare
import javax.inject.Inject

class CalculateSplitUseCase @Inject constructor(
    private val splitEngine: SplitEngine
) {
    operator fun invoke(type: SplitType, input: SplitInput): AppResult<List<SplitShare>> =
        splitEngine.calculate(type, input)
}
