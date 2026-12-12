package com.salati.app.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.salati.app.SalatiApp
import com.salati.app.audio.AdhanPlaybackService
import com.salati.app.di.AppContainer
import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.schedule.PrayerEventPlanner
import com.salati.app.domain.schedule.PrayerEventType
import com.salati.app.ui.common.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant

/** Handles all prayer alarms. Work is short and done with goAsync(). */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as SalatiApp).container
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    ACTION_EVENT -> handleEvent(context, container, intent)
                    ACTION_TEST -> handleTest(context, container, intent)
                    ACTION_RESTORE, ACTION_RESTORE_NOW -> {
                        container.runtimeState.log("Restore sound (${intent.action?.substringAfterLast('.')})")
                        container.soundController.restore()
                        container.notifications.cancelSilentActive()
                        if (intent.action == ACTION_RESTORE_NOW) container.alarmScheduler.cancelRestore()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle ${intent.action}", e)
                runCatching { container.runtimeState.log("ERROR ${intent.action?.substringAfterLast('.')}: ${e.javaClass.simpleName} ${e.message}") }
            } finally {
                runCatching { container.scheduleCoordinator.rescheduleAll() }
                    .onFailure { Log.e(TAG, "Reschedule failed", it) }
                pending.finish()
            }
        }
    }

    private suspend fun handleEvent(context: Context, c: AppContainer, intent: Intent) {
        val type = intent.getStringExtra(EXTRA_TYPE)?.let { runCatching { PrayerEventType.valueOf(it) }.getOrNull() } ?: return
        val prayer = intent.getStringExtra(EXTRA_PRAYER)?.let { runCatching { Prayer.valueOf(it) }.getOrNull() } ?: return
        val prayerTime = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_PRAYER_TIME, 0L))
        val settings = c.settingsRepository.current()
        val config = settings.configFor(prayer)
        val zone = settings.location?.zone ?: java.time.ZoneId.systemDefault()
        val friday = prayer == Prayer.DHUHR && prayerTime.atZone(zone).dayOfWeek == DayOfWeek.FRIDAY
        val now = Instant.now()
        val lateSeconds = Duration.between(prayerTime, now).seconds
        c.runtimeState.log("Alarm $type $prayer (late ${lateSeconds}s, mode ${config.adhanMode})")

        when (type) {
            PrayerEventType.PRAYER -> {
                // Alarms delivered very late (device off, extreme battery saving) should not
                // blast the Adhan long after prayer time.
                val lateness = Duration.between(prayerTime, now)
                val windowEnd = PrayerEventPlanner.silentWindowEnd(prayerTime, config)

                if (config.silentEnabled && now.isBefore(windowEnd)) {
                    val session = c.soundController.silence(settings.silenceStrategy, windowEnd.toEpochMilli(), prayer.name)
                    c.runtimeState.log(if (session != null) "Silenced (${session.strategy})" else "Silence skipped (already quiet or not allowed)")
                    if (session != null) {
                        c.alarmScheduler.scheduleRestore(session.restoreAtEpochMillis)
                        val until = formatTime(context, Instant.ofEpochMilli(session.restoreAtEpochMillis), zone)
                        c.notifications.showSilentActive(prayer, friday, until)
                    }
                    if (!c.soundController.hasPolicyAccess() && settings.silenceStrategy != SilenceStrategy.RINGER_VIBRATE) {
                        c.notifications.showDndPermissionNeeded()
                    }
                }

                if (lateness <= MAX_ADHAN_LATENESS) {
                    when (config.adhanMode) {
                        AdhanMode.FULL_ADHAN -> playAdhan(context, c, prayer, config.sound, friday)
                        AdhanMode.NOTIFICATION -> c.notifications.showPrayerTime(prayer, friday)
                        AdhanMode.OFF -> Unit
                    }
                } else {
                    c.runtimeState.log("Adhan skipped: alarm arrived ${lateness.toMinutes()} min late (battery restrictions?)")
                }
            }
            PrayerEventType.IQAMA -> c.notifications.showIqama(prayer, friday)
            PrayerEventType.PRE_ALERT -> c.notifications.showPreAlert(prayer, friday, config.preAlertMinutes)
            PrayerEventType.AFTER_PRAYER_ADHKAR -> {
                val smart = c.smartStore.current()
                if (smart.afterPrayerEnabled) c.smartAdhkar.fire(com.salati.app.data.adhkar.AdhkarTrigger.AFTER_PRAYER)
                if (smart.morningEveningEnabled) {
                    when (prayer) {
                        Prayer.FAJR -> c.smartAdhkar.fire(com.salati.app.data.adhkar.AdhkarTrigger.MORNING)
                        Prayer.ASR -> c.smartAdhkar.fire(com.salati.app.data.adhkar.AdhkarTrigger.EVENING)
                        else -> Unit
                    }
                }
            }
        }
    }

    /** Real end-to-end test: delivered by AlarmManager exactly like a prayer alarm. */
    private suspend fun handleTest(context: Context, c: AppContainer, intent: Intent) {
        val settings = c.settingsRepository.current()
        val type = intent.getStringExtra(EXTRA_TYPE)
        c.runtimeState.log("TEST alarm $type received")
        if (type == PrayerEventType.IQAMA.name) {
            c.notifications.showIqama(Prayer.DHUHR, false)
        } else {
            playAdhan(context, c, Prayer.DHUHR, settings.configFor(Prayer.DHUHR).sound, false)
        }
    }

    private suspend fun playAdhan(context: Context, c: AppContainer, prayer: Prayer, sound: com.salati.app.domain.model.AdhanSound, friday: Boolean) {
        val started = AdhanPlaybackService.start(context, prayer, sound, friday)
        if (started) {
            c.runtimeState.log("Adhan service started")
        } else {
            // The system refused a foreground service (background limits): play the Adhan as a
            // high-priority notification sound instead so the prayer is never missed silently.
            c.notifications.showAdhanFallback(prayer, friday)
            c.runtimeState.log("Adhan service refused by system -> fallback notification with Adhan sound")
        }
    }

    companion object {
        const val ACTION_TEST = "com.salati.app.action.TEST_ADHAN"
        const val ACTION_EVENT = "com.salati.app.action.PRAYER_EVENT"
        const val ACTION_RESTORE = "com.salati.app.action.RESTORE_SOUND"
        const val ACTION_RESTORE_NOW = "com.salati.app.action.RESTORE_SOUND_NOW"
        const val EXTRA_TYPE = "type"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_PRAYER_TIME = "prayer_time"
        private const val TAG = "AlarmReceiver"
        private val MAX_ADHAN_LATENESS: Duration = Duration.ofMinutes(10)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
