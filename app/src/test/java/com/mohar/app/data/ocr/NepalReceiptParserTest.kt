package com.mohar.app.data.ocr

import com.mohar.app.util.bsdate.BsDate
import com.mohar.app.util.bsdate.BsDateConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NepalReceiptParserTest {

    @Test
    fun extractsGrandTotalFromNepalVatBillIgnoringSubtotalVatDiscountTenderAndChange() {
        val rawReceipt = """
            TAX INVOICE
            BHAT-BHATENI SUPERMARKET PVT LTD
            Maharajgunj, Kathmandu
            PAN No: 301234567
            Miti: 2083/09/11
            Bill No: BB-0049182
            --------------------------------
            Basmati Rice 5kg          1,450.00
            Mustard Oil 1L              350.00
            Sub Total                 1,800.00
            Discount                    100.00
            Taxable Amount            1,700.00
            13% VAT                     221.00
            Grand Total            Rs. 1,921.00
            Cash Tendered          Rs. 2,000.00
            Change Return             Rs. 79.00
            Thank you for shopping!
        """.trimIndent()

        val parsed = NepalReceiptParser.parse(rawReceipt)
        assertEquals("BHAT-BHATENI SUPERMARKET PVT LTD", parsed.merchantName)
        assertEquals("301234567", parsed.panVatNumber)
        assertEquals(192_100L, parsed.totalAmountPaisa)
        assertNotNull(parsed.dateEpochMillis)
        assertEquals(BsDate(2083, 9, 11), BsDateConverter.epochMillisToBsDate(parsed.dateEpochMillis!!))
    }

    @Test
    fun extractsFromEsewaPaymentScreenshotWithNepaliRupeeSymbol() {
        val screenshotOcr = """
            eSewa
            Payment Successful
            Paid To: Himalayan Java Coffee
            Date: Dec 26, 2026
            Service Charge: रू 0.00
            Net Payable: रू 845.50
            Ref ID: 00A92KL
        """.trimIndent()

        val parsed = NepalReceiptParser.parse(screenshotOcr)
        assertEquals("Himalayan Java Coffee", parsed.merchantName)
        assertEquals(84_550L, parsed.totalAmountPaisa)
        assertEquals("eSewa", parsed.paymentMethodHint)
        assertNotNull(parsed.dateEpochMillis)
    }

    @Test
    fun handlesTwoLineNetPayableLayoutWithNrsPrefix() {
        val receipt = """
            ABBREVIATED TAX INVOICE
            Roadhouse Cafe Thamel
            VAT No: 601987654
            Subtotal: NRs. 2,200.00
            13% VAT: NRs. 286.00
            Net Payable
            NRs. 2,486.00
            Tender: NRs. 3,000.00
            Change: NRs. 514.00
        """.trimIndent()

        val parsed = NepalReceiptParser.parse(receipt)
        assertEquals("Roadhouse Cafe Thamel", parsed.merchantName)
        assertEquals("601987654", parsed.panVatNumber)
        assertEquals(248_600L, parsed.totalAmountPaisa)
    }
}
