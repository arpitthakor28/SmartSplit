package com.example.smartsplit.domain.split

import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SplitValidationError
import java.math.BigDecimal

/**
 * Itemized split: assign each line item (Pizza, Drinks, ...) to one or more people.
 * Tax, tip, and service charge are distributed proportionally to each person's item subtotal.
 */
class ItemizedSplitStrategy : SplitStrategy {
    override val type: SplitType = SplitType.ITEMIZED

    override fun validate(input: SplitInput): ValidationResult {
        validateBaseParticipants(input)?.let { return ValidationResult.Invalid(it) }
        if (input.taxMinor < 0L || input.tipMinor < 0L || input.serviceChargeMinor < 0L) {
            return ValidationResult.Invalid(SplitValidationError.NegativeAmount("Tax, tip, or service charge cannot be negative"))
        }
        if (input.totalMinor > 0L && input.items.isEmpty()) {
            return ValidationResult.Invalid(SplitValidationError.MissingItems())
        }
        val activeSet = input.participants.toSet()
        var itemsTotal = 0L
        for (item in input.items) {
            if (item.amountMinor < 0L) {
                return ValidationResult.Invalid(SplitValidationError.NegativeAmount("Item '${item.name}' cannot be negative"))
            }
            if (item.amountMinor > 0L && item.assigneeUserIds.isEmpty()) {
                return ValidationResult.Invalid(SplitValidationError.ItemMissingAssignee(item.name))
            }
            for (assigneeId in item.assigneeUserIds) {
                if (assigneeId in input.removedMemberIds) {
                    return ValidationResult.Invalid(SplitValidationError.RemovedMember(assigneeId))
                }
                if (assigneeId !in activeSet) {
                    return ValidationResult.Invalid(SplitValidationError.RemovedMember(assigneeId, "Assignee '$assigneeId' is not in selected participants"))
                }
            }
            itemsTotal += item.amountMinor
        }
        val grandTotal = itemsTotal + input.taxMinor + input.tipMinor + input.serviceChargeMinor
        val remaining = input.totalMinor - grandTotal
        if (remaining != 0L) {
            return ValidationResult.Invalid(SplitValidationError.ItemTotalMismatch(remaining))
        }
        return ValidationResult.Valid
    }

    override fun calculate(input: SplitInput): List<SplitShare> {
        val sortedParticipants = input.participants.sorted()
        val subtotals = sortedParticipants.associateWith { 0L }.toMutableMap()

        for (item in input.items) {
            if (item.amountMinor <= 0L || item.assigneeUserIds.isEmpty()) continue
            val itemAlloc = SplitDistributor.distributeEqual(item.amountMinor, item.assigneeUserIds.distinct())
            itemAlloc.forEach { (userId, amt) ->
                subtotals[userId] = (subtotals[userId] ?: 0L) + amt
            }
        }

        val extrasMinor = input.taxMinor + input.tipMinor + input.serviceChargeMinor
        val extrasAlloc = if (extrasMinor > 0L) {
            val weights = subtotals.mapValues { BigDecimal.valueOf(it.value) }
            SplitDistributor.distributeByWeights(extrasMinor, weights)
        } else {
            emptyMap()
        }

        return sortedParticipants.map { userId ->
            val subtotal = subtotals[userId] ?: 0L
            val extra = extrasAlloc[userId] ?: 0L
            SplitShare(
                userId = userId,
                owedMinor = subtotal + extra,
                shareValue = BigDecimal.valueOf(subtotal, 2)
            )
        }
    }
}
