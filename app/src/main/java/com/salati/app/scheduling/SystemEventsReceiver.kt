package com.salati.app.scheduling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.salati.app.SalatiApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Alarms are cleared on reboot and can become wrong after app updates, manual clock
 * changes or time-zone changes (travel). All of these simply rebuild the schedule; the
 * coordinator also restores sound if a silence window ended while the phone was off.
 */
class SystemEventsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED) return
        val container = (context.applicationContext as SalatiApp).container
        val pending = goAsync()
        scope.launch {
            try {
                container.scheduleCoordinator.rescheduleAll()
                container.smartAdhkar.registerGeofences()
            } catch (e: Exception) {
                Log.e("SystemEventsReceiver", "Reschedule after ${intent.action} failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
