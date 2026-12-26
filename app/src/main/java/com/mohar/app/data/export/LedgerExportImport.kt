package com.mohar.app.data.export

import com.mohar.app.data.db.AccountEntity
import com.mohar.app.data.db.CategoryEntity
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionStatus
import com.mohar.app.data.db.TransactionType
import com.mohar.app.util.CurrencyFormatter
import com.mohar.app.util.bsdate.BsDateConverter
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class ExportRow(
    val id: String,
    val dateAd: String,
    val dateBs: String,
    val time: String,
    val type: TransactionType,
    val amountNpr: String,
    val account: String,
    val toAccount: String,
    val category: String,
    val counterparty: String,
    val paymentMethod: String,
    val sapatiPerson: String,
    val tags: String,
    val note: String,
    val source: TransactionSource,
    val referenceId: String,
    val status: TransactionStatus = TransactionStatus.APPROVED,
    val rawText: String = "",
    val receiptImagePath: String? = null
)

data class ImportSummary(
    val importedCount: Int,
    val skippedDuplicates: Int,
    val failedRows: Int
)

/**
 * RFC 4180 CSV (UTF-8 with BOM for clean Devanagari support in Excel) and companion JSONL
 * serialization/deserialization for Mohar's portable offline storage.
 */
object LedgerExportImport {

    const val UTF8_BOM = "\uFEFF"

    val CSV_HEADERS = listOf(
        "id", "date_ad", "date_bs", "time", "type", "amount_npr",
        "account", "to_account", "category", "counterparty",
        "payment_method", "sapati_person", "tags", "note", "source", "reference_id"
    )

    fun toExportRows(
        transactions: List<TransactionEntity>,
        accounts: Map<String, AccountEntity>,
        categories: Map<String, CategoryEntity>
    ): List<ExportRow> {
        return transactions.map { tx ->
            ExportRow(
                id = tx.id,
                dateAd = BsDateConverter.formatAdIso(tx.timestamp),
                dateBs = BsDateConverter.formatBsIso(tx.timestamp),
                time = BsDateConverter.formatTime24(tx.timestamp),
                type = tx.type,
                amountNpr = CurrencyFormatter.paisaToPlainDecimal(tx.amountPaisa),
                account = accounts[tx.accountId]?.name ?: tx.accountId,
                toAccount = tx.toAccountId?.let { accounts[it]?.name ?: it } ?: "",
                category = tx.categoryId?.let { categories[it]?.name ?: it } ?: "",
                counterparty = tx.counterparty,
                paymentMethod = tx.paymentMethod,
                sapatiPerson = tx.sapatiPerson,
                tags = tx.tags,
                note = tx.note,
                source = tx.source,
                referenceId = tx.referenceId,
                status = tx.status,
                rawText = tx.rawText,
                receiptImagePath = tx.receiptImagePath
            )
        }
    }

    fun exportCsv(
        transactions: List<TransactionEntity>,
        accounts: Map<String, AccountEntity>,
        categories: Map<String, CategoryEntity>
    ): String {
        val rows = toExportRows(transactions, accounts, categories)
        val sb = StringBuilder()
        sb.append(UTF8_BOM)
        sb.append(CSV_HEADERS.joinToString(",") { escapeCsvField(it) })
        sb.append("\r\n")
        for (row in rows) {
            val fields = listOf(
                row.id,
                row.dateAd,
                row.dateBs,
                row.time,
                row.type.name,
                row.amountNpr,
                row.account,
                row.toAccount,
                row.category,
                row.counterparty,
                row.paymentMethod,
                row.sapatiPerson,
                row.tags,
                row.note,
                row.source.name,
                row.referenceId
            )
            sb.append(fields.joinToString(",") { escapeCsvField(it) })
            sb.append("\r\n")
        }
        return sb.toString()
    }

    fun parseCsv(csvContent: String): List<ExportRow> {
        val cleaned = csvContent.removePrefix(UTF8_BOM)
        val records = parseRfc4180Records(cleaned)
        if (records.size <= 1) return emptyList()

        val headerIndex = records.first().mapIndexed { idx, name ->
            name.trim().lowercase() to idx
        }.toMap()

        fun List<String>.col(name: String): String {
            val idx = headerIndex[name] ?: return ""
            return getOrNull(idx)?.trim() ?: ""
        }

        val result = mutableListOf<ExportRow>()
        for (record in records.drop(1)) {
            if (record.all { it.isBlank() }) continue
            val amount = record.col("amount_npr")
            if (amount.isBlank()) continue
            val type = runCatching { TransactionType.valueOf(record.col("type").uppercase()) }
                .getOrDefault(TransactionType.EXPENSE)
            val source = runCatching { TransactionSource.valueOf(record.col("source").uppercase()) }
                .getOrDefault(TransactionSource.IMPORT)

            result.add(
                ExportRow(
                    id = record.col("id").ifBlank { UUID.randomUUID().toString() },
                    dateAd = record.col("date_ad"),
                    dateBs = record.col("date_bs"),
                    time = record.col("time").ifBlank { "12:00" },
                    type = type,
                    amountNpr = amount,
                    account = record.col("account"),
                    toAccount = record.col("to_account"),
                    category = record.col("category"),
                    counterparty = record.col("counterparty"),
                    paymentMethod = record.col("payment_method"),
                    sapatiPerson = record.col("sapati_person"),
                    tags = record.col("tags"),
                    note = record.col("note"),
                    source = source,
                    referenceId = record.col("reference_id")
                )
            )
        }
        return result
    }

