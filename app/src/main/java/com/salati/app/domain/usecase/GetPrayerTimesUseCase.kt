package com.salati.app.domain.usecase

import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.domain.calc.PrayerTimeCalculator
import com.salati.app.domain.model.AppSettings
import com.salati.app.domain.model.PrayerTimes
import java.time.LocalDate

/** Applies user settings (location, Hijri offset, Ramadan Isha rule) to the calculator. */
class GetPrayerTimesUseCase(
    private val calculator: PrayerTimeCalculator = PrayerTimeCalculator(),
) {
    operator fun invoke(settings: AppSettings, date: LocalDate): PrayerTimes? {
        val location = settings.location ?: return null
        val isRamadan = settings.ramadanIshaExtension &&
            HijriCalendar.fromGregorian(date, settings.hijriOffsetDays).isRamadan
        return calculator.calculate(date, location.coordinates, location.zone, isRamadan)
    }

    /** Today and tomorrow in the location's time zone. */
    fun todayAndTomorrow(settings: AppSettings, today: LocalDate): List<PrayerTimes> =
        listOfNotNull(invoke(settings, today), invoke(settings, today.plusDays(1)))
}
