package com.example.smartsplit.domain.split

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Deterministic minor-unit (paise/cent) allocator backed by [BigDecimal].
 * Guarantees:
 * - Zero-sum conservation: returned amounts ALWAYS sum exactly to [totalMinor].
 * - Deterministic ordering: leftover paise are assigned in sorted `userId` order (or largest remainder, then sorted `userId`),
 *   so every device calculates identical results.
 */
object SplitDistributor {

    private val HIGH_SCALE = 12

    /**
     * Distributes [totalMinor] equally among [userIds].
     * Leftover `totalMinor % n` paise go +1 paisa each to the first participants sorted by `userId`.
     */
    fun distributeEqual(totalMinor: Long, userIds: List<String>): Map<String, Long> {
        if (userIds.isEmpty()) return emptyMap()
        val sorted = userIds.sorted()
        val n = sorted.size.toLong()
        val base = totalMinor / n
        val remainder = (totalMinor % n).toInt()
        return buildMap(sorted.size) {
            sorted.forEachIndexed { index, userId ->
                put(userId, base + if (index < remainder) 1L else 0L)
            }
        }
    }

    /**
     * Distributes [totalMinor] proportionally to [weights] using the largest-remainder (Hamilton) method.
     * Ties in fractional remainder are broken deterministically by ascending `userId`.
     */
    fun distributeByWeights(totalMinor: Long, weights: Map<String, BigDecimal>): Map<String, Long> {
        if (weights.isEmpty()) return emptyMap()
        if (totalMinor == 0L) return weights.keys.sorted().associateWith { 0L }

        val sortedEntries = weights.entries.sortedBy { it.key }
        val totalWeight = sortedEntries.fold(BigDecimal.ZERO) { acc, e -> acc.add(e.value) }
        if (totalWeight.signum() <= 0) {
            return distributeEqual(totalMinor, sortedEntries.map { it.key })
        }

        val totalBd = BigDecimal.valueOf(totalMinor)
        data class Quota(val userId: String, val floorMinor: Long, val remainder: BigDecimal)

        val quotas = sortedEntries.map { (userId, weight) ->
            val exact = totalBd.multiply(weight).divide(totalWeight, HIGH_SCALE, RoundingMode.HALF_UP)
            val floor = exact.setScale(0, RoundingMode.DOWN).longValueExact()
            val rem = exact.subtract(BigDecimal.valueOf(floor))
            Quota(userId, floor, rem)
        }

        val allocated = quotas.sumOf { it.floorMinor }
        val leftover = (totalMinor - allocated).toInt()

        val bonusRecipients = quotas
            .sortedWith(compareByDescending<Quota> { it.remainder }.thenBy { it.userId })
            .take(leftover.coerceAtLeast(0))
            .map { it.userId }
            .toSet()

        return buildMap(quotas.size) {
            quotas.forEach { q ->
                put(q.userId, q.floorMinor + if (q.userId in bonusRecipients) 1L else 0L)
            }
        }
    }
}
