package com.salati.app.ui.setup

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.di.AppContainer
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SystemSettingsIntents
import com.salati.app.ui.common.appViewModelFactory
import com.salati.app.ui.common.formatTime
import com.salati.app.ui.common.rememberPermissionStatus
import com.salati.app.ui.common.startSafely
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class SetupViewModel(private val container: AppContainer) : ViewModel() {
    val log = container.runtimeState.eventLog.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = container.settingsRepository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun nextAlarm(): Long? = container.alarmScheduler.nextAlarmClockMillis()

    fun scheduleTest() {
        container.alarmScheduler.scheduleTest(60)
        viewModelScope.launch { container.runtimeState.log("TEST scheduled: Adhan in 60 s, Iqama in 120 s") }
    }

    fun finish(onDone: () -> Unit) {
        container.appScope.launch {
            container.runtimeState.setOnboardingDone(true)
            runCatching { container.scheduleCoordinator.rescheduleAll() }
        }
        onDone()
    }

    fun clearLog() = viewModelScope.launch { container.runtimeState.clearLog() }

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> SetupViewModel(c) }
    }
}

/**
 * First-run setup and, later, the "Adhan & alerts check-up" screen: every permission the
 * Adhan needs, phone-maker specific background settings, a real end-to-end test through
 * AlarmManager, and a diagnostics log.
 */
@Composable
fun SetupScreen(
    firstRun: Boolean,
    onOpenLocation: () -> Unit,
    onDone: () -> Unit,
    viewModel: SetupViewModel = viewModel(factory = SetupViewModel.Factory),
) {
    val context = LocalContext.current
    val status = rememberPermissionStatus()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var nextAlarm by remember { mutableStateOf(viewModel.nextAlarm()) }
    LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { nextAlarm = viewModel.nextAlarm() }
    val testToast = stringResource(R.string.setup_test_scheduled)

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) context.startSafely(SystemSettingsIntents.notifications(context))
    }

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.setup_title), onBack = if (firstRun) null else onDone) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyMedium)

            StepCard(Icons.Filled.LocationOn, stringResource(R.string.perm_location), stringResource(R.string.setup_location_desc),
                done = settings?.location != null, action = stringResource(R.string.choose_location), onAction = onOpenLocation)

            StepCard(Icons.Filled.Notifications, stringResource(R.string.perm_notifications), stringResource(R.string.perm_notifications_desc),
                done = status.notifications, action = stringResource(R.string.grant)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                else context.startSafely(SystemSettingsIntents.notifications(context))
            }

            StepCard(Icons.Filled.Alarm, stringResource(R.string.perm_exact_alarm), stringResource(R.string.perm_exact_alarm_desc),
                done = status.exactAlarms, action = stringResource(R.string.grant)) {
                context.startSafely(SystemSettingsIntents.exactAlarm(context))
            }

            StepCard(Icons.Filled.BatteryChargingFull, stringResource(R.string.perm_battery), stringResource(R.string.setup_battery_desc),
                done = status.batteryUnrestricted, action = stringResource(R.string.grant)) {
                OemSettings.requestIgnoreBatteryOptimizations(context)
            }

            if (OemSettings.needsAutoStartSetting) {
                val brandText = when (OemSettings.brand) {
                    OemSettings.Brand.HUAWEI, OemSettings.Brand.HONOR -> stringResource(R.string.setup_autostart_huawei)
                    OemSettings.Brand.XIAOMI -> stringResource(R.string.setup_autostart_xiaomi)
                    else -> stringResource(R.string.setup_autostart_generic)
                }
                StepCard(Icons.Filled.RocketLaunch, stringResource(R.string.setup_autostart_title), brandText,
                    done = null, action = stringResource(R.string.open_settings)) {
                    OemSettings.openAutoStart(context)
                }
            }

            StepCard(Icons.Filled.DoNotDisturbOn, stringResource(R.string.perm_dnd), stringResource(R.string.perm_dnd_desc),
                done = status.dndAccess, action = stringResource(R.string.grant)) {
                context.startSafely(SystemSettingsIntents.dndAccess())
            }

            // Real end-to-end test
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayCircle, null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.setup_test_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Text(stringResource(R.string.setup_test_desc), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        viewModel.scheduleTest()
                        Toast.makeText(context, testToast, Toast.LENGTH_LONG).show()
                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_test_button)) }
                }
            }

            // Diagnostics
            val zone = settings?.location?.zone ?: ZoneId.systemDefault()
            Text(stringResource(R.string.setup_diagnostics), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    R.string.setup_next_alarm,
                    nextAlarm?.let { formatTime(context, Instant.ofEpochMilli(it), zone) } ?: "—",
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    if (log.isEmpty()) Text(stringResource(R.string.setup_log_empty), style = MaterialTheme.typography.bodySmall)
                    log.take(30).forEach { line ->
                        Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
            Row {
                TextButton(onClick = { viewModel.clearLog() }) { Text(stringResource(R.string.setup_clear_log)) }
            }

            Spacer(Modifier.height(8.dp))
            if (firstRun) {
                Button(onClick = { viewModel.finish(onDone) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_finish)) }
            } else {
                OutlinedButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_finish)) }
            }
        }
    }
}

@Composable
private fun StepCard(
    icon: ImageVector,
    title: String,
    description: String,
    done: Boolean?,
    action: String,
    onAction: () -> Unit,
) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.width(8.dp))
            if (done == true) {
                Icon(Icons.Filled.CheckCircle, stringResource(R.string.granted), tint = MaterialTheme.colorScheme.primary)
            } else {
                FilledTonalButton(onClick = onAction) { Text(action) }
            }
        }
    }
}
