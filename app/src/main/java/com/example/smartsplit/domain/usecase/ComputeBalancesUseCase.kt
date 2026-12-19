package com.example.smartsplit.domain.usecase

import com.example.smartsplit.domain.model.BalanceEntry
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.GroupSummary
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SyncStatus
import javax.inject.Inject

/**
 * Pure Kotlin balance engine.
 * Always computes net balances from immutable ledger entries (expenses + settlements),
 * ignoring soft-deleted rows and converting multi-currency expenses using their stored exchange rate.
 *
 * Sign convention:
 * - Positive net balance: others owe this member (creditor).
 * - Negative net balance: this member owes others (debtor).
 */
class ComputeBalancesUseCase @Inject constructor() {

    operator fun invoke(
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>
    ): List<BalanceEntry> {
        val ledger = mutableMapOf<String, Long>()
        val names = mutableMapOf<String, String>()

        members.filter { !it.isDeleted }.forEach { member ->
            ledger[member.userId] = 0L
            names[member.userId] = member.displayName
        }

        expenses.filter { !it.isDeleted }.forEach { expense ->
            val rate = expense.exchangeRateToBase
            expense.payers.forEach { payer ->
                val basePaid = MoneyFormatter.convertMinor(payer.paidMinor, rate)
                ledger[payer.userId] = (ledger[payer.userId] ?: 0L) + basePaid
            }
            expense.splits.forEach { split ->
                val baseOwed = MoneyFormatter.convertMinor(split.owedMinor, rate)
                ledger[split.userId] = (ledger[split.userId] ?: 0L) - baseOwed
            }
        }

        settlements.filter { !it.isDeleted }.forEach { settlement ->
            // When `fromUserId` pays `toUserId`, `from`'s balance increases toward 0 and `to`'s decreases.
            ledger[settlement.fromUserId] = (ledger[settlement.fromUserId] ?: 0L) + settlement.amountMinor
            ledger[settlement.toUserId] = (ledger[settlement.toUserId] ?: 0L) - settlement.amountMinor
        }

        return ledger.entries
            .map { (userId, balance) ->
                BalanceEntry(
                    userId = userId,
                    displayName = names[userId] ?: userId,
                    netBalanceMinor = balance
                )
            }
            .sortedWith(compareByDescending<BalanceEntry> { it.netBalanceMinor }.thenBy { it.displayName })
    }

    fun summarize(
        currentUserId: String,
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>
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

        val balances = invoke(members, activeExpenses, settlements)
        val yourNet = balances.firstOrNull { it.userId == currentUserId }?.netBalanceMinor ?: 0L
        val pendingCount =
            expenses.count { it.syncStatus != SyncStatus.SYNCED } +
                settlements.count { it.syncStatus != SyncStatus.SYNCED }

        return GroupSummary(
            totalSpentMinor = totalSpent,
            yourPaidMinor = yourPaid,
            yourShareMinor = yourShare,
            yourNetBalanceMinor = yourNet,
            pendingSyncCount = pendingCount
        )
    }
}
