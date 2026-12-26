package com.mohar.app.data.ocr

import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDate
import com.mohar.app.util.bsdate.BsDateConverter
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

data class ParsedReceipt(
    val merchantName: String = "",
    val totalAmountPaisa: Long? = null,
    val dateEpochMillis: Long? = null,
    val detectedDateRaw: String = "",
    val panVatNumber: String = "",
    val paymentMethodHint: String = "",
    val rawText: String = ""
)

/**
 * Pure-Kotlin Nepal VAT/PAN bill & digital payment screenshot (eSewa/Khalti/Fonepay) OCR heuristics.
 * Prioritizes Grand Total / Net Payable while ignoring Subtotal, 13% VAT, Discount, Tender, and Change.
 */
object NepalReceiptParser {

    private val PAN_VAT_REGEX = Regex(
        """(?i)(?:PAN|VAT|TPIN)\s*(?:No\.?|Number|#|:)?\s*[:\-]?\s*(\d{9})\b"""
    )

    // Matches Rs., NRs., NPR, रू, रु. followed by amount, OR standalone decimal numbers on total lines
    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?i)(?:NRs\.?|NPR|Rs\.?|रू\.?|रु\.?)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    )

    private val GENERIC_NUMBER_REGEX = Regex(
        """(?<![0-9A-Za-z\-/])([0-9]{1,3}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{2}))(?![0-9%])"""
    )

    private val HIGH_PRIORITY_TOTAL_REGEX = Regex(
        """(?i)\b(grand\s*total|net\s*payable|total\s*payable|net\s*total|net\s*amount|amount\s*paid|total\s*paid|paid\s*amount|total\s*amount|bill\s*total|final\s*total|payable\s*amount|total\s*\(\s*(?:npr|rs\.?|nrs\.?)\s*\))\b"""
    )

    private val MEDIUM_PRIORITY_TOTAL_REGEX = Regex(
        """(?i)(?:^|\s)(total|net|amount)(?:\s*[:\-=]|\s+(?:npr|rs\.?|nrs\.?|रू))"""
    )

    // Lines explicitly ignored when hunting for the final payable total
    private val EXCLUDED_AMOUNT_LINE_REGEX = Regex(
        """(?i)\b(sub[\s\-]*total|subtotal|vat\b|13\s*%|taxable|non[\s\-]*taxable|tax\s*amount|discount|disc\.?|service\s*charge|s\.?\s*c\.?\s*10%|tender|tendered|cash\s*received|received\s*cash|change|return|balance\s*due\s*0|rounding|qty|quantity|rate|unit\s*price|pan\s*no|vat\s*no|phone|tel|bill\s*no|invoice\s*no)\b"""
    )

    private val HEADER_NOISE_REGEX = Regex(
        """(?i)^(?:abbreviated\s+)?(?:tax\s+invoice|invoice|cash\s+memo|receipt|estimate|bill|welcome|payment\s+successful|transaction\s+successful|esewa|khalti|fonepay|nepal\s+government|date|miti|pan|vat|tel|phone|bill\s+no).*"""
    )

    private val BS_DATE_REGEX = Regex(
        """(?i)(?:miti|date|bs)?\s*[:\-]?\s*(20[7-9]\d)[/\-.](\d{1,2})[/\-.](\d{1,2})\b"""
    )

    private val AD_ISO_DATE_REGEX = Regex(
        """\b(20[1-3]\d)[/\-.](\d{1,2})[/\-.](\d{1,2})\b"""
    )

    private val AD_DMY_DATE_REGEX = Regex(
        """\b(\d{1,2})[/\-.](\d{1,2})[/\-.](20[1-3]\d)\b"""
    )

    private val TEXT_MONTH_DATE_REGEX = Regex(
        """(?i)\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{1,2}),?\s+(20[1-3]\d)\b"""
    )

    private val BS_TEXT_MONTH_DATE_REGEX = Regex(
        """(?i)\b(\d{1,2})\s+(Baisakh|Jestha|Ashadh|Shrawan|Bhadra|Ashwin|Kartik|Mangsir|Poush|Magh|Falgun|Chaitra)\s+(20[7-9]\d)\b"""
    )

    fun parse(rawText: String): ParsedReceipt {
        val lines = rawText
            .lines()
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotEmpty() }

        if (lines.isEmpty()) return ParsedReceipt(rawText = rawText)

        val panVat = extractPanVat(rawText)
        val (dateMillis, dateRaw) = extractDate(rawText)
        val merchant = extractMerchantName(lines, rawText)
        val totalPaisa = extractGrandTotalPaisa(lines)
        val methodHint = detectPaymentMethodHint(rawText)

        return ParsedReceipt(
            merchantName = merchant,
            totalAmountPaisa = totalPaisa,
            dateEpochMillis = dateMillis,
            detectedDateRaw = dateRaw,
            panVatNumber = panVat,
            paymentMethodHint = methodHint,
            rawText = rawText
        )
    }

    private fun extractPanVat(rawText: String): String {
        return PAN_VAT_REGEX.find(rawText)?.groupValues?.getOrNull(1) ?: ""
    }

    private fun extractMerchantName(lines: List<String>, rawText: String): String {
        // Payment screenshot special case: "Paid To: ..." / "Merchant: ..." / "Receiver: ..."
        val screenshotMerchant = Regex(
            """(?i)(?:paid\s+to|merchant(?:\s+name)?|receiver|beneficiary|to)\s*[:\-]\s*([A-Za-z0-9&.,'()\- ]{2,48})"""
        ).find(rawText)?.groupValues?.getOrNull(1)?.trim()
        if (!screenshotMerchant.isNullOrBlank()) {
            return screenshotMerchant.take(48)
        }

        // Paper bill: scan first 6 lines for the business name, skipping headers, PAN, phones, dates
        for (line in lines.take(7)) {
            if (line.length < 3) continue
            if (HEADER_NOISE_REGEX.matches(line)) continue
            if (line.all { it.isDigit() || it in setOf('-', '/', '.', ':', ' ', '+') }) continue
            if (line.contains("PAN", ignoreCase = true) || line.contains("VAT", ignoreCase = true)) continue
            if (line.contains("Tel", ignoreCase = true) || line.contains("Ph:", ignoreCase = true)) continue
            if (line.contains("Kathmandu", ignoreCase = true) || line.contains("Lalitpur", ignoreCase = true) || line.contains("Pokhara", ignoreCase = true)) {
                // Usually address line appears right below merchant name; keep as fallback only
                continue
            }
            return line.take(48)
        }
        return lines.firstOrNull { it.length >= 3 }?.take(48) ?: ""
    }

    private fun extractGrandTotalPaisa(lines: List<String>): Long? {
        data class Candidate(val paisa: Long, val priority: Int, val lineIndex: Int)

        val candidates = mutableListOf<Candidate>()

        for (i in lines.indices) {
            val line = lines[i]
            val isExcluded = EXCLUDED_AMOUNT_LINE_REGEX.containsMatchIn(line)
            val isHighTotal = HIGH_PRIORITY_TOTAL_REGEX.containsMatchIn(line)
            val isMedTotal = !isExcluded && MEDIUM_PRIORITY_TOTAL_REGEX.containsMatchIn(line)

            if (isExcluded && !isHighTotal) continue

            // Extract amounts on this line; if a total label has no amount on the same line,
            // peek at the immediately following line (common in two-column thermal receipts & screenshots)
            val sameLineAmounts = extractLineAmountsPaisa(line)
            val nextLineAmounts = if (sameLineAmounts.isEmpty() && (isHighTotal || isMedTotal) && i + 1 < lines.size) {
                if (!EXCLUDED_AMOUNT_LINE_REGEX.containsMatchIn(lines[i + 1])) {
                    extractLineAmountsPaisa(lines[i + 1])
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }

            val found = sameLineAmounts.ifEmpty { nextLineAmounts }
            if (found.isEmpty()) continue

            val chosenOnLine = found.last() // right-most value on a receipt line is the column total
            when {
                isHighTotal -> candidates.add(Candidate(chosenOnLine, priority = 3, lineIndex = i))
                isMedTotal -> candidates.add(Candidate(chosenOnLine, priority = 2, lineIndex = i))
                !isExcluded && CURRENCY_AMOUNT_REGEX.containsMatchIn(line) -> {
                    candidates.add(Candidate(chosenOnLine, priority = 1, lineIndex = i))
                }
            }
        }

        if (candidates.isEmpty()) {
            // Final fallback: largest non-excluded currency/decimal amount in bottom half of receipt
            val bottomStart = (lines.size / 3).coerceAtLeast(0)
            val fallback = lines.drop(bottomStart)
                .filterNot { EXCLUDED_AMOUNT_LINE_REGEX.containsMatchIn(it) }
                .flatMap { extractLineAmountsPaisa(it) }
                .filter { it in 100L..500_000_000_00L } // Rs. 1 to Rs. 50 Cr
                .maxOrNull()
            return fallback
        }

        // Highest priority wins; ties break by bottom-most line (Grand Total appears after Subtotal/VAT), then larger amount
        return candidates
            .sortedWith(
                compareByDescending<Candidate> { it.priority }
                    .thenByDescending { it.lineIndex }
                    .thenByDescending { it.paisa }
            )
            .first()
            .paisa
    }

    private fun extractLineAmountsPaisa(line: String): List<Long> {
        val currencyMatches = CURRENCY_AMOUNT_REGEX.findAll(line)
            .mapNotNull { CurrencyFormatter.parseRupeesStringToPaisa(it.groupValues[1]) }
            .filter { it > 0L }
            .toList()
        if (currencyMatches.isNotEmpty()) return currencyMatches

        return GENERIC_NUMBER_REGEX.findAll(line)
            .mapNotNull { CurrencyFormatter.parseRupeesStringToPaisa(it.groupValues[1]) }
            .filter { it > 0L }
            .toList()
    }

    private fun extractDate(rawText: String): Pair<Long?, String> {
        // 1. BS YYYY/MM/DD (2070..2095)
        BS_DATE_REGEX.find(rawText)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null &&
                y in BsDateConverter.MIN_BS_YEAR..BsDateConverter.MAX_BS_YEAR &&
                mo in 1..12 && d in 1..BsDateConverter.daysInBsMonth(y, mo)
            ) {
                val bs = BsDate(y, mo, d)
                return BsDateConverter.bsDateToEpochMillis(bs, LocalTime.NOON) to "${bs.toIsoString()} BS"
            }
        }

        // 2. BS textual month (e.g. "11 Poush 2083")
        BS_TEXT_MONTH_DATE_REGEX.find(rawText)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = BsDateConverter.parseMonthNameToNumber(m.groupValues[2])
            val y = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null &&
                y in BsDateConverter.MIN_BS_YEAR..BsDateConverter.MAX_BS_YEAR &&
                d in 1..BsDateConverter.daysInBsMonth(y, mo)
            ) {
                val bs = BsDate(y, mo, d)
                return BsDateConverter.bsDateToEpochMillis(bs, LocalTime.NOON) to bs.toDisplayString()
            }
        }

        // 3. AD YYYY-MM-DD
        AD_ISO_DATE_REGEX.find(rawText)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                runCatching { LocalDate.of(y, mo, d) }.getOrNull()?.let { ad ->
                    return BsDateConverter.adDateToEpochMillis(ad, LocalTime.NOON) to ad.toString()
                }
            }
        }

        // 4. AD DD/MM/YYYY
        AD_DMY_DATE_REGEX.find(rawText)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                runCatching { LocalDate.of(y, mo, d) }.getOrNull()?.let { ad ->
                    return BsDateConverter.adDateToEpochMillis(ad, LocalTime.NOON) to ad.toString()
                }
            }
        }

        // 5. AD textual month (e.g. "Dec 26, 2026")
        TEXT_MONTH_DATE_REGEX.find(rawText)?.let { m ->
            val monthIdx = when (m.groupValues[1].lowercase(Locale.ENGLISH).take(3)) {
                "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4
                "may" -> 5; "jun" -> 6; "jul" -> 7; "aug" -> 8
                "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
                else -> null
            }
            val d = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            if (y != null && monthIdx != null && d != null) {
                runCatching { LocalDate.of(y, monthIdx, d) }.getOrNull()?.let { ad ->
                    return BsDateConverter.adDateToEpochMillis(ad, LocalTime.NOON) to m.value
                }
            }
        }

        return null to ""
    }

    private fun detectPaymentMethodHint(rawText: String): String {
        val lower = rawText.lowercase(Locale.ENGLISH)
        return when {
            lower.contains("esewa") -> "eSewa"
            lower.contains("khalti") || lower.contains("ime pay") -> "Khalti"
            lower.contains("fonepay") -> "Fonepay"
            lower.contains("connectips") -> "ConnectIPS"
            lower.contains("nepalpay") -> "NepalPay"
            else -> ""
        }
    }
}
