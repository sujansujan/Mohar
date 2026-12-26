package com.mohar.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionStatus
import com.mohar.app.data.db.TransactionType
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDateConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

data class StatementRow(
    val dateEpochMillis: Long,
    val description: String,
    val type: TransactionType,
    val amountPaisa: Long,
    val referenceId: String = "",
    val remarks: String = ""
)

data class StatementParseResult(
    val rows: List<StatementRow>,
    val openingBalancePaisa: Long? = null,
    val closingBalancePaisa: Long? = null
)

data class StatementImportPreview(
    val fileName: String,
    val totalParsed: Int,
    val newRows: List<StatementRow>,
    val duplicateCount: Int,
    val openingBalancePaisa: Long? = null,
    val closingBalancePaisa: Long? = null
)

data class WatchFolderStatementFile(
    val name: String,
    val uriString: String,
    val lastModified: Long,
    val sizeBytes: Long
)

/**
 * Lightweight pure-Kotlin bounding box representing a single OCR text line or element,
 * used for 2D spatial table reconstruction on multi-column Nepali bank PDF statements.
 */
data class OcrBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

/**
 * 100% offline Nepali bank & wallet statement parser supporting:
 * 1. Bank Statement CSVs (Global IME / Global Smart Plus, Nabil, Everest, NIC Asia, eSewa, ConnectIPS)
 * 2. Multi-column Bank Statement PDFs rendered locally via Android PdfRenderer + on-device ML Kit OCR
 *    with 2D spatial column & row reconstruction (handles wrapped descriptions & Withdraw/Deposit columns).
 *
 * Deduplicates intelligently against existing SMS / notification / manual / paired transfer+fee
 * transactions on the same account (±36 hours) so ONLY missed transactions are imported.
 */
object BankStatementParser {

    const val STATEMENT_DEDUP_WINDOW_MS: Long = 36L * 60L * 60L * 1000L

    private val DATE_TOKEN_REGEX = Regex(
        """(?i)(20[1-9]\d[/\-.]\d{1,2}[/\-.]\d{1,2}|\d{1,2}[/\-.]\d{1,2}[/\-.]20[1-9]\d|\d{1,2}\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+20[1-3]\d)"""
    )

    private val AMOUNT_TOKEN_REGEX = Regex(
        """(?<![0-9A-Za-z\-/])([0-9]{1,3}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]+\.[0-9]{2})(?![0-9%])"""
    )

