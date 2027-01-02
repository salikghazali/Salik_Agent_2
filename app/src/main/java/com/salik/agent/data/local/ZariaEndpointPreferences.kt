package com.salik.agent.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.remote.ZariaEndpointConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

data class ZariaEndpointSummary(
    val cloudBaseUrl: String = "",
    val webhookUrl: String = "",
    val hasApiToken: Boolean = false,
    val hasWebhookSecret: Boolean = false
)

/**
 * Stores Zaria HTTPS endpoint URLs in settings DataStore and stores Bearer tokens /
 * webhook HMAC secrets strictly encrypted via [CipherEngine] in the key-vault DataStore.
 */
class ZariaEndpointPreferences(
    private val settingsDataStore: DataStore<Preferences>,
    private val vaultDataStore: DataStore<Preferences>,
    private val cipherEngine: CipherEngine
) {
    private object Keys {
        val CLOUD_BASE_URL = stringPreferencesKey("zaria_cloud_base_url")
        val WEBHOOK_URL = stringPreferencesKey("zaria_webhook_url")
        val ENCRYPTED_API_TOKEN = stringPreferencesKey("zaria_encrypted_api_token")
        val ENCRYPTED_WEBHOOK_SECRET = stringPreferencesKey("zaria_encrypted_webhook_secret")
    }

    val summaryFlow: Flow<ZariaEndpointSummary> = combine(
        settingsDataStore.data,
        vaultDataStore.data
    ) { prefs, vault ->
        ZariaEndpointSummary(
            cloudBaseUrl = prefs[Keys.CLOUD_BASE_URL].orEmpty(),
            webhookUrl = prefs[Keys.WEBHOOK_URL].orEmpty(),
            hasApiToken = !vault[Keys.ENCRYPTED_API_TOKEN].isNullOrBlank(),
            hasWebhookSecret = !vault[Keys.ENCRYPTED_WEBHOOK_SECRET].isNullOrBlank()
        )
    }

    suspend fun saveEndpoints(cloudBaseUrl: String, webhookUrl: String) {
        settingsDataStore.edit { prefs ->
            prefs[Keys.CLOUD_BASE_URL] = cloudBaseUrl.trim()
            prefs[Keys.WEBHOOK_URL] = webhookUrl.trim()
        }
    }

    suspend fun saveSecrets(apiToken: String?, webhookSecret: String?) {
        vaultDataStore.edit { prefs ->
            apiToken?.let { token ->
                val clean = token.trim()
                if (clean.isEmpty()) prefs.remove(Keys.ENCRYPTED_API_TOKEN)
                else prefs[Keys.ENCRYPTED_API_TOKEN] = cipherEngine.encrypt(clean)
            }
            webhookSecret?.let { secret ->
                val clean = secret.trim()
                if (clean.isEmpty()) prefs.remove(Keys.ENCRYPTED_WEBHOOK_SECRET)
                else prefs[Keys.ENCRYPTED_WEBHOOK_SECRET] = cipherEngine.encrypt(clean)
            }
        }
    }

    suspend fun loadConfig(): ZariaEndpointConfig {
        val settings = settingsDataStore.data.first()
        val vault = vaultDataStore.data.first()
        val token = vault[Keys.ENCRYPTED_API_TOKEN]
            ?.let { enc -> runCatching { cipherEngine.decrypt(enc) }.getOrNull() }
            .orEmpty()
        val secret = vault[Keys.ENCRYPTED_WEBHOOK_SECRET]
            ?.let { enc -> runCatching { cipherEngine.decrypt(enc) }.getOrNull() }
            .orEmpty()
        return ZariaEndpointConfig(
            cloudBaseUrl = settings[Keys.CLOUD_BASE_URL].orEmpty(),
            webhookUrl = settings[Keys.WEBHOOK_URL].orEmpty(),
            apiToken = token,
            webhookSecret = secret
        )
    }

    suspend fun clearAll() {
        settingsDataStore.edit { prefs ->
            prefs.remove(Keys.CLOUD_BASE_URL)
            prefs.remove(Keys.WEBHOOK_URL)
        }
        vaultDataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_API_TOKEN)
            prefs.remove(Keys.ENCRYPTED_WEBHOOK_SECRET)
        }
    }
}
