package com.salik.agent.ui.live

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiTtsModel
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.service.live.AudioRouteMode
import com.salik.agent.service.live.GeminiLiveClient
import com.salik.agent.service.live.LiveUiState
import com.salik.agent.service.live.LiveVoiceService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LiveScreenState(
    val liveModel: String = UserPreferences.DEFAULT_LIVE_MODEL,
    val liveVoiceName: String = UserPreferences.DEFAULT_LIVE_VOICE,
    val ttsModel: String = GeminiTtsModel.FAST.modelId,
    val speechLanguage: SpeechLanguage = SpeechLanguage.AUTO,
    val defaultAudioRoute: AudioRouteMode = AudioRouteMode.SPEAKER,
    val idleTimeout: LiveIdleTimeout = LiveIdleTimeout.FIVE_MIN,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val hasActiveGeminiKey: Boolean = false,
    val session: LiveUiState = LiveUiState()
)

class LiveViewModel(
    private val appContext: Context,
    private val liveClient: GeminiLiveClient,
    private val settingsRepository: SettingsRepository,
    private val keyVaultRepository: KeyVaultRepository
) : ViewModel() {

    val uiState: StateFlow<LiveScreenState> = combine(
        settingsRepository.preferencesFlow,
        keyVaultRepository.vaultFlow,
        liveClient.uiState
    ) { prefs, vault, session ->
        LiveScreenState(
            liveModel = prefs.liveModel,
            liveVoiceName = prefs.liveVoiceName,
            ttsModel = prefs.ttsModel,
            speechLanguage = prefs.speechLanguage,
            defaultAudioRoute = runCatching { AudioRouteMode.valueOf(prefs.defaultAudioRoute) }
                .getOrDefault(AudioRouteMode.SPEAKER),
            idleTimeout = prefs.liveIdleTimeout,
            language = prefs.language,
            hasActiveGeminiKey = vault.activeGeminiKeyCount > 0,
            session = session
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LiveScreenState()
    )

    fun startLive() {
        LiveVoiceService.start(appContext)
    }

    fun stopLive() {
        liveClient.stopSession()
        LiveVoiceService.stop(appContext)
    }

    fun toggleMute() {
        liveClient.toggleMute()
    }

    fun toggleScreenSharing() {
        liveClient.toggleScreenSharing()
    }

    fun startMediaProjectionShare(resultCode: Int, data: android.content.Intent) {
        val started = LiveVoiceService.startProjection(appContext, resultCode, data)
        if (!started) {
            liveClient.startMediaProjectionShare(resultCode, data)
        }
    }

    fun setAudioRoute(route: AudioRouteMode) {
        liveClient.setAudioRoute(route)
        viewModelScope.launch { settingsRepository.setDefaultAudioRoute(route.name) }
    }

    fun setLiveVoice(voiceName: String) {
        viewModelScope.launch { settingsRepository.setLiveVoiceName(voiceName) }
    }

    fun setSpeechLanguage(language: SpeechLanguage) {
        viewModelScope.launch { settingsRepository.setSpeechLanguage(language) }
    }

    suspend fun getActiveGeminiApiKey(): String? {
        val vault = keyVaultRepository.vaultFlow.first()
        val eligible = vault.geminiKeys.filter { it.enabled && it.status == KeyHealthStatus.READY }
        return eligible.firstNotNullOfOrNull { entry ->
            keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrNull()?.takeIf { it.isNotBlank() }
        }
    }

    class Factory(
        private val appContext: Context,
        private val liveClient: GeminiLiveClient,
        private val settingsRepository: SettingsRepository,
        private val keyVaultRepository: KeyVaultRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LiveViewModel(
                appContext.applicationContext,
                liveClient,
                settingsRepository,
                keyVaultRepository
            ) as T
        }
    }
}
