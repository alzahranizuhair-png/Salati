package com.salati.app.ui.common

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

data class PermissionStatus(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val dndAccess: Boolean,
    val location: Boolean,
    val batteryUnrestricted: Boolean,
) {
    /** Permissions that affect core prayer features. */
    val essentialMissing: Boolean get() = !notifications || !exactAlarms || !dndAccess

    companion object {
        fun read(context: Context): PermissionStatus {
            val nm = context.getSystemService(NotificationManager::class.java)
            val am = context.getSystemService(AlarmManager::class.java)
            val pm = context.getSystemService(PowerManager::class.java)
            return PermissionStatus(
                notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    granted(context, Manifest.permission.POST_NOTIFICATIONS),
                exactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms(),
                dndAccess = nm.isNotificationPolicyAccessGranted,
                location = granted(context, Manifest.permission.ACCESS_COARSE_LOCATION) ||
                    granted(context, Manifest.permission.ACCESS_FINE_LOCATION),
                batteryUnrestricted = pm.isIgnoringBatteryOptimizations(context.packageName),
            )
        }

        private fun granted(context: Context, permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}

/** Re-reads permission state every time the screen resumes (user may return from Settings). */
@Composable
fun rememberPermissionStatus(): PermissionStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(PermissionStatus.read(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = PermissionStatus.read(context) }
    return status
}

object SystemSettingsIntents {
    fun exactAlarm(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        } else appDetails(context)

    fun dndAccess(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun notifications(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    /** Opens the battery optimisation list; does not require REQUEST_IGNORE_BATTERY_OPTIMIZATIONS. */
    fun battery(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

    fun appDetails(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
}

fun Context.startSafely(intent: Intent) {
    runCatching { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { startActivity(SystemSettingsIntents.appDetails(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
