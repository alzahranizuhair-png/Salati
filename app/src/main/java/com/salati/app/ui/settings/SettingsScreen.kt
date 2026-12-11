package com.salati.app.ui.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.BuildConfig
import com.salati.app.R
import com.salati.app.domain.model.AdhanMode
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.model.ThemeMode
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.isArabic
import com.salati.app.ui.common.localizeDigits
import com.salati.app.ui.common.prayerLabelRes

@Composable
fun SettingsScreen(
    onOpenPrayer: (Prayer) -> Unit,
    onOpenLocation: () -> Unit,
    onOpenPermissions: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val s = settings ?: return
    val context = LocalContext.current
    val arabic = isArabic(context)
    var dialog by remember { mutableStateOf<String?>(null) }

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.settings_title)) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { SectionHeader(R.string.section_general) }
            item {
                val label = when (viewModel.currentLanguage()) {
                    AppLanguage.SYSTEM -> R.string.language_system
                    AppLanguage.ARABIC -> R.string.language_arabic
                    AppLanguage.ENGLISH -> R.string.language_english
                }
                SettingRow(stringResource(R.string.language), stringResource(label)) { dialog = "language" }
            }
            item {
                val label = when (s.themeMode) {
                    ThemeMode.SYSTEM -> R.string.theme_system
                    ThemeMode.LIGHT -> R.string.theme_light
                    ThemeMode.DARK -> R.string.theme_dark
                }
                SettingRow(stringResource(R.string.theme), stringResource(label)) { dialog = "theme" }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                item { SwitchRow(stringResource(R.string.dynamic_color), null, s.dynamicColor, viewModel::setDynamicColor) }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.hijri_adjustment), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            localizeDigits(context, stringResource(R.string.days_value, s.hijriOffsetDays)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { viewModel.setHijriOffset(s.hijriOffsetDays - 1) }, enabled = s.hijriOffsetDays > -2) {
                        Icon(Icons.Filled.Remove, null)
                    }
                    IconButton(onClick = { viewModel.setHijriOffset(s.hijriOffsetDays + 1) }, enabled = s.hijriOffsetDays < 2) {
                        Icon(Icons.Filled.Add, null)
                    }
                }
            }

            item { SectionHeader(R.string.section_location) }
            item {
                SettingRow(
                    stringResource(R.string.location_title),
                    s.location?.displayName(arabic) ?: stringResource(R.string.choose_location),
                    onClick = onOpenLocation,
                )
            }

            item { SectionHeader(R.string.section_prayers) }
            Prayer.obligatory.forEach { p ->
                item(key = p.name) {
                    val cfg = s.configFor(p)
                    val mode = when (cfg.adhanMode) {
                        AdhanMode.FULL_ADHAN -> R.string.adhan_mode_full
                        AdhanMode.NOTIFICATION -> R.string.adhan_mode_notification
                        AdhanMode.OFF -> R.string.adhan_mode_off
                    }
                    val summary = buildString {
                        append(stringResource(mode))
                        append(" · ")
                        append(stringResource(R.string.iqama_delay)).append(' ')
                        append(localizeDigits(context, stringResource(R.string.minutes_value, cfg.iqamaDelayMinutes)))
                        if (cfg.silentEnabled) append(" · 🔕")
                    }
                    SettingRow(stringResource(prayerLabelRes(p)), summary) { onOpenPrayer(p) }
                }
            }
            item {
                SettingRow(stringResource(R.string.silent_method), stringResource(strategyLabel(s.silenceStrategy))) { dialog = "silence" }
            }
            item {
                SwitchRow(
                    stringResource(R.string.ramadan_isha),
                    stringResource(R.string.ramadan_isha_desc),
                    s.ramadanIshaExtension,
                    viewModel::setRamadanIsha,
                )
            }
            item { SettingRow(stringResource(R.string.permissions_title), null, onClick = onOpenPermissions) }

            item { SectionHeader(R.string.section_about) }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.padding(4.dp))
                    Text(stringResource(R.string.data_sources), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.data_sources_body), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    when (dialog) {
        "language" -> ChoiceDialog(
            title = stringResource(R.string.language),
            options = AppLanguage.entries.map {
                it to stringResource(
                    when (it) {
                        AppLanguage.SYSTEM -> R.string.language_system
                        AppLanguage.ARABIC -> R.string.language_arabic
                        AppLanguage.ENGLISH -> R.string.language_english
                    },
                )
            },
            selected = viewModel.currentLanguage(),
            onSelect = { dialog = null; viewModel.setLanguage(it) },
            onDismiss = { dialog = null },
        )
        "theme" -> ChoiceDialog(
            title = stringResource(R.string.theme),
            options = listOf(
                ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                ThemeMode.LIGHT to stringResource(R.string.theme_light),
                ThemeMode.DARK to stringResource(R.string.theme_dark),
            ),
            selected = s.themeMode,
            onSelect = { dialog = null; viewModel.setTheme(it) },
            onDismiss = { dialog = null },
        )
        "silence" -> ChoiceDialog(
            title = stringResource(R.string.silent_method),
            options = SilenceStrategy.entries
                .filter { it != SilenceStrategy.DND_RULE || Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q }
                .map { it to stringResource(strategyLabel(it)) },
            descriptions = SilenceStrategy.entries.associateWith { stringResource(strategyDescription(it)) },
            selected = s.silenceStrategy,
            onSelect = { dialog = null; viewModel.setSilenceStrategy(it) },
            onDismiss = { dialog = null },
        )
    }
}

@StringRes
fun strategyLabel(s: SilenceStrategy): Int = when (s) {
    SilenceStrategy.DND_RULE -> R.string.silent_method_dnd_rule
    SilenceStrategy.DND_FILTER -> R.string.silent_method_dnd
    SilenceStrategy.RINGER_SILENT -> R.string.silent_method_silent
    SilenceStrategy.RINGER_VIBRATE -> R.string.silent_method_vibrate
}

@StringRes
fun strategyDescription(s: SilenceStrategy): Int = when (s) {
    SilenceStrategy.DND_RULE -> R.string.silent_method_dnd_rule_desc
    SilenceStrategy.DND_FILTER -> R.string.silent_method_dnd_desc
    SilenceStrategy.RINGER_SILENT -> R.string.silent_method_silent_desc
    SilenceStrategy.RINGER_VIBRATE -> R.string.silent_method_vibrate_desc
}

@Composable
fun SectionHeader(@StringRes title: Int) {
    Text(
        stringResource(title),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun SettingRow(title: String, summary: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SwitchRow(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    descriptions: Map<T, String> = emptyMap(),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = value == selected, onClick = { onSelect(value) }).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                            descriptions[value]?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
