package com.salati.app.di

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.salati.app.audio.QuranAudioCache
import com.salati.app.audio.QuranPlayerController
import com.salati.app.data.db.SalatiDatabase
import com.salati.app.data.importer.ContentImporter
import com.salati.app.data.importer.ContentReadiness
import com.salati.app.data.location.LocationRepositoryImpl
import com.salati.app.data.repository.HadithRepositoryImpl
import com.salati.app.data.repository.QuranRepositoryImpl
import com.salati.app.data.settings.RuntimeStateStore
import com.salati.app.data.settings.SettingsDataStore
import com.salati.app.domain.repository.HadithRepository
import com.salati.app.domain.repository.QuranRepository
import com.salati.app.domain.repository.SettingsRepository
import com.salati.app.domain.usecase.GetPrayerTimesUseCase
import com.salati.app.notifications.NotificationHelper
import com.salati.app.scheduling.PrayerAlarmScheduler
import com.salati.app.scheduling.PrayerScheduleCoordinator
import com.salati.app.sound.SoundModeController
import java.util.Locale

/**
 * Manual dependency injection: one place that wires the object graph. Kept deliberately
 * simple (no DI framework) so the dependency graph is easy to read and test.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    /** Application-lifetime scope for work that must outlive a screen (writes, rescheduling). */
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)

    val settingsRepository: SettingsRepository by lazy { SettingsDataStore(appContext) }
    val runtimeState: RuntimeStateStore by lazy { RuntimeStateStore(appContext) }
    val database: SalatiDatabase by lazy { SalatiDatabase.create(appContext) }

    val quranRepository: QuranRepository by lazy { QuranRepositoryImpl(database.quranDao(), this::isArabicUi) }
    val hadithRepository: HadithRepository by lazy { HadithRepositoryImpl(database.hadithDao()) }
    val locationRepository: LocationRepositoryImpl by lazy { LocationRepositoryImpl(appContext) }
    val contentImporter: ContentImporter by lazy { ContentImporter(appContext, database, runtimeState) }
    val contentReadiness: ContentReadiness by lazy { ContentReadiness(appContext, runtimeState) }

    val getPrayerTimes: GetPrayerTimesUseCase by lazy { GetPrayerTimesUseCase() }
    val notifications: NotificationHelper by lazy { NotificationHelper(appContext) }
    val soundController: SoundModeController by lazy { SoundModeController(appContext, runtimeState) }
    val alarmScheduler: PrayerAlarmScheduler by lazy { PrayerAlarmScheduler(appContext) }
    val scheduleCoordinator: PrayerScheduleCoordinator by lazy {
        PrayerScheduleCoordinator(
            settingsRepository, runtimeState, alarmScheduler, soundController, notifications, getPrayerTimes,
            afterPrayerAdhkarEnabled = { smartStore.current().let { it.afterPrayerEnabled || it.morningEveningEnabled } },
        )
    }

    val mushafRepository by lazy { com.salati.app.data.mushaf.MushafRepository(appContext) }
    val mushafState by lazy { com.salati.app.data.mushaf.MushafStateStore(appContext) }
    val ibnKathir by lazy { com.salati.app.data.mushaf.TafsirIbnKathirRepository(appContext) }

    val adhkarRepository by lazy { com.salati.app.data.adhkar.AdhkarRepository(appContext) }
    val smartStore by lazy { com.salati.app.data.adhkar.SmartAdhkarStore(appContext) }
    val smartAdhkar by lazy {
        com.salati.app.smart.SmartAdhkarEngine(appContext, smartStore, adhkarRepository, notifications, runtimeState, settingsRepository, getPrayerTimes)
    }

    val hifzStore by lazy { com.salati.app.data.hifz.HifzStore(appContext) }
    val voskModels by lazy { com.salati.app.speech.VoskModelManager(appContext) }

    val quranAudioCache: QuranAudioCache by lazy { QuranAudioCache(appContext) }
    val quranPlayer: QuranPlayerController by lazy { QuranPlayerController(appContext) }

    fun isArabicUi(): Boolean {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val locale = if (!appLocales.isEmpty) appLocales[0] else Locale.getDefault()
        return locale?.language == "ar"
    }
}
