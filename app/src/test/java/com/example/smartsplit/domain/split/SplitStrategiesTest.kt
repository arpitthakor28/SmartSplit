package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitStrategiesTest {

    private val engine = SplitEngine()

    private fun requireSuccess(type: SplitType, input: SplitInput): List<SplitShare> {
        val result = engine.calculate(type, input)
        assertTrue("Expected Success for $type but got $result", result is AppResult.Success)
        return (result as AppResult.Success).data
    }

    private fun requireFailure(type: SplitType, input: SplitInput): SplitValidationError {
        val result = engine.calculate(type, input)
        assertTrue("Expected Failure for $type but got $result", result is AppResult.Failure)
        return (result as AppResult.Failure).error
    }

    @Test
    fun supportedTypes_containsOnlyFiveCoreStrategies() {
        assertEquals(
            listOf(
                SplitType.EQUAL,
                SplitType.EXACT,
                SplitType.PERCENTAGE,
                SplitType.SHARES,
                SplitType.ITEMIZED
            ),
            engine.supportedTypes()
        )
    }

    // ---------- EQUAL ----------

    @Test
    fun equal_oddPaise_conservesTotalDeterministically() {
        val sharesA = requireSuccess(
            SplitType.EQUAL,
            SplitInput(totalMinor = 1_000L, participants = listOf("u_c", "u_a", "u_b"))
        )
        val sharesB = requireSuccess(
            SplitType.EQUAL,
            SplitInput(totalMinor = 1_000L, participants = listOf("u_b", "u_c", "u_a"))
        )
        assertEquals(sharesA, sharesB)
        assertEquals(1_000L, sharesA.sumOf { it.owedMinor })
        assertEquals(334L, sharesA.first { it.userId == "u_a" }.owedMinor)
        assertEquals(333L, sharesA.first { it.userId == "u_b" }.owedMinor)
        assertEquals(333L, sharesA.first { it.userId == "u_c" }.owedMinor)
    }

    @Test
    fun equal_onePaisaThreeWays_assignsToFirstSortedUser() {
        val shares = requireSuccess(
            SplitType.EQUAL,
            SplitInput(totalMinor = 1L, participants = listOf("u_3", "u_1", "u_2"))
        )
        assertEquals(1L, shares.sumOf { it.owedMinor })
        assertEquals(1L, shares.first { it.userId == "u_1" }.owedMinor)
        assertEquals(0L, shares.first { it.userId == "u_2" }.owedMinor)
    }

    @Test
    fun equal_zeroAmount_validAndAllZero() {
        val shares = requireSuccess(
            SplitType.EQUAL,
            SplitInput(totalMinor = 0L, participants = listOf("u_a", "u_b"))
        )
        assertEquals(listOf(0L, 0L), shares.map { it.owedMinor })
    }

    @Test
    fun equal_singleParticipant_owesFullAmount() {
        val shares = requireSuccess(
            SplitType.EQUAL,
            SplitInput(totalMinor = 45_000L, participants = listOf("u_solo"))
        )
        assertEquals(1, shares.size)
        assertEquals(45_000L, shares.first().owedMinor)
    }

    @Test
    fun equal_removedMemberInParticipants_rejected() {
        val error = requireFailure(
            SplitType.EQUAL,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_a", "u_removed"),
                removedMemberIds = setOf("u_removed")
            )
        )
        assertTrue(error is SplitValidationError.RemovedMember)
    }

    @Test
    fun equal_removedMemberAsPayer_rejected() {
        val error = requireFailure(
            SplitType.EQUAL,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_a", "u_b"),
                payers = listOf(ExpensePayer(userId = "u_removed", paidMinor = 10_000L)),
                removedMemberIds = setOf("u_removed")
            )
        )
        assertTrue(error is SplitValidationError.RemovedMember)
    }

    @Test
    fun equal_payerNotInParticipants_stillConservesTotal() {
        val shares = requireSuccess(
            SplitType.EQUAL,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_b", "u_c", "u_d"),
                payers = listOf(ExpensePayer(userId = "u_payer", paidMinor = 10_000L))
            )
        )
        assertEquals(10_000L, shares.sumOf { it.owedMinor })
        assertTrue(shares.none { it.userId == "u_payer" })
    }

    // ---------- EXACT ----------

    @Test
    fun exact_matchingTotal_succeeds() {
        val shares = requireSuccess(
            SplitType.EXACT,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_a", "u_b", "u_c"),
                exactAmountsMinor = mapOf("u_a" to 5_000L, "u_b" to 3_250L, "u_c" to 1_750L)
            )
        )
        assertEquals(10_000L, shares.sumOf { it.owedMinor })
    }

    @Test
    fun exact_mismatch_reportsLiveRemainingMinor() {
        val error = requireFailure(
            SplitType.EXACT,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_a", "u_b"),
                exactAmountsMinor = mapOf("u_a" to 6_000L, "u_b" to 2_500L)
            )
        )
        assertTrue(error is SplitValidationError.ExactMismatch)
        assertEquals(1_500L, (error as SplitValidationError.ExactMismatch).remainingMinor)
    }

    // ---------- PERCENTAGE ----------

    @Test
    fun percentage_thirdsTotaling100_distributesOddPaiseExactly() {
        val shares = requireSuccess(
            SplitType.PERCENTAGE,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_a", "u_b", "u_c"),
                percentages = mapOf(
                    "u_a" to BigDecimal("33.33"),
                    "u_b" to BigDecimal("33.33"),
                    "u_c" to BigDecimal("33.34")
                )
            )
        )
        assertEquals(10_000L, shares.sumOf { it.owedMinor })
        assertEquals(3_334L, shares.first { it.userId == "u_c" }.owedMinor)
    }

    @Test
    fun percentage_not100_failsWithRemaining() {
        val error = requireFailure(
            SplitType.PERCENTAGE,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_a", "u_b"),
                percentages = mapOf("u_a" to BigDecimal("60"), "u_b" to BigDecimal("30"))
            )
        )
        assertTrue(error is SplitValidationError.PercentageMismatch)
        assertEquals("10", (error as SplitValidationError.PercentageMismatch).remainingPercent)
    }

    // ---------- SHARES ----------

    @Test
    fun shares_adultsAndChild_proportionalExact() {
        val shares = requireSuccess(
            SplitType.SHARES,
            SplitInput(
                totalMinor = 10_000L,
                participants = listOf("u_adult1", "u_adult2", "u_child"),
                shares = mapOf(
                    "u_adult1" to BigDecimal("2"),
                    "u_adult2" to BigDecimal("2"),
                    "u_child" to BigDecimal("1")
                )
            )
        )
        assertEquals(4_000L, shares.first { it.userId == "u_adult1" }.owedMinor)
        assertEquals(4_000L, shares.first { it.userId == "u_adult2" }.owedMinor)
        assertEquals(2_000L, shares.first { it.userId == "u_child" }.owedMinor)
    }

    @Test
    fun shares_allZeroWithPositiveTotal_rejected() {
        val error = requireFailure(
            SplitType.SHARES,
            SplitInput(
                totalMinor = 5_000L,
                participants = listOf("u_a", "u_b"),
                shares = mapOf("u_a" to BigDecimal.ZERO, "u_b" to BigDecimal.ZERO)
            )
        )
        assertTrue(error is SplitValidationError.InvalidShares)
    }

    // ---------- ITEMIZED ----------

    @Test
    fun itemized_proportionalTaxTipService_exactSum() {
        val shares = requireSuccess(
            SplitType.ITEMIZED,
            SplitInput(
                totalMinor = 105_000L,
                participants = listOf("u_a", "u_b", "u_c"),
                items = listOf(
                    LineItemInput("i1", "Pizza", 60_000L, listOf("u_a", "u_b", "u_c")),
                    LineItemInput("i2", "Drinks", 30_000L, listOf("u_b", "u_c"))
                ),
                taxMinor = 9_000L,
                tipMinor = 4_000L,
                serviceChargeMinor = 2_000L
            )
        )
        assertEquals(105_000L, shares.sumOf { it.owedMinor })
        assertTrue(shares.first { it.userId == "u_a" }.owedMinor < shares.first { it.userId == "u_b" }.owedMinor)
    }

    @Test
    fun itemized_removedAssignee_rejected() {
        val error = requireFailure(
            SplitType.ITEMIZED,
            SplitInput(
                totalMinor = 50_000L,
                participants = listOf("u_a", "u_b"),
                removedMemberIds = setOf("u_gone"),
                items = listOf(LineItemInput("i1", "Meal", 50_000L, listOf("u_a", "u_gone")))
            )
        )
        assertTrue(error is SplitValidationError.RemovedMember)
    }
}
