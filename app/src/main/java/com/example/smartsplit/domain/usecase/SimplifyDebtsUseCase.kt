package com.example.smartsplit.domain.usecase

import com.example.smartsplit.domain.model.BalanceEntry
import com.example.smartsplit.domain.model.DebtTransfer
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.TRIP_POOL_USER_ID
import com.example.smartsplit.domain.split.SplitDistributor
import javax.inject.Inject

/**
 * Computes debt transfers with either:
 * - Greedy net-balance simplification (at most n - 1 transfers).
 * - Direct pairwise transfers (when user toggles simplification OFF).
 */
class SimplifyDebtsUseCase @Inject constructor() {

    operator fun invoke(
        balances: List<BalanceEntry>,
        currency: String = "INR"
    ): List<DebtTransfer> {
        data class MutableNode(val userId: String, val name: String, var amountMinor: Long)

        val creditors = balances
            .filter { it.netBalanceMinor > 0L }
            .map { MutableNode(it.userId, it.displayName, it.netBalanceMinor) }
            .sortedWith(compareByDescending<MutableNode> { it.amountMinor }.thenBy { it.userId })
            .toMutableList()

        val debtors = balances
            .filter { it.netBalanceMinor < 0L }
            .map { MutableNode(it.userId, it.displayName, -it.netBalanceMinor) }
            .sortedWith(compareByDescending<MutableNode> { it.amountMinor }.thenBy { it.userId })
            .toMutableList()

        val transfers = mutableListOf<DebtTransfer>()
        var ci = 0
        var di = 0

        while (ci < creditors.size && di < debtors.size) {
            val creditor = creditors[ci]
            val debtor = debtors[di]
            val transferMinor = minOf(creditor.amountMinor, debtor.amountMinor)
            if (transferMinor > 0L) {
                transfers += DebtTransfer(
                    fromUserId = debtor.userId,
                    fromName = debtor.name,
                    toUserId = creditor.userId,
                    toName = creditor.name,
                    amountMinor = transferMinor,
                    currency = currency
                )
            }
            creditor.amountMinor -= transferMinor
            debtor.amountMinor -= transferMinor
            if (creditor.amountMinor == 0L) ci++
            if (debtor.amountMinor == 0L) di++
        }

        return transfers
    }

    /**
     * Direct (unsimplified) pairwise debts derived from each expense's payers vs splits and settlements.
     */
    fun directPairwise(
        members: List<GroupMember>,
        expenses: List<Expense>,
        settlements: List<Settlement>,
        currency: String = "INR",
        contributions: List<PoolContribution> = emptyList()
    ): List<DebtTransfer> {
        val names = members.associate { it.userId to it.displayName } + (TRIP_POOL_USER_ID to "Trip Pool")
        // Pair key is ordered (a, b) with a < b; positive means a owes b.
        val pairNet = mutableMapOf<Pair<String, String>, Long>()

        fun addDebt(debtor: String, creditor: String, amountMinor: Long) {
            if (debtor == creditor || amountMinor <= 0L) return
            val key = if (debtor < creditor) debtor to creditor else creditor to debtor
            val delta = if (debtor < creditor) amountMinor else -amountMinor
            pairNet[key] = (pairNet[key] ?: 0L) + delta
        }

        // Trip Pool owes each contributor their contribution until spent or refunded.
        contributions.filter { !it.isDeleted }.forEach { c ->
            addDebt(debtor = TRIP_POOL_USER_ID, creditor = c.userId, amountMinor = c.amountMinor)
        }

        expenses.filter { !it.isDeleted }.forEach { expense ->
            val rate = expense.exchangeRateToBase
            val payerWeights = expense.payers
                .filter { it.paidMinor > 0L }
                .associate { it.userId to java.math.BigDecimal.valueOf(it.paidMinor) }
            if (payerWeights.isEmpty()) return@forEach

            expense.splits.forEach { split ->
                val owedBase = MoneyFormatter.convertMinor(split.owedMinor, rate)
                val allocatedToPayers = SplitDistributor.distributeByWeights(owedBase, payerWeights)
                allocatedToPayers.forEach { (payerId, portion) ->
                    addDebt(debtor = split.userId, creditor = payerId, amountMinor = portion)
                }
            }
        }

        settlements.filter { !it.isDeleted }.forEach { settlement ->
            // Settlement reduces what `from` owes `to` (equivalent to `to` owing `from` that amount in net terms).
            addDebt(debtor = settlement.toUserId, creditor = settlement.fromUserId, amountMinor = settlement.amountMinor)
        }

        return pairNet.entries.mapNotNull { (pair, net) ->
            val (a, b) = pair
            when {
                net > 0L -> DebtTransfer(
                    fromUserId = a,
                    fromName = names[a] ?: a,
                    toUserId = b,
                    toName = names[b] ?: b,
                    amountMinor = net,
                    currency = currency
                )
                net < 0L -> DebtTransfer(
                    fromUserId = b,
                    fromName = names[b] ?: b,
                    toUserId = a,
                    toName = names[a] ?: a,
                    amountMinor = -net,
                    currency = currency
                )
                else -> null
            }
        }.sortedByDescending { it.amountMinor }
    }
}
