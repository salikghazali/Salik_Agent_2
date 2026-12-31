package com.salik.agent.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.remote.ServicesCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/**
 * Metadata for an owner-added AI provider stored in DataStore.
 * API keys are encrypted separately with [CipherEngine] (AndroidKeyStore AES-256-GCM)
 * and never serialized in plaintext.
 */
data class ConfiguredService(
    val providerId: String,
    val customBaseUrl: String = "",
    val selectedModelId: String = "",
    val encryptedApiKey: String = "",
    val isVerified: Boolean = false,
    val lastVerifiedMs: Long = 0L,
    val lastError: String = "",
    val availableModels: List<String> = emptyList(),
    val enabled: Boolean = true
) {
    val hasKey: Boolean get() = encryptedApiKey.isNotBlank()

    fun effectiveBaseUrl(): String {
        val spec = ServicesCatalog.findById(providerId) ?: return customBaseUrl
        return customBaseUrl.trim().ifBlank { spec.defaultBaseUrl }
    }

    fun effectiveModelId(): String {
        val spec = ServicesCatalog.findById(providerId) ?: return selectedModelId
        return selectedModelId.trim().ifBlank { spec.defaultModelId }
    }
}

data class ServicesState(
    val services: List<ConfiguredService> = emptyList(),
    val useAsFallback: Boolean = true
)

class ServicesStore(
    private val dataStore: DataStore<Preferences>,
    private val cipherEngine: CipherEngine
) {
    val stateFlow: Flow<ServicesState> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_SERVICES_JSON].orEmpty()
        val fallback = prefs[KEY_USE_AS_FALLBACK] ?: true
        ServicesState(
            services = decodeList(raw),
            useAsFallback = fallback
        )
    }

    suspend fun addService(providerId: String): Boolean {
        val spec = ServicesCatalog.findById(providerId) ?: return false
        var added = false
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_SERVICES_JSON].orEmpty()).toMutableList()
            if (current.none { it.providerId == providerId }) {
                current.add(
                    ConfiguredService(
                        providerId = providerId,
                        customBaseUrl = if (spec.editableBaseUrl) spec.defaultBaseUrl else "",
                        selectedModelId = spec.defaultModelId,
                        isVerified = !spec.requiresApiKey,
                        enabled = true
                    )
                )
                prefs[KEY_SERVICES_JSON] = encodeList(current)
                added = true
            }
        }
        return added
    }

    suspend fun removeService(providerId: String) {
        dataStore.edit { prefs ->
            val updated = decodeList(prefs[KEY_SERVICES_JSON].orEmpty())
                .filterNot { it.providerId == providerId }
            prefs[KEY_SERVICES_JSON] = encodeList(updated)
        }
    }

    suspend fun moveService(providerId: String, delta: Int) {
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_SERVICES_JSON].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.providerId == providerId }
            if (idx < 0) return@edit
            val target = (idx + delta).coerceIn(0, current.lastIndex)
            if (target == idx) return@edit
            val item = current.removeAt(idx)
            current.add(target, item)
            prefs[KEY_SERVICES_JSON] = encodeList(current)
        }
    }

    suspend fun setUseAsFallback(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_USE_AS_FALLBACK] = enabled
        }
    }

    suspend fun setServiceEnabled(providerId: String, enabled: Boolean) {
        updateEntry(providerId) { it.copy(enabled = enabled) }
    }

    suspend fun saveVerifiedService(
        providerId: String,
        plainApiKey: String?,
        baseUrl: String,
        selectedModelId: String,
        availableModels: List<String>,
        verified: Boolean,
        error: String = ""
    ) {
        val encrypted = if (plainApiKey != null) {
            if (plainApiKey.isBlank()) "" else cipherEngine.encrypt(plainApiKey.trim())
        } else null

        updateEntry(providerId) { existing ->
            existing.copy(
                customBaseUrl = baseUrl.trim(),
                selectedModelId = selectedModelId.trim().ifBlank { existing.selectedModelId },
                encryptedApiKey = encrypted ?: existing.encryptedApiKey,
                availableModels = if (availableModels.isNotEmpty()) availableModels else existing.availableModels,
                isVerified = verified,
                lastVerifiedMs = if (verified) System.currentTimeMillis() else existing.lastVerifiedMs,
                lastError = error
            )
        }
    }

    suspend fun getDecryptedApiKey(providerId: String): String? {
        val state = stateFlow.first()
        val entry = state.services.firstOrNull { it.providerId == providerId } ?: return null
        if (entry.encryptedApiKey.isBlank()) return null
        return runCatching { cipherEngine.decrypt(entry.encryptedApiKey) }.getOrNull()
    }

    private suspend fun updateEntry(
        providerId: String,
        transform: (ConfiguredService) -> ConfiguredService
    ) {
        dataStore.edit { prefs ->
            val current = decodeList(prefs[KEY_SERVICES_JSON].orEmpty()).toMutableList()
            val idx = current.indexOfFirst { it.providerId == providerId }
            if (idx >= 0) {
                current[idx] = transform(current[idx])
                prefs[KEY_SERVICES_JSON] = encodeList(current)
            }
        }
    }

    private fun encodeList(items: List<ConfiguredService>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val modelsArr = JSONArray()
            item.availableModels.take(60).forEach { modelsArr.put(it) }
            arr.put(
                JSONObject()
                    .put("providerId", item.providerId)
                    .put("customBaseUrl", item.customBaseUrl)
                    .put("selectedModelId", item.selectedModelId)
                    .put("encryptedApiKey", item.encryptedApiKey)
                    .put("isVerified", item.isVerified)
                    .put("lastVerifiedMs", item.lastVerifiedMs)
                    .put("lastError", item.lastError)
                    .put("availableModels", modelsArr)
                    .put("enabled", item.enabled)
            )
        }
        return arr.toString()
    }

    private fun decodeList(raw: String): List<ConfiguredService> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val providerId = obj.optString("providerId")
                    if (providerId.isBlank()) continue
                    val modelsJson = obj.optJSONArray("availableModels")
                    val models = buildList {
                        if (modelsJson != null) {
                            for (j in 0 until modelsJson.length()) {
                                val m = modelsJson.optString(j)
                                if (m.isNotBlank()) add(m)
                            }
                        }
                    }
                    add(
                        ConfiguredService(
                            providerId = providerId,
                            customBaseUrl = obj.optString("customBaseUrl"),
                            selectedModelId = obj.optString("selectedModelId"),
                            encryptedApiKey = obj.optString("encryptedApiKey"),
                            isVerified = obj.optBoolean("isVerified", false),
                            lastVerifiedMs = obj.optLong("lastVerifiedMs", 0L),
                            lastError = obj.optString("lastError"),
                            availableModels = models,
                            enabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val KEY_SERVICES_JSON = stringPreferencesKey("aurora_services_v1_json")
        private val KEY_USE_AS_FALLBACK = booleanPreferencesKey("aurora_services_use_fallback")
    }
}
