package com.mohar.app.data.export

import com.mohar.app.data.db.TransactionEntity
import com.mohar.app.data.db.TransactionSource
import com.mohar.app.data.db.TransactionType
import com.mohar.app.util.bsdate.BsDateConverter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.Deflater

class BankStatementParserTest {

    @Test
    fun parsesNepaliBankCsvStatementWithMetadataHeaderAndSkipsAlreadyLoggedSms() {
        val csv = """
            Global IME Bank Ltd.
            Account Statement - 1234
            Txn Date,Description,Debit,Credit,Balance,Ref No
            2026-12-20,Opening Balance,,,50000.00,
            2026-12-21,FonePay QR Himalayan Java,450.00,,49550.00,FP1122
            2026-12-22,CIPS NEA Electricity,851.00,,48699.00,CIPS998
            2026-12-23,Salary Credit,,50000.00,98699.00,SAL01
        """.trimIndent()

        val parsed = BankStatementParser.parseCsvStatement(csv)
        assertEquals(3, parsed.size)
        assertEquals(45_000L, parsed[0].amountPaisa)
        assertEquals(TransactionType.EXPENSE, parsed[0].type)
        assertEquals(85_100L, parsed[1].amountPaisa)
        assertEquals(5_000_000L, parsed[2].amountPaisa)
        assertEquals(TransactionType.INCOME, parsed[2].type)

        // NEA Electricity (Rs. 851) already arrived via SMS on Dec 22; the other two missed SMS
        val existingSms = listOf(
            TransactionEntity(
                id = "sms-nea",
                timestamp = BsDateConverter.adDateToEpochMillis(LocalDate.of(2026, 12, 22), LocalTime.of(11, 54)),
                type = TransactionType.EXPENSE,
                amountPaisa = 85_100L,
                accountId = "acc_bank",
                counterparty = "NEA Payment",
                source = TransactionSource.SMS
            )
        )

        val (missed, dupes) = BankStatementParser.filterMissedRows(parsed, existingSms, "acc_bank")
        assertEquals(1, dupes)
        assertEquals(2, missed.size)
        assertEquals(45_000L, missed[0].amountPaisa)
        assertEquals(5_000_000L, missed[1].amountPaisa)
    }

    @Test
    fun parsesOcrPdfStatementRowsUsingBalanceDeltaForDirection() {
        val ocrText = """
            STATEMENT OF ACCOUNT
            2026-12-15 Opening Balance 20,000.00
            2026-12-16 Bhat-Bhateni Mart 1,250.00 18,750.00
            2026-12-17 Refund Cashback 250.00 19,000.00
            2026-12-18 WorldLink ISP 1,450.00 17,550.00
        """.trimIndent()

        val rows = BankStatementParser.parseOcrStatementText(ocrText)
        assertEquals(3, rows.size)
        assertEquals(TransactionType.EXPENSE, rows[0].type)
        assertEquals(125_000L, rows[0].amountPaisa)
        assertEquals(TransactionType.INCOME, rows[1].type)
        assertEquals(25_000L, rows[1].amountPaisa)
        assertEquals(TransactionType.EXPENSE, rows[2].type)
        assertEquals(145_000L, rows[2].amountPaisa)
    }

