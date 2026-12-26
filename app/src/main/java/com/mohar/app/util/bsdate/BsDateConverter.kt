package com.mohar.app.util.bsdate

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class CalendarMode {
    BS,
    AD
}

enum class SmsImportScope {
    START_OF_MONTH,
    START_OF_YEAR
}

data class BsDate(
    val year: Int,
    val month: Int, // 1..12 (1 = Baisakh, 12 = Chaitra)
    val day: Int    // 1..32
) : Comparable<BsDate> {

    val monthNameEn: String
        get() = BsDateConverter.BS_MONTHS_EN[month - 1]

    val monthNameNp: String
        get() = BsDateConverter.BS_MONTHS_NP[month - 1]

    val monthShortEn: String
        get() = BsDateConverter.BS_MONTHS_SHORT_EN[month - 1]

    fun toIsoString(): String =
        "%04d-%02d-%02d".format(Locale.US, year, month, day)

    fun toDisplayString(): String = "$monthNameEn $day, $year"

    fun toShortDisplayString(): String = "$monthShortEn $day, $year"

    fun toMonthYearString(): String = "$monthNameEn $year"

    fun toNepaliMonthYearString(): String =
        "$monthNameNp ${BsDateConverter.toDevanagariDigits(year.toString())}"

    fun toNepaliDisplayString(): String =
        "$monthNameNp ${BsDateConverter.toDevanagariDigits(day.toString())}, ${BsDateConverter.toDevanagariDigits(year.toString())}"

    override fun compareTo(other: BsDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }
}

data class ActiveMonthPeriod(
    val calendarMode: CalendarMode,
    val year: Int,
    val month: Int // 1..12
) {
    val budgetPeriodKey: String
        get() = "%s-%04d-%02d".format(Locale.US, calendarMode.name, year, month)

    fun label(): String = when (calendarMode) {
        CalendarMode.BS -> "${BsDateConverter.BS_MONTHS_EN[(month - 1).coerceIn(0, 11)]} $year"
        CalendarMode.AD -> {
            val ym = YearMonth.of(year, month)
            ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
        }
    }

    fun nepaliLabel(): String? = when (calendarMode) {
        CalendarMode.BS -> "${BsDateConverter.BS_MONTHS_NP[(month - 1).coerceIn(0, 11)]} ${BsDateConverter.toDevanagariDigits(year.toString())}"
        CalendarMode.AD -> null
    }

    fun shortLabel(): String = when (calendarMode) {
        CalendarMode.BS -> "${BsDateConverter.BS_MONTHS_SHORT_EN[(month - 1).coerceIn(0, 11)]} $year"
        CalendarMode.AD -> {
            val ym = YearMonth.of(year, month)
            ym.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH))
        }
    }

    fun previous(): ActiveMonthPeriod {
        return if (month == 1) {
            val prevYear = if (calendarMode == CalendarMode.BS) {
                (year - 1).coerceAtLeast(BsDateConverter.MIN_BS_YEAR)
            } else {
                year - 1
            }
            copy(year = prevYear, month = 12)
        } else {
            copy(month = month - 1)
        }
    }

    fun next(): ActiveMonthPeriod {
        return if (month == 12) {
            val nextYear = if (calendarMode == CalendarMode.BS) {
                (year + 1).coerceAtMost(BsDateConverter.MAX_BS_YEAR)
            } else {
                year + 1
            }
            copy(year = nextYear, month = 1)
        } else {
            copy(month = month + 1)
        }
    }

    fun toEpochRange(): Pair<Long, Long> = when (calendarMode) {
        CalendarMode.BS -> BsDateConverter.getBsMonthEpochRange(year, month)
        CalendarMode.AD -> BsDateConverter.getAdMonthEpochRange(year, month)
    }

    fun switchMode(newMode: CalendarMode): ActiveMonthPeriod {
        if (newMode == calendarMode) return this
        return when (newMode) {
            CalendarMode.BS -> {
                val midAd = LocalDate.of(year, month, 15)
                val bs = BsDateConverter.adToBs(midAd)
                ActiveMonthPeriod(CalendarMode.BS, bs.year, bs.month)
            }
            CalendarMode.AD -> {
                val clampedBsYear = year.coerceIn(BsDateConverter.MIN_BS_YEAR, BsDateConverter.MAX_BS_YEAR)
                val midAd = BsDateConverter.bsToAd(BsDate(clampedBsYear, month, 15))
                ActiveMonthPeriod(CalendarMode.AD, midAd.year, midAd.monthValue)
            }
        }
    }
}

