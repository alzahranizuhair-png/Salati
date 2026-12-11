package com.salati.app.ui.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.domain.model.LocationSource
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SearchField
import com.salati.app.ui.common.isArabic

@Composable
fun LocationScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val gps by viewModel.gps.collectAsStateWithLifecycle()
    val arabic = isArabic(LocalContext.current)
    var query by rememberSaveable { mutableStateOf("") }
    var showManual by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) viewModel.useGps()
    }

    val filtered = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) viewModel.cities
        else viewModel.cities.filter {
            it.nameEnglish.contains(q, ignoreCase = true) || it.nameArabic.contains(q) ||
                it.countryEnglish.contains(q, ignoreCase = true) || it.countryArabic.contains(q)
        }
    }

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.location_title), onBack = onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Column(Modifier.padding(16.dp)) {
                    settings?.location?.let { loc ->
                        Text(
                            stringResource(R.string.current_location, loc.displayName(arabic)),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            "%.4f, %.4f · %s".format(java.util.Locale.US, loc.latitude, loc.longitude, loc.zoneId),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.size(12.dp))
                    }
                    Button(
                        onClick = {
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = gps != GpsState.Locating,
                    ) {
                        if (gps == GpsState.Locating) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.locating))
                        } else {
                            Icon(Icons.Filled.MyLocation, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.use_gps))
                        }
                    }
                    if (gps == GpsState.Failed) {
                        Text(
                            stringResource(R.string.location_failed),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (settings?.location?.source == LocationSource.GPS) {
                        SwitchRow(stringResource(R.string.refresh_gps_daily), null, settings?.autoUpdateGps == true, viewModel::setAutoGps)
                    }
                    Spacer(Modifier.size(8.dp))
                    OutlinedButton(onClick = { showManual = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.EditLocationAlt, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.manual_coordinates))
                    }
                    Spacer(Modifier.size(16.dp))
                    Text(stringResource(R.string.choose_city), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(8.dp))
                    SearchField(query, { query = it }, stringResource(R.string.search_city))
                }
            }
            items(filtered, key = { "${it.nameEnglish}-${it.latitude}" }) { city ->
                Row(
                    Modifier.fillMaxWidth().clickable { viewModel.chooseCity(city); onBack() }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Place, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(if (arabic) city.nameArabic else city.nameEnglish, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (arabic) city.countryArabic else city.countryEnglish,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            }
        }
    }

    if (showManual) {
        ManualLocationDialog(
            onDismiss = { showManual = false },
            onSave = { name, lat, lng ->
                val ok = viewModel.setManual(name, lat, lng)
                if (ok) { showManual = false; onBack() }
                ok
            },
        )
    }
}

@Composable
private fun ManualLocationDialog(onDismiss: () -> Unit, onSave: (String, Double?, Double?) -> Boolean) {
    var name by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf("") }
    var lng by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_coordinates)) },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.location_name)) }, singleLine = true)
                OutlinedTextField(
                    lat, { lat = it; error = false },
                    label = { Text(stringResource(R.string.latitude)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    lng, { lng = it; error = false },
                    label = { Text(stringResource(R.string.longitude)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (error) Text(stringResource(R.string.invalid_coordinates), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ok = onSave(name, lat.trim().replace(',', '.').toDoubleOrNull(), lng.trim().replace(',', '.').toDoubleOrNull())
                error = !ok
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
