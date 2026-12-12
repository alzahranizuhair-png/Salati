package com.salati.app

import android.app.Application
import com.salati.app.data.importer.ContentImportWorker
import com.salati.app.di.AppContainer
import com.salati.app.scheduling.RescheduleWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SalatiApp : Application() {

    lateinit var container: AppContainer
        private set

    /** Application-lifetime scope for fire-and-forget work such as rescheduling. */
    val appScope: CoroutineScope get() = container.appScope

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifications.createChannels()
        ContentImportWorker.enqueue(this)
        RescheduleWorker.enqueuePeriodic(this)
        observeSchedulingInputs()
        appScope.launch { runCatching { container.smartAdhkar.registerGeofences() } }
    }

    /**
     * Rebuilds alarms whenever anything that affects them changes (location, prayer
     * configuration, Ramadan rule, Hijri offset, silencing method). Also runs once at start.
     */
    private fun observeSchedulingInputs() {
        appScope.launch {
            container.settingsRepository.settings
                .map { listOf(it.location, it.prayerConfigs, it.ramadanIshaExtension, it.hijriOffsetDays, it.silenceStrategy) }
                .distinctUntilChanged()
                .collect { runCatching { container.scheduleCoordinator.rescheduleAll() } }
        }
    }
}
