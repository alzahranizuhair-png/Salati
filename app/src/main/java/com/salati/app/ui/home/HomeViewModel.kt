package com.salati.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.salati.app.data.importer.ContentState
import com.salati.app.di.AppContainer
import com.salati.app.domain.calc.HijriCalendar
import com.salati.app.domain.calc.HijriDate
import com.salati.app.domain.model.AppSettings
import com.salati.app.domain.model.Hadith
import com.salati.app.domain.model.LocationSource
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.model.PrayerTimes
import com.salati.app.domain.schedule.PrayerEventPlanner
import com.salati.app.domain.sound.SilenceSession
import com.salati.app.ui.common.appViewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class PrayerRow(
    val prayer: Prayer,
    val time: Instant,
    val config: PrayerConfig?,
    val isNext: Boolean,
    val isFriday: Boolean,
)

data class HomeUiState(
    val loading: Boolean = true,
    val settings: AppSettings? = null,
    val zone: ZoneId = ZoneId.systemDefault(),
    val rows: List<PrayerRow> = emptyList(),
    val days: List<PrayerTimes> = emptyList(),
    val hijri: HijriDate? = null,
    val silence: SilenceSession? = null,
) {
    val needsLocation: Boolean get() = !loading && settings?.location == null
}

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    /** Ticks at each minute boundary so the list and "next prayer" roll over on time. */
    private val minuteTicker = flow {
        while (true) {
            emit(LocalDate.now())
            val now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 50)
        }
    }

    val state: StateFlow<HomeUiState> = combine(
        container.settingsRepository.settings,
        container.runtimeState.silenceSession,
        minuteTicker,
    ) { settings, silence, _ -> build(settings, silence) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    private val _hadith = MutableStateFlow<Hadith?>(null)
    val hadithOfTheDay: StateFlow<Hadith?> = _hadith

    init {
        viewModelScope.launch {
            container.contentReadiness.state.filter { it == ContentState.Ready }.first()
            _hadith.value = container.hadithRepository.hadithOfTheDay(LocalDate.now().toEpochDay())
        }
        refreshGpsIfNeeded()
    }

    private fun build(settings: AppSettings, silence: SilenceSession?): HomeUiState {
        val location = settings.location ?: return HomeUiState(loading = false, settings = settings, silence = silence)
        val zone = location.zone
        val today = LocalDate.now(zone)
        val days = container.getPrayerTimes.todayAndTomorrow(settings, today)
        val now = Instant.now()
        val next = PrayerEventPlanner.nextPrayer(days, now)
        // Show today's list until Isha has passed, then tomorrow's.
        val shown = days.firstOrNull { d -> d[Prayer.ISHA].isAfter(now) } ?: days.last()
        val friday = shown.date.dayOfWeek == DayOfWeek.FRIDAY
        val rows = Prayer.entries.map { p ->
            PrayerRow(
                prayer = p,
                time = shown[p],
                config = if (p.isObligatory) settings.configFor(p) else null,
                isNext = next != null && next.first == p && next.second == shown[p],
                isFriday = friday && p == Prayer.DHUHR,
            )
        }
        return HomeUiState(
            loading = false,
            settings = settings,
            zone = zone,
            rows = rows,
            days = days,
            hijri = HijriCalendar.fromGregorian(today, settings.hijriOffsetDays),
            silence = silence,
        )
    }

    /** Keeps an automatic GPS location fresh when the user opens the app (foreground only). */
    private fun refreshGpsIfNeeded() {
        viewModelScope.launch {
            val settings = container.settingsRepository.current()
            val loc = settings.location ?: return@launch
            if (loc.source != LocationSource.GPS || !settings.autoUpdateGps) return@launch
            if (!container.locationRepository.hasPermission()) return@launch
            val fresh = runCatching { container.locationRepository.currentDeviceLocation() }.getOrNull() ?: return@launch
            val movedKm = distanceKm(loc.latitude, loc.longitude, fresh.latitude, fresh.longitude)
            if (movedKm > 3.0 || fresh.zoneId != loc.zoneId) container.settingsRepository.setLocation(fresh)
        }
    }

    fun restoreSoundNow() {
        viewModelScope.launch {
            container.soundController.restore()
            container.notifications.cancelSilentActive()
            container.alarmScheduler.cancelRestore()
        }
    }

    private fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2).let { it * it }
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)))
    }

    companion object {
        val Factory = appViewModelFactory { c, _, _ -> HomeViewModel(c) }
    }
}
