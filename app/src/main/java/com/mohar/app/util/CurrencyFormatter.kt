package com.mohar.app.util

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Formats NPR amounts using South Asian Lakh/Crore digit grouping (3-2-2-2...),
 * e.g. 125000.00 -> "Rs. 1,25,000.00", 12345678.50 -> "Rs. 1,23,45,678.50".
 *
 * Internally Mohar stores amounts in paisa (1 NPR = 100 paisa) as Long to avoid
 * floating-point precision drift.
 */
object CurrencyFormatter {

    fun formatPaisa(
        paisa: Long,
        showPrefix: Boolean = true,
        showSign: Boolean = false,
        showDecimals: Boolean = true
    ): String {
        val isNegative = paisa < 0
        val absPaisa = abs(paisa)
        val rupees = absPaisa / 100L
        val remainderPaisa = absPaisa % 100L

        val groupedRupees = groupSouthAsian(rupees)
        val amountPart = if (showDecimals) {
            "$groupedRupees.${remainderPaisa.toString().padStart(2, '0')}"
        } else {
            groupedRupees
        }

        val prefix = if (showPrefix) "Rs. " else ""
        return when {
            isNegative -> "-$prefix$amountPart"
            showSign && paisa > 0 -> "+$prefix$amountPart"
            else -> "$prefix$amountPart"
        }
    }

    fun formatRupees(
        rupees: Double,
        showPrefix: Boolean = true,
        showSign: Boolean = false,
        showDecimals: Boolean = true
    ): String {
        val paisa = rupeesToPaisa(rupees)
        return formatPaisa(paisa, showPrefix = showPrefix, showSign = showSign, showDecimals = showDecimals)
    }

    fun formatCompactPaisa(paisa: Long, showPrefix: Boolean = true): String {
        val sign = if (paisa < 0) "-" else ""
        val absRupees = abs(paisa) / 100.0
        val prefix = if (showPrefix) "Rs. " else ""
        return when {
            absRupees >= 10_000_000.0 -> {
                val cr = absRupees / 10_000_000.0
                "$sign$prefix${trimTrailingZeros(cr)} Cr"
            }
            absRupees >= 100_000.0 -> {
                val lakh = absRupees / 100_000.0
                "$sign$prefix${trimTrailingZeros(lakh)} L"
            }
            absRupees >= 1_000.0 -> {
                val k = absRupees / 1_000.0
                "$sign$prefix${trimTrailingZeros(k)}k"
            }
            else -> formatPaisa(paisa, showPrefix = showPrefix, showDecimals = false)
        }
    }

    fun rupeesToPaisa(rupees: Double): Long {
        if (rupees.isNaN() || rupees.isInfinite()) return 0L
        return BigDecimal.valueOf(rupees)
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun parseRupeesStringToPaisa(raw: String): Long? {
        val cleaned = raw
            .replace("NRs.", "", ignoreCase = true)
            .replace("NRs", "", ignoreCase = true)
            .replace("NPR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace("रू", "")
            .replace("रु.", "")
            .replace("रु", "")
            .replace(",", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned)
                .multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun paisaToPlainDecimal(paisa: Long): String {
        val sign = if (paisa < 0) "-" else ""
        val absPaisa = abs(paisa)
        val rupees = absPaisa / 100L
        val rem = absPaisa % 100L
        return "$sign$rupees.${rem.toString().padStart(2, '0')}"
    }

    internal fun groupSouthAsian(number: Long): String {
        val digits = number.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.substring(digits.length - 3)
        val leading = digits.substring(0, digits.length - 3)
        val groupedLeading = StringBuilder()
        var count = 0
        for (i in leading.length - 1 downTo 0) {
            groupedLeading.append(leading[i])
            count++
            if (count == 2 && i > 0) {
                groupedLeading.append(',')
                count = 0
            }
        }
        return "${groupedLeading.reverse()},$lastThree"
    }

    private fun trimTrailingZeros(value: Double): String {
        val formatted = "%.1f".format(value)
        return if (formatted.endsWith(".0")) formatted.dropLast(2) else formatted
    }
}
