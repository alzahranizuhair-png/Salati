package com.salati.app.domain.repository

import com.salati.app.domain.model.AppSettings
import com.salati.app.domain.model.Ayah
import com.salati.app.domain.model.AyahSearchResult
import com.salati.app.domain.model.City
import com.salati.app.domain.model.Hadith
import com.salati.app.domain.model.HadithBook
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.model.SavedLocation
import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.model.Surah
import com.salati.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun current(): AppSettings
    suspend fun setLocation(location: SavedLocation)
    suspend fun setAutoUpdateGps(enabled: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setHijriOffset(days: Int)
    suspend fun setRamadanIshaExtension(enabled: Boolean)
    suspend fun setSilenceStrategy(strategy: SilenceStrategy)
    suspend fun setPrayerConfig(prayer: Prayer, config: PrayerConfig)
    suspend fun setAllPrayerConfigs(configs: Map<Prayer, PrayerConfig>)
    suspend fun setReaderFontSize(sp: Float)
    suspend fun setReaderTextColor(argb: Long)
    suspend fun setReaderShowTranslation(show: Boolean)
    suspend fun setReciter(id: String)
    suspend fun setLastRead(surah: Int, ayah: Int)
}

interface QuranRepository {
    fun surahs(): Flow<List<Surah>>
    fun ayahs(surah: Int): Flow<List<Ayah>>
    suspend fun ayah(surah: Int, ayah: Int): Ayah?
    fun bookmarks(): Flow<List<Ayah>>
    suspend fun toggleBookmark(ayah: Ayah)
    suspend fun search(query: String, limit: Int = 100): List<AyahSearchResult>
}

interface HadithRepository {
    fun books(): Flow<List<HadithBook>>
    fun hadiths(bookId: Int): Flow<List<Hadith>>
    fun favorites(): Flow<List<Hadith>>
    suspend fun setFavorite(id: Int, favorite: Boolean)
    suspend fun search(query: String, limit: Int = 100): List<Hadith>
    suspend fun hadithOfTheDay(epochDay: Long): Hadith?
}

interface LocationRepository {
    /** One-shot current location from the device, or null if unavailable. */
    suspend fun currentDeviceLocation(): SavedLocation?
    suspend fun cities(): List<City>
}
