package com.salati.app.domain

import com.salati.app.domain.calc.PrayerTimeCalculator
import com.salati.app.domain.model.Coordinates
import com.salati.app.domain.model.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Expected values come from the reference "adhan" library (UMM_AL_QURA method).
 * We allow 2 minutes of tolerance; Saudi cities typically match to the minute.
 */
class PrayerTimeCalculatorTest {

    private val calc = PrayerTimeCalculator()

    private data class Case(
        val name: String, val lat: Double, val lng: Double, val zone: String, val date: LocalDate,
        val expected: List<String>, // fajr, sunrise, dhuhr, asr, maghrib, isha
    )

    private val cases = listOf(
        Case("Makkah", 21.4225, 39.8262, "Asia/Riyadh", LocalDate.of(2026, 12, 12),
            listOf("05:27", "06:49", "12:14", "15:19", "17:40", "19:10")),
        Case("Riyadh", 24.7136, 46.6753, "Asia/Riyadh", LocalDate.of(2026, 6, 21),
            listOf("03:33", "05:05", "11:55", "15:16", "18:45", "20:15")),
        Case("London", 51.5074, -0.1278, "Europe/London", LocalDate.of(2026, 3, 15),
            listOf("04:19", "06:15", "12:09", "15:21", "18:05", "19:35")),
        Case("New York (DST)", 40.7128, -74.0060, "America/New_York", LocalDate.of(2026, 7, 4),
            listOf("03:21", "05:30", "13:01", "17:00", "20:31", "22:01")),
        Case("Sydney (southern hemisphere)", -33.8688, 151.2093, "Australia/Sydney", LocalDate.of(2026, 1, 10),
            listOf("04:10", "05:55", "13:03", "16:47", "20:10", "21:40")),
    )

    @Test
    fun matchesReferenceTimetables() {
        for (c in cases) {
            val zone = ZoneId.of(c.zone)
            val times = calc.calculate(c.date, Coordinates(c.lat, c.lng), zone)
            Prayer.entries.forEachIndexed { i, prayer ->
                val actual = times[prayer].atZone(zone)
                val expected = c.date.atTime(LocalTime.parse(c.expected[i])).atZone(zone)
                val diff = abs(Duration.between(expected, actual).toMinutes())
                assertTrue("${c.name} $prayer expected ${c.expected[i]} got ${actual.toLocalTime()}", diff <= 2)
            }
        }
    }

    @Test
    fun ishaIsNinetyMinutesAfterMaghribAndHundredTwentyInRamadan() {
        val zone = ZoneId.of("Asia/Riyadh")
        val c = Coordinates(24.7136, 46.6753)
        val normal = calc.calculate(LocalDate.of(2026, 5, 1), c, zone)
        assertEquals(90, Duration.between(normal[Prayer.MAGHRIB], normal[Prayer.ISHA]).toMinutes())
        val ramadan = calc.calculate(LocalDate.of(2026, 2, 20), c, zone, isRamadan = true)
        assertEquals(120, Duration.between(ramadan[Prayer.MAGHRIB], ramadan[Prayer.ISHA]).toMinutes())
    }

    @Test
    fun timesAreChronologicalAndOnRequestedDate() {
        val zone = ZoneId.of("Pacific/Kiritimati") // UTC+14, far from its meridian
        val date = LocalDate.of(2026, 9, 1)
        val times = calc.calculate(date, Coordinates(1.87, -157.4), zone)
        assertEquals(date, times[Prayer.DHUHR].atZone(zone).toLocalDate())
        val ordered = Prayer.entries.map { times[it] }
        assertEquals(ordered.sorted(), ordered)
    }

    @Test
    fun highLatitudeSummerStillProducesFajr() {
        // In Oslo in June the sun never reaches 18.5° below the horizon.
        val zone = ZoneId.of("Europe/Oslo")
        val times = calc.calculate(LocalDate.of(2026, 6, 21), Coordinates(59.91, 10.75), zone)
        assertTrue(times[Prayer.FAJR].isBefore(times[Prayer.SUNRISE]))
    }

    @Test
    fun roundsToNearestMinute() {
        assertEquals(Instant.parse("2026-01-01T10:01:00Z"),
            PrayerTimeCalculator.roundToMinute(Instant.parse("2026-01-01T10:00:30Z")))
        assertEquals(Instant.parse("2026-01-01T10:00:00Z"),
            PrayerTimeCalculator.roundToMinute(Instant.parse("2026-01-01T10:00:29.999Z")))
    }
}
