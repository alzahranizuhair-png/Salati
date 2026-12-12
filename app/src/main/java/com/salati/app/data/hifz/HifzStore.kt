package com.salati.app.data.hifz

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.hifzStore: DataStore<Preferences> by preferencesDataStore(name = "hifz")

/** Memorisation progress: best recitation score (0–100) per ayah, plus the last practised range. */
class HifzStore(context: Context) {
    private val store = context.applicationContext.hifzStore
    private val json = Json
    private val mapSerializer = MapSerializer(Int.serializer(), Int.serializer())

    val scores: Flow<Map<Int, Int>> = store.data.map { prefs ->
        prefs[SCORES]?.let { runCatching { json.decodeFromString(mapSerializer, it) }.getOrNull() } ?: emptyMap()
    }

    val lastRange: Flow<Triple<Int, Int, Int>> = store.data.map {
        Triple(it[SURAH] ?: 1, it[FROM] ?: 1, it[TO] ?: 7)
    }

    suspend fun saveRange(surah: Int, from: Int, to: Int) {
        store.edit {
            it[SURAH] = surah
            it[FROM] = from
            it[TO] = to
        }
    }

    /** Keeps the best score for the ayah. */
    suspend fun recordScore(surah: Int, ayah: Int, score: Int) {
        store.edit { prefs ->
            val cur = prefs[SCORES]?.let { runCatching { json.decodeFromString(mapSerializer, it) }.getOrNull() } ?: emptyMap()
            val key = surah * 1000 + ayah
            if (score > (cur[key] ?: -1)) prefs[SCORES] = json.encodeToString(mapSerializer, cur + (key to score))
        }
    }

    private companion object {
        val SCORES = stringPreferencesKey("scores")
        val SURAH = intPreferencesKey("surah")
        val FROM = intPreferencesKey("from")
        val TO = intPreferencesKey("to")
    }
}