    @Test
    fun parsesGlobalIme2DSpatialPdfTableAndSkipsPairedTransferPlusFee() {
        // Synthetic 2D element bounding boxes matching a multi-column Nepali bank PDF statement
        val boxes = listOf(
            // Header row at Y = 200..220
            OcrBox("TXN", 80f, 200f, 110f, 220f),
            OcrBox("Date", 115f, 200f, 150f, 220f),
            OcrBox("Description", 295f, 200f, 380f, 220f),
            OcrBox("Remarks", 500f, 200f, 570f, 220f),
            OcrBox("Withdraw", 645f, 200f, 710f, 220f),
            OcrBox("Deposit", 745f, 200f, 805f, 220f),
            OcrBox("Balance", 855f, 200f, 920f, 220f),

            // Row 1: Missed eSewa food payment (Rs. 60.00 withdraw)
            OcrBox("2026-12-26", 80f, 250f, 160f, 268f),
            OcrBox("2026-12-26", 195f, 250f, 275f, 268f),
            OcrBox("MOS:eSewa:9800000001:food", 295f, 250f, 480f, 268f),
            OcrBox("REF0000001:98", 500f, 250f, 610f, 268f),
            OcrBox("60.00", 645f, 250f, 690f, 268f),
            OcrBox("-", 745f, 250f, 755f, 268f),
            OcrBox("50,000.00", 855f, 250f, 930f, 268f),

            // Row 2: Wrapped FonePay QR payment (Rs. 120.00 withdraw)
            OcrBox("2026-12-26", 80f, 310f, 160f, 328f),
            OcrBox("FPS:FPQR:1000000001:6157:", 295f, 310f, 470f, 328f),
            OcrBox("9800000002:LXBLNPKA:CAF", 295f, 330f, 470f, 348f),
            OcrBox("E", 295f, 350f, 305f, 368f),
            OcrBox("120.00", 645f, 310f, 695f, 328f),
            OcrBox("50,060.00", 855f, 310f, 930f, 328f),

            // Row 3: CIPS 10,008.00 withdraw (already paired as Transfer 10,000 + Fee 8)
            OcrBox("2026-12-22", 80f, 400f, 160f, 418f),
            OcrBox("CIPS/REF123456/AARAV/REF123456-1/EBL", 295f, 400f, 480f, 418f),
            OcrBox("10,008.00", 645f, 400f, 710f, 418f),
            OcrBox("50,180.00", 855f, 400f, 930f, 418f),

            // Row 4: Salary deposit (Rs. 50,000.50 in Deposit column)
            OcrBox("2026-12-22", 80f, 460f, 160f, 478f),
            OcrBox("SALARY", 295f, 460f, 350f, 478f),
            OcrBox("TRF", 355f, 460f, 385f, 478f),
            OcrBox("-", 645f, 460f, 655f, 478f),
            OcrBox("50,000.50", 745f, 460f, 820f, 478f),
            OcrBox("60,188.00", 855f, 460f, 930f, 478f),

            // Footer
            OcrBox("Records: 4 of 4", 80f, 540f, 200f, 558f)
        )

        val rows = BankStatementParser.parseSpatialOcrPage(boxes, 1000f)
        assertEquals(4, rows.size)

        assertEquals("eSewa", rows[0].description)
        assertEquals("food", rows[0].remarks)
        assertEquals(TransactionType.EXPENSE, rows[0].type)
        assertEquals(6_000L, rows[0].amountPaisa)

        assertEquals("CAFE (FonePay QR)", rows[1].description)
        assertEquals("1000000001", rows[1].referenceId)
        assertEquals(12_000L, rows[1].amountPaisa)

        assertEquals(TransactionType.EXPENSE, rows[2].type)
        assertEquals(1_000_800L, rows[2].amountPaisa)

        assertEquals("Salary", rows[3].description)
        assertEquals(TransactionType.INCOME, rows[3].type)
        assertEquals(5_000_050L, rows[3].amountPaisa)

        // Verify paired Transfer (10,000) + Fee (8) AND rounded Salary (50,000.00) are skipped as duplicates
        val dec22 = BsDateConverter.adDateToEpochMillis(LocalDate.of(2026, 12, 22), LocalTime.of(17, 10))
        val existing = listOf(
            TransactionEntity(
                id = "tr1",
                timestamp = dec22,
                type = TransactionType.TRANSFER,
                amountPaisa = 1_000_000L,
                accountId = "acc_bank",
                toAccountId = "acc_bank2"
            ),
            TransactionEntity(
                id = "fee1",
                timestamp = dec22,
                type = TransactionType.EXPENSE,
                amountPaisa = 800L,
                accountId = "acc_bank"
            ),
            TransactionEntity(
                id = "sal1",
                timestamp = dec22,
                type = TransactionType.INCOME,
                amountPaisa = 5_000_000L,
                accountId = "acc_bank"
            )
        )

        val (missed, dupes) = BankStatementParser.filterMissedRows(rows, existing, "acc_bank")
        assertEquals(2, dupes)
        assertEquals(2, missed.size)
        assertEquals(6_000L, missed[0].amountPaisa)
        assertEquals(12_000L, missed[1].amountPaisa)
    }

