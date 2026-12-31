package com.salik.agent.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Persists the latest Gemini Live session resumption handle so reconnects
 * across network blips or GoAway signals continue the conversation seamlessly.
 * Cleared on explicit user Stop.
 */
class LiveSessionStore(
    private val dataStore: DataStore<Preferences>
) {
    private val handleKey = stringPreferencesKey("live_resumption_handle")

    suspend fun getHandle(): String? {
        return dataStore.data.map { it[handleKey] }.first()?.takeIf { it.isNotBlank() }
    }

    suspend fun saveHandle(handle: String) {
        if (handle.isBlank()) return
        dataStore.edit { prefs ->
            prefs[handleKey] = handle
        }
    }

    suspend fun clearHandle() {
        dataStore.edit { prefs ->
            prefs.remove(handleKey)
        }
    }
}
