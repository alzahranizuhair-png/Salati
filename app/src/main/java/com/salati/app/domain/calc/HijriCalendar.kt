package com.salati.app.domain.calc

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

data class HijriDate(val year: Int, val month: Int, val day: Int) {
    val isRamadan: Boolean get() = month == 9
}

/**
 * Hijri dates from java.time's HijrahChronology, which on Android and the JDK is the
 * Umm Al-Qura calendar ("Hijrah-umalqura"). [offsetDays] lets users align with local
 * moon sighting announcements.
 */
object HijriCalendar {

    private val monthsAr = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )
    private val monthsEn = listOf(
        "Muharram", "Safar", "Rabi' al-Awwal", "Rabi' al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
        "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah",
    )

    fun fromGregorian(date: LocalDate, offsetDays: Int = 0): HijriDate {
        val shifted = date.plusDays(offsetDays.toLong())
        return runCatching {
            val h = HijrahDate.from(shifted)
            HijriDate(
                year = h.get(ChronoField.YEAR_OF_ERA),
                month = h.get(ChronoField.MONTH_OF_YEAR),
                day = h.get(ChronoField.DAY_OF_MONTH),
            )
        }.getOrElse { tabularFallback(shifted) }
    }

    fun monthName(month: Int, arabic: Boolean): String =
        (if (arabic) monthsAr else monthsEn)[(month - 1).coerceIn(0, 11)]

    fun format(date: HijriDate, arabic: Boolean): String {
        return if (arabic) {
            "${toArabicDigits(date.day)} ${monthName(date.month, true)} ${toArabicDigits(date.year)} هـ"
        } else {
            "${date.day} ${monthName(date.month, false)} ${date.year} AH"
        }
    }

    fun toArabicDigits(n: Int): String =
        n.toString().map { c -> if (c in '0'..'9') '٠' + (c - '0') else c }.joinToString("")

    /**
     * Arithmetic (tabular) Islamic calendar, only used outside the Umm Al-Qura table range
     * (1300–1600 AH). Accurate to ±1 day.
     */
    internal fun tabularFallback(date: LocalDate): HijriDate {
        val jd = PrayerTimeCalculator.julianDay(date.year, date.monthValue, date.dayOfMonth) + 0.5
        val l0 = Math.floor(jd).toLong() - 1948440 + 10632
        val n = (l0 - 1) / 10631
        val l1 = l0 - 10631 * n + 354
        val j = ((10985 - l1) / 5316) * ((50 * l1) / 17719) + (l1 / 5670) * ((43 * l1) / 15238)
        val l2 = l1 - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val month = (24 * l2) / 709
        val day = l2 - (709 * month) / 24
        val year = 30 * n + j - 30
        return HijriDate(year.toInt(), month.toInt(), day.toInt())
    }
}
