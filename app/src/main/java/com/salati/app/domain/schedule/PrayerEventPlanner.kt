package com.salati.app.domain.schedule

import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.model.PrayerTimes
import java.time.Duration
import java.time.Instant

enum class PrayerEventType {
    /** Adhan time: plays Adhan / posts notification and starts the silent window. */
    PRAYER,
    /** Iqama reminder. */
    IQAMA,
    /** Reminder N minutes before the Adhan. */
    PRE_ALERT,
    /** Adhkar after the prayer (plus morning adhkar after Fajr, evening adhkar after Asr). */
    AFTER_PRAYER_ADHKAR,
}

data class PrayerEvent(
    val type: PrayerEventType,
    val prayer: Prayer,
    /** The Adhan instant this event belongs to (used to compute the silent window at fire time). */
    val prayerTime: Instant,
    val triggerAt: Instant,
    /** 0 = today's batch, 1 = tomorrow's. Keeps PendingIntent request codes stable. */
    val daySlot: Int,
) {
    /** Stable, unique PendingIntent request code. */
    val requestCode: Int
        get() = REQUEST_BASE + daySlot * 100 + type.ordinal * 10 + prayer.ordinal

    companion object {
        const val REQUEST_BASE = 1000

        /** Every request code the planner can produce, so stale alarms can be cancelled. */
        val allRequestCodes: List<Int> = buildList {
            for (slot in 0..1) for (t in PrayerEventType.entries) for (p in Prayer.entries) {
                add(REQUEST_BASE + slot * 100 + t.ordinal * 10 + p.ordinal)
            }
        }
    }
}

/**
 * Pure planning logic: decides which alarms to set from prayer times and user configuration.
 * Kept free of Android types so it can be unit tested.
 */
object PrayerEventPlanner {

    /**
     * @param days prayer times for today (index 0) and tomorrow (index 1).
     * @param now events at or before this instant are dropped.
     */
    fun plan(
        days: List<PrayerTimes>,
        configs: Map<Prayer, PrayerConfig>,
        now: Instant,
        afterPrayerAdhkar: Boolean = false,
    ): List<PrayerEvent> {
        val events = mutableListOf<PrayerEvent>()
        days.take(2).forEachIndexed { slot, times ->
            for (prayer in Prayer.obligatory) {
                val config = (configs[prayer] ?: PrayerConfig.defaultFor(prayer)).sanitized()
                val adhan = times[prayer]
                val needsPrayerEvent = config.adhanMode != AdhanMode.OFF || config.silentEnabled
                if (needsPrayerEvent) {
                    events += PrayerEvent(PrayerEventType.PRAYER, prayer, adhan, adhan, slot)
                }
                if (config.iqamaReminder && config.iqamaDelayMinutes > 0) {
                    val iqama = adhan.plus(Duration.ofMinutes(config.iqamaDelayMinutes.toLong()))
                    events += PrayerEvent(PrayerEventType.IQAMA, prayer, adhan, iqama, slot)
                }
                if (afterPrayerAdhkar) {
                    events += PrayerEvent(PrayerEventType.AFTER_PRAYER_ADHKAR, prayer, adhan, silentWindowEnd(adhan, config), slot)
                }
                if (config.preAlertMinutes > 0) {
                    val pre = adhan.minus(Duration.ofMinutes(config.preAlertMinutes.toLong()))
                    events += PrayerEvent(PrayerEventType.PRE_ALERT, prayer, adhan, pre, slot)
                }
            }
        }
        return events.filter { it.triggerAt.isAfter(now) }.sortedBy { it.triggerAt }
    }

    /** End of the silent window for a prayer whose Adhan is at [prayerTime]. */
    fun silentWindowEnd(prayerTime: Instant, config: PrayerConfig): Instant =
        prayerTime.plus(Duration.ofMinutes(config.sanitized().silentWindowMinutes.toLong()))

    /**
     * The prayer currently "in progress" (Adhan passed, window not ended) or the next one.
     * Returns null if [days] is empty.
     */
    fun nextPrayer(days: List<PrayerTimes>, now: Instant): Pair<Prayer, Instant>? {
        for (times in days) {
            for (prayer in Prayer.entries) {
                val t = times[prayer]
                if (t.isAfter(now)) return prayer to t
            }
        }
        return null
    }

    fun previousPrayer(days: List<PrayerTimes>, now: Instant): Pair<Prayer, Instant>? {
        var last: Pair<Prayer, Instant>? = null
        for (times in days) {
            for (prayer in Prayer.entries) {
                val t = times[prayer]
                if (!t.isAfter(now)) last = prayer to t
            }
        }
        return last
    }
}
