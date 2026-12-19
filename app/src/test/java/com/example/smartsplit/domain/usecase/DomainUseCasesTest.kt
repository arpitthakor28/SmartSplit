package com.example.smartsplit.domain.usecase

import app.cash.turbine.test
import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.ExpenseSplit
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import com.example.smartsplit.domain.model.TRIP_POOL_USER_ID
import com.example.smartsplit.domain.repository.SmartSplitRepository
import com.example.smartsplit.domain.split.SplitEngine
import com.example.smartsplit.domain.split.SplitInput
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainUseCasesTest {

    private val members = listOf(
        GroupMember("g1", "u_a", "Aarav"),
        GroupMember("g1", "u_b", "Priya"),
        GroupMember("g1", "u_c", "Rohan")
    )

    @Test
    fun computeBalances_multiPayerAndSettlementAndSoftDelete_exactZeroSum() {
        val compute = ComputeBalancesUseCase()
        val expenses = listOf(
            Expense(
                id = "e1", groupId = "g1", title = "Hotel", amountMinor = 90_000L,
                dateMillis = 1L, createdBy = "u_a",
                payers = listOf(ExpensePayer("e1", "u_a", 60_000L), ExpensePayer("e1", "u_b", 30_000L)),
                splits = listOf(
                    ExpenseSplit("e1", "u_a", 30_000L),
                    ExpenseSplit("e1", "u_b", 30_000L),
                    ExpenseSplit("e1", "u_c", 30_000L)
                )
            ),
            Expense(
                id = "e_deleted", groupId = "g1", title = "Deleted", amountMinor = 99_999L,
                dateMillis = 2L, createdBy = "u_a", isDeleted = true,
                payers = listOf(ExpensePayer("e_deleted", "u_a", 99_999L)),
                splits = listOf(ExpenseSplit("e_deleted", "u_b", 99_999L))
            )
        )
        val settlements = listOf(
            Settlement("s1", "g1", "u_c", "u_a", 10_000L, "INR", PaymentMethod.UPI, null, 3L, "u_c")
        )

        val balances = compute(members, expenses, settlements)
        assertEquals(0L, balances.sumOf { it.netBalanceMinor })
        assertEquals(20_000L, balances.first { it.userId == "u_a" }.netBalanceMinor)
        assertEquals(0L, balances.first { it.userId == "u_b" }.netBalanceMinor)
        assertEquals(-20_000L, balances.first { it.userId == "u_c" }.netBalanceMinor)
    }

    @Test
    fun computeBalances_multiCurrencyExpense_usesStoredExchangeRate() {
        val compute = ComputeBalancesUseCase()
        val expense = Expense(
            id = "e_usd", groupId = "g1", title = "Airport Coffee", amountMinor = 1_000L, // $10.00
            currency = "USD", exchangeRateToBase = "83.50", dateMillis = 1L, createdBy = "u_a",
            payers = listOf(ExpensePayer("e_usd", "u_a", 1_000L)),
            splits = listOf(
                ExpenseSplit("e_usd", "u_a", 500L),
                ExpenseSplit("e_usd", "u_b", 500L)
            )
        )
        val balances = compute(members, listOf(expense), emptyList())
        assertEquals(41_750L, balances.first { it.userId == "u_a" }.netBalanceMinor)
        assertEquals(-41_750L, balances.first { it.userId == "u_b" }.netBalanceMinor)
    }

    @Test
    fun simplifyDebts_chainDebt_minimizesToSingleTransfer() {
        val compute = ComputeBalancesUseCase()
        val simplify = SimplifyDebtsUseCase()
        val expenses = listOf(
            Expense(
                id = "e1", groupId = "g1", title = "AB", amountMinor = 10_000L, dateMillis = 1L, createdBy = "u_a",
                payers = listOf(ExpensePayer("e1", "u_a", 10_000L)),
                splits = listOf(ExpenseSplit("e1", "u_b", 10_000L))
            ),
            Expense(
                id = "e2", groupId = "g1", title = "BC", amountMinor = 10_000L, dateMillis = 2L, createdBy = "u_b",
                payers = listOf(ExpensePayer("e2", "u_b", 10_000L)),
                splits = listOf(ExpenseSplit("e2", "u_c", 10_000L))
            )
        )
        val balances = compute(members, expenses, emptyList())
        val simplified = simplify(balances)
        val direct = simplify.directPairwise(members, expenses, emptyList())

        assertEquals(2, direct.size)
        assertEquals(1, simplified.size)
        assertEquals("u_c", simplified.first().fromUserId)
        assertEquals("u_a", simplified.first().toUserId)
        assertEquals(10_000L, simplified.first().amountMinor)
    }

    @Test
    fun addExpenseUseCase_validInput_persistsExpenseAndLog() = runTest {
        val repo = mockk<SmartSplitRepository>()
        coEvery { repo.saveExpense(any(), any()) } returns Unit
        val useCase = AddExpenseUseCase(CalculateSplitUseCase(SplitEngine()), repo)

        val result = useCase(
            AddExpenseUseCase.Params(
                groupId = "g1",
                title = "Cab Ride",
                amountMinor = 1_000L,
                category = ExpenseCategory.TRAVEL,
                splitType = SplitType.EQUAL,
                createdBy = "u_a",
                splitInput = SplitInput(
                    totalMinor = 1_000L,
                    participants = listOf("u_a", "u_b", "u_c"),
                    payers = listOf(ExpensePayer(userId = "u_a", paidMinor = 1_000L))
                )
            )
        )

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { repo.saveExpense(any(), any()) }
    }

    @Test
    fun addExpenseUseCase_payerMismatch_returnsFailureWithoutSaving() = runTest {
        val repo = mockk<SmartSplitRepository>(relaxed = true)
        val useCase = AddExpenseUseCase(CalculateSplitUseCase(SplitEngine()), repo)

        val result = useCase(
            AddExpenseUseCase.Params(
                groupId = "g1",
                title = "Broken Expense",
                amountMinor = 10_000L,
                splitType = SplitType.EQUAL,
                createdBy = "u_a",
                splitInput = SplitInput(
                    totalMinor = 10_000L,
                    participants = listOf("u_a", "u_b"),
                    payers = listOf(ExpensePayer(userId = "u_a", paidMinor = 5_000L))
                )
            )
        )

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is SplitValidationError.PayerMismatch)
        coVerify(exactly = 0) { repo.saveExpense(any(), any()) }
    }

    @Test
    fun settleUpUseCase_sameUser_rejected() = runTest {
        val repo = mockk<SmartSplitRepository>(relaxed = true)
        val useCase = SettleUpUseCase(repo)

        val result = useCase(
            SettleUpUseCase.Params(
                groupId = "g1",
                fromUserId = "u_a", fromName = "Aarav",
                toUserId = "u_a", toName = "Aarav",
                amountMinor = 5_000L
            )
        )
        assertTrue(result is AppResult.Failure)
        coVerify(exactly = 0) { repo.saveSettlement(any(), any()) }
    }

    @Test
    fun tripPool_contributionsAndPoolExpense_conservesZeroSumAndShowsRefund() {
        val compute = ComputeBalancesUseCase()
        val simplify = SimplifyDebtsUseCase()

        val contributions = listOf(
            PoolContribution("pc1", "g1", "u_a", 200_000L, "INR"), // ₹2,000
            PoolContribution("pc2", "g1", "u_b", 200_000L, "INR"), // ₹2,000
            PoolContribution("pc_deleted", "g1", "u_c", 99_999L, "INR", isDeleted = true)
        )
        val expenses = listOf(
            Expense(
                id = "e_pool", groupId = "g1", title = "Fuel & Snacks", amountMinor = 300_000L,
                dateMillis = 1L, createdBy = "u_a",
                payers = listOf(ExpensePayer("e_pool", TRIP_POOL_USER_ID, 300_000L)),
                splits = listOf(
                    ExpenseSplit("e_pool", "u_a", 150_000L),
                    ExpenseSplit("e_pool", "u_b", 150_000L)
                )
            )
        )

        val pool = compute.computePoolSummary(expenses, contributions)
        assertEquals(400_000L, pool.totalContributedMinor)
        assertEquals(300_000L, pool.totalSpentFromPoolMinor)
        assertEquals(100_000L, pool.remainingMinor)
        assertEquals(2, pool.contributionCount)

        val balances = compute(members, expenses, emptyList(), contributions)
        assertEquals(0L, balances.sumOf { it.netBalanceMinor })
        assertEquals(50_000L, balances.first { it.userId == "u_a" }.netBalanceMinor)
        assertEquals(50_000L, balances.first { it.userId == "u_b" }.netBalanceMinor)
        assertEquals(-100_000L, balances.first { it.userId == TRIP_POOL_USER_ID }.netBalanceMinor)

        val refunds = simplify(balances)
        assertEquals(2, refunds.size)
        assertTrue(refunds.all { it.fromUserId == TRIP_POOL_USER_ID && it.amountMinor == 50_000L })
    }

    @Test
    fun tripPool_overspent_showsMembersOwingPool() {
        val compute = ComputeBalancesUseCase()
        val contributions = listOf(
            PoolContribution("pc1", "g1", "u_a", 100_000L, "INR")
        )
        val expenses = listOf(
            Expense(
                id = "e_over", groupId = "g1", title = "Villa", amountMinor = 150_000L,
                dateMillis = 1L, createdBy = "u_a",
                payers = listOf(ExpensePayer("e_over", TRIP_POOL_USER_ID, 150_000L)),
                splits = listOf(
                    ExpenseSplit("e_over", "u_a", 75_000L),
                    ExpenseSplit("e_over", "u_b", 75_000L)
                )
            )
        )

        val pool = compute.computePoolSummary(expenses, contributions)
        assertEquals(-50_000L, pool.remainingMinor)

        val balances = compute(members, expenses, emptyList(), contributions)
        assertEquals(0L, balances.sumOf { it.netBalanceMinor })
        assertEquals(25_000L, balances.first { it.userId == "u_a" }.netBalanceMinor)
        assertEquals(-75_000L, balances.first { it.userId == "u_b" }.netBalanceMinor)
        assertEquals(50_000L, balances.first { it.userId == TRIP_POOL_USER_ID }.netBalanceMinor)
    }

    @Test
    fun directVsTripPool_stayStrictlySeparated() {
        val compute = ComputeBalancesUseCase()
        val simplify = SimplifyDebtsUseCase()

        val sixMembers = listOf(
            GroupMember("g1", "u_payer", "Harsh"),
            GroupMember("g1", "u_1", "F1"),
            GroupMember("g1", "u_2", "F2"),
            GroupMember("g1", "u_3", "F3"),
            GroupMember("g1", "u_4", "F4"),
            GroupMember("g1", "u_5", "F5")
        )
        val contributions = listOf(
            PoolContribution("pc1", "g1", "u_payer", 100_000L, "INR")
        )
        val poolExpense = Expense(
            id = "e_pool", groupId = "g1", title = "Tea", amountMinor = 60_000L,
            dateMillis = 1L, createdBy = "u_payer",
            payers = listOf(ExpensePayer("e_pool", TRIP_POOL_USER_ID, 60_000L)),
            splits = listOf(ExpenseSplit("e_pool", "u_payer", 30_000L), ExpenseSplit("e_pool", "u_1", 30_000L))
        )
        // Harsh pays ₹500 personally for 5 OTHER friends (Harsh NOT in split)
        val directExpense = Expense(
            id = "e_direct", groupId = "g1", title = "Chicken", amountMinor = 50_000L,
            dateMillis = 2L, createdBy = "u_payer",
            payers = listOf(ExpensePayer("e_direct", "u_payer", 50_000L)),
            splits = listOf(
                ExpenseSplit("e_direct", "u_1", 10_000L),
                ExpenseSplit("e_direct", "u_2", 10_000L),
                ExpenseSplit("e_direct", "u_3", 10_000L),
                ExpenseSplit("e_direct", "u_4", 10_000L),
                ExpenseSplit("e_direct", "u_5", 10_000L)
            )
        )

        val allExpenses = listOf(poolExpense, directExpense)
        val poolSummary = compute.computePoolSummary(allExpenses, contributions)
        assertEquals(60_000L, poolSummary.totalSpentFromPoolMinor)
        assertEquals(40_000L, poolSummary.remainingMinor)

        val directBalances = compute.computeDirectBalances(sixMembers, allExpenses, emptyList())
        assertTrue(directBalances.none { it.userId == TRIP_POOL_USER_ID })
        assertEquals(50_000L, directBalances.first { it.userId == "u_payer" }.netBalanceMinor)
        assertEquals(-10_000L, directBalances.first { it.userId == "u_2" }.netBalanceMinor)

        val directTransfers = simplify(directBalances)
        assertEquals(5, directTransfers.size)
        assertTrue(directTransfers.all { it.toUserId == "u_payer" && it.amountMinor == 10_000L })

        val poolBalances = compute.computePoolBalances(sixMembers, allExpenses, emptyList(), contributions)
        assertEquals(-40_000L, poolBalances.first { it.userId == TRIP_POOL_USER_ID }.netBalanceMinor)
    }

    @Test
    fun observeExpenses_withTurbine_emitsUpdatesReactively() = runTest {
        val stream = MutableStateFlow<List<Expense>>(emptyList())
        val repo = mockk<SmartSplitRepository>()
        every { repo.observeExpenses("g1") } returns stream

        repo.observeExpenses("g1").test {
            assertEquals(emptyList<Expense>(), awaitItem())
            val added = Expense(
                id = "e1", groupId = "g1", title = "Snacks", amountMinor = 5_000L,
                dateMillis = 1L, createdBy = "u_a"
            )
            stream.value = listOf(added)
            assertEquals(listOf(added), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
