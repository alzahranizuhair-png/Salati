package com.salati.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.salati.app.domain.sound.SilenceSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.runtimeStore: DataStore<Preferences> by preferencesDataStore(name = "runtime_state")

/** Device-local runtime state (not user preferences): the active silence session and content import status. */
class RuntimeStateStore(context: Context) {

    private val store = context.applicationContext.runtimeStore

    val silenceSession: Flow<SilenceSession?> = store.data.map { prefs ->
        prefs[SESSION]?.let { raw ->
            runCatching { SettingsDataStore.json.decodeFromString(SilenceSession.serializer(), raw) }.getOrNull()
        }
    }

    suspend fun currentSession(): SilenceSession? = silenceSession.first()

    suspend fun saveSession(session: SilenceSession) {
        store.edit { it[SESSION] = SettingsDataStore.json.encodeToString(SilenceSession.serializer(), session) }
    }

    suspend fun clearSession() {
        store.edit { it.remove(SESSION) }
    }

    val importedContentVersion: Flow<Int> = store.data.map { it[CONTENT_VERSION] ?: 0 }

    suspend fun setImportedContentVersion(version: Int) {
        store.edit { it[CONTENT_VERSION] = version }
    }

    suspend fun zenRuleId(): String? = store.data.first()[ZEN_RULE_ID]

    suspend fun setZenRuleId(id: String?) {
        store.edit { if (id == null) it.remove(ZEN_RULE_ID) else it[ZEN_RULE_ID] = id }
    }

    /** Small rolling diagnostics log (newest first), shown in the diagnostics screen. */
    val eventLog: Flow<List<String>> = store.data.map { prefs ->
        prefs[EVENT_LOG]?.split(LOG_SEPARATOR)?.filter { it.isNotBlank() } ?: emptyList()
    }

    suspend fun log(message: String) {
        val stamp = java.time.LocalDateTime.now().withNano(0).toString().replace('T', ' ')
        store.edit { prefs ->
            val existing = prefs[EVENT_LOG]?.split(LOG_SEPARATOR)?.filter { it.isNotBlank() } ?: emptyList()
            prefs[EVENT_LOG] = (listOf("$stamp  $message") + existing).take(MAX_LOG).joinToString(LOG_SEPARATOR)
        }
    }

    suspend fun clearLog() {
        store.edit { it.remove(EVENT_LOG) }
    }

    val onboardingDone: Flow<Boolean> = store.data.map { it[ONBOARDING_DONE] ?: false }

    suspend fun setOnboardingDone(done: Boolean) {
        store.edit { it[ONBOARDING_DONE] = done }
    }

    private companion object {
        val EVENT_LOG = stringPreferencesKey("event_log")
        val ONBOARDING_DONE = androidx.datastore.preferences.core.booleanPreferencesKey("onboarding_done")
        const val LOG_SEPARATOR = "\u001E"
        const val MAX_LOG = 80
        val SESSION = stringPreferencesKey("silence_session")
        val CONTENT_VERSION = intPreferencesKey("content_version")
        val ZEN_RULE_ID = stringPreferencesKey("zen_rule_id")
    }
}
