package com.salati.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.salati.app.domain.model.AppSettings
import com.salati.app.domain.model.Prayer
import com.salati.app.domain.model.PrayerConfig
import com.salati.app.domain.model.QuranReaderPrefs
import com.salati.app.domain.model.SavedLocation
import com.salati.app.domain.model.SilenceStrategy
import com.salati.app.domain.model.ThemeMode
import com.salati.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsDataStore(context: Context) : SettingsRepository {

    private val store = context.applicationContext.settingsStore

    override val settings: Flow<AppSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toSettings() }

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun setLocation(location: SavedLocation) {
        store.edit { it[Keys.LOCATION] = json.encodeToString(SavedLocation.serializer(), location) }
    }

    override suspend fun setAutoUpdateGps(enabled: Boolean) { store.edit { it[Keys.AUTO_GPS] = enabled } }
    override suspend fun setThemeMode(mode: ThemeMode) { store.edit { it[Keys.THEME] = mode.name } }
    override suspend fun setDynamicColor(enabled: Boolean) { store.edit { it[Keys.DYNAMIC_COLOR] = enabled } }
    override suspend fun setHijriOffset(days: Int) { store.edit { it[Keys.HIJRI_OFFSET] = days.coerceIn(-2, 2) } }
    override suspend fun setRamadanIshaExtension(enabled: Boolean) { store.edit { it[Keys.RAMADAN_ISHA] = enabled } }
    override suspend fun setSilenceStrategy(strategy: SilenceStrategy) { store.edit { it[Keys.SILENCE] = strategy.name } }

    override suspend fun setPrayerConfig(prayer: Prayer, config: PrayerConfig) {
        store.edit { prefs ->
            val current = decodeConfigs(prefs[Keys.PRAYER_CONFIGS]).toMutableMap()
            current[prayer] = config.sanitized()
            prefs[Keys.PRAYER_CONFIGS] = encodeConfigs(current)
        }
    }

    override suspend fun setAllPrayerConfigs(configs: Map<Prayer, PrayerConfig>) {
        store.edit { it[Keys.PRAYER_CONFIGS] = encodeConfigs(configs.mapValues { (_, c) -> c.sanitized() }) }
    }

    override suspend fun setReaderFontSize(sp: Float) { store.edit { it[Keys.READER_FONT] = sp.coerceIn(16f, 56f) } }
    override suspend fun setReaderTextColor(argb: Long) { store.edit { it[Keys.READER_COLOR] = argb } }
    override suspend fun setReaderShowTranslation(show: Boolean) { store.edit { it[Keys.READER_TRANSLATION] = show } }
    override suspend fun setReciter(id: String) { store.edit { it[Keys.RECITER] = id } }

    override suspend fun setLastRead(surah: Int, ayah: Int) {
        store.edit {
            it[Keys.LAST_SURAH] = surah
            it[Keys.LAST_AYAH] = ayah
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            location = this[Keys.LOCATION]?.let { raw ->
                runCatching { json.decodeFromString(SavedLocation.serializer(), raw) }.getOrNull()
            },
            autoUpdateGps = this[Keys.AUTO_GPS] ?: defaults.autoUpdateGps,
            themeMode = enumOrDefault(this[Keys.THEME], defaults.themeMode),
            dynamicColor = this[Keys.DYNAMIC_COLOR] ?: defaults.dynamicColor,
            hijriOffsetDays = this[Keys.HIJRI_OFFSET] ?: defaults.hijriOffsetDays,
            ramadanIshaExtension = this[Keys.RAMADAN_ISHA] ?: defaults.ramadanIshaExtension,
            silenceStrategy = enumOrDefault(this[Keys.SILENCE], defaults.silenceStrategy),
            prayerConfigs = decodeConfigs(this[Keys.PRAYER_CONFIGS]),
            reader = QuranReaderPrefs(
                fontSizeSp = this[Keys.READER_FONT] ?: defaults.reader.fontSizeSp,
                textColorArgb = this[Keys.READER_COLOR] ?: defaults.reader.textColorArgb,
                showTranslation = this[Keys.READER_TRANSLATION] ?: defaults.reader.showTranslation,
                reciterId = this[Keys.RECITER] ?: defaults.reader.reciterId,
                lastReadSurah = this[Keys.LAST_SURAH] ?: 0,
                lastReadAyah = this[Keys.LAST_AYAH] ?: 0,
            ),
        )
    }

    private object Keys {
        val LOCATION = stringPreferencesKey("location")
        val AUTO_GPS = booleanPreferencesKey("auto_gps")
        val THEME = stringPreferencesKey("theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HIJRI_OFFSET = intPreferencesKey("hijri_offset")
        val RAMADAN_ISHA = booleanPreferencesKey("ramadan_isha")
        val SILENCE = stringPreferencesKey("silence_strategy")
        val PRAYER_CONFIGS = stringPreferencesKey("prayer_configs")
        val READER_FONT = floatPreferencesKey("reader_font")
        val READER_COLOR = longPreferencesKey("reader_color")
        val READER_TRANSLATION = booleanPreferencesKey("reader_translation")
        val RECITER = stringPreferencesKey("reciter")
        val LAST_SURAH = intPreferencesKey("last_surah")
        val LAST_AYAH = intPreferencesKey("last_ayah")
    }

    companion object {
        internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        internal fun encodeConfigs(configs: Map<Prayer, PrayerConfig>): String =
            json.encodeToString(ConfigMap.serializer(), ConfigMap(configs.mapKeys { it.key.name }))

        /** Missing or corrupt entries fall back to defaults per prayer. */
        internal fun decodeConfigs(raw: String?): Map<Prayer, PrayerConfig> {
            val stored = raw?.let { runCatching { json.decodeFromString(ConfigMap.serializer(), it).items }.getOrNull() }
                ?: emptyMap()
            return Prayer.obligatory.associateWith { p -> stored[p.name]?.sanitized() ?: PrayerConfig.defaultFor(p) }
        }

        private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
            name?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
    }
}

@kotlinx.serialization.Serializable
internal data class ConfigMap(val items: Map<String, PrayerConfig>)
