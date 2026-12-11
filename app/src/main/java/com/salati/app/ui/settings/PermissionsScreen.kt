package com.salati.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.salati.app.R
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SystemSettingsIntents
import com.salati.app.ui.common.rememberPermissionStatus
import com.salati.app.ui.common.startSafely

/**
 * Explains every permission and links to the right system screen. Special access
 * (exact alarms, DND) can only be granted by the user in system settings.
 */
@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val status = rememberPermissionStatus()
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.startSafely(SystemSettingsIntents.notifications(context))
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.none { it }) context.startSafely(SystemSettingsIntents.appDetails(context))
    }

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.permissions_title), onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PermissionCard(Icons.Filled.Notifications, R.string.perm_notifications, R.string.perm_notifications_desc, status.notifications) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startSafely(SystemSettingsIntents.notifications(context))
                }
            }
            PermissionCard(Icons.Filled.Alarm, R.string.perm_exact_alarm, R.string.perm_exact_alarm_desc, status.exactAlarms) {
                context.startSafely(SystemSettingsIntents.exactAlarm(context))
            }
            PermissionCard(Icons.Filled.DoNotDisturbOn, R.string.perm_dnd, R.string.perm_dnd_desc, status.dndAccess) {
                context.startSafely(SystemSettingsIntents.dndAccess())
            }
            PermissionCard(Icons.Filled.LocationOn, R.string.perm_location, R.string.perm_location_desc, status.location) {
                locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            PermissionCard(Icons.Filled.BatteryAlert, R.string.perm_battery, R.string.perm_battery_desc, status.batteryUnrestricted) {
                context.startSafely(SystemSettingsIntents.battery())
            }
        }
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, title: Int, description: Int, granted: Boolean, onGrant: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(description), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.granted), tint = MaterialTheme.colorScheme.primary)
            } else {
                FilledTonalButton(onClick = onGrant) { Text(stringResource(R.string.grant)) }
            }
        }
    }
}
