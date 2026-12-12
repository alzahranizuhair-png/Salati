package com.salati.app.scheduling

import android.util.Log
import com.salati.app.data.settings.RuntimeStateStore
import com.salati.app.domain.repository.SettingsRepository
import com.salati.app.domain.schedule.PrayerEventPlanner
import com.salati.app.domain.usecase.GetPrayerTimesUseCase
import com.salati.app.notifications.NotificationHelper
import com.salati.app.sound.SoundModeController
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate

/**
 * Single entry point that (re)builds all alarms from current settings. Called on app
 * start, after every alarm, after settings changes, on boot, on app update, and on
 * time / time-zone changes. Idempotent.
 */
class PrayerScheduleCoordinator(
    private val settings: SettingsRepository,
    private val runtime: RuntimeStateStore,
    private val scheduler: PrayerAlarmScheduler,
    private val soundController: SoundModeController,
    private val notifications: NotificationHelper,
    private val getPrayerTimes: GetPrayerTimesUseCase,
    private val afterPrayerAdhkarEnabled: suspend () -> Boolean = { false },
    private val clock: Clock = Clock.systemUTC(),
) {
    private val mutex = Mutex()

    suspend fun rescheduleAll(): Unit = mutex.withLock {
        val now = clock.instant()

        // 1) A silence window that should already have ended (missed while off) is restored now;
        //    an active one gets its restore alarm re-armed (alarms are cleared on reboot).
        val session = runtime.currentSession()
        if (session != null) {
            if (session.restoreAtEpochMillis <= now.toEpochMilli()) {
                soundController.restore()
                notifications.cancelSilentActive()
                scheduler.cancelRestore()
            } else {
                scheduler.scheduleRestore(session.restoreAtEpochMillis)
            }
        }

        // 2) Prayer events for today and tomorrow.
        scheduler.cancelAllEvents()
        val current = settings.current()
        val location = current.location ?: return@withLock
        val today = LocalDate.now(clock.withZone(location.zone))
        val days = getPrayerTimes.todayAndTomorrow(current, today)
        val events = PrayerEventPlanner.plan(days, current.prayerConfigs, now, afterPrayerAdhkarEnabled())
        events.forEach(scheduler::schedule)
        Log.d(TAG, "Scheduled ${events.size} prayer events; exact=${scheduler.canScheduleExact()}")
    }

    private companion object {
        const val TAG = "ScheduleCoordinator"
    }
}
