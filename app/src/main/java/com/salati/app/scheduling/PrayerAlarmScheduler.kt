package com.salati.app.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.salati.app.domain.schedule.PrayerEvent
import com.salati.app.domain.schedule.PrayerEventType
import com.salati.app.ui.MainActivity

/**
 * Thin wrapper over AlarmManager.
 *
 * - Prayer (Adhan) and sound-restore alarms use setAlarmClock(): exact, exempt from Doze
 *   and from the 9-minute rate limit, and allowed to start a foreground service.
 * - Iqama / pre-alert reminders use setExactAndAllowWhileIdle().
 * - If the user has not granted "Alarms & reminders", we fall back to inexact
 *   setAndAllowWhileIdle() rather than crashing; the UI explains the consequence.
 */
class PrayerAlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun schedule(event: PrayerEvent) {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_EVENT)
            .putExtra(AlarmReceiver.EXTRA_TYPE, event.type.name)
            .putExtra(AlarmReceiver.EXTRA_PRAYER, event.prayer.name)
            .putExtra(AlarmReceiver.EXTRA_PRAYER_TIME, event.prayerTime.toEpochMilli())
        val pi = PendingIntent.getBroadcast(context, event.requestCode, intent, FLAGS)
        setAlarm(event.triggerAt.toEpochMilli(), pi, clockStyle = event.type == PrayerEventType.PRAYER)
    }

    fun cancelAllEvents() {
        val base = Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_EVENT)
        for (code in PrayerEvent.allRequestCodes) {
            PendingIntent.getBroadcast(context, code, base, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { alarmManager.cancel(it); it.cancel() }
        }
    }

    /** End-to-end test through AlarmManager: Adhan in [adhanDelaySec], Iqama notification 60 s later. */
    fun scheduleTest(adhanDelaySec: Long = 60) {
        val now = System.currentTimeMillis()
        listOf(
            Triple(REQ_TEST_ADHAN, PrayerEventType.PRAYER, now + adhanDelaySec * 1000),
            Triple(REQ_TEST_IQAMA, PrayerEventType.IQAMA, now + (adhanDelaySec + 60) * 1000),
        ).forEach { (code, type, at) ->
            val intent = Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_TEST)
                .putExtra(AlarmReceiver.EXTRA_TYPE, type.name)
            setAlarm(at, PendingIntent.getBroadcast(context, code, intent, FLAGS), clockStyle = type == PrayerEventType.PRAYER)
        }
    }

    /** The next alarm-clock alarm registered by this app or another, for diagnostics. */
    fun nextAlarmClockMillis(): Long? = alarmManager.nextAlarmClock?.triggerTime

    fun scheduleRestore(atMillis: Long) {
        setAlarm(atMillis, restoreIntent(), clockStyle = true)
    }

    fun cancelRestore() {
        PendingIntent.getBroadcast(
            context, REQ_RESTORE,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RESTORE),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )?.let { alarmManager.cancel(it); it.cancel() }
    }

    private fun restoreIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, REQ_RESTORE,
        Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RESTORE),
        FLAGS,
    )

    private fun setAlarm(triggerAtMillis: Long, pi: PendingIntent, clockStyle: Boolean) {
        try {
            if (canScheduleExact()) {
                if (clockStyle) {
                    val show = PendingIntent.getActivity(
                        context, REQ_SHOW, Intent(context, MainActivity::class.java), FLAGS,
                    )
                    alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, show), pi)
                } else {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (e: SecurityException) {
            // Permission revoked between check and call: degrade gracefully.
            Log.w(TAG, "Exact alarm not permitted, using inexact alarm", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private companion object {
        const val TAG = "PrayerAlarmScheduler"
        const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        const val REQ_RESTORE = 900
        const val REQ_SHOW = 901
        const val REQ_TEST_ADHAN = 950
        const val REQ_TEST_IQAMA = 951
    }
}
