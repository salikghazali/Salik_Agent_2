package com.salik.agent.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.VaultSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/**
 * Stores encrypted Gemini API keys and an optional OpenAI-compatible key inside DataStore.
 * Keys are encrypted with [CipherEngine] (AndroidKeyStore AES-256-GCM in production) and
 * never logged or exposed in plaintext to UI models.
 */
class KeyVaultRepository(
    private val dataStore: DataStore<Preferences>,
    private val cipherEngine: CipherEngine
) {
    private data class StoredKeyRecord(
        val id: String,
        val label: String,
        val maskedPreview: String,
        val cipherText: String,
        val enabled: Boolean,
        val createdAtMs: Long
    )

    val vaultFlow: Flow<VaultSnapshot> = dataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs -> mapSnapshot(prefs) }

    suspend fun addGeminiKey(label: String, rawApiKey: String): Result<KeyEntrySummary> {
        val cleanedKey = rawApiKey.trim()
        if (cleanedKey.length < MIN_KEY_LENGTH) {
            return Result.failure(IllegalArgumentException("KEY_TOO_SHORT"))
        }
        return runCatching {
            val encrypted = cipherEngine.encrypt(cleanedKey)
            val masked = KeyMasker.mask(cleanedKey)
            val newId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val safeLabel = label.trim().ifEmpty { "Gemini Key" }.take(MAX_LABEL_LENGTH)
            var createdIndex = 0

            dataStore.edit { prefs ->
                val records = decodeRecords(prefs[KEY_GEMINI_ENTRIES]).toMutableList()
                createdIndex = records.size
                records.add(
                    StoredKeyRecord(
                        id = newId,
                        label = safeLabel,
                        maskedPreview = masked,
                        cipherText = encrypted,
                        enabled = true,
                        createdAtMs = now
                    )
                )
                prefs[KEY_GEMINI_ENTRIES] = encodeRecords(records)
            }

            KeyEntrySummary(
                id = newId,
                label = safeLabel,
                maskedPreview = masked,
                enabled = true,
                priorityOrder = createdIndex,
                createdAtMs = now,
                status = KeyHealthStatus.READY
            )
        }
    }

    suspend fun seedBuildConfigGeminiKeyIfNeeded(rawBuildConfigKey: String?): Boolean {
        val candidate = rawBuildConfigKey?.trim().orEmpty()
        if (!isUsableBuildConfigKey(candidate)) return false
        val fingerprint = candidate.hashCode().toString()
        val prefs = dataStore.data.first()
        if (prefs[KEY_SEEDED_BUILD_CONFIG_HASH] == fingerprint) return false
        val existingRecords = decodeRecords(prefs[KEY_GEMINI_ENTRIES])
        val alreadyStored = existingRecords.any { record ->
            runCatching { cipherEngine.decrypt(record.cipherText) }.getOrNull() == candidate
        }
        if (alreadyStored) {
            dataStore.edit { it[KEY_SEEDED_BUILD_CONFIG_HASH] = fingerprint }
            return false
        }
        val result = addGeminiKey(label = "AI Studio Secret", rawApiKey = candidate)
        if (result.isSuccess) {
            dataStore.edit { it[KEY_SEEDED_BUILD_CONFIG_HASH] = fingerprint }
            return true
        }
        return false
    }

    suspend fun setKeyEnabled(id: String, enabled: Boolean): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            val updated = decodeRecords(prefs[KEY_GEMINI_ENTRIES]).map { record ->
                if (record.id == id) record.copy(enabled = enabled) else record
            }
            prefs[KEY_GEMINI_ENTRIES] = encodeRecords(updated)
        }
    }

    suspend fun moveKey(id: String, delta: Int): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            val records = decodeRecords(prefs[KEY_GEMINI_ENTRIES]).toMutableList()
            val index = records.indexOfFirst { it.id == id }
            if (index == -1) return@edit
            val target = (index + delta).coerceIn(0, records.lastIndex)
            if (target == index) return@edit
            val item = records.removeAt(index)
            records.add(target, item)
            prefs[KEY_GEMINI_ENTRIES] = encodeRecords(records)
        }
    }

    suspend fun deleteGeminiKey(id: String): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            val remaining = decodeRecords(prefs[KEY_GEMINI_ENTRIES]).filterNot { it.id == id }
            prefs[KEY_GEMINI_ENTRIES] = encodeRecords(remaining)
        }
    }

    suspend fun clearAllKeys(): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            prefs.remove(KEY_GEMINI_ENTRIES)
            prefs.remove(KEY_OPENAI_CIPHER)
            prefs.remove(KEY_OPENAI_MASKED)
            prefs.remove(KEY_CUSTOM_MODEL_KEYS)
        }
    }

    suspend fun saveOpenAiKey(rawApiKey: String): Result<Unit> {
        val cleanedKey = rawApiKey.trim()
        if (cleanedKey.length < MIN_OPENAI_KEY_LENGTH) {
            return Result.failure(IllegalArgumentException("KEY_TOO_SHORT"))
        }
        return runCatching {
            val encrypted = cipherEngine.encrypt(cleanedKey)
            val masked = KeyMasker.mask(cleanedKey)
            dataStore.edit { prefs ->
                prefs[KEY_OPENAI_CIPHER] = encrypted
                prefs[KEY_OPENAI_MASKED] = masked
            }
        }
    }

    suspend fun removeOpenAiKey(): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            prefs.remove(KEY_OPENAI_CIPHER)
            prefs.remove(KEY_OPENAI_MASKED)
        }
    }

    /**
     * Retrieves a decrypted Gemini API key for outbound authenticated requests only.
     * Never pass the return value to UI state or logs.
     */
    suspend fun getDecryptedGeminiKey(id: String): Result<String> = runCatching {
        val prefs = dataStore.data.first()
        val record = decodeRecords(prefs[KEY_GEMINI_ENTRIES]).firstOrNull { it.id == id }
            ?: error("Key not found")
        cipherEngine.decrypt(record.cipherText)
    }

    suspend fun getDecryptedOpenAiKey(): Result<String?> = runCatching {
        val prefs = dataStore.data.first()
        val cipher = prefs[KEY_OPENAI_CIPHER] ?: return@runCatching null
        cipherEngine.decrypt(cipher)
    }

    suspend fun saveTelegramToken(rawToken: String): Result<String> {
        val cleaned = rawToken.trim()
        if (cleaned.length < 15 || !cleaned.contains(':')) {
            return Result.failure(IllegalArgumentException("INVALID_TOKEN"))
        }
        return runCatching {
            val encrypted = cipherEngine.encrypt(cleaned)
            val masked = KeyMasker.mask(cleaned)
            dataStore.edit { prefs ->
                prefs[KEY_TELEGRAM_CIPHER] = encrypted
                prefs[KEY_TELEGRAM_MASKED] = masked
            }
            masked
        }
    }

    suspend fun removeTelegramToken(): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            prefs.remove(KEY_TELEGRAM_CIPHER)
            prefs.remove(KEY_TELEGRAM_MASKED)
        }
    }

    suspend fun getTelegramMaskedPreview(): String? {
        return dataStore.data.first()[KEY_TELEGRAM_MASKED]
    }

    suspend fun getDecryptedTelegramToken(): Result<String?> = runCatching {
        val cipher = dataStore.data.first()[KEY_TELEGRAM_CIPHER] ?: return@runCatching null
        cipherEngine.decrypt(cipher)
    }

    suspend fun saveCustomModelKey(modelId: String, rawApiKey: String): Result<Unit> {
        val cleanedKey = rawApiKey.trim()
        if (cleanedKey.length < MIN_OPENAI_KEY_LENGTH) {
            return Result.failure(IllegalArgumentException("KEY_TOO_SHORT"))
        }
        return runCatching {
            val encrypted = cipherEngine.encrypt(cleanedKey)
            dataStore.edit { prefs ->
                val map = runCatching {
                    JSONObject(prefs[KEY_CUSTOM_MODEL_KEYS].orEmpty())
                }.getOrElse { JSONObject() }
                map.put(modelId, encrypted)
                prefs[KEY_CUSTOM_MODEL_KEYS] = map.toString()
            }
        }
    }

    suspend fun getDecryptedCustomModelKey(modelId: String): Result<String?> = runCatching {
        val raw = dataStore.data.first()[KEY_CUSTOM_MODEL_KEYS] ?: return@runCatching null
        val map = runCatching { JSONObject(raw) }.getOrNull() ?: return@runCatching null
        val cipher = map.optString(modelId).takeIf { it.isNotBlank() } ?: return@runCatching null
        cipherEngine.decrypt(cipher)
    }

    suspend fun removeCustomModelKey(modelId: String): Result<Unit> = runCatching {
        dataStore.edit { prefs ->
            val raw = prefs[KEY_CUSTOM_MODEL_KEYS] ?: return@edit
            val map = runCatching { JSONObject(raw) }.getOrNull() ?: return@edit
            map.remove(modelId)
            prefs[KEY_CUSTOM_MODEL_KEYS] = map.toString()
        }
    }

    private fun mapSnapshot(prefs: Preferences): VaultSnapshot {
        return try {
            val records = decodeRecords(prefs[KEY_GEMINI_ENTRIES])
            val summaries = records.mapIndexed { index, record ->
                val canDecrypt = runCatching { cipherEngine.decrypt(record.cipherText) }.isSuccess
                val status = when {
                    !canDecrypt -> KeyHealthStatus.CORRUPTED
                    !record.enabled -> KeyHealthStatus.DISABLED
                    else -> KeyHealthStatus.READY
                }
                KeyEntrySummary(
                    id = record.id,
                    label = record.label,
                    maskedPreview = record.maskedPreview,
                    enabled = record.enabled,
                    priorityOrder = index,
                    createdAtMs = record.createdAtMs,
                    status = status
                )
            }
            val openAiCipher = prefs[KEY_OPENAI_CIPHER]
            val openAiMasked = prefs[KEY_OPENAI_MASKED] ?: ""
            val hasOpenAi = !openAiCipher.isNullOrBlank()
            val openAiCorrupted = hasOpenAi &&
                runCatching { cipherEngine.decrypt(openAiCipher!!) }.isFailure

            VaultSnapshot(
                geminiKeys = summaries,
                hasOpenAiKey = hasOpenAi,
                openAiMaskedPreview = openAiMasked,
                openAiKeyCorrupted = openAiCorrupted,
                cipherLabel = cipherEngine.providerLabel,
                loadError = null
            )
        } catch (err: Exception) {
            VaultSnapshot(
                cipherLabel = cipherEngine.providerLabel,
                loadError = KeyMasker.redactSecrets(err.message ?: "Unable to read encrypted vault")
            )
        }
    }

    private fun encodeRecords(records: List<StoredKeyRecord>): String {
        val array = JSONArray()
        records.forEach { rec ->
            val obj = JSONObject()
                .put("id", rec.id)
                .put("label", rec.label)
                .put("masked", rec.maskedPreview)
                .put("cipher", rec.cipherText)
                .put("enabled", rec.enabled)
                .put("createdAt", rec.createdAtMs)
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeRecords(raw: String?): List<StoredKeyRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        val result = ArrayList<StoredKeyRecord>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            result.add(
                StoredKeyRecord(
                    id = obj.getString("id"),
                    label = obj.optString("label", "Gemini Key"),
                    maskedPreview = obj.optString("masked", "••••"),
                    cipherText = obj.getString("cipher"),
                    enabled = obj.optBoolean("enabled", true),
                    createdAtMs = obj.optLong("createdAt", 0L)
                )
            )
        }
        return result
    }

    companion object {
        private const val MIN_KEY_LENGTH = 10
        private const val MIN_OPENAI_KEY_LENGTH = 6
        private const val MAX_LABEL_LENGTH = 40
        private val KEY_GEMINI_ENTRIES = stringPreferencesKey("gemini_keys_json")
        private val KEY_OPENAI_CIPHER = stringPreferencesKey("openai_key_cipher")
        private val KEY_OPENAI_MASKED = stringPreferencesKey("openai_key_masked")
        private val KEY_TELEGRAM_CIPHER = stringPreferencesKey("telegram_token_cipher")
        private val KEY_TELEGRAM_MASKED = stringPreferencesKey("telegram_token_masked")
        private val KEY_CUSTOM_MODEL_KEYS = stringPreferencesKey("custom_model_keys_json")
        private val KEY_SEEDED_BUILD_CONFIG_HASH = stringPreferencesKey("seeded_build_config_hash")

        fun isUsableBuildConfigKey(raw: String?): Boolean {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.length < MIN_KEY_LENGTH) return false
            val upper = cleaned.uppercase()
            if (upper.contains("MY_GEMINI_API_KEY") ||
                upper.contains("YOUR_API_KEY") ||
                upper.contains("PLACEHOLDER") ||
                upper == "NULL"
            ) {
                return false
            }
            return true
        }
    }
}
