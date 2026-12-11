package com.salati.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salati.app.SalatiApp
import com.salati.app.audio.AdhanPlaybackService
import com.salati.app.di.AppContainer
import com.salati.app.domain.model.AdhanSound
import com.salati.app.domain.model.AppSettings
import com.salati.app.domain.model.City
import com.salati.app.domain.model.LocationSource
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.model.PrayerTimes
import com.salati.app.domain.model.SavedLocation
import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.model.ThemeMode
import com.salati.app.ui.common.appViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class AppLanguage(val tag: String) { SYSTEM(""), ARABIC("ar"), ENGLISH("en") }

sealed interface GpsState {
    data object Idle : GpsState
    data object Locating : GpsState
    data object Failed : GpsState
}

class SettingsViewModel(
    private val container: AppContainer,
    private val app: SalatiApp,
    handle: SavedStateHandle,
) : ViewModel() {

    /** Set when this ViewModel backs the per-prayer screen. */
    val prayer: Prayer? = handle.get<String>("prayer")?.let { runCatching { Prayer.valueOf(it) }.getOrNull() }

    val settings: StateFlow<AppSettings?> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Today's times, used to preview the silent window on the prayer screen. */
    val today: StateFlow<PrayerTimes?> = container.settingsRepository.settings
        .map { s -> s.location?.let { container.getPrayerTimes(s, LocalDate.now(it.zone)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _gps = MutableStateFlow<GpsState>(GpsState.Idle)
    val gps: StateFlow<GpsState> = _gps.asStateFlow()

    val cities: List<City> get() = com.salati.app.data.location.CityCatalog.cities

    fun currentLanguage(): AppLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) return AppLanguage.SYSTEM
        return when (locales[0]?.language) {
            "ar" -> AppLanguage.ARABIC
            "en" -> AppLanguage.ENGLISH
            else -> AppLanguage.SYSTEM
        }
    }

    /** Must be called on the main thread; recreates the activity with the new locale. */
    fun setLanguage(language: AppLanguage) {
        val list = if (language == AppLanguage.SYSTEM) LocaleListCompat.getEmptyLocaleList()
        else LocaleListCompat.forLanguageTags(language.tag)
        AppCompatDelegate.setApplicationLocales(list)
    }

    fun setTheme(mode: ThemeMode) = launch { container.settingsRepository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = launch { container.settingsRepository.setDynamicColor(enabled) }
    fun setHijriOffset(days: Int) = launch { container.settingsRepository.setHijriOffset(days) }
    fun setRamadanIsha(enabled: Boolean) = launch { container.settingsRepository.setRamadanIshaExtension(enabled) }
    fun setSilenceStrategy(strategy: SilenceStrategy) = launch { container.settingsRepository.setSilenceStrategy(strategy) }
    fun setAutoGps(enabled: Boolean) = launch { container.settingsRepository.setAutoUpdateGps(enabled) }

    fun updatePrayerConfig(prayer: Prayer, transform: (PrayerConfig) -> PrayerConfig) = launch {
        val current = container.settingsRepository.current().configFor(prayer)
        container.settingsRepository.setPrayerConfig(prayer, transform(current))
    }

    /** Copies timing and behaviour (not the voice) from [source] to every prayer. */
    fun applyToAll(source: Prayer) = launch {
        val s = container.settingsRepository.current()
        val src = s.configFor(source)
        val updated = Prayer.obligatory.associateWith { p ->
            s.configFor(p).copy(
                adhanMode = src.adhanMode,
                silentEnabled = src.silentEnabled,
                iqamaDelayMinutes = src.iqamaDelayMinutes,
                iqamaReminder = src.iqamaReminder,
                prayerDurationMinutes = src.prayerDurationMinutes,
                preAlertMinutes = src.preAlertMinutes,
            )
        }
        container.settingsRepository.setAllPrayerConfigs(updated)
    }

    fun setCustomAdhan(prayer: Prayer, uri: Uri) = launch {
        val resolver = app.contentResolver
        // Keep read access across reboots; never copy the user's file.
        runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        updatePrayerConfig(prayer) { it.copy(sound = AdhanSound(bundledId = null, customUri = uri.toString(), customName = name)) }
    }

    fun previewAdhan(sound: AdhanSound) = AdhanPlaybackService.preview(app, sound)
    fun stopPreview() = AdhanPlaybackService.stop(app)

    fun useGps() = launch {
        _gps.value = GpsState.Locating
        val location = runCatching { container.locationRepository.currentDeviceLocation() }.getOrNull()
        if (location == null) {
            _gps.value = GpsState.Failed
        } else {
            container.settingsRepository.setLocation(location)
            _gps.value = GpsState.Idle
        }
    }

    // Location writes use the app scope: the screen closes right after choosing.
    fun chooseCity(city: City) = app.appScope.launch {
        container.settingsRepository.setLocation(
            SavedLocation(city.nameEnglish, city.nameArabic, city.latitude, city.longitude, city.zoneId, LocationSource.CITY),
        )
    }

    /** @return false if the coordinates are invalid. */
    fun setManual(name: String, lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
        app.appScope.launch {
            container.settingsRepository.setLocation(
                SavedLocation(
                    name = name.ifBlank { "%.4f, %.4f".format(java.util.Locale.US, lat, lng) },
                    latitude = lat,
                    longitude = lng,
                    zoneId = java.time.ZoneId.systemDefault().id,
                    source = LocationSource.MANUAL,
                ),
            )
        }
        return true
    }

    private fun launch(block: suspend () -> Unit) = viewModelScope.launch { block() }

    companion object {
        val Factory = appViewModelFactory { c, app, handle -> SettingsViewModel(c, app, handle) }
    }
}