/**
 * 100% offline Bikram Sambat (BS) <-> Gregorian (AD) converter covering BS 2070–2095
 * (AD 2013-04-14 through AD 2039-04-13), anchored in Nepal Standard Time (Asia/Kathmandu, UTC+05:45).
 */
object BsDateConverter {

    val NEPAL_ZONE: ZoneId = ZoneId.of("Asia/Kathmandu")

    const val MIN_BS_YEAR = 2070
    const val MAX_BS_YEAR = 2095

    // Verified anchor: BS 2070 Baisakh 1 = AD 2013-04-14
    private val ANCHOR_AD_DATE: LocalDate = LocalDate.of(2013, 4, 14)

    val BS_MONTHS_EN = listOf(
        "Baisakh", "Jestha", "Ashadh", "Shrawan",
        "Bhadra", "Ashwin", "Kartik", "Mangsir",
        "Poush", "Magh", "Falgun", "Chaitra"
    )

    val BS_MONTHS_SHORT_EN = listOf(
        "Bai", "Jes", "Ash", "Shr",
        "Bha", "Asw", "Kar", "Man",
        "Pou", "Mag", "Fal", "Cha"
    )

    val BS_MONTHS_NP = listOf(
        "बैशाख", "जेठ", "असार", "श्रावण",
        "भदौ", "आश्विन", "कार्तिक", "मंसिर",
        "पुस", "माघ", "फागुन", "चैत्र"
    )

