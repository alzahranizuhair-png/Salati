package com.salati.app.data.mushaf

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.mushafStore: DataStore<Preferences> by preferencesDataStore(name = "mushaf_state")

/** Coloured ribbons like a physical mushaf: daily reading, memorisation, revision. */
@Serializable
enum class MarkerKind { READING, HIFZ, REVIEW }

@Serializable
data class MushafMarker(val kind: MarkerKind, val surah: Int, val ayah: Int, val page: Int, val updatedAt: Long)

class MushafStateStore(context: Context) {
    private val store = context.applicationContext.mushafStore
    private val json = Json { ignoreUnknownKeys = true }
    private val listSerializer = ListSerializer(MushafMarker.serializer())

    val lastPage: Flow<Int> = store.data.map { it[LAST_PAGE] ?: 1 }

    val markers: Flow<List<MushafMarker>> = store.data.map { prefs ->
        prefs[MARKERS]?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() } ?: emptyList()
    }

    suspend fun setLastPage(page: Int) {
        store.edit { it[LAST_PAGE] = page.coerceIn(1, MushafRepository.PAGE_COUNT) }
    }

    /** One ribbon per kind: setting it again moves it ("وصلت هنا"). */
    suspend fun setMarker(marker: MushafMarker) {
        store.edit { prefs ->
            val current = prefs[MARKERS]?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() } ?: emptyList()
            prefs[MARKERS] = json.encodeToString(listSerializer, current.filter { it.kind != marker.kind } + marker)
        }
    }

    suspend fun removeMarker(kind: MarkerKind) {
        store.edit { prefs ->
            val current = prefs[MARKERS]?.let { runCatching { json.decodeFromString(listSerializer, it) }.getOrNull() } ?: emptyList()
            prefs[MARKERS] = json.encodeToString(listSerializer, current.filter { it.kind != kind })
        }
    }

    private companion object {
        val LAST_PAGE = intPreferencesKey("last_page")
        val MARKERS = stringPreferencesKey("markers")
    }
}
