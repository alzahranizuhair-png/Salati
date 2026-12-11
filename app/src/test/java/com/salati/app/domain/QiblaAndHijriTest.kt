package com.salati.app.domain

import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.domain.calc.HijriDate
import com.salati.app.domain.calc.QiblaCalculator
import com.salati.app.domain.model.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

class QiblaAndHijriTest {

    @Test
    fun qiblaBearings() {
        assertEquals(243.8, QiblaCalculator.bearing(Coordinates(24.7136, 46.6753)), 0.1)   // Riyadh
        assertEquals(118.99, QiblaCalculator.bearing(Coordinates(51.5074, -0.1278)), 0.1) // London
        assertEquals(58.48, QiblaCalculator.bearing(Coordinates(40.7128, -74.0060)), 0.1) // New York
        assertEquals(295.15, QiblaCalculator.bearing(Coordinates(-6.2088, 106.8456)), 0.1) // Jakarta
    }

    @Test
    fun distanceRiyadhToMakkahIsAbout870Km() {
        val d = QiblaCalculator.distanceKm(Coordinates(24.7136, 46.6753))
        assertTrue("was $d", abs(d - 870) < 15)
    }

    @Test
    fun angleDeltaWrapsAround() {
        assertEquals(20.0, QiblaCalculator.angleDelta(350.0, 10.0), 1e-9)
        assertEquals(-20.0, QiblaCalculator.angleDelta(10.0, 350.0), 1e-9)
    }

    @Test
    fun ummAlQuraDates() {
        // Reference: Umm Al-Qura calendar
        assertEquals(HijriDate(1447, 9, 1), HijriCalendar.fromGregorian(LocalDate.of(2026, 2, 18)))
        assertEquals(HijriDate(1447, 10, 1), HijriCalendar.fromGregorian(LocalDate.of(2026, 3, 20)))
        assertEquals(HijriDate(1447, 12, 10), HijriCalendar.fromGregorian(LocalDate.of(2026, 5, 27)))
        assertEquals(HijriDate(1448, 7, 3), HijriCalendar.fromGregorian(LocalDate.of(2026, 12, 12)))
        assertTrue(HijriCalendar.fromGregorian(LocalDate.of(2026, 3, 1)).isRamadan)
    }

    @Test
    fun offsetShiftsDay() {
        assertEquals(HijriDate(1448, 7, 4), HijriCalendar.fromGregorian(LocalDate.of(2026, 12, 12), offsetDays = 1))
    }

    @Test
    fun tabularFallbackWithinOneDay() {
        val d = LocalDate.of(2026, 12, 12)
        val t = HijriCalendar.tabularFallback(d)
        assertEquals(1448, t.year)
        assertEquals(7, t.month)
        assertTrue(abs(t.day - 3) <= 1)
    }

    @Test
    fun arabicDigits() {
        assertEquals("١٤٤٨", HijriCalendar.toArabicDigits(1448))
    }
}
