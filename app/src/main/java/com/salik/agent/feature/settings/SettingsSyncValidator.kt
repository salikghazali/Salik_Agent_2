package com.salik.agent.feature.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsSyncDataStore by preferencesDataStore("settings_sync_store")

/**
 * Persists and validates synchronized Settings state (Continuous Live Auto-VAD,
 * Local Model Engine tuning, Universal Accessibility controls, Plugin Home pins)
 * and removes deprecated ghost keys during migration.
 */
class SettingsSyncValidator(private val context: Context) {

    val stateFlow: Flow<SettingsSyncState> = context.settingsSyncDataStore.data.map { prefs ->
        val rawMode = prefs[KEY_VOICE_MODE] ?: SettingsSyncSpec.DEFAULT_VOICE_MODE
        val mode = if (rawMode in SettingsSyncSpec.allowedVoiceModes) {
            rawMode
        } else {
            SettingsSyncSpec.DEFAULT_VOICE_MODE
        }
        SettingsSyncState(
            voiceMode = mode,
            vadStartSensitivity = SettingsSyncSpec.normalizeVadStart(prefs[KEY_VAD_START]),
            vadEndSensitivity = SettingsSyncSpec.normalizeVadEnd(prefs[KEY_VAD_END]),
            vadPrefixPaddingMs = prefs[KEY_VAD_PREFIX_MS] ?: SettingsSyncSpec.DEFAULT_VAD_PREFIX_PADDING_MS,
            vadSilenceDurationMs = (prefs[KEY_VAD_SILENCE_MS] ?: SettingsSyncSpec.DEFAULT_VAD_SILENCE_DURATION_MS)
                .coerceIn(SettingsSyncSpec.MIN_VAD_SILENCE_MS, SettingsSyncSpec.MAX_VAD_SILENCE_MS),
            inputTranscriptionEnabled = prefs[KEY_INPUT_TRANSCRIPTION] ?: true,
            outputTranscriptionEnabled = prefs[KEY_OUTPUT_TRANSCRIPTION] ?: true,
            continuousLiveVadEnabled = prefs[KEY_CONTINUOUS_LIVE_VAD] ?: true,
            universalUiEngineEnabled = prefs[KEY_UNIVERSAL_UI_ENGINE] ?: true,
            whatsAppSmartSearchFallback = prefs[KEY_WHATSAPP_SMART_FALLBACK] ?: true,
            disabledAutomationPackages = prefs[KEY_DISABLED_PACKAGES] ?: emptySet(),
            localReasoningFilterEnabled = prefs[KEY_LOCAL_REASONING_FILTER] ?: true,
            localMaxTokens = (prefs[KEY_LOCAL_MAX_TOKENS] ?: SettingsSyncSpec.DEFAULT_MAX_LOCAL_TOKENS)
                .coerceIn(256, 4096),
            localContextSize = (prefs[KEY_LOCAL_CONTEXT_SIZE] ?: SettingsSyncSpec.DEFAULT_LOCAL_CONTEXT)
                .coerceIn(1024, 8192),
            localTemperature = (prefs[KEY_LOCAL_TEMPERATURE] ?: SettingsSyncSpec.DEFAULT_LOCAL_TEMPERATURE)
                .coerceIn(0f, 1.5f),
            localTopP = (prefs[KEY_LOCAL_TOP_P] ?: SettingsSyncSpec.DEFAULT_LOCAL_TOP_P)
                .coerceIn(0.1f, 1f),
            localShowReasoning = prefs[KEY_LOCAL_SHOW_REASONING] ?: false,
            localFallbackModelId = prefs[KEY_LOCAL_FALLBACK_MODEL]
                ?.takeIf { it.isNotBlank() }
                ?: SettingsSyncSpec.DEFAULT_FALLBACK_LOCAL_MODEL,
            homePinnedPluginIds = prefs[KEY_HOME_PINNED_PLUGINS] ?: emptySet()
        )
    }

    suspend fun currentState(): SettingsSyncState = stateFlow.first()

    suspend fun migrateDeprecatedKeys() {
        context.settingsSyncDataStore.edit { prefs ->
            SettingsSyncSpec.deprecatedKeys.forEach { oldKey ->
                prefs.remove(stringPreferencesKey(oldKey))
                prefs.remove(booleanPreferencesKey(oldKey))
            }
            prefs[KEY_VOICE_MODE] = SettingsSyncSpec.DEFAULT_VOICE_MODE
        }
    }

    fun isDeprecated(key: String): Boolean = SettingsSyncSpec.deprecatedKeys.contains(key)

    suspend fun getVoiceMode(): String {
        val raw = context.settingsSyncDataStore.data.first()[KEY_VOICE_MODE]
            ?: SettingsSyncSpec.DEFAULT_VOICE_MODE
        return if (raw in SettingsSyncSpec.allowedVoiceModes) {
            raw
        } else {
            SettingsSyncSpec.DEFAULT_VOICE_MODE
        }
    }

    suspend fun setVoiceMode(mode: String) {
        require(mode in SettingsSyncSpec.allowedVoiceModes) {
            "Only Continuous Live mode is supported (Hands-Free is merged into Live)."
        }
        context.settingsSyncDataStore.edit { it[KEY_VOICE_MODE] = mode }
    }

