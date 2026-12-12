package com.salati.app.ui.adhkar

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.salati.app.R
import com.salati.app.data.adhkar.AdhkarTrigger
import com.salati.app.data.adhkar.PlaceType
import com.salati.app.data.adhkar.SavedPlace
import com.salati.app.data.adhkar.SmartAdhkarSettings
import com.salati.app.di.AppContainer
import com.salati.app.ui.common.SalatiTopBar
import com.salati.app.ui.common.SystemSettingsIntents
import com.salati.app.ui.common.appViewModelFactory
import com.salati.app.ui.common.startSafely
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SmartAdhkarSettingsViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<SmartAdhkarSettings> = container.smartStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, SmartAdhkarSettings())
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    val engine get() = container.smartAdhkar

    fun update(transform: (SmartAdhkarSettings) -> SmartAdhkarSettings) = container.appScope.launch {
        container.smartStore.update(transform)
        container.smartAdhkar.registerGeofences()
        container.scheduleCoordinator.rescheduleAll()
    }

    /** Saves the phone's current position as a place. Home is unique; mosques/markets can be many. */
    fun addPlaceHere(type: PlaceType, name: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val here = runCatching { container.locationRepository.currentDeviceLocation() }.getOrNull()
            _busy.value = false
            if (here == null) { onResult(false); return@launch }
            update { s ->
                val nextId = (s.places.maxOfOrNull { it.id } ?: -1) + 1
                val kept = if (type == PlaceType.HOME) s.places.filter { it.type != PlaceType.HOME } else s.places
                s.copy(places = kept + SavedPlace(nextId, type, name, here.latitude, here.longitude, if (type == PlaceType.MOSQUE) 80f else 120f))
            }
            onResult(true)
        }
    }

    fun removePlace(id: Int) = update { s -> s.copy(places = s.places.filter { it.id != id }) }

    fun test() = viewModelScope.launch { container.smartAdhkar.fire(AdhkarTrigger.LEAVE_HOME) }

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> SmartAdhkarSettingsViewModel(c) }
    }
}

@Composable
fun SmartAdhkarSettingsScreen(
    onBack: () -> Unit,
    viewModel: SmartAdhkarSettingsViewModel = viewModel(factory = SmartAdhkarSettingsViewModel.Factory),
) {
    val context = LocalContext.current
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val fine = remember(refresh) { viewModel.engine.hasFineLocation() }
    val background = remember(refresh) { viewModel.engine.hasBackgroundLocation() }
    val bt = remember(refresh) { viewModel.engine.hasBluetoothConnect() }
    var pickCar by remember { mutableStateOf(false) }
    val failed = stringResource(R.string.location_failed)
    val saved = stringResource(R.string.place_saved)
    val homeName = stringResource(R.string.place_home)
    val mosqueName = stringResource(R.string.place_mosque)
    val marketName = stringResource(R.string.place_market)

    val fineLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (!granted) context.startSafely(SystemSettingsIntents.appDetails(context))
    }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (granted) pickCar = true
    }

    fun placeHere(type: PlaceType, name: String) =
        viewModel.addPlaceHere(type, name) { ok -> Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_SHORT).show() }

    Scaffold(topBar = { SalatiTopBar(stringResource(R.string.smart_adhkar_title), onBack = onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.smart_adhkar_explain), style = MaterialTheme.typography.bodyMedium)

            // Permissions
            PermRow(Icons.Filled.LocationOn, stringResource(R.string.perm_location_precise), fine) {
                fineLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                PermRow(Icons.Filled.LocationOn, stringResource(R.string.perm_location_always), background, enabled = fine) {
                    backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }
            }

            SectionCard {
                SwitchLine(stringResource(R.string.smart_home), s.homeEnabled) { v -> viewModel.update { it.copy(homeEnabled = v) } }
                SwitchLine(stringResource(R.string.smart_mosque), s.mosqueEnabled) { v -> viewModel.update { it.copy(mosqueEnabled = v) } }
                SwitchLine(stringResource(R.string.smart_car), s.carEnabled) { v -> viewModel.update { it.copy(carEnabled = v) } }
                SwitchLine(stringResource(R.string.smart_after_prayer), s.afterPrayerEnabled) { v -> viewModel.update { it.copy(afterPrayerEnabled = v) } }
                SwitchLine(stringResource(R.string.smart_morning_evening), s.morningEveningEnabled) { v -> viewModel.update { it.copy(morningEveningEnabled = v) } }
            }

            Text(stringResource(R.string.my_places), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.my_places_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { placeHere(PlaceType.HOME, homeName) }, enabled = fine && !busy) {
                    Icon(Icons.Filled.Home, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.set_home_here))
                }
                FilledTonalButton(onClick = { placeHere(PlaceType.MOSQUE, mosqueName) }, enabled = fine && !busy) {
                    Icon(Icons.Filled.Mosque, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.add_mosque_here))
                }
            }
            OutlinedButton(onClick = { placeHere(PlaceType.MARKET, marketName) }, enabled = fine && !busy) {
                Icon(Icons.Filled.ShoppingBag, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.add_market_here))
            }
            if (s.places.isNotEmpty()) {
                SectionCard {
                    s.places.forEach { p ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (p.type) { PlaceType.HOME -> Icons.Filled.Home; PlaceType.MOSQUE -> Icons.Filled.Mosque; PlaceType.MARKET -> Icons.Filled.ShoppingBag },
                                null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text("%.5f, %.5f".format(java.util.Locale.US, p.latitude, p.longitude), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.removePlace(p.id) }) { Icon(Icons.Filled.Delete, null) }
                        }
                    }
                }
            }

            Text(stringResource(R.string.my_car), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.my_car_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = {
                if (bt) pickCar = true else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            }) {
                Icon(Icons.Filled.Bluetooth, null); Spacer(Modifier.width(6.dp))
                Text(s.carDeviceName ?: stringResource(R.string.choose_car_bluetooth))
            }

            OutlinedButton(onClick = { viewModel.test() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.smart_test)) }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (pickCar) {
        val devices = remember { bondedDevices(context) }
        AlertDialog(
            onDismissRequest = { pickCar = false },
            title = { Text(stringResource(R.string.choose_car_bluetooth)) },
            text = {
                Column {
                    if (devices.isEmpty()) Text(stringResource(R.string.no_bluetooth_devices))
                    devices.forEach { (name, address) ->
                        Text(name, Modifier.fillMaxWidth().clickable {
                            viewModel.update { it.copy(carDeviceAddress = address, carDeviceName = name, carEnabled = true) }
                            pickCar = false
                        }.padding(vertical = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickCar = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@SuppressLint("MissingPermission")
private fun bondedDevices(context: Context): List<Pair<String, String>> = runCatching {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
    adapter.bondedDevices.map { (it.name ?: it.address) to it.address }.sortedBy { it.first }
}.getOrDefault(emptyList())

@Composable
private fun PermRow(icon: ImageVector, title: String, granted: Boolean, enabled: Boolean = true, onGrant: () -> Unit) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (granted) Text(stringResource(R.string.granted), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            else FilledTonalButton(onClick = onGrant, enabled = enabled) { Text(stringResource(R.string.grant)) }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(vertical = 6.dp)) { content() }
    }
}

@Composable
private fun SwitchLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
