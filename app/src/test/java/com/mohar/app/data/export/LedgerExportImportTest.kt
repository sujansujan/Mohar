package com.mohar.app.data.export

import com.mohar.app.data.db.AccountEntity
import com.mohar.app.data.db.AccountType
import com.mohar.app.data.db.CategoryEntity
import com.mohar.app.data.db.CategoryType
import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionType
import com.mohar.app.util.bsdate.BsDate
import com.mohar.app.util.bsdate.BsDateConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class LedgerExportImportTest {

    private val accounts = mapOf(
        "acc_esewa" to AccountEntity(id = "acc_esewa", name = "eSewa", type = AccountType.WALLET),
        "acc_bank" to AccountEntity(id = "acc_bank", name = "Nabil Bank", type = AccountType.BANK)
    )
    private val categories = mapOf(
        "cat_food" to CategoryEntity(id = "cat_food", name = "Food & Chiya", type = CategoryType.EXPENSE)
    )

    private fun sampleTransactions(): List<TransactionEntity> {
        val ts = BsDateConverter.bsDateToEpochMillis(BsDate(2083, 9, 11), LocalTime.of(14, 30))
        return listOf(
            TransactionEntity(
                id = "tx-101",
                timestamp = ts,
                type = TransactionType.EXPENSE,
                amountPaisa = 125_050L,
                accountId = "acc_esewa",
                categoryId = "cat_food",
                counterparty = "चिया अड्डा, पाटन",
                paymentMethod = "eSewa",
                tags = "chiya,friends",
                note = "Momo, \"chiya\" & snacks\nPatan Durbar",
                source = TransactionSource.MANUAL,
                referenceId = "REF-001"
            ),
            TransactionEntity(
                id = "tx-102",
                timestamp = ts + 60_000L,
                type = TransactionType.TRANSFER,
                amountPaisa = 500_000L,
                accountId = "acc_bank",
                toAccountId = "acc_esewa",
                counterparty = "Load eSewa",
                paymentMethod = "ConnectIPS",
                source = TransactionSource.SMS,
                referenceId = "CIPS-900"
            )
        )
    }

    @Test
    fun csvRoundTripPreservesUtf8BomDevanagariQuotesNewlinesAndExactColumns() {
        val csv = LedgerExportImport.exportCsv(sampleTransactions(), accounts, categories)
        assertTrue("CSV must start with UTF-8 BOM for Excel Devanagari support", csv.startsWith(LedgerExportImport.UTF8_BOM))

        val headerLine = csv.removePrefix(LedgerExportImport.UTF8_BOM).lineSequence().first()
        assertEquals(
            "id,date_ad,date_bs,time,type,amount_npr,account,to_account,category,counterparty,payment_method,sapati_person,tags,note,source,reference_id",
            headerLine
        )

        val parsed = LedgerExportImport.parseCsv(csv)
        assertEquals(2, parsed.size)

        val r0 = parsed[0]
        assertEquals("tx-101", r0.id)
        assertEquals("2026-12-26", r0.dateAd)
        assertEquals("2083-09-11", r0.dateBs)
        assertEquals("14:30", r0.time)
        assertEquals(TransactionType.EXPENSE, r0.type)
        assertEquals("1250.50", r0.amountNpr)
        assertEquals("eSewa", r0.account)
        assertEquals("Food & Chiya", r0.category)
        assertEquals("चिया अड्डा, पाटन", r0.counterparty)
        assertEquals("Momo, \"chiya\" & snacks\nPatan Durbar", r0.note)
        assertEquals("REF-001", r0.referenceId)

        val r1 = parsed[1]
        assertEquals(TransactionType.TRANSFER, r1.type)
        assertEquals("Nabil Bank", r1.account)
        assertEquals("eSewa", r1.toAccount)
        assertEquals("CIPS-900", r1.referenceId)
    }

    @Test
    fun jsonlRoundTripPreservesAllFields() {
        val jsonl = LedgerExportImport.exportJsonl(sampleTransactions(), accounts, categories)
        val lines = jsonl.lines().filter { it.isNotBlank() }
        assertEquals(2, lines.size)

        val parsed = LedgerExportImport.parseJsonl(jsonl)
        assertEquals(2, parsed.size)
        assertEquals("tx-101", parsed[0].id)
        assertEquals("चिया अड्डा, पाटन", parsed[0].counterparty)
        assertEquals("2083-09-11", parsed[0].dateBs)
        assertEquals("5000.00", parsed[1].amountNpr)
        assertEquals("eSewa", parsed[1].toAccount)
    }
}
