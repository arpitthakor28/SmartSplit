package com.example.smartsplit.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Pure helper for formatting and converting monetary values stored as minor units (e.g., paise/cents).
 * Never uses floating-point arithmetic (`Double`/`Float`) for ledger math.
 */
object MoneyFormatter {

    private val defaultCurrencySymbols = mapOf(
        "INR" to "₹",
        "USD" to "$",
        "EUR" to "€",
        "GBP" to "£",
        "JPY" to "¥",
        "AED" to "د.إ"
    )

    fun symbolFor(currencyCode: String): String =
        defaultCurrencySymbols[currencyCode.uppercase(Locale.ROOT)]
            ?: runCatching { Currency.getInstance(currencyCode).getSymbol(Locale.getDefault()) }
                .getOrDefault(currencyCode)

    /** Converts minor units (e.g. 12345 paise) to exact [BigDecimal] major units (123.45). */
    fun minorToMajor(amountMinor: Long, fractionDigits: Int = 2): BigDecimal =
        BigDecimal.valueOf(amountMinor, fractionDigits)

    /** Parses user-entered major-unit text (e.g. "123.45") safely into minor units, or null if invalid. */
    fun parseMajorToMinor(text: String, fractionDigits: Int = 2): Long? {
        val cleaned = text.trim().replace(",", "")
        if (cleaned.isEmpty()) return null
        return runCatching {
            val bd = BigDecimal(cleaned)
            if (bd.signum() < 0) return null
            bd.movePointRight(fractionDigits).setScale(0, RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()
    }

    /** Formats minor units with currency symbol, e.g. 123450 -> "₹1,234.50". */
    fun format(
        amountMinor: Long,
        currencyCode: String = "INR",
        showSign: Boolean = false,
        locale: Locale = if (currencyCode.equals("INR", ignoreCase = true)) {
            Locale("en", "IN")
        } else {
            Locale.getDefault()
        }
    ): String {
        val isNegative = amountMinor < 0
        val absMajor = minorToMajor(kotlin.math.abs(amountMinor))
        val formatter = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = "${symbolFor(currencyCode)}${formatter.format(absMajor)}"
        return when {
            isNegative -> "-$formatted"
            showSign && amountMinor > 0 -> "+$formatted"
            else -> formatted
        }
    }

    /**
     * Converts minor units from an expense currency into the group's base currency
     * using an exact decimal [exchangeRate] (e.g. "83.25" for USD -> INR).
     */
    fun convertMinor(amountMinor: Long, exchangeRate: String): Long {
        val rate = runCatching { BigDecimal(exchangeRate.trim()) }.getOrDefault(BigDecimal.ONE)
        if (rate.signum() <= 0) return amountMinor
        return BigDecimal.valueOf(amountMinor)
            .multiply(rate)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }
}