    @Test
    fun extractsOpeningAndClosingBalancesFromStatementHeader() {
        val header = """
            Electronic Account Statement
            Opening Balance 10,000.00
            Closing Balance 45,250.75
            Accrued Interest 120.50
        """.trimIndent()
        val (opening, closing) = BankStatementParser.extractHeaderBalances(header)
        assertEquals(1_000_000L, opening)
        assertEquals(4_525_075L, closing)
    }

    @Test
    fun fastPdfExtractorParsesSyntheticFlateDecodeDigitalPdfWithoutOcr() {
        val contentStream = """
            BT 1 0 0 1 50 740 Tm /F1 9 Tf (Opening Balance) Tj ET
            BT 1 0 0 1 480 740 Tm /F1 9 Tf (10,000.00) Tj ET
            BT 1 0 0 1 50 725 Tm /F1 9 Tf (Closing Balance) Tj ET
            BT 1 0 0 1 480 725 Tm /F1 9 Tf (9,550.00) Tj ET
            BT 1 0 0 1 50 680 Tm /F1 8 Tf (TXN Date) Tj ET
            BT 1 0 0 1 180 680 Tm /F1 8 Tf (Description) Tj ET
            BT 1 0 0 1 300 680 Tm /F1 8 Tf (Remarks) Tj ET
            BT 1 0 0 1 385 680 Tm /F1 8 Tf (Withdraw) Tj ET
            BT 1 0 0 1 450 680 Tm /F1 8 Tf (Deposit) Tj ET
            BT 1 0 0 1 510 680 Tm /F1 8 Tf (Balance) Tj ET
            BT 1 0 0 1 50 650 Tm /F1 8 Tf (2026-12-26) Tj ET
            BT 1 0 0 1 180 650 Tm /F1 8 Tf (MOS:eSewa:9800000001:food) Tj ET
            BT 1 0 0 1 385 650 Tm /F1 8 Tf (450.00) Tj ET
            BT 1 0 0 1 510 650 Tm /F1 8 Tf (9,550.00) Tj ET
        """.trimIndent()

        val compressed = deflate(contentStream.toByteArray(StandardCharsets.ISO_8859_1))
        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(StandardCharsets.ISO_8859_1))
        out.write("1 0 obj << /Type /Pages /Count 1 /Kids [2 0 R] >> endobj\n".toByteArray(StandardCharsets.ISO_8859_1))
        out.write("2 0 obj << /Type /Page /Parent 1 0 R /MediaBox [0 0 595.28 841.89] /Contents 3 0 R >> endobj\n".toByteArray(StandardCharsets.ISO_8859_1))
        out.write("3 0 obj << /Length ${compressed.size} /Filter /FlateDecode >>\nstream\n".toByteArray(StandardCharsets.ISO_8859_1))
        out.write(compressed)
        out.write("\nendstream\nendobj\n%%EOF\n".toByteArray(StandardCharsets.ISO_8859_1))

        val pages = FastPdfTextExtractor.extractPages(out.toByteArray())
        assertEquals(1, pages.size)
        val rows = BankStatementParser.parseSpatialOcrPage(pages[0].boxes, pages[0].width)
        assertEquals(1, rows.size)
        assertEquals("eSewa", rows[0].description)
        assertEquals("food", rows[0].remarks)
        assertEquals(45_000L, rows[0].amountPaisa)
        assertEquals(TransactionType.EXPENSE, rows[0].type)
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }
}
