package com.salik.agent.service.alwayson

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

data class AgentHealthSnapshot(
    val serviceAlive: Boolean = false,
    val lastHeartbeatMs: Long = 0L,
    val lastJobSummary: String = "",
    val lastError: String = "",
    val companionHttpsUrl: String = "",
    val companionStatus: String = "Not configured"
)

/**
 * Persists REAL heartbeat and job timestamps for the Always-On specialUse service.
 * Never fabricates heartbeat timestamps.
 */
class AgentHealthStore(
    private val dataStore: DataStore<Preferences>
) {
    private val aliveFlow = MutableStateFlow(false)
    val isServiceAlive: StateFlow<Boolean> = aliveFlow.asStateFlow()

    val healthFlow: Flow<AgentHealthSnapshot> = dataStore.data.map { prefs ->
        val url = prefs[KEY_COMPANION_URL].orEmpty()
        AgentHealthSnapshot(
            serviceAlive = aliveFlow.value || (prefs[KEY_LAST_ALIVE] ?: false),
            lastHeartbeatMs = prefs[KEY_LAST_HEARTBEAT] ?: 0L,
            lastJobSummary = prefs[KEY_LAST_JOB].orEmpty(),
            lastError = prefs[KEY_LAST_ERROR].orEmpty(),
            companionHttpsUrl = url,
            companionStatus = prefs[KEY_COMPANION_STATUS].orEmpty().ifBlank {
                if (url.isBlank()) "Not configured" else "Untested"
            }
        )
    }

    suspend fun recordHeartbeat(alive: Boolean) {
        aliveFlow.value = alive
        dataStore.edit { prefs ->
            prefs[KEY_LAST_ALIVE] = alive
            if (alive) prefs[KEY_LAST_HEARTBEAT] = System.currentTimeMillis()
        }
    }

    suspend fun recordJob(summary: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_JOB] = summary.take(200)
            prefs[KEY_LAST_HEARTBEAT] = System.currentTimeMillis()
        }
    }

    suspend fun recordError(error: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_ERROR] = error.take(240)
        }
    }

    suspend fun saveCompanionUrl(url: String, status: String) {
        dataStore.edit { prefs ->
            prefs[KEY_COMPANION_URL] = url.trim()
            prefs[KEY_COMPANION_STATUS] = status
        }
    }

    companion object {
        private val KEY_LAST_ALIVE = booleanPreferencesKey("always_on_alive")
        private val KEY_LAST_HEARTBEAT = longPreferencesKey("always_on_heartbeat_ms")
        private val KEY_LAST_JOB = stringPreferencesKey("always_on_last_job")
        private val KEY_LAST_ERROR = stringPreferencesKey("always_on_last_error")
        private val KEY_COMPANION_URL = stringPreferencesKey("companion_https_url")
        private val KEY_COMPANION_STATUS = stringPreferencesKey("companion_status")
    }
}
