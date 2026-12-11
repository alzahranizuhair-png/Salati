package com.salati.app.domain.calc

import com.salati.app.domain.model.Coordinates
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/**
 * Umm Al-Qura prayer times (Umm Al-Qura University, Makkah):
 *  - Fajr: sun 18.5° below the horizon
 *  - Sunrise / Maghrib: upper limb on the horizon with refraction (0.833°)
 *  - Dhuhr: solar transit
 *  - Asr: shadow length = object length + noon shadow (Shafi'i/standard, factor 1)
 *  - Isha: 90 minutes after Maghrib (120 minutes during Ramadan when enabled)
 *
 * Solar position uses the low-precision algorithm from the U.S. Naval Observatory
 * (accurate to well under a minute for prayer purposes). Each event is refined
 * iteratively by recomputing the sun's position at the estimated event time.
 *
 * Results were verified against the reference "adhan" library across 10 cities
 * and a full year (max deviation 2 minutes, typically 0–1).
 *
 * Pure Kotlin with no Android dependencies, so it is fully unit-testable.
 */
class PrayerTimeCalculator(
    private val fajrAngle: Double = FAJR_ANGLE,
    private val ishaIntervalMinutes: Int = ISHA_INTERVAL,
    private val ramadanIshaIntervalMinutes: Int = RAMADAN_ISHA_INTERVAL,
    private val asrShadowFactor: Double = 1.0,
) {

    fun calculate(
        date: LocalDate,
        coordinates: Coordinates,
        zoneId: ZoneId,
        isRamadan: Boolean = false,
    ): PrayerTimes {
        // The solar day is computed on a UTC base day. For zones far from their
        // meridian the local date of Dhuhr can differ, so shift the base day.
        for (shift in longArrayOf(0, -1, 1)) {
            val base = date.plusDays(shift)
            val raw = computeUtc(base, coordinates, isRamadan)
            val dhuhrLocalDate = raw.getValue(Prayer.DHUHR).atZone(zoneId).toLocalDate()
            if (dhuhrLocalDate == date) return PrayerTimes(date, zoneId, raw)
        }
        // Not reachable for valid zones, but never crash the scheduler.
        return PrayerTimes(date, zoneId, computeUtc(date, coordinates, isRamadan))
    }

    private fun computeUtc(base: LocalDate, c: Coordinates, isRamadan: Boolean): Map<Prayer, Instant> {
        val lat = c.latitude
        val lng = c.longitude
        val jd0 = julianDay(base.year, base.monthValue, base.dayOfMonth) - lng / (15.0 * 24.0)
        val solar = SolarDay(lat, jd0)

        val dhuhr: Double = refine(12.0) { solar.noon(it) } ?: 12.0
        val sunrise = refine(6.0) { solar.angleTime(SUN_ALTITUDE_HORIZON, it, beforeNoon = true) }
        val sunset = refine(18.0) { solar.angleTime(SUN_ALTITUDE_HORIZON, it, beforeNoon = false) }
        var fajr = refine(5.0) { solar.angleTime(fajrAngle, it, beforeNoon = true) }
        val asr = refine(13.0) { solar.asr(asrShadowFactor, it) }

        // High latitudes: the sun may never reach 18.5°. Fall back to middle of the night.
        if (fajr == null && sunrise != null && sunset != null) {
            val night = 24.0 - (sunset - sunrise)
            fajr = sunrise - night / 2.0
        }

        val maghrib = sunset ?: dhuhr + 6.0
        val ishaMinutes = if (isRamadan) ramadanIshaIntervalMinutes else ishaIntervalMinutes
        val isha = maghrib + ishaMinutes / 60.0

        val midnightUtc = base.atStartOfDay(ZoneOffset.UTC).toInstant()
        fun toInstant(localMeanHours: Double): Instant {
            val utcHours = localMeanHours - lng / 15.0
            return roundToMinute(midnightUtc.plusMillis((utcHours * 3_600_000.0).roundToLong()))
        }

        return linkedMapOf(
            Prayer.FAJR to toInstant(fajr ?: (dhuhr - 6.0)),
            Prayer.SUNRISE to toInstant(sunrise ?: (dhuhr - 5.0)),
            Prayer.DHUHR to toInstant(dhuhr),
            Prayer.ASR to toInstant(asr ?: (dhuhr + 3.0)),
            Prayer.MAGHRIB to toInstant(maghrib),
            Prayer.ISHA to toInstant(isha),
        )
    }

    private inline fun refine(initial: Double, step: (Double) -> Double?): Double? {
        var t = initial
        repeat(ITERATIONS) { t = step(t) ?: return null }
        return t
    }

    /** Sun geometry for one day; times are hours in local mean time at the given longitude. */
    private class SolarDay(private val lat: Double, private val jd0: Double) {

        fun noon(t: Double): Double = fixHour(12.0 - sunPosition(jd0 + t / 24.0).equationOfTime)

        /** Time when the sun is [angle] degrees below the horizon; null if it never gets there. */
        fun angleTime(angle: Double, t: Double, beforeNoon: Boolean): Double? {
            val decl = sunPosition(jd0 + t / 24.0).declination
            val noon = noon(t)
            val cosH = (-dSin(angle) - dSin(decl) * dSin(lat)) / (dCos(decl) * dCos(lat))
            if (cosH < -1.0 || cosH > 1.0 || cosH.isNaN()) return null
            val h = dAcos(cosH) / 15.0
            return if (beforeNoon) noon - h else noon + h
        }

        fun asr(factor: Double, t: Double): Double? {
            val decl = sunPosition(jd0 + t / 24.0).declination
            val angle = -dAcot(factor + dTan(abs(lat - decl)))
            return angleTime(angle, t, beforeNoon = false)
        }
    }

    companion object {
        private data class SunPosition(val declination: Double, val equationOfTime: Double)

        const val FAJR_ANGLE = 18.5
        const val ISHA_INTERVAL = 90
        const val RAMADAN_ISHA_INTERVAL = 120
        private const val SUN_ALTITUDE_HORIZON = 0.833
        private const val ITERATIONS = 3

        internal fun julianDay(year: Int, month: Int, day: Int): Double {
            var y = year
            var m = month
            if (m <= 2) { y -= 1; m += 12 }
            val a = floor(y / 100.0)
            val b = 2 - a + floor(a / 4.0)
            return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
        }

        private fun sunPosition(jd: Double): SunPosition {
            val d = jd - 2451545.0
            val g = fixAngle(357.529 + 0.98560028 * d)
            val q = fixAngle(280.459 + 0.98564736 * d)
            val l = fixAngle(q + 1.915 * dSin(g) + 0.020 * dSin(2 * g))
            val e = 23.439 - 0.00000036 * d
            val ra = dAtan2(dCos(e) * dSin(l), dCos(l)) / 15.0
            var eqt = q / 15.0 - fixHour(ra)
            if (eqt > 12) eqt -= 24
            if (eqt < -12) eqt += 24
            val decl = dAsin(dSin(e) * dSin(l))
            return SunPosition(decl, eqt)
        }

        /** Rounds to the nearest minute (30 s rounds up), matching published timetables. */
        internal fun roundToMinute(instant: Instant): Instant {
            val seconds = instant.epochSecond
            val nano = instant.nano
            val secOfMinute = Math.floorMod(seconds, 60L)
            val floor = seconds - secOfMinute
            val totalSec = secOfMinute + nano / 1e9
            return Instant.ofEpochSecond(if (totalSec >= 30.0) floor + 60 else floor)
        }

        private fun rad(d: Double) = Math.toRadians(d)
        private fun deg(r: Double) = Math.toDegrees(r)
        private fun dSin(d: Double) = sin(rad(d))
        private fun dCos(d: Double) = cos(rad(d))
        private fun dTan(d: Double) = tan(rad(d))
        private fun dAsin(x: Double) = deg(asin(x))
        private fun dAcos(x: Double) = deg(acos(x))
        private fun dAtan2(y: Double, x: Double) = deg(atan2(y, x))
        private fun dAcot(x: Double) = deg(atan2(1.0, x))
        private fun fixAngle(a: Double) = a - 360.0 * floor(a / 360.0)
        private fun fixHour(a: Double) = a - 24.0 * floor(a / 24.0)
    }
}
