package com.salik.agent.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.salik.agent.data.model.AgentIntelligenceMode
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.AppPalette
import com.salik.agent.data.model.AssistantPersona
import com.salik.agent.data.model.GeminiTtsModel
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Persists non-secret owner preferences via DataStore.
 */
class SettingsRepository(
    private val dataStore: DataStore<Preferences>
) {
    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            val rawTimeout = prefs[KEY_LIVE_IDLE_TIMEOUT_MIN]
            UserPreferences(
                language = AppLanguage.fromCode(prefs[KEY_LANGUAGE]),
                themeMode = ThemeMode.fromKey(prefs[KEY_THEME_MODE]),
                themePalette = AppPalette.fromKey(prefs[KEY_THEME_PALETTE]),
                dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
                textModel = UserPreferences.normalizeTextModel(prefs[KEY_TEXT_MODEL]),
                liveModel = UserPreferences.normalizeLiveModel(prefs[KEY_LIVE_MODEL]),
                liveVoiceName = UserPreferences.normalizeVoiceName(prefs[KEY_LIVE_VOICE]),
                ttsModel = GeminiTtsModel.normalize(prefs[KEY_TTS_MODEL]),
                speechLanguage = SpeechLanguage.fromKey(prefs[KEY_SPEECH_LANGUAGE]),
                dictationAutoSend = prefs[KEY_DICTATION_AUTO_SEND] ?: false,
                autoSpeakReplies = prefs[KEY_AUTO_SPEAK_REPLIES] ?: false,
                defaultAudioRoute = UserPreferences.normalizeAudioRoute(prefs[KEY_DEFAULT_AUDIO_ROUTE]),
                liveIdleTimeout = LiveIdleTimeout.fromMinutes(rawTimeout ?: 5),
                openAiEnabled = prefs[KEY_OPENAI_ENABLED] ?: false,
                openAiBaseUrl = prefs[KEY_OPENAI_BASE_URL] ?: "",
                openAiModel = prefs[KEY_OPENAI_MODEL] ?: "",
                assistantName = prefs[KEY_ASSISTANT_NAME]?.takeIf { it.isNotBlank() }
                    ?: UserPreferences.DEFAULT_ASSISTANT_NAME,
                persona = AssistantPersona.fromKey(prefs[KEY_ASSISTANT_PERSONA]),
                intelligenceMode = AgentIntelligenceMode.fromKey(prefs[KEY_INTELLIGENCE_MODE])
            )
        }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.storageKey }
    }

    suspend fun setThemePalette(palette: AppPalette) {
        dataStore.edit { it[KEY_THEME_PALETTE] = palette.storageKey }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setTextModel(model: String) {
        val cleaned = UserPreferences.normalizeTextModel(model)
        dataStore.edit { it[KEY_TEXT_MODEL] = cleaned }
    }

    suspend fun setLiveModel(model: String) {
        val cleaned = UserPreferences.normalizeLiveModel(model)
        dataStore.edit { it[KEY_LIVE_MODEL] = cleaned }
    }

    suspend fun setLiveVoiceName(voiceName: String) {
        val cleaned = UserPreferences.normalizeVoiceName(voiceName)
        dataStore.edit { it[KEY_LIVE_VOICE] = cleaned }
    }

    suspend fun setTtsModel(modelId: String) {
        dataStore.edit { it[KEY_TTS_MODEL] = GeminiTtsModel.normalize(modelId) }
    }

    suspend fun setSpeechLanguage(language: SpeechLanguage) {
        dataStore.edit { it[KEY_SPEECH_LANGUAGE] = language.storageKey }
    }

    suspend fun setDictationAutoSend(enabled: Boolean) {
        dataStore.edit { it[KEY_DICTATION_AUTO_SEND] = enabled }
    }

    suspend fun setAutoSpeakReplies(enabled: Boolean) {
        dataStore.edit { it[KEY_AUTO_SPEAK_REPLIES] = enabled }
    }

    suspend fun setDefaultAudioRoute(route: String) {
        val cleaned = UserPreferences.normalizeAudioRoute(route)
        dataStore.edit { it[KEY_DEFAULT_AUDIO_ROUTE] = cleaned }
    }

    suspend fun resetModelsToDefault() {
        dataStore.edit {
            it[KEY_TEXT_MODEL] = UserPreferences.DEFAULT_TEXT_MODEL
            it[KEY_LIVE_MODEL] = UserPreferences.DEFAULT_LIVE_MODEL
            it[KEY_LIVE_VOICE] = UserPreferences.DEFAULT_LIVE_VOICE
        }
    }

    suspend fun setLiveIdleTimeout(timeout: LiveIdleTimeout) {
        dataStore.edit {
            it[KEY_LIVE_IDLE_TIMEOUT_MIN] = timeout.minutes ?: -1
        }
    }

    suspend fun setOpenAiEndpoint(enabled: Boolean, baseUrl: String, model: String) {
        dataStore.edit {
            it[KEY_OPENAI_ENABLED] = enabled
            it[KEY_OPENAI_BASE_URL] = baseUrl.trim().trimEnd('/')
            it[KEY_OPENAI_MODEL] = model.trim()
        }
    }

    suspend fun setAssistantPersona(name: String, persona: AssistantPersona) {
        dataStore.edit {
            it[KEY_ASSISTANT_NAME] = name.trim().ifEmpty { UserPreferences.DEFAULT_ASSISTANT_NAME }.take(32)
            it[KEY_ASSISTANT_PERSONA] = persona.storageKey
        }
    }

    suspend fun setIntelligenceMode(mode: AgentIntelligenceMode) {
        dataStore.edit { it[KEY_INTELLIGENCE_MODE] = mode.storageKey }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_THEME_PALETTE = stringPreferencesKey("theme_palette")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_TEXT_MODEL = stringPreferencesKey("text_model")
        private val KEY_LIVE_MODEL = stringPreferencesKey("live_model")
        private val KEY_LIVE_VOICE = stringPreferencesKey("live_voice_name")
        private val KEY_TTS_MODEL = stringPreferencesKey("tts_model")
        private val KEY_SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        private val KEY_DICTATION_AUTO_SEND = booleanPreferencesKey("dictation_auto_send")
        private val KEY_AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        private val KEY_DEFAULT_AUDIO_ROUTE = stringPreferencesKey("default_audio_route")
        private val KEY_LIVE_IDLE_TIMEOUT_MIN = intPreferencesKey("live_idle_timeout_min")
        private val KEY_OPENAI_ENABLED = booleanPreferencesKey("openai_enabled")
        private val KEY_OPENAI_BASE_URL = stringPreferencesKey("openai_base_url")
        private val KEY_OPENAI_MODEL = stringPreferencesKey("openai_model")
        private val KEY_ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        private val KEY_ASSISTANT_PERSONA = stringPreferencesKey("assistant_persona")
        private val KEY_INTELLIGENCE_MODE = stringPreferencesKey("intelligence_mode")
    }
}
