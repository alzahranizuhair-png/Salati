package com.salati.app.data.adhkar

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.smartStore: DataStore<Preferences> by preferencesDataStore(name = "smart_adhkar")

@Serializable
enum class PlaceType { HOME, MOSQUE, MARKET }

@Serializable
data class SavedPlace(
    val id: Int,
    val type: PlaceType,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 120f,
)

@Serializable
data class SmartAdhkarSettings(
    val homeEnabled: Boolean = true,
    val mosqueEnabled: Boolean = true,
    val carEnabled: Boolean = true,
    val afterPrayerEnabled: Boolean = true,
    val morningEveningEnabled: Boolean = true,
    val places: List<SavedPlace> = emptyList(),
    /** Bluetooth MAC of the car stereo / hands-free; null = car trigger off. */
    val carDeviceAddress: String? = null,
    val carDeviceName: String? = null,
)

@Serializable
data class LastTrigger(val trigger: AdhkarTrigger, val atMillis: Long)

class SmartAdhkarStore(context: Context) {
    private val store = context.applicationContext.smartStore
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    val settings: Flow<SmartAdhkarSettings> = store.data.map { prefs ->
        prefs[SETTINGS]?.let { runCatching { json.decodeFromString(SmartAdhkarSettings.serializer(), it) }.getOrNull() }
            ?: SmartAdhkarSettings()
    }

    suspend fun current(): SmartAdhkarSettings = settings.first()

    suspend fun update(transform: (SmartAdhkarSettings) -> SmartAdhkarSettings) {
        store.edit { prefs ->
            val cur = prefs[SETTINGS]?.let { runCatching { json.decodeFromString(SmartAdhkarSettings.serializer(), it) }.getOrNull() }
                ?: SmartAdhkarSettings()
            prefs[SETTINGS] = json.encodeToString(SmartAdhkarSettings.serializer(), transform(cur))
        }
    }

    /** The most recent automatic trigger, shown as a banner at the top of the Adhkar tab. */
    val lastTrigger: Flow<LastTrigger?> = store.data.map { prefs ->
        prefs[LAST]?.let { runCatching { json.decodeFromString(LastTrigger.serializer(), it) }.getOrNull() }
    }

    suspend fun setLastTrigger(t: LastTrigger) {
        store.edit { it[LAST] = json.encodeToString(LastTrigger.serializer(), t) }
    }

    /** Per-trigger cooldown so GPS jitter at the door doesn't fire the same adhkar repeatedly. */
    suspend fun tryConsumeCooldown(key: String, cooldownMillis: Long): Boolean {
        val now = System.currentTimeMillis()
        var allowed = false
        store.edit { prefs ->
            val k = stringPreferencesKey("cd_$key")
            val last = prefs[k]?.toLongOrNull() ?: 0L
            if (now - last >= cooldownMillis) {
                prefs[k] = now.toString()
                allowed = true
            }
        }
        return allowed
    }

    private companion object {
        val SETTINGS = stringPreferencesKey("settings")
        val LAST = stringPreferencesKey("last_trigger")
    }
}
