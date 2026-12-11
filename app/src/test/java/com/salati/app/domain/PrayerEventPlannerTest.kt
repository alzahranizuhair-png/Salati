package com.salati.app.domain

import com.salati.app.domain.calc.PrayerTimeCalculator
import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.Coordinates
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.schedule.PrayerEvent
import com.salati.app.domain.schedule.PrayerEventPlanner
import com.salati.app.domain.schedule.PrayerEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

class PrayerEventPlannerTest {

    private val zone = ZoneId.of("Asia/Riyadh")
    private val today = LocalDate.of(2026, 12, 12)
    private val calc = PrayerTimeCalculator()
    private val days = listOf(
        calc.calculate(today, Coordinates(21.4225, 39.8262), zone),
        calc.calculate(today.plusDays(1), Coordinates(21.4225, 39.8262), zone),
    )

    @Test
    fun plansOnlyFutureEventsInOrder() {
        val now = days[0][Prayer.ASR].plusSeconds(1)
        val events = PrayerEventPlanner.plan(days, PrayerConfig.defaults(), now)
        assertTrue(events.all { it.triggerAt.isAfter(now) })
        assertEquals(events.sortedBy { it.triggerAt }, events)
        // Asr's Iqama (20 min later) is still in the future
        assertTrue(events.any { it.type == PrayerEventType.IQAMA && it.prayer == Prayer.ASR && it.daySlot == 0 })
        assertFalse(events.any { it.type == PrayerEventType.PRAYER && it.prayer == Prayer.ASR && it.daySlot == 0 })
        // Sunrise is never scheduled as a prayer
        assertFalse(events.any { it.prayer == Prayer.SUNRISE })
    }

    @Test
    fun iqamaUsesConfiguredDelay() {
        val configs = PrayerConfig.defaults() + (Prayer.MAGHRIB to PrayerConfig(iqamaDelayMinutes = 7))
        val events = PrayerEventPlanner.plan(days, configs, days[0][Prayer.FAJR].minusSeconds(60))
        val iqama = events.first { it.type == PrayerEventType.IQAMA && it.prayer == Prayer.MAGHRIB && it.daySlot == 0 }
        assertEquals(7, Duration.between(days[0][Prayer.MAGHRIB], iqama.triggerAt).toMinutes())
    }

    @Test
    fun disabledPrayerProducesNoPrayerEvent() {
        val off = PrayerConfig(adhanMode = AdhanMode.OFF, silentEnabled = false, iqamaReminder = false)
        val configs = PrayerConfig.defaults() + (Prayer.DHUHR to off)
        val events = PrayerEventPlanner.plan(days, configs, days[0][Prayer.FAJR].minusSeconds(60))
        assertFalse(events.any { it.prayer == Prayer.DHUHR })
    }

    @Test
    fun silentOnlyStillSchedulesPrayerEvent() {
        val silentOnly = PrayerConfig(adhanMode = AdhanMode.OFF, silentEnabled = true)
        val configs = PrayerConfig.defaults() + (Prayer.ISHA to silentOnly)
        val events = PrayerEventPlanner.plan(days, configs, days[0][Prayer.FAJR].minusSeconds(60))
        assertTrue(events.any { it.type == PrayerEventType.PRAYER && it.prayer == Prayer.ISHA })
    }

    @Test
    fun preAlertBeforeAdhan() {
        val configs = PrayerConfig.defaults() + (Prayer.FAJR to PrayerConfig.defaultFor(Prayer.FAJR).copy(preAlertMinutes = 15))
        val events = PrayerEventPlanner.plan(days, configs, days[0][Prayer.FAJR].minusSeconds(3600))
        val pre = events.first { it.type == PrayerEventType.PRE_ALERT && it.daySlot == 0 }
        assertEquals(15, Duration.between(pre.triggerAt, days[0][Prayer.FAJR]).toMinutes())
    }

    @Test
    fun silentWindowCoversIqamaPlusPrayer() {
        val config = PrayerConfig(iqamaDelayMinutes = 20, prayerDurationMinutes = 15)
        val adhan = days[0][Prayer.DHUHR]
        assertEquals(35, Duration.between(adhan, PrayerEventPlanner.silentWindowEnd(adhan, config)).toMinutes())
    }

    @Test
    fun requestCodesAreUnique() {
        val codes = PrayerEvent.allRequestCodes
        assertEquals(codes.size, codes.toSet().size)
        val events = PrayerEventPlanner.plan(days, PrayerConfig.defaults(), days[0][Prayer.FAJR].minusSeconds(3600))
        assertEquals(events.size, events.map { it.requestCode }.toSet().size)
        assertTrue(events.all { it.requestCode in codes })
    }

    @Test
    fun nextPrayerRollsOverToTomorrow() {
        val afterIsha = days[0][Prayer.ISHA].plusSeconds(60)
        val (prayer, time) = PrayerEventPlanner.nextPrayer(days, afterIsha)!!
        assertEquals(Prayer.FAJR, prayer)
        assertEquals(days[1][Prayer.FAJR], time)
    }

    @Test
    fun sanitizedClampsValues() {
        val c = PrayerConfig(iqamaDelayMinutes = 500, prayerDurationMinutes = 0, preAlertMinutes = -3).sanitized()
        assertEquals(PrayerConfig.MAX_IQAMA, c.iqamaDelayMinutes)
        assertEquals(1, c.prayerDurationMinutes)
        assertEquals(0, c.preAlertMinutes)
    }
}