    suspend fun setVadStartSensitivity(value: String) {
        context.settingsSyncDataStore.edit {
            it[KEY_VAD_START] = SettingsSyncSpec.normalizeVadStart(value)
        }
    }

    suspend fun setVadEndSensitivity(value: String) {
        context.settingsSyncDataStore.edit {
            it[KEY_VAD_END] = SettingsSyncSpec.normalizeVadEnd(value)
        }
    }

    suspend fun setVadSilenceDurationMs(ms: Int) {
        val clamped = ms.coerceIn(SettingsSyncSpec.MIN_VAD_SILENCE_MS, SettingsSyncSpec.MAX_VAD_SILENCE_MS)
        context.settingsSyncDataStore.edit { it[KEY_VAD_SILENCE_MS] = clamped }
    }

    suspend fun setInputTranscriptionEnabled(enabled: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_INPUT_TRANSCRIPTION] = enabled }
    }

    suspend fun setOutputTranscriptionEnabled(enabled: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_OUTPUT_TRANSCRIPTION] = enabled }
    }

    suspend fun setContinuousLiveVadEnabled(enabled: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_CONTINUOUS_LIVE_VAD] = enabled }
    }

    suspend fun setUniversalUiEngineEnabled(enabled: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_UNIVERSAL_UI_ENGINE] = enabled }
    }

    suspend fun setWhatsAppSmartSearchFallback(enabled: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_WHATSAPP_SMART_FALLBACK] = enabled }
    }

    suspend fun setAutomationPackageEnabled(packageName: String, enabled: Boolean) {
        context.settingsSyncDataStore.edit { prefs ->
            val current = prefs[KEY_DISABLED_PACKAGES] ?: emptySet()
            prefs[KEY_DISABLED_PACKAGES] = if (enabled) current - packageName else current + packageName
        }
    }

    suspend fun setLocalReasoningFilterEnabled(enabled: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_REASONING_FILTER] = enabled }
    }

    suspend fun setLocalMaxTokens(tokens: Int) {
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_MAX_TOKENS] = tokens.coerceIn(256, 4096) }
    }

    suspend fun setLocalContextSize(tokens: Int) {
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_CONTEXT_SIZE] = tokens.coerceIn(1024, 8192) }
    }

    suspend fun setLocalTemperature(temp: Float) {
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_TEMPERATURE] = temp.coerceIn(0f, 1.5f) }
    }

    suspend fun setLocalTopP(topP: Float) {
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_TOP_P] = topP.coerceIn(0.1f, 1f) }
    }

    suspend fun setLocalShowReasoning(show: Boolean) {
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_SHOW_REASONING] = show }
    }

    suspend fun setLocalFallbackModelId(modelId: String) {
        val cleaned = modelId.trim().ifBlank { SettingsSyncSpec.DEFAULT_FALLBACK_LOCAL_MODEL }
        context.settingsSyncDataStore.edit { it[KEY_LOCAL_FALLBACK_MODEL] = cleaned }
    }

    suspend fun setPluginPinnedOnHome(pluginId: String, pinned: Boolean) {
        context.settingsSyncDataStore.edit { prefs ->
            val current = prefs[KEY_HOME_PINNED_PLUGINS] ?: emptySet()
            prefs[KEY_HOME_PINNED_PLUGINS] = if (pinned) current + pluginId else current - pluginId
        }
    }

    companion object {
        private val KEY_VOICE_MODE = stringPreferencesKey("voice_mode")
        private val KEY_VAD_START = stringPreferencesKey("vad_start_sensitivity")
        private val KEY_VAD_END = stringPreferencesKey("vad_end_sensitivity")
        private val KEY_VAD_PREFIX_MS = intPreferencesKey("vad_prefix_padding_ms")
        private val KEY_VAD_SILENCE_MS = intPreferencesKey("vad_silence_duration_ms")
        private val KEY_INPUT_TRANSCRIPTION = booleanPreferencesKey("live_input_transcription")
        private val KEY_OUTPUT_TRANSCRIPTION = booleanPreferencesKey("live_output_transcription")
        private val KEY_CONTINUOUS_LIVE_VAD = booleanPreferencesKey("continuous_live_vad_enabled")
        private val KEY_UNIVERSAL_UI_ENGINE = booleanPreferencesKey("universal_ui_engine_enabled")
        private val KEY_WHATSAPP_SMART_FALLBACK = booleanPreferencesKey("whatsapp_smart_search_fallback")
        private val KEY_DISABLED_PACKAGES = stringSetPreferencesKey("disabled_automation_packages")
        private val KEY_LOCAL_REASONING_FILTER = booleanPreferencesKey("local_reasoning_filter_enabled")
        private val KEY_LOCAL_MAX_TOKENS = intPreferencesKey("local_max_tokens")
        private val KEY_LOCAL_CONTEXT_SIZE = intPreferencesKey("local_context_size")
        private val KEY_LOCAL_TEMPERATURE = floatPreferencesKey("local_temperature")
        private val KEY_LOCAL_TOP_P = floatPreferencesKey("local_top_p")
        private val KEY_LOCAL_SHOW_REASONING = booleanPreferencesKey("local_show_reasoning")
        private val KEY_LOCAL_FALLBACK_MODEL = stringPreferencesKey("local_fallback_model_id")
        private val KEY_HOME_PINNED_PLUGINS = stringSetPreferencesKey("home_pinned_plugins")
    }
}
