package com.salik.agent.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

val Context.salikSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "salik_settings"
)

val Context.salikKeyVaultDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "salik_key_vault"
)
