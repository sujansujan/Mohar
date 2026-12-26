package com.mohar.app.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyFormatterTest {

    @Test
    fun formatsSouthAsianLakhAndCroreGrouping() {
        assertEquals("Rs. 0.00", CurrencyFormatter.formatPaisa(0L))
        assertEquals("Rs. 500.00", CurrencyFormatter.formatPaisa(50_000L))
        assertEquals("Rs. 1,250.50", CurrencyFormatter.formatPaisa(125_050L))
        assertEquals("Rs. 1,25,000.00", CurrencyFormatter.formatPaisa(12_500_000L))
        assertEquals("Rs. 12,34,56,789.25", CurrencyFormatter.formatPaisa(12_345_678_925L))
    }

    @Test
    fun formatsNegativeAndPositiveSignsCorrectly() {
        assertEquals("-Rs. 1,25,000.00", CurrencyFormatter.formatPaisa(-12_500_000L))
        assertEquals("+Rs. 85,000.00", CurrencyFormatter.formatPaisa(8_500_000L, showSign = true))
        assertEquals("1,25,000", CurrencyFormatter.formatPaisa(12_500_000L, showPrefix = false, showDecimals = false))
    }

    @Test
    fun parsesAllNepaliCurrencyPrefixes() {
        assertEquals(125_000_00L, CurrencyFormatter.parseRupeesStringToPaisa("Rs. 1,25,000.00"))
        assertEquals(45_050L, CurrencyFormatter.parseRupeesStringToPaisa("NRs. 450.50"))
        assertEquals(1_200_00L, CurrencyFormatter.parseRupeesStringToPaisa("NPR 1,200"))
        assertEquals(75_00L, CurrencyFormatter.parseRupeesStringToPaisa("रू 75"))
    }

    @Test
    fun compactFormatterUsesLakhAndCrore() {
        assertEquals("Rs. 1.5 L", CurrencyFormatter.formatCompactPaisa(15_000_000L))
        assertEquals("Rs. 2.5 Cr", CurrencyFormatter.formatCompactPaisa(250_000_000_0L))
    }
}