    // Days in each BS month [Baisakh..Chaitra] for BS 2070..2095
    private val BS_MONTH_DAYS: Map<Int, IntArray> = mapOf(
        2070 to intArrayOf(31, 31, 31, 32, 31, 31, 29, 30, 30, 29, 30, 30),
        2071 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2072 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 29, 30, 29, 30, 30),
        2073 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 31),
        2074 to intArrayOf(31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30),
        2075 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2076 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
        2077 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31),
        2078 to intArrayOf(31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30),
        2079 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2080 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
        2081 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 30, 30),
        2082 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2083 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2084 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 31),
        2085 to intArrayOf(31, 31, 31, 32, 31, 31, 29, 30, 30, 29, 30, 30),
        2086 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2087 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 29, 30, 29, 30, 30),
        2088 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 31),
        2089 to intArrayOf(31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30),
        2090 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2091 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30),
        2092 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31),
        2093 to intArrayOf(31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30),
        2094 to intArrayOf(31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30),
        2095 to intArrayOf(31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30)
    )

    // Precomputed O(1) prefix tables for BS 2070..2095 (zero loops/allocations per conversion)
    private val YEAR_COUNT = MAX_BS_YEAR - MIN_BS_YEAR + 1
    private val ANCHOR_EPOCH_DAY: Long = ANCHOR_AD_DATE.toEpochDay()
    private val YEAR_START_OFFSET: IntArray = IntArray(YEAR_COUNT + 1).also { arr ->
        var acc = 0
        for (i in 0 until YEAR_COUNT) {
            arr[i] = acc
            acc += BS_MONTH_DAYS.getValue(MIN_BS_YEAR + i).sum()
        }
        arr[YEAR_COUNT] = acc
    }
    private val MONTH_START_OFFSETS: Array<IntArray> = Array(YEAR_COUNT) { idx ->
        val lengths = BS_MONTH_DAYS.getValue(MIN_BS_YEAR + idx)
        IntArray(12).also { prefix ->
            var acc = 0
            for (m in 0 until 12) {
                prefix[m] = acc
                acc += lengths[m]
            }
        }
    }
    private val TOTAL_SUPPORTED_DAYS: Long = YEAR_START_OFFSET[YEAR_COUNT].toLong()

    private val BS_DATE_PARSE_REGEX = Regex("""(20[7-9]\d)[/\-.](\d{1,2})[/\-.](\d{1,2})""")

    private val AD_DISPLAY_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
    private val AD_ISO_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val TIME_12H_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun daysInBsMonth(year: Int, month: Int): Int {
        require(year in MIN_BS_YEAR..MAX_BS_YEAR) { "BS year $year out of supported range ($MIN_BS_YEAR..$MAX_BS_YEAR)" }
        require(month in 1..12) { "BS month $month must be in 1..12" }
        return BS_MONTH_DAYS.getValue(year)[month - 1]
    }

    fun isSupportedAdDate(adDate: LocalDate): Boolean {
        val diff = adDate.toEpochDay() - ANCHOR_EPOCH_DAY
        return diff in 0 until TOTAL_SUPPORTED_DAYS
    }

    fun adToBs(adDate: LocalDate): BsDate {
        val totalDiff = adDate.toEpochDay() - ANCHOR_EPOCH_DAY
        require(totalDiff in 0 until TOTAL_SUPPORTED_DAYS) {
            "AD date $adDate is outside supported BS range ($MIN_BS_YEAR..$MAX_BS_YEAR)"
        }
        val dayOffset = totalDiff.toInt()
        // Binary search on YEAR_START_OFFSET (26 entries -> <= 5 comparisons, zero allocations)
        var lo = 0
        var hi = YEAR_COUNT - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (YEAR_START_OFFSET[mid] <= dayOffset) lo = mid + 1 else hi = mid - 1
        }
        val yIdx = hi
        val dayInYear = dayOffset - YEAR_START_OFFSET[yIdx]
        val monthOffsets = MONTH_START_OFFSETS[yIdx]
        var mIdx = 0
        while (mIdx < 11 && monthOffsets[mIdx + 1] <= dayInYear) {
            mIdx++
        }
        return BsDate(
            year = MIN_BS_YEAR + yIdx,
            month = mIdx + 1,
            day = (dayInYear - monthOffsets[mIdx]) + 1
        )
    }

    fun bsToAd(bsDate: BsDate): LocalDate {
        require(bsDate.year in MIN_BS_YEAR..MAX_BS_YEAR) {
            "BS year ${bsDate.year} out of supported range ($MIN_BS_YEAR..$MAX_BS_YEAR)"
        }
        require(bsDate.month in 1..12) {
            "BS month ${bsDate.month} must be in 1..12"
        }
        val maxDay = daysInBsMonth(bsDate.year, bsDate.month)
        require(bsDate.day in 1..maxDay) {
            "BS day ${bsDate.day} invalid for ${bsDate.year}-${bsDate.month} (max $maxDay)"
        }
        val yIdx = bsDate.year - MIN_BS_YEAR
        val offsetDays = YEAR_START_OFFSET[yIdx] + MONTH_START_OFFSETS[yIdx][bsDate.month - 1] + (bsDate.day - 1)
        return LocalDate.ofEpochDay(ANCHOR_EPOCH_DAY + offsetDays)
    }

    fun epochMillisToAdDate(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(NEPAL_ZONE).toLocalDate()

    fun epochMillisToBsDate(epochMillis: Long): BsDate {
        val adDate = epochMillisToAdDate(epochMillis)
        return if (isSupportedAdDate(adDate)) {
            adToBs(adDate)
        } else {
            adToBs(LocalDate.now(NEPAL_ZONE))
        }
    }

    fun adDateToEpochMillis(adDate: LocalDate, time: LocalTime = LocalTime.NOON): Long =
        ZonedDateTime.of(adDate, time, NEPAL_ZONE).toInstant().toEpochMilli()

    fun bsDateToEpochMillis(bsDate: BsDate, time: LocalTime = LocalTime.NOON): Long =
        adDateToEpochMillis(bsToAd(bsDate), time)

    fun currentPeriod(mode: CalendarMode): ActiveMonthPeriod {
        val today = LocalDate.now(NEPAL_ZONE)
        return when (mode) {
            CalendarMode.BS -> {
                val bs = adToBs(today)
                ActiveMonthPeriod(CalendarMode.BS, bs.year, bs.month)
            }
            CalendarMode.AD -> ActiveMonthPeriod(CalendarMode.AD, today.year, today.monthValue)
        }
    }

    fun getBsMonthEpochRange(year: Int, month: Int): Pair<Long, Long> {
        val startAd = bsToAd(BsDate(year, month, 1))
        val lastDay = daysInBsMonth(year, month)
        val endAdExclusive = bsToAd(BsDate(year, month, lastDay)).plusDays(1)
        val startMillis = startAd.atStartOfDay(NEPAL_ZONE).toInstant().toEpochMilli()
        val endMillis = endAdExclusive.atStartOfDay(NEPAL_ZONE).toInstant().toEpochMilli() - 1L
        return startMillis to endMillis
    }

    fun getAdMonthEpochRange(year: Int, month: Int): Pair<Long, Long> {
        val ym = YearMonth.of(year, month)
        val startMillis = ym.atDay(1).atStartOfDay(NEPAL_ZONE).toInstant().toEpochMilli()
        val endMillis = ym.plusMonths(1).atDay(1).atStartOfDay(NEPAL_ZONE).toInstant().toEpochMilli() - 1L
        return startMillis to endMillis
    }

    fun getImportStartEpochMillis(
        mode: CalendarMode,
        scope: SmsImportScope,
        todayAd: LocalDate = LocalDate.now(NEPAL_ZONE)
    ): Long {
        val startAd: LocalDate = when (mode) {
            CalendarMode.BS -> {
                val bs = adToBs(todayAd)
                when (scope) {
                    SmsImportScope.START_OF_MONTH -> bsToAd(BsDate(bs.year, bs.month, 1))
                    SmsImportScope.START_OF_YEAR -> bsToAd(BsDate(bs.year, 1, 1))
                }
            }
            CalendarMode.AD -> when (scope) {
                SmsImportScope.START_OF_MONTH -> todayAd.withDayOfMonth(1)
                SmsImportScope.START_OF_YEAR -> LocalDate.of(todayAd.year, 1, 1)
            }
        }
        return startAd.atStartOfDay(NEPAL_ZONE).toInstant().toEpochMilli()
    }

    fun describeImportStart(
        mode: CalendarMode,
        scope: SmsImportScope,
        todayAd: LocalDate = LocalDate.now(NEPAL_ZONE)
    ): String {
        val startMillis = getImportStartEpochMillis(mode, scope, todayAd)
        val adStr = formatDate(startMillis, CalendarMode.AD)
        return when (mode) {
            CalendarMode.BS -> "${formatDate(startMillis, CalendarMode.BS)} ($adStr)"
            CalendarMode.AD -> adStr
        }
    }

    fun toDevanagariDigits(input: String): String {
        val map = charArrayOf('०', '१', '२', '३', '४', '५', '६', '७', '८', '९')
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') sb.append(map[ch - '0']) else sb.append(ch)
        }
        return sb.toString()
    }

    fun formatDate(epochMillis: Long, mode: CalendarMode): String {
        val ad = epochMillisToAdDate(epochMillis)
        return when (mode) {
            CalendarMode.BS -> if (isSupportedAdDate(ad)) adToBs(ad).toDisplayString() else ad.format(AD_DISPLAY_FORMATTER)
            CalendarMode.AD -> ad.format(AD_DISPLAY_FORMATTER)
        }
    }

    fun formatDayHeader(epochMillis: Long, mode: CalendarMode): String {
        val ad = epochMillisToAdDate(epochMillis)
        val today = LocalDate.now(NEPAL_ZONE)
        val base = formatDate(epochMillis, mode)
        return when (ad) {
            today -> "Today · $base"
            today.minusDays(1) -> "Yesterday · $base"
            else -> base
        }
    }

    fun formatAdIso(epochMillis: Long): String =
        epochMillisToAdDate(epochMillis).format(AD_ISO_FORMATTER)

    fun formatBsIso(epochMillis: Long): String {
        val ad = epochMillisToAdDate(epochMillis)
        return if (isSupportedAdDate(ad)) adToBs(ad).toIsoString() else ""
    }

    fun formatTime24(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(NEPAL_ZONE).toLocalTime().format(TIME_FORMATTER)

    fun formatTime12(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(NEPAL_ZONE).toLocalTime().format(TIME_12H_FORMATTER)

    fun parseBsDate(raw: String): BsDate? {
        val match = BS_DATE_PARSE_REGEX.find(raw.trim()) ?: return null
        val y = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        val d = match.groupValues[3].toIntOrNull() ?: return null
        if (y !in MIN_BS_YEAR..MAX_BS_YEAR || m !in 1..12) return null
        val maxD = daysInBsMonth(y, m)
        if (d !in 1..maxD) return null
        return BsDate(y, m, d)
    }

    fun parseMonthNameToNumber(name: String): Int? {
        val lower = name.trim().lowercase(Locale.ENGLISH)
        return when {
            lower.startsWith("bai") || lower.startsWith("vai") -> 1
            lower.startsWith("jes") || lower.startsWith("jet") -> 2
            lower.startsWith("asha") || lower.startsWith("asa") -> 3
            lower.startsWith("shr") || lower.startsWith("saw") -> 4
            lower.startsWith("bha") -> 5
            lower.startsWith("ashw") || lower.startsWith("asw") || lower.startsWith("aso") -> 6
            lower.startsWith("kar") -> 7
            lower.startsWith("man") -> 8
            lower.startsWith("pou") || lower.startsWith("pus") -> 9
            lower.startsWith("mag") -> 10
            lower.startsWith("fal") || lower.startsWith("pha") -> 11
            lower.startsWith("cha") -> 12
            else -> null
        }
    }
}
