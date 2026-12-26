package com.mohar.app.util.bsdate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BsDateConverterTest {

    @Test
    fun anchorDatesMatchExpectedAdToBsAndBsToAd() {
        val anchors = listOf(
            LocalDate.of(2013, 4, 14) to BsDate(2070, 1, 1),
            LocalDate.of(2020, 4, 13) to BsDate(2077, 1, 1),
            LocalDate.of(2023, 4, 14) to BsDate(2080, 1, 1),
            LocalDate.of(2024, 4, 13) to BsDate(2081, 1, 1),
            LocalDate.of(2025, 4, 14) to BsDate(2082, 1, 1),
            LocalDate.of(2026, 4, 14) to BsDate(2083, 1, 1),
            LocalDate.of(2026, 12, 26) to BsDate(2083, 9, 11) // Poush 11, 2083
        )

        for ((ad, bs) in anchors) {
            assertEquals("AD->BS failed for $ad", bs, BsDateConverter.adToBs(ad))
            assertEquals("BS->AD failed for $bs", ad, BsDateConverter.bsToAd(bs))
        }
    }

    @Test
    fun roundTripAcrossFull2070To2095Range() {
        // Verify start, middle, and end of every BS year from 2070 to 2095
        for (year in BsDateConverter.MIN_BS_YEAR..BsDateConverter.MAX_BS_YEAR) {
            for (month in listOf(1, 4, 9, 12)) {
                val maxDay = BsDateConverter.daysInBsMonth(year, month)
                for (day in listOf(1, maxDay)) {
                    val bs = BsDate(year, month, day)
                    val ad = BsDateConverter.bsToAd(bs)
                    val back = BsDateConverter.adToBs(ad)
                    assertEquals("Round-trip mismatch for $bs via $ad", bs, back)
                }
            }
        }
    }

    @Test
    fun bsMonthEpochRangeCoversEntirePoush2083() {
        val (startMillis, endMillis) = BsDateConverter.getBsMonthEpochRange(2083, 9)
        assertTrue(endMillis > startMillis)
        assertEquals(BsDate(2083, 9, 1), BsDateConverter.epochMillisToBsDate(startMillis))
        val lastDay = BsDateConverter.daysInBsMonth(2083, 9)
        assertEquals(BsDate(2083, 9, lastDay), BsDateConverter.epochMillisToBsDate(endMillis))
    }

    @Test
    fun parseBsDateStringHandlesSlashAndDash() {
        val parsedSlash = BsDateConverter.parseBsDate("2083/09/11")
        val parsedDash = BsDateConverter.parseBsDate("2083-09-11")
        assertNotNull(parsedSlash)
        assertEquals(BsDate(2083, 9, 11), parsedSlash)
        assertEquals(parsedSlash, parsedDash)
        assertEquals("Poush 11, 2083", parsedSlash!!.toDisplayString())
    }

    @Test
    fun importStartDateComputesBsAndAdMonthAndYearStartsAccurately() {
        val sampleToday = LocalDate.of(2026, 12, 26) // BS 2083-09-11 (Poush 11, 2083)

        val bsMonthStart = BsDateConverter.getImportStartEpochMillis(CalendarMode.BS, SmsImportScope.START_OF_MONTH, sampleToday)
        assertEquals(BsDate(2083, 9, 1), BsDateConverter.epochMillisToBsDate(bsMonthStart))

        val bsYearStart = BsDateConverter.getImportStartEpochMillis(CalendarMode.BS, SmsImportScope.START_OF_YEAR, sampleToday)
        assertEquals(BsDate(2083, 1, 1), BsDateConverter.epochMillisToBsDate(bsYearStart))
        assertEquals(LocalDate.of(2026, 4, 14), BsDateConverter.epochMillisToAdDate(bsYearStart))

        val adMonthStart = BsDateConverter.getImportStartEpochMillis(CalendarMode.AD, SmsImportScope.START_OF_MONTH, sampleToday)
        assertEquals(LocalDate.of(2026, 12, 1), BsDateConverter.epochMillisToAdDate(adMonthStart))

        val adYearStart = BsDateConverter.getImportStartEpochMillis(CalendarMode.AD, SmsImportScope.START_OF_YEAR, sampleToday)
        assertEquals(LocalDate.of(2026, 1, 1), BsDateConverter.epochMillisToAdDate(adYearStart))
    }
}
