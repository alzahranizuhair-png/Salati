package com.salati.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.audio.AdhanSoundCatalog
import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.AdhanSound
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.schedule.PrayerEventPlanner
import com.salati.app.ui.common.InfoCard
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SystemSettingsIntents
import com.salati.app.ui.common.formatTime
import com.salati.app.ui.common.localizeDigits
import com.salati.app.ui.common.prayerLabelRes
import com.salati.app.ui.common.rememberPermissionStatus
import com.salati.app.ui.common.startSafely

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val prayer = viewModel.prayer ?: Prayer.DHUHR
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val cfg = settings?.configFor(prayer) ?: PrayerConfig.defaultFor(prayer)
    val context = LocalContext.current
    val permissions = rememberPermissionStatus()
    val title = stringResource(R.string.prayer_settings_title, stringResource(prayerLabelRes(prayer)))
    val pickAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.setCustomAdhan(prayer, uri)
    }
    fun update(transform: (PrayerConfig) -> PrayerConfig) = viewModel.updatePrayerConfig(prayer, transform)

    Scaffold(topBar = { SalatiTopBar(title, onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            SectionHeader(R.string.adhan_mode)
            listOf(
                AdhanMode.FULL_ADHAN to R.string.adhan_mode_full,
                AdhanMode.NOTIFICATION to R.string.adhan_mode_notification,
                AdhanMode.OFF to R.string.adhan_mode_off,
            ).forEach { (mode, label) ->
                RadioRow(stringResource(label), cfg.adhanMode == mode) { update { it.copy(adhanMode = mode) } }
            }

            if (cfg.adhanMode == AdhanMode.FULL_ADHAN) {
                SectionHeader(R.string.adhan_sound)
                AdhanSoundCatalog.bundled.forEach { b ->
                    val sound = AdhanSound(bundledId = b.id)
                    RadioRow(
                        label = stringResource(b.label),
                        selected = !cfg.sound.isCustom && cfg.sound.bundledId == b.id,
                        trailing = {
                            IconButton(onClick = { viewModel.previewAdhan(sound) }) { Icon(Icons.Filled.PlayArrow, stringResource(R.string.test_adhan)) }
                        },
                    ) { update { it.copy(sound = sound) } }
                }
                RadioRow(
                    label = if (cfg.sound.isCustom) stringResource(R.string.custom_adhan_selected, cfg.sound.customName ?: "…")
                    else stringResource(R.string.custom_adhan),
                    selected = cfg.sound.isCustom,
                    trailing = {
                        if (cfg.sound.isCustom) {
                            IconButton(onClick = { viewModel.previewAdhan(cfg.sound) }) { Icon(Icons.Filled.PlayArrow, stringResource(R.string.test_adhan)) }
                        } else {
                            Icon(Icons.Filled.AudioFile, null, Modifier.padding(12.dp))
                        }
                    },
                ) { pickAudio.launch(arrayOf("audio/*")) }
                Row(Modifier.padding(horizontal = 16.dp)) {
                    OutlinedButton(onClick = viewModel::stopPreview) {
                        Icon(Icons.Filled.Stop, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.stop))
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            MinutesSlider(
                label = stringResource(R.string.iqama_delay),
                value = cfg.iqamaDelayMinutes,
                range = 0..PrayerConfig.MAX_IQAMA,
            ) { v -> update { it.copy(iqamaDelayMinutes = v) } }
            SwitchRow(stringResource(R.string.iqama_reminder), null, cfg.iqamaReminder) { v -> update { it.copy(iqamaReminder = v) } }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            SwitchRow(
                stringResource(R.string.silent_during_prayer),
                stringResource(R.string.silent_during_prayer_desc),
                cfg.silentEnabled,
            ) { v -> update { it.copy(silentEnabled = v) } }
            if (cfg.silentEnabled) {
                MinutesSlider(
                    label = stringResource(R.string.prayer_duration),
                    value = cfg.prayerDurationMinutes,
                    range = 1..PrayerConfig.MAX_DURATION,
                ) { v -> update { it.copy(prayerDurationMinutes = v) } }
                val zone = settings?.location?.zone
                today?.let { t ->
                    if (zone != null) {
                        val start = t[prayer]
                        val end = PrayerEventPlanner.silentWindowEnd(start, cfg)
                        Text(
                            stringResource(R.string.silent_total, formatTime(context, start, zone), formatTime(context, end, zone)),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (!permissions.dndAccess) {
                    Box(Modifier.padding(16.dp)) {
                        InfoCard(
                            icon = Icons.Filled.WarningAmber,
                            title = stringResource(R.string.perm_dnd),
                            body = stringResource(R.string.dnd_permission_missing),
                            actionLabel = stringResource(R.string.grant),
                            onAction = { context.startSafely(SystemSettingsIntents.dndAccess()) },
                        )
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Text(stringResource(R.string.pre_alert), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
            FlowRow(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 5, 10, 15, 20, 30).forEach { m ->
                    FilterChip(
                        selected = cfg.preAlertMinutes == m,
                        onClick = { update { it.copy(preAlertMinutes = m) } },
                        label = {
                            Text(if (m == 0) stringResource(R.string.off) else localizeDigits(context, stringResource(R.string.minutes_value, m)))
                        },
                    )
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                OutlinedButton(onClick = { viewModel.applyToAll(prayer) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.apply_to_all))
                }
            }
        }
    }
}

@Composable
private fun RadioRow(
    label: String,
    selected: Boolean,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, Modifier.weight(1f).padding(vertical = 10.dp))
        trailing?.invoke()
    }
}

@Composable
private fun MinutesSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(
                localizeDigits(context, stringResource(R.string.minutes_value, current.toInt())),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = current,
            onValueChange = { current = it },
            onValueChangeFinished = { onChange(current.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}