    fun exportJsonl(
        transactions: List<TransactionEntity>,
        accounts: Map<String, AccountEntity>,
        categories: Map<String, CategoryEntity>
    ): String {
        val rows = toExportRows(transactions, accounts, categories)
        return rows.joinToString("\n") { row ->
            JSONObject().apply {
                put("id", row.id)
                put("date_ad", row.dateAd)
                put("date_bs", row.dateBs)
                put("time", row.time)
                put("type", row.type.name)
                put("amount_npr", row.amountNpr)
                put("account", row.account)
                put("to_account", row.toAccount)
                put("category", row.category)
                put("counterparty", row.counterparty)
                put("payment_method", row.paymentMethod)
                put("sapati_person", row.sapatiPerson)
                put("tags", row.tags)
                put("note", row.note)
                put("source", row.source.name)
                put("reference_id", row.referenceId)
                put("status", row.status.name)
                if (row.rawText.isNotBlank()) put("raw_text", row.rawText)
                if (!row.receiptImagePath.isNullOrBlank()) put("receipt_image_path", row.receiptImagePath)
            }.toString()
        }
    }

    fun parseJsonl(jsonlContent: String): List<ExportRow> {
        val result = mutableListOf<ExportRow>()
        for (rawLine in jsonlContent.removePrefix(UTF8_BOM).lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            runCatching {
                val obj = JSONObject(line)
                val type = runCatching { TransactionType.valueOf(obj.optString("type", "EXPENSE").uppercase()) }
                    .getOrDefault(TransactionType.EXPENSE)
                val source = runCatching { TransactionSource.valueOf(obj.optString("source", "IMPORT").uppercase()) }
                    .getOrDefault(TransactionSource.IMPORT)
                val status = runCatching { TransactionStatus.valueOf(obj.optString("status", "APPROVED").uppercase()) }
                    .getOrDefault(TransactionStatus.APPROVED)

                ExportRow(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    dateAd = obj.optString("date_ad"),
                    dateBs = obj.optString("date_bs"),
                    time = obj.optString("time", "12:00"),
                    type = type,
                    amountNpr = obj.optString("amount_npr"),
                    account = obj.optString("account"),
                    toAccount = obj.optString("to_account"),
                    category = obj.optString("category"),
                    counterparty = obj.optString("counterparty"),
                    paymentMethod = obj.optString("payment_method"),
                    sapatiPerson = obj.optString("sapati_person"),
                    tags = obj.optString("tags"),
                    note = obj.optString("note"),
                    source = source,
                    referenceId = obj.optString("reference_id"),
                    status = status,
                    rawText = obj.optString("raw_text"),
                    receiptImagePath = obj.optString("receipt_image_path").ifBlank { null }
                )
            }.getOrNull()?.let { result.add(it) }
        }
        return result
    }

    fun resolveRowTimestamp(row: ExportRow): Long {
        val time = runCatching { LocalTime.parse(row.time) }.getOrDefault(LocalTime.NOON)
        val adDate = runCatching { LocalDate.parse(row.dateAd) }.getOrNull()
            ?: BsDateConverter.parseBsDate(row.dateBs)?.let { BsDateConverter.bsToAd(it) }
            ?: LocalDate.now(BsDateConverter.NEPAL_ZONE)
        return BsDateConverter.adDateToEpochMillis(adDate, time)
    }

    internal fun escapeCsvField(field: String): String {
        val needsQuoting = field.contains(',') ||
            field.contains('"') ||
            field.contains('\n') ||
            field.contains('\r')
        return if (needsQuoting) {
            "\"${field.replace("\"", "\"\"")}\""
        } else {
            field
        }
    }

    internal fun parseRfc4180Records(input: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = input.length

        while (i < len) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && input[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentField.toString())
                        currentField.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < len && input[i + 1] == '\n') i++
                        currentRow.add(currentField.toString())
                        currentField.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.setLength(0)
                        records.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            records.add(currentRow.toList())
        }
        return records
    }
}
