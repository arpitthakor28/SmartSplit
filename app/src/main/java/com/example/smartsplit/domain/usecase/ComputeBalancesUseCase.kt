package com.example.smartsplit.domain.usecase

import com.example.smartsplit.domain.model.BalanceEntry
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.GroupSummary
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.PoolSummary
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.model.TRIP_POOL_USER_ID
import javax.inject.Inject

/**
 * Pure Kotlin balance engine with clean separation between:
 * 1. **Direct / Other Payments**: expenses paid personally by members (never mixed into Trip Pool).
 * 2. **Trip Pool**: pre-trip contributions and expenses paid from [TRIP_POOL_USER_ID].
 *
 * Sign convention:
 * - Positive net balance: others (or the Trip Pool) owe this member.
 * - Negative net balance: this member owes others (or the Trip Pool holds leftover cash).
 */
class ComputeBalancesUseCase @Inject constructor() {

    /**
     * Computes balances strictly for **Direct / Other Payments** (excludes Trip Pool contributions
     * and expenses funded from the Trip Pool).
     */
    fun computeDirectBalances(
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): List<BalanceEntry> {
        val directExpenses = expenses.filter { !it.isDeleted && !isPoolExpense(it) }
        val directSettlements = settlements.filter {
            !it.isDeleted && it.fromUserId != TRIP_POOL_USER_ID && it.toUserId != TRIP_POOL_USER_ID
        }
        return invoke(members, directExpenses, directSettlements, emptyList())
    }

    /**
     * Computes balances strictly for the **Trip Pool** (contributions vs expenses paid from Trip Pool).
     */
    fun computePoolBalances(
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution>
    ): List<BalanceEntry> {
        val poolExpenses = expenses.filter { !it.isDeleted && isPoolExpense(it) }
        val poolSettlements = settlements.filter {
            !it.isDeleted && (it.fromUserId == TRIP_POOL_USER_ID || it.toUserId == TRIP_POOL_USER_ID)
        }
        return invoke(members, poolExpenses, poolSettlements, contributions)
    }

    fun isPoolExpense(expense: Expense): Boolean =
        expense.payers.any { it.userId == TRIP_POOL_USER_ID }

    operator fun invoke(
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution> = emptyList()
    ): List<BalanceEntry> {
        val ledger = mutableMapOf<String, Long>()
        val names = mutableMapOf<String, String>()

        members.filter { !it.isDeleted }.forEach { member ->
            ledger[member.userId] = 0L
            names[member.userId] = member.displayName
        }

        // Pre-trip pool contributions: member puts cash INTO the pool (+member, -TRIP_POOL)
        contributions.filter { !it.isDeleted }.forEach { c ->
            ledger[c.userId] = (ledger[c.userId] ?: 0L) + c.amountMinor
            ledger[TRIP_POOL_USER_ID] = (ledger[TRIP_POOL_USER_ID] ?: 0L) - c.amountMinor
            names[TRIP_POOL_USER_ID] = "Trip Pool"
        }

        expenses.filter { !it.isDeleted }.forEach { expense ->
            val rate = expense.exchangeRateToBase
            expense.payers.forEach { payer ->
                val basePaid = MoneyFormatter.convertMinor(payer.paidMinor, rate)
                ledger[payer.userId] = (ledger[payer.userId] ?: 0L) + basePaid
                if (payer.userId == TRIP_POOL_USER_ID) names[TRIP_POOL_USER_ID] = "Trip Pool"
            }
            expense.splits.forEach { split ->
                val baseOwed = MoneyFormatter.convertMinor(split.owedMinor, rate)
                ledger[split.userId] = (ledger[split.userId] ?: 0L) - baseOwed
            }
        }

        settlements.filter { !it.isDeleted }.forEach { settlement ->
            ledger[settlement.fromUserId] = (ledger[settlement.fromUserId] ?: 0L) + settlement.amountMinor
            ledger[settlement.toUserId] = (ledger[settlement.toUserId] ?: 0L) - settlement.amountMinor
        }

        // Omit TRIP_POOL entry if its balance is exactly 0 so settled pools stay clean.
        return ledger.entries
            .filter { (userId, balance) -> userId != TRIP_POOL_USER_ID || balance != 0L }
            .map { (userId, balance) ->
                BalanceEntry(
                    userId = userId,
                    displayName = names[userId] ?: if (userId == TRIP_POOL_USER_ID) "Trip Pool" else userId,
                    netBalanceMinor = balance
                )
            }
            .sortedWith(compareByDescending<BalanceEntry> { it.netBalanceMinor }.thenBy { it.displayName })
    }

    fun computePoolSummary(
        expenses: List<Expense>,
        contributions: List<PoolContribution>
    ): PoolSummary {
        val activeContributions = contributions.filter { !it.isDeleted }
        val contributed = activeContributions.sumOf { it.amountMinor }
        val spentFromPool = expenses.filter { !it.isDeleted }.sumOf { expense ->
            expense.payers
                .filter { it.userId == TRIP_POOL_USER_ID }
                .sumOf { MoneyFormatter.convertMinor(it.paidMinor, expense.exchangeRateToBase) }
        }
        return PoolSummary(
            totalContributedMinor = contributed,
            totalSpentFromPoolMinor = spentFromPool,
            remainingMinor = contributed - spentFromPool,
            contributionCount = activeContributions.size
        )
    }

    fun summarize(
        currentUserId: String,
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        contributions: List<PoolContribution> = emptyList()
    ): GroupSummary {
        val activeExpenses = expenses.filter { !it.isDeleted }
        var totalSpent = 0L
        var yourPaid = 0L
        var yourShare = 0L

        activeExpenses.forEach { expense ->
            val rate = expense.exchangeRateToBase
            totalSpent += MoneyFormatter.convertMinor(expense.amountMinor, rate)
            yourPaid += expense.payers
                .filter { it.userId == currentUserId }
                .sumOf { MoneyFormatter.convertMinor(it.paidMinor, rate) }
            yourShare += expense.splits
                .filter { it.userId == currentUserId }
                .sumOf { MoneyFormatter.convertMinor(it.owedMinor, rate) }
        }

        val yourContributed = contributions
            .filter { !it.isDeleted && it.userId == currentUserId }
            .sumOf { it.amountMinor }

        val balances = invoke(members, activeExpenses, settlements, contributions)
        val yourNet = balances.firstOrNull { it.userId == currentUserId }?.netBalanceMinor ?: 0L
        val pendingCount =
            expenses.count { it.syncStatus != SyncStatus.SYNCED } +
                settlements.count { it.syncStatus != SyncStatus.SYNCED } +
                contributions.count { it.syncStatus != SyncStatus.SYNCED }

        return GroupSummary(
            totalSpentMinor = totalSpent,
            yourPaidMinor = yourPaid + yourContributed,
            yourShareMinor = yourShare,
            yourNetBalanceMinor = yourNet,
            pendingSyncCount = pendingCount
        )
    }
}