    private val NON_ALNUM_SPLIT_REGEX = Regex("""[^a-z0-9]+""")
    private val NON_ALPHA_SPLIT_REGEX = Regex("""[^a-z]+""")
    private val WHITESPACE_COLLAPSE_REGEX = Regex("""\s+""")
    private val WITHDRAW_DASH_BAL_REGEX = Regex("""([0-9][0-9,]*\.[0-9]{2})\s+-\s+([0-9][0-9,]*\.[0-9]{2})\s*$""")
    private val DASH_DEPOSIT_BAL_REGEX = Regex("""-\s+([0-9][0-9,]*\.[0-9]{2})\s+([0-9][0-9,]*\.[0-9]{2})\s*$""")
    private val EXPLICIT_CR_REGEX = Regex("""(?i)\b(cr\.?|credit|deposit|received|salary|interest|refund|cashback)\b""")
    private val EXPLICIT_DR_REGEX = Regex("""(?i)\b(dr\.?|debit|withdraw|paid|cips|fonepay|esewa|khalti|pos|atm|charge|fee)\b""")
    private val WRAPPED_TAIL_JOIN_REGEX = Regex("""(?<=[a-z])\s+(?=[a-z]{1,3}\b)""")
    private val FLEX_AD_YMD_REGEX = Regex("""\b(20[1-3]\d)[/\-.](\d{1,2})[/\-.](\d{1,2})\b""")
    private val FLEX_AD_DMY_REGEX = Regex("""\b(\d{1,2})[/\-.](\d{1,2})[/\-.](20[1-3]\d)\b""")
    private val FLEX_TEXT_FORMATTERS: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH)
    )

    private val CLOSING_BALANCE_REGEX = Regex(
        """(?i)closing\s+balance\s*[:\-]?\s*(?:NPR|NRs\.?|Rs\.?)?\s*([0-9][0-9,]*\.[0-9]{2})"""
    )

    private val OPENING_BALANCE_REGEX = Regex(
        """(?i)opening\s+balance\s*[:\-]?\s*(?:NPR|NRs\.?|Rs\.?)?\s*([0-9][0-9,]*\.[0-9]{2})"""
    )

    fun extractHeaderBalances(rawText: String): Pair<Long?, Long?> {
        val opening = OPENING_BALANCE_REGEX.find(rawText)?.groupValues?.getOrNull(1)
            ?.let { CurrencyFormatter.parseRupeesStringToPaisa(it) }
        val closing = CLOSING_BALANCE_REGEX.find(rawText)?.groupValues?.getOrNull(1)
            ?.let { CurrencyFormatter.parseRupeesStringToPaisa(it) }
        return opening to closing
    }

    fun parseCsvStatementWithBalances(csvContent: String): StatementParseResult {
        val rows = parseCsvStatement(csvContent)
        val cleaned = csvContent.removePrefix(LedgerExportImport.UTF8_BOM)
        val (hdrOpening, hdrClosing) = extractHeaderBalances(cleaned)
        if (hdrClosing != null) {
            return StatementParseResult(rows = rows, openingBalancePaisa = hdrOpening, closingBalancePaisa = hdrClosing)
        }
        // Fallback: grab last numeric Balance column cell from CSV
        val records = LedgerExportImport.parseRfc4180Records(cleaned)
        val headerIdx = records.indexOfFirst { r ->
            val j = r.joinToString(" ").lowercase(Locale.ENGLISH)
            (j.contains("date") || j.contains("miti")) && j.contains("balance")
        }
        var lastBal: Long? = null
        if (headerIdx >= 0) {
            val balCol = records[headerIdx].indexOfFirst { it.trim().lowercase(Locale.ENGLISH).contains("balance") }
            if (balCol >= 0) {
                for (rec in records.drop(headerIdx + 1)) {
                    val v = rec.getOrNull(balCol)?.trim()
                    val parsed = v?.let { CurrencyFormatter.parseRupeesStringToPaisa(it) }
                    if (parsed != null) lastBal = parsed
                }
            }
        }
        return StatementParseResult(rows = rows, openingBalancePaisa = hdrOpening, closingBalancePaisa = lastBal)
    }

    fun parseCsvStatement(csvContent: String): List<StatementRow> {
        val cleaned = csvContent.removePrefix(LedgerExportImport.UTF8_BOM)
        val records = LedgerExportImport.parseRfc4180Records(cleaned)
        if (records.size < 2) return emptyList()

        val headerRowIndex = records.indexOfFirst { row ->
            val joined = row.joinToString(" ").lowercase(Locale.ENGLISH)
            (joined.contains("date") || joined.contains("miti")) &&
                (joined.contains("debit") || joined.contains("credit") ||
                    joined.contains("withdraw") || joined.contains("deposit") ||
                    joined.contains("dr") || joined.contains("amount"))
        }
        if (headerRowIndex < 0) return emptyList()

        val headers = records[headerRowIndex].map { it.trim().lowercase(Locale.ENGLISH) }

        fun findCol(vararg keywords: String): Int =
            headers.indexOfFirst { h ->
                val tokens = h.split(NON_ALNUM_SPLIT_REGEX).filter { it.isNotEmpty() }
                keywords.any { kw ->
                    h == kw ||
                        (kw.length >= 4 && h.contains(kw)) ||
                        tokens.contains(kw)
                }
            }

        val dateIdx = findCol("txn date", "transaction date", "value date", "date", "miti")
        val descIdx = findCol("description", "particular", "narration", "details", "merchant")
        val remarksIdx = findCol("remark", "note", "memo")
        val debitIdx = findCol("debit", "withdrawal", "withdraw", "dr amount", "dr", "out")
        val creditIdx = findCol("credit", "deposit", "cr amount", "cr", "in")
        val amountIdx = findCol("amount", "npr", "rs")
        val typeIdx = findCol("type", "dr/cr", "drcr", "direction")
        val refIdx = findCol("ref", "reference", "cheque", "txn id", "voucher", "trace")

        if (dateIdx < 0) return emptyList()

        val rows = mutableListOf<StatementRow>()
        for (record in records.drop(headerRowIndex + 1)) {
            if (record.all { it.isBlank() }) continue
            val rawDate = record.getOrNull(dateIdx)?.trim().orEmpty()
            val epochMillis = parseFlexibleDate(rawDate) ?: continue

            val debitPaisa = if (debitIdx >= 0) parsePositivePaisa(record.getOrNull(debitIdx)) else 0L
            val creditPaisa = if (creditIdx >= 0) parsePositivePaisa(record.getOrNull(creditIdx)) else 0L

            var txType: TransactionType? = null
            var amountPaisa = 0L

            when {
                debitPaisa > 0L && creditPaisa == 0L -> {
                    txType = TransactionType.EXPENSE
                    amountPaisa = debitPaisa
                }
                creditPaisa > 0L && debitPaisa == 0L -> {
                    txType = TransactionType.INCOME
                    amountPaisa = creditPaisa
                }
                amountIdx >= 0 -> {
                    val rawAmt = record.getOrNull(amountIdx)?.trim().orEmpty()
                    val parsed = CurrencyFormatter.parseRupeesStringToPaisa(rawAmt) ?: 0L
                    if (parsed != 0L) {
                        val dirStr = if (typeIdx >= 0) record.getOrNull(typeIdx)?.lowercase(Locale.ENGLISH).orEmpty() else ""
                        txType = when {
                            parsed < 0L -> TransactionType.EXPENSE
                            dirStr.contains("cr") || dirStr.contains("credit") || dirStr.contains("in") -> TransactionType.INCOME
                            dirStr.contains("dr") || dirStr.contains("debit") || dirStr.contains("out") -> TransactionType.EXPENSE
                            else -> TransactionType.EXPENSE
                        }
                        amountPaisa = abs(parsed)
                    }
                }
            }

            if (txType == null || amountPaisa <= 0L) continue

            val rawDesc = record.getOrNull(descIdx)?.trim().orEmpty()
            val rawRem = if (remarksIdx >= 0 && remarksIdx != descIdx) record.getOrNull(remarksIdx)?.trim().orEmpty() else ""
            val ref = if (refIdx >= 0) record.getOrNull(refIdx)?.trim().orEmpty() else ""

            if (rawDesc.equals("opening balance", ignoreCase = true) ||
                rawDesc.equals("closing balance", ignoreCase = true) ||
                rawDesc.equals("balance b/f", ignoreCase = true)
            ) continue

            val (cleanMerchant, cleanRemark, extractedRef) = cleanBankDescription(rawDesc, rawRem)
            rows.add(
                StatementRow(
                    dateEpochMillis = epochMillis,
                    description = cleanMerchant,
                    type = txType,
                    amountPaisa = amountPaisa,
                    referenceId = ref.ifBlank { extractedRef }.take(32),
                    remarks = cleanRemark.take(100)
                )
            )
        }
        return rows
    }

    /**
     * Reconstructs multi-column Nepali bank PDF statement tables (like Global IME, Nabil, EBL)
     * directly from 2D ML Kit OCR bounding boxes.
     *
     * Handles:
     * - Column-order OCR grouping (where ML Kit outputs column by column instead of row by row)
     * - Multi-line wrapped Description & Remarks cells
     * - Separate Withdraw / Debit vs Deposit / Credit columns using exact X-coordinates!
     */
    fun parseSpatialOcrPage(boxes: List<OcrBox>, pageWidth: Float): List<StatementRow> {
        if (boxes.isEmpty()) return emptyList()

        // 1. Locate header row columns (TXN Date / Description / Remarks / Withdraw / Deposit / Balance)
        fun findHeader(vararg words: String): OcrBox? = boxes.firstOrNull { box ->
            val lower = box.text.trim().lowercase(Locale.ENGLISH)
            val tokens = lower.split(NON_ALPHA_SPLIT_REGEX).filter { it.isNotEmpty() }
            words.any { w -> lower == w || tokens.contains(w) || (w.length >= 5 && lower.contains(w)) }
        }

        val withdrawHeader = findHeader("withdraw", "withdrawal", "debit", "dr")
        val depositHeader = findHeader("deposit", "credit", "cr")
        val balanceHeader = findHeader("balance")
        val descHeader = findHeader("description", "particular", "particulars", "narration", "details")
        val remarksHeader = findHeader("remarks", "remark")
        val dateHeader = findHeader("txn", "date", "miti")

        // Prefer the header row that contains Withdraw/Deposit/Balance so "Opening Balance" at top-right isn't mistaken for table header
        val tableHeaderY = listOfNotNull(withdrawHeader, depositHeader, descHeader, remarksHeader)
            .map { it.centerY }
            .average()
            .takeIf { !it.isNaN() }?.toFloat()

        val alignedBalanceHeader = if (tableHeaderY != null) {
            boxes.firstOrNull { box ->
                box.text.trim().equals("balance", ignoreCase = true) &&
                    abs(box.centerY - tableHeaderY) <= 45f
            } ?: balanceHeader
        } else {
            balanceHeader
        }

        val headerY = listOfNotNull(withdrawHeader, depositHeader, alignedBalanceHeader, descHeader, remarksHeader)
            .map { it.bottom }
            .maxOrNull() ?: 0f

        // 2. Find primary date anchor boxes in the leftmost date column below the header
        val leftDateMaxX = pageWidth * 0.18f
        val rawDateAnchors = boxes
            .filter { box ->
                box.top >= headerY - 4f &&
                    box.left <= leftDateMaxX &&
                    !box.text.contains("Records:", ignoreCase = true) &&
                    !box.text.contains("Generated", ignoreCase = true) &&
                    !box.text.contains("From ", ignoreCase = true) &&
                    DATE_TOKEN_REGEX.containsMatchIn(box.text)
            }
            .sortedBy { it.top }

        if (rawDateAnchors.isEmpty()) return emptyList()

        // Deduplicate date anchors that sit on the same visual row (e.g. TXN Date + Value Date both on left)
        val rowAnchors = mutableListOf<OcrBox>()
        for (anchor in rawDateAnchors) {
            val sameRow = rowAnchors.lastOrNull()?.let { prev ->
                abs(prev.centerY - anchor.centerY) <= maxOf(prev.height, anchor.height) * 0.8f
            } == true
            if (!sameRow) {
                rowAnchors.add(anchor)
            }
        }

        // Determine footer Y cutoff (e.g., "Records: 14 of 17", "Total Record:", "Page: 1 of 2")
        val footerY = boxes
            .filter { box ->
                box.top > rowAnchors.last().bottom &&
                    (box.text.contains("Records:", ignoreCase = true) ||
                        box.text.contains("Total Record", ignoreCase = true) ||
                        box.text.contains("Page:", ignoreCase = true) ||
                        box.text.contains("Closing Balance", ignoreCase = true))
            }
            .minOfOrNull { it.top } ?: Float.MAX_VALUE

        // Column X centers / boundaries
        val descLeft = descHeader?.left?.minus(pageWidth * 0.02f) ?: (pageWidth * 0.26f)
        val remarksLeft = remarksHeader?.left?.minus(pageWidth * 0.02f) ?: (pageWidth * 0.48f)
        val withdrawLeft = withdrawHeader?.left?.minus(pageWidth * 0.03f) ?: (pageWidth * 0.61f)
        val withdrawX = withdrawHeader?.centerX ?: (pageWidth * 0.67f)
        val depositX = depositHeader?.centerX ?: (pageWidth * 0.77f)
        val balanceX = alignedBalanceHeader?.centerX ?: (pageWidth * 0.89f)

        val rows = mutableListOf<StatementRow>()

        for (i in rowAnchors.indices) {
            val anchor = rowAnchors[i]
            val dateMatch = DATE_TOKEN_REGEX.find(anchor.text) ?: continue
            val dateMillis = parseFlexibleDate(dateMatch.value) ?: continue

            val bandTop = anchor.top - anchor.height * 0.45f
            val bandBottom = if (i + 1 < rowAnchors.size) {
                rowAnchors[i + 1].top - rowAnchors[i + 1].height * 0.35f
            } else {
                minOf(footerY - 4f, anchor.bottom + anchor.height * 5.5f)
            }

            val bandBoxes = boxes.filter { b ->
                b.centerY >= bandTop && b.centerY < bandBottom && b.top < footerY
            }

            // Collect Description & Remarks text (bucket Y by ~half line-height so words on same visual line stay left-to-right)
            val lineBucketPx = (anchor.height * 0.7f).coerceAtLeast(8f)
            val descText = bandBoxes
                .filter { it.centerX >= descLeft && it.centerX < remarksLeft }
                .sortedWith(compareBy<OcrBox> { (it.centerY / lineBucketPx).toInt() }.thenBy { it.left })
                .joinToString(" ") { it.text.trim() }
                .replace(WHITESPACE_COLLAPSE_REGEX, " ")
                .trim()

            val remarksText = bandBoxes
                .filter { it.centerX >= remarksLeft && it.centerX < withdrawLeft }
                .sortedWith(compareBy<OcrBox> { (it.centerY / lineBucketPx).toInt() }.thenBy { it.left })
                .joinToString(" ") { it.text.trim() }
                .replace(WHITESPACE_COLLAPSE_REGEX, " ")
                .trim()

            // Collect numeric amounts in the Withdraw / Deposit / Balance region
            val amountBoxes = bandBoxes
                .filter { it.centerX >= withdrawLeft - pageWidth * 0.02f }
                .sortedBy { it.centerX }

            var withdrawPaisa = 0L
            var depositPaisa = 0L

            for (amtBox in amountBoxes) {
                val amtMatch = AMOUNT_TOKEN_REGEX.find(amtBox.text) ?: continue
                val paisa = CurrencyFormatter.parseRupeesStringToPaisa(amtMatch.groupValues[1]) ?: continue
                if (paisa <= 0L) continue

                val distW = abs(amtBox.centerX - withdrawX)
                val distD = abs(amtBox.centerX - depositX)
                val distB = abs(amtBox.centerX - balanceX)

                when {
                    distW <= distD && distW <= distB -> if (withdrawPaisa == 0L) withdrawPaisa = paisa
                    distD < distW && distD <= distB -> if (depositPaisa == 0L) depositPaisa = paisa
                    // else -> Running Balance column (ignored as transaction amount)
                }
            }

            val txType: TransactionType
            val amountPaisa: Long
            when {
                withdrawPaisa > 0L && depositPaisa == 0L -> {
                    txType = TransactionType.EXPENSE
                    amountPaisa = withdrawPaisa
                }
                depositPaisa > 0L && withdrawPaisa == 0L -> {
                    txType = TransactionType.INCOME
                    amountPaisa = depositPaisa
                }
                else -> continue
            }

            val (cleanMerchant, cleanRemark, extractedRef) = cleanBankDescription(descText, remarksText)
            rows.add(
                StatementRow(
                    dateEpochMillis = dateMillis,
                    description = cleanMerchant,
                    type = txType,
                    amountPaisa = amountPaisa,
                    referenceId = extractedRef.take(32),
                    remarks = cleanRemark.take(100)
                )
            )
        }

        return rows
    }

    /**
     * Multi-line text-flow parser fallback (handles plain extracted PDF text where a single
     * bank transaction wraps across 2–5 lines, e.g., Global IME PDF text exports).
     */
    fun parseOcrStatementText(rawText: String): List<StatementRow> {
        val lines = rawText.lines().map { it.replace(WHITESPACE_COLLAPSE_REGEX, " ").trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()

        // Group lines into logical transaction records whenever a line begins with a date
        val recordBlocks = mutableListOf<String>()
        val currentBlock = StringBuilder()
        var previousBalancePaisa: Long? = null

        for (line in lines) {
            val lower = line.lowercase(Locale.ENGLISH)
            if (lower.contains("opening balance") || lower.contains("balance b/f")) {
                AMOUNT_TOKEN_REGEX.findAll(line).lastOrNull()?.let { m ->
                    previousBalancePaisa = CurrencyFormatter.parseRupeesStringToPaisa(m.groupValues[1])
                }
                continue
            }
            if (lower.startsWith("records:") ||
                lower.startsWith("total record") ||
                lower.startsWith("txn date") ||
                lower.startsWith("closing balance") ||
                lower.startsWith("from ") ||
                lower.startsWith("statement of account") ||
                lower.startsWith("electronic account statement")
            ) {
                continue
            }

            val startsWithDate = DATE_TOKEN_REGEX.find(line)?.range?.first?.let { it <= 2 } == true
            if (startsWithDate) {
                if (currentBlock.isNotEmpty()) {
                    recordBlocks.add(currentBlock.toString().trim())
                    currentBlock.setLength(0)
                }
                currentBlock.append(line)
            } else if (currentBlock.isNotEmpty()) {
                currentBlock.append(' ').append(line)
            }
        }
        if (currentBlock.isNotEmpty()) {
            recordBlocks.add(currentBlock.toString().trim())
        }

        val rows = mutableListOf<StatementRow>()
        for (block in recordBlocks) {
            val dateMatch = DATE_TOKEN_REGEX.find(block) ?: continue
            val dateMillis = parseFlexibleDate(dateMatch.value) ?: continue

            var body = block.substring(dateMatch.range.last + 1).trim()
            // Strip optional second Value Date right after TXN Date
            DATE_TOKEN_REGEX.find(body)?.takeIf { it.range.first <= 2 }?.let { secondDate ->
                body = body.substring(secondDate.range.last + 1).trim()
            }

            val amountMatches = AMOUNT_TOKEN_REGEX.findAll(body).toList()
            if (amountMatches.isEmpty()) continue

            // Check explicit "<withdraw> - <balance>" vs "- <deposit> <balance>" pattern (Global IME standard!)
            val withdrawDashBal = WITHDRAW_DASH_BAL_REGEX.find(body)
            val dashDepositBal = DASH_DEPOSIT_BAL_REGEX.find(body)

            val txType: TransactionType
            val txnAmountPaisa: Long
            val descSegment: String

            when {
                withdrawDashBal != null -> {
                    txType = TransactionType.EXPENSE
                    txnAmountPaisa = CurrencyFormatter.parseRupeesStringToPaisa(withdrawDashBal.groupValues[1]) ?: continue
                    previousBalancePaisa = CurrencyFormatter.parseRupeesStringToPaisa(withdrawDashBal.groupValues[2])
                    descSegment = body.substring(0, withdrawDashBal.range.first).trim()
                }
                dashDepositBal != null -> {
                    txType = TransactionType.INCOME
                    txnAmountPaisa = CurrencyFormatter.parseRupeesStringToPaisa(dashDepositBal.groupValues[1]) ?: continue
                    previousBalancePaisa = CurrencyFormatter.parseRupeesStringToPaisa(dashDepositBal.groupValues[2])
                    descSegment = body.substring(0, dashDepositBal.range.first).trim()
                }
                else -> {
                    val amounts = amountMatches.mapNotNull { CurrencyFormatter.parseRupeesStringToPaisa(it.groupValues[1]) }
                        .filter { it > 0L }
                    if (amounts.isEmpty()) continue
                    val currentBalancePaisa = if (amounts.size >= 2) amounts.last() else null
                    txnAmountPaisa = if (amounts.size >= 2) amounts[amounts.size - 2] else amounts.first()

                    val hasExplicitCr = EXPLICIT_CR_REGEX.containsMatchIn(body)
                    val hasExplicitDr = EXPLICIT_DR_REGEX.containsMatchIn(body)
                    txType = when {
                        hasExplicitCr && !hasExplicitDr -> TransactionType.INCOME
                        hasExplicitDr && !hasExplicitCr -> TransactionType.EXPENSE
                        previousBalancePaisa != null && currentBalancePaisa != null -> {
                            if (currentBalancePaisa > previousBalancePaisa!!) TransactionType.INCOME else TransactionType.EXPENSE
                        }
                        else -> TransactionType.EXPENSE
                    }
                    if (currentBalancePaisa != null) previousBalancePaisa = currentBalancePaisa
                    descSegment = body.substring(0, amountMatches.first().range.first).trim()
                }
            }

            if (txnAmountPaisa <= 0L) continue
            val (cleanMerchant, cleanRemark, extractedRef) = cleanBankDescription(descSegment, "")
            rows.add(
                StatementRow(
                    dateEpochMillis = dateMillis,
                    description = cleanMerchant,
                    type = txType,
                    amountPaisa = txnAmountPaisa,
                    referenceId = extractedRef.take(32),
                    remarks = cleanRemark.take(100)
                )
            )
        }
        return rows
    }

    /**
     * Turns raw Nepali bank statement descriptions into readable merchant names, remarks, and refs:
     * - "MOS:eSewa:9800000001:food" -> ("eSewa", "food", "")
     * - "MOS:NEA Payment:44667:NEA Payment to" -> ("NEA Payment", "", "")
     * - "FPS:FPQR:1000000001:6157:9800000002:LXBLNPKA:CAFE" -> ("CAFE (FonePay QR)", "", "1000000001")
     * - "FPS:IBFT:1000000002:6138:GLBBNPKA:NARBNPKA:AARAV" -> ("AARAV (FonePay IBFT)", "", "1000000002")
     * - "CIPS/REF123456/AARAV SHARMA/REF123456-1/EBL" -> ("ConnectIPS · EBL", "AARAV SHARMA", "REF123456")
     * - "SALARY TRF FOR MONTH OF MANGSI" -> ("Salary", "SALARY TRF FOR MONTH OF MANGSI", "")
     */
    internal fun cleanBankDescription(rawDesc: String, rawRemarks: String): Triple<String, String, String> {
        // Rejoin line-wrapped tokens inside colon/slash codes (e.g. "HAD A" -> "HADA", "path ao" -> "pathao")
        val desc = rawDesc.trim()
        val remarks = rawRemarks.trim()

        // 1. Global IME MOS:<Channel>:<id>:<user_remark>
        if (desc.startsWith("MOS:", ignoreCase = true) || desc.startsWith("MOS/", ignoreCase = true)) {
            val sep = if (desc.startsWith("MOS:", ignoreCase = true)) ':' else '/'
            val parts = desc.split(sep).map { it.trim() }.filter { it.isNotEmpty() }
            val channel = parts.getOrNull(1)?.replace(WHITESPACE_COLLAPSE_REGEX, " ") ?: "Bank Payment"
            val userNote = parts.drop(3).joinToString(" ")
                .replace(WRAPPED_TAIL_JOIN_REGEX, "")
                .removeSuffix(" to")
                .trim()
            val ref = remarks.substringBefore(':').takeIf { it.length in 6..20 && it.none { c -> c.isWhitespace() } }.orEmpty()
            return Triple(
                channel.take(48),
                userNote.takeIf { !it.equals(channel, ignoreCase = true) } ?: "",
                ref
            )
        }

        // 2. FonePay FPS:FPQR:<trace>:...:<merchant> or FPS:IBFT:<trace>:...:<name>
        if (desc.startsWith("FPS:", ignoreCase = true)) {
            val compact = desc.replace(WHITESPACE_COLLAPSE_REGEX, "")
            val parts = compact.split(':').filter { it.isNotEmpty() }
            val mode = parts.getOrNull(1)?.uppercase(Locale.ENGLISH) ?: "QR"
            val trace = parts.getOrNull(2)?.takeIf { it.all(Char::isDigit) }.orEmpty()
            val tail = parts.lastOrNull()?.takeIf { it.length >= 2 && it.any(Char::isLetter) }.orEmpty()
            val label = when {
                tail.isNotBlank() && mode == "FPQR" -> "$tail (FonePay QR)"
                tail.isNotBlank() && mode == "IBFT" -> "$tail (FonePay IBFT)"
                mode == "FPQR" -> "FonePay QR"
                mode == "IBFT" -> "FonePay IBFT"
                else -> "FonePay"
            }
            return Triple(label.take(48), "", trace)
        }

        // 3. ConnectIPS CIPS/<ref>/<name>/<subref>/<bank>
        if (desc.startsWith("CIPS/", ignoreCase = true)) {
            val parts = desc.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            val ref = parts.getOrNull(1).orEmpty()
            val name = parts.getOrNull(2).orEmpty()
            val bank = parts.lastOrNull()?.takeIf { it.length in 2..6 }.orEmpty()
            val label = if (bank.isNotBlank()) "ConnectIPS · $bank" else "ConnectIPS"
            return Triple(label, name, ref)
        }

        // 4. Salary credit
        if (desc.contains("SALARY", ignoreCase = true)) {
            return Triple("Salary", desc, "")
        }

        val cleanMerchant = desc.ifBlank { remarks.ifBlank { "Bank Statement Entry" } }.take(48)
        val cleanRemark = remarks.takeIf { it.isNotBlank() && !it.equals(desc, ignoreCase = true) }.orEmpty()
        return Triple(cleanMerchant, cleanRemark, "")
    }

    /**
     * Filters out statement rows that already exist in Mohar (from SMS, notifications, manual entry,
     * OR paired inter-account Transfer + Transfer Fee!) so ONLY missed transactions are imported.
     */
    fun filterMissedRows(
        parsedRows: List<StatementRow>,
        existingAccountTransactions: List<TransactionEntity>,
        accountId: String
    ): Pair<List<StatementRow>, Int> {
        val relevant = existingAccountTransactions.filter {
            it.accountId == accountId || it.toAccountId == accountId
        }
        val existingRefs = relevant
            .mapNotNull { it.referenceId.takeIf { r -> r.isNotBlank() }?.lowercase(Locale.ENGLISH) }
            .toSet()

        val matchedExistingIds = HashSet<String>()
        val missed = mutableListOf<StatementRow>()
        var duplicates = 0

        for (row in parsedRows) {
            if (row.referenceId.isNotBlank() && existingRefs.contains(row.referenceId.lowercase(Locale.ENGLISH))) {
                duplicates++
                continue
            }

            // 1. Direct match against existing transaction on same account within ±36h
            val directMatch = relevant.firstOrNull { tx ->
                if (tx.id in matchedExistingIds) return@firstOrNull false
                if (abs(tx.timestamp - row.dateEpochMillis) > STATEMENT_DEDUP_WINDOW_MS) return@firstOrNull false
                if (tx.amountPaisa != row.amountPaisa) return@firstOrNull false

                val txDirectionOnAccount = when {
                    tx.type == TransactionType.EXPENSE && tx.accountId == accountId -> TransactionType.EXPENSE
                    tx.type == TransactionType.INCOME && tx.accountId == accountId -> TransactionType.INCOME
                    tx.type == TransactionType.TRANSFER && tx.accountId == accountId -> TransactionType.EXPENSE
                    tx.type == TransactionType.TRANSFER && tx.toAccountId == accountId -> TransactionType.INCOME
                    else -> null
                }
                txDirectionOnAccount == row.type
            }

            if (directMatch != null) {
                matchedExistingIds.add(directMatch.id)
                duplicates++
                continue
            }

            // 2. Match against a paired Transfer + Transfer Fee (e.g., Statement debit 10,008.00 == Transfer 10,000 + Fee 8.00)
            if (row.type == TransactionType.EXPENSE) {
                val transferWithFeeMatch = relevant.firstOrNull { tx ->
                    tx.id !in matchedExistingIds &&
                        tx.type == TransactionType.TRANSFER &&
                        tx.accountId == accountId &&
                        abs(tx.timestamp - row.dateEpochMillis) <= STATEMENT_DEDUP_WINDOW_MS &&
                        row.amountPaisa > tx.amountPaisa &&
                        (row.amountPaisa - tx.amountPaisa) <= 50_000L &&
                        relevant.any { fee ->
                            fee.type == TransactionType.EXPENSE &&
                                fee.accountId == accountId &&
                                fee.amountPaisa == (row.amountPaisa - tx.amountPaisa) &&
                                abs(fee.timestamp - tx.timestamp) <= STATEMENT_DEDUP_WINDOW_MS
                        }
                }
                if (transferWithFeeMatch != null) {
                    matchedExistingIds.add(transferWithFeeMatch.id)
                    duplicates++
                    continue
                }
            }

            // 3. Match rounded manual entry on same day (e.g., manual Rs. 50,000.00 vs statement Rs. 50,000.75, diff < Rs. 1)
            val roundedManualMatch = relevant.firstOrNull { tx ->
                tx.id !in matchedExistingIds &&
                    tx.type == row.type &&
                    tx.accountId == accountId &&
                    abs(tx.timestamp - row.dateEpochMillis) <= STATEMENT_DEDUP_WINDOW_MS &&
                    abs(tx.amountPaisa - row.amountPaisa) < 100L
            }
            if (roundedManualMatch != null) {
                matchedExistingIds.add(roundedManualMatch.id)
                duplicates++
                continue
            }

            missed.add(row)
        }
        return missed to duplicates
    }

    fun toTransactionEntity(
        row: StatementRow,
        accountId: String,
        accountName: String
    ): TransactionEntity {
        val lower = "${row.description} ${row.remarks}".lowercase(Locale.ENGLISH)
        val defaultCat = when {
            row.type == TransactionType.INCOME && lower.contains("salary") -> DefaultSeedData.CAT_SALARY_ID
            row.type == TransactionType.INCOME -> DefaultSeedData.CAT_OTHER_INCOME_ID
            lower.contains("charge") || lower.contains("fee") -> DefaultSeedData.CAT_FEES_ID
            lower.contains("food") || lower.contains("chiya") || lower.contains("cafe") -> DefaultSeedData.CAT_FOOD_ID
            lower.contains("pathao") || lower.contains("indrive") || lower.contains("fuel") -> DefaultSeedData.CAT_TRANSPORT_ID
            lower.contains("nea") || lower.contains("worldlink") || lower.contains("isp") -> DefaultSeedData.CAT_UTILITIES_ID
            else -> DefaultSeedData.CAT_OTHER_EXPENSE_ID
        }
        return TransactionEntity(
            id = UUID.randomUUID().toString(),
            timestamp = row.dateEpochMillis,
            type = row.type,
            amountPaisa = row.amountPaisa,
            accountId = accountId,
            categoryId = defaultCat,
            counterparty = row.description,
            paymentMethod = accountName,
            note = row.remarks.ifBlank { "Bank statement" },
            source = TransactionSource.IMPORT,
            status = TransactionStatus.PENDING,
            referenceId = row.referenceId
        )
    }

    private fun parsePositivePaisa(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw.trim()
        if (cleaned == "-" || cleaned == "0" || cleaned == "0.00") return 0L
        return CurrencyFormatter.parseRupeesStringToPaisa(cleaned)?.let { abs(it) } ?: 0L
    }

    internal fun parseFlexibleDate(raw: String): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        BsDateConverter.parseBsDate(text)?.let { bs ->
            return BsDateConverter.bsDateToEpochMillis(bs, LocalTime.NOON)
        }

        FLEX_AD_YMD_REGEX.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                runCatching { LocalDate.of(y, mo, d) }.getOrNull()?.let { ad ->
                    return BsDateConverter.adDateToEpochMillis(ad, LocalTime.NOON)
                }
            }
        }

        FLEX_AD_DMY_REGEX.find(text)?.let { m ->
            val a = m.groupValues[1].toIntOrNull()
            val b = m.groupValues[2].toIntOrNull()
            val y = m.groupValues[3].toIntOrNull()
            if (a != null && b != null && y != null) {
                val ad = runCatching { LocalDate.of(y, b, a) }.getOrNull()
                    ?: runCatching { LocalDate.of(y, a, b) }.getOrNull()
                if (ad != null) return BsDateConverter.adDateToEpochMillis(ad, LocalTime.NOON)
            }
        }

        for (fmt in FLEX_TEXT_FORMATTERS) {
            val parsed = runCatching { LocalDate.parse(text, fmt) }.getOrNull()
            if (parsed != null) return BsDateConverter.adDateToEpochMillis(parsed, LocalTime.NOON)
        }
        return null
    }
}

/**
 * Android file reader for CSV and PDF bank statements (100% on-device using PdfRenderer + ML Kit OCR).
 * Uses ML Kit's 2D bounding boxes to reconstruct multi-column tables accurately.
 */
class BankStatementFileReader(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun parseStatementUri(uri: Uri, fileNameHint: String): Result<StatementParseResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ENGLISH)
                val isPdf = mime.contains("pdf") || fileNameHint.endsWith(".pdf", ignoreCase = true)
                if (isPdf) {
                    extractPdfStatementResult(uri)
                } else {
                    val text = context.contentResolver.openInputStream(uri)?.use {
                        it.readBytes().toString(StandardCharsets.UTF_8)
                    } ?: error("Unable to read selected statement file.")
                    BankStatementParser.parseCsvStatementWithBalances(text)
                }
            }
        }

    fun listRecentStatementsInFolder(treeUriString: String): List<WatchFolderStatementFile> {
        return runCatching {
            val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, Uri.parse(treeUriString))
                ?: return emptyList()
            root.listFiles()
                .filter { f ->
                    if (!f.isFile) return@filter false
                    val name = f.name?.lowercase(Locale.ENGLISH).orEmpty()
                    name.endsWith(".pdf") || name.endsWith(".csv")
                }
                .sortedByDescending { it.lastModified() }
                .take(12)
                .map { f ->
                    WatchFolderStatementFile(
                        name = f.name ?: "Statement",
                        uriString = f.uri.toString(),
                        lastModified = f.lastModified(),
                        sizeBytes = f.length()
                    )
                }
        }.getOrDefault(emptyList())
    }

    private suspend fun extractPdfStatementResult(uri: Uri): StatementParseResult {
        // Fast path (~15ms, <1MB RAM, zero neural nets): extract lossless text + 2D coords from digital PDF streams
        val fastResult = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) extractDigitalPdfFast(bytes) else null
        }.getOrNull()
        if (fastResult != null && fastResult.rows.isNotEmpty()) {
            return fastResult
        }

        // Fallback path for scanned/image-only PDFs: PdfRenderer + ML Kit 2D OCR
        val allRows = mutableListOf<StatementRow>()
        val fallbackText = StringBuilder()
        var detectedOpening: Long? = null
        var detectedClosing: Long? = null

        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val maxPages = renderer.pageCount.coerceAtMost(20)
                for (i in 0 until maxPages) {
                    renderer.openPage(i).use { page ->
                        val scale = 2.5f
                        val width = (page.width * scale).toInt().coerceIn(1000, 2400)
                        val height = (page.height * scale).toInt().coerceIn(1200, 3400)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val visionText = recognizeBitmap(bitmap)
                        bitmap.recycle()

                        val pageText = visionText.text
                        fallbackText.append(pageText).append('\n')

                        if (i == 0) {
                            val (op, cl) = BankStatementParser.extractHeaderBalances(pageText)
                            if (op != null) detectedOpening = op
                            if (cl != null) detectedClosing = cl
                        }

                        val boxes = visionText.textBlocks.flatMap { block ->
                            block.lines.flatMap { line ->
                                if (line.elements.isNotEmpty()) {
                                    line.elements.mapNotNull { el ->
                                        val rect = el.boundingBox ?: return@mapNotNull null
                                        OcrBox(
                                            text = el.text,
                                            left = rect.left.toFloat(),
                                            top = rect.top.toFloat(),
                                            right = rect.right.toFloat(),
                                            bottom = rect.bottom.toFloat()
                                        )
                                    }
                                } else {
                                    val rect = line.boundingBox
                                    if (rect != null) {
                                        listOf(
                                            OcrBox(
                                                text = line.text,
                                                left = rect.left.toFloat(),
                                                top = rect.top.toFloat(),
                                                right = rect.right.toFloat(),
                                                bottom = rect.bottom.toFloat()
                                            )
                                        )
                                    } else emptyList()
                                }
                            }
                        }

                        // Spatial fallback for Closing Balance if label & value are in separate OCR blocks
                        if (i == 0 && detectedClosing == null) {
                            val closingLabel = boxes.firstOrNull { it.text.equals("Closing", ignoreCase = true) }
                            if (closingLabel != null) {
                                val sameRowNums = boxes
                                    .filter { abs(it.centerY - closingLabel.centerY) <= closingLabel.height * 1.2f && it.left > closingLabel.right }
                                    .sortedBy { it.left }
                                    .mapNotNull { CurrencyFormatter.parseRupeesStringToPaisa(it.text) }
                                detectedClosing = sameRowNums.lastOrNull()
                            }
                        }

                        val pageRows = BankStatementParser.parseSpatialOcrPage(boxes, width.toFloat())
                        allRows.addAll(pageRows)
                    }
                }
            }
        } ?: error("Could not open PDF document.")

        val finalRows = allRows.ifEmpty {
            BankStatementParser.parseOcrStatementText(fallbackText.toString())
        }
        return StatementParseResult(
            rows = finalRows,
            openingBalancePaisa = detectedOpening,
            closingBalancePaisa = detectedClosing
        )
    }

    private fun extractDigitalPdfFast(pdfBytes: ByteArray): StatementParseResult? {
        val pages = FastPdfTextExtractor.extractPages(pdfBytes)
        if (pages.isEmpty()) return null

        val allRows = mutableListOf<StatementRow>()
        var detectedOpening: Long? = null
        var detectedClosing: Long? = null

        for ((idx, page) in pages.withIndex()) {
            if (idx == 0) {
                val (op, cl) = BankStatementParser.extractHeaderBalances(page.plainText)
                if (op != null) detectedOpening = op
                if (cl != null) detectedClosing = cl
                if (detectedClosing == null) {
                    val closingLabel = page.boxes.firstOrNull { it.text.contains("Closing Balance", ignoreCase = true) }
                    if (closingLabel != null) {
                        val sameRowNums = page.boxes
                            .filter { abs(it.centerY - closingLabel.centerY) <= closingLabel.height * 1.4f && it.left > closingLabel.right }
                            .sortedBy { it.left }
                            .mapNotNull { CurrencyFormatter.parseRupeesStringToPaisa(it.text) }
                        detectedClosing = sameRowNums.lastOrNull()
                    }
                }
            }
            allRows.addAll(BankStatementParser.parseSpatialOcrPage(page.boxes, page.width))
        }
        return if (allRows.isNotEmpty()) {
            StatementParseResult(
                rows = allRows,
                openingBalancePaisa = detectedOpening,
                closingBalancePaisa = detectedClosing
            )
        } else {
            null
        }
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap): Text = suspendCancellableCoroutine { cont ->
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
    }
}
