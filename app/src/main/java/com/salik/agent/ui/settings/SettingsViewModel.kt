package com.salik.agent.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.AppPalette
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.data.remote.KeyCooldownInfo
import com.salik.agent.data.remote.KeyCooldownTracker
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.RemoteModelInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.net.URI

sealed interface SettingsUiState {
    data object Loading : SettingsUiState
    data class Ready(
        val preferences: UserPreferences,
        val vault: VaultSnapshot,
        val cooldowns: Map<String, KeyCooldownInfo>
    ) : SettingsUiState
}

data class ModelListUiState(
    val isLoading: Boolean = false,
    val models: List<RemoteModelInfo> = emptyList(),
    val error: String? = null
)

enum class SettingsEvent {
    KEY_SAVED,
    KEY_DELETED,
    ALL_KEYS_CLEARED,
    MODELS_SAVED,
    MODELS_RESET,
    MODELS_LOADED,
    MODELS_LOAD_FAILED,
    OPENAI_SAVED,
    OPENAI_KEY_SAVED,
    OPENAI_KEY_REMOVED,
    VAULT_FAILED,
    INVALID_URL,
    KEY_TOO_SHORT
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val keyVaultRepository: KeyVaultRepository,
    private val cooldownTracker: KeyCooldownTracker,
    private val failoverRouter: LlmFailoverRouter
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.preferencesFlow,
        keyVaultRepository.vaultFlow,
        cooldownTracker.cooldowns
    ) { prefs, vault, cooldowns ->
        SettingsUiState.Ready(preferences = prefs, vault = vault, cooldowns = cooldowns)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState.Loading
    )

    private val _modelListState = MutableStateFlow(ModelListUiState())
    val modelListState: StateFlow<ModelListUiState> = _modelListState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    fun loadModelsFromApi() {
        if (_modelListState.value.isLoading) return
        _modelListState.value = _modelListState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            failoverRouter.fetchAvailableModels().fold(
                onSuccess = { models ->
                    _modelListState.value = ModelListUiState(isLoading = false, models = models)
                    _events.tryEmit(SettingsEvent.MODELS_LOADED)
                },
                onFailure = { err ->
                    _modelListState.value = _modelListState.value.copy(
                        isLoading = false,
                        error = err.message ?: "LOAD_FAILED"
                    )
                    _events.tryEmit(SettingsEvent.MODELS_LOAD_FAILED)
                }
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setThemePalette(palette: AppPalette) {
        viewModelScope.launch { settingsRepository.setThemePalette(palette) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setLiveIdleTimeout(timeout: LiveIdleTimeout) {
        viewModelScope.launch { settingsRepository.setLiveIdleTimeout(timeout) }
    }

    fun setLiveVoiceName(voiceName: String) {
        viewModelScope.launch { settingsRepository.setLiveVoiceName(voiceName) }
    }

    fun setTtsModel(modelId: String) {
        viewModelScope.launch { settingsRepository.setTtsModel(modelId) }
    }

    fun setSpeechLanguage(language: SpeechLanguage) {
        viewModelScope.launch { settingsRepository.setSpeechLanguage(language) }
    }

    fun setDictationAutoSend(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDictationAutoSend(enabled) }
    }

    fun setAutoSpeakReplies(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSpeakReplies(enabled) }
    }

    fun setDefaultAudioRoute(route: String) {
        viewModelScope.launch { settingsRepository.setDefaultAudioRoute(route) }
    }

    suspend fun getActiveGeminiApiKey(): String? {
        val vault = keyVaultRepository.vaultFlow.first()
        val eligible = vault.geminiKeys.filter { it.enabled && it.status == KeyHealthStatus.READY }
        return eligible.firstNotNullOfOrNull { entry ->
            keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrNull()?.takeIf { it.isNotBlank() }
        }
    }

    fun addGeminiKey(label: String, rawApiKey: String) {
        viewModelScope.launch {
            val result = keyVaultRepository.addGeminiKey(label, rawApiKey)
            result.fold(
                onSuccess = { _events.tryEmit(SettingsEvent.KEY_SAVED) },
                onFailure = { err ->
                    if (err.message == "KEY_TOO_SHORT") {
                        _events.tryEmit(SettingsEvent.KEY_TOO_SHORT)
                    } else {
                        _events.tryEmit(SettingsEvent.VAULT_FAILED)
                    }
                }
            )
        }
    }

    fun setKeyEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            keyVaultRepository.setKeyEnabled(id, enabled)
                .onFailure { _events.tryEmit(SettingsEvent.VAULT_FAILED) }
        }
    }

    fun moveKeyUp(id: String) {
        viewModelScope.launch {
            keyVaultRepository.moveKey(id, -1)
                .onFailure { _events.tryEmit(SettingsEvent.VAULT_FAILED) }
        }
    }

    fun moveKeyDown(id: String) {
        viewModelScope.launch {
            keyVaultRepository.moveKey(id, 1)
                .onFailure { _events.tryEmit(SettingsEvent.VAULT_FAILED) }
        }
    }

    fun deleteKey(id: String) {
        viewModelScope.launch {
            keyVaultRepository.deleteGeminiKey(id)
                .onSuccess { _events.tryEmit(SettingsEvent.KEY_DELETED) }
                .onFailure { _events.tryEmit(SettingsEvent.VAULT_FAILED) }
        }
    }

    fun clearAllKeys() {
        viewModelScope.launch {
            keyVaultRepository.clearAllKeys()
                .onSuccess { _events.tryEmit(SettingsEvent.ALL_KEYS_CLEARED) }
                .onFailure { _events.tryEmit(SettingsEvent.VAULT_FAILED) }
        }
    }

    fun saveModels(textModel: String, liveModel: String) {
        viewModelScope.launch {
            settingsRepository.setTextModel(textModel)
            settingsRepository.setLiveModel(liveModel)
            _events.tryEmit(SettingsEvent.MODELS_SAVED)
        }
    }

    fun resetModels() {
        viewModelScope.launch {
            settingsRepository.resetModelsToDefault()
            _events.tryEmit(SettingsEvent.MODELS_RESET)
        }
    }

    fun saveOpenAiEndpoint(enabled: Boolean, baseUrl: String, model: String) {
        val trimmedUrl = baseUrl.trim()
        if (enabled || trimmedUrl.isNotEmpty()) {
            if (!isValidHttpsUrl(trimmedUrl)) {
                _events.tryEmit(SettingsEvent.INVALID_URL)
                return
            }
        }
        viewModelScope.launch {
            settingsRepository.setOpenAiEndpoint(enabled, trimmedUrl, model)
            _events.tryEmit(SettingsEvent.OPENAI_SAVED)
        }
    }

    fun saveOpenAiKey(rawKey: String) {
        viewModelScope.launch {
            keyVaultRepository.saveOpenAiKey(rawKey)
                .onSuccess { _events.tryEmit(SettingsEvent.OPENAI_KEY_SAVED) }
                .onFailure { err ->
                    if (err.message == "KEY_TOO_SHORT") {
                        _events.tryEmit(SettingsEvent.KEY_TOO_SHORT)
                    } else {
                        _events.tryEmit(SettingsEvent.VAULT_FAILED)
                    }
                }
        }
    }

    fun removeOpenAiKey() {
        viewModelScope.launch {
            keyVaultRepository.removeOpenAiKey()
                .onSuccess { _events.tryEmit(SettingsEvent.OPENAI_KEY_REMOVED) }
                .onFailure { _events.tryEmit(SettingsEvent.VAULT_FAILED) }
        }
    }

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        return try {
            val uri = URI(rawUrl.trim())
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val keyVaultRepository: KeyVaultRepository,
        private val cooldownTracker: KeyCooldownTracker,
        private val failoverRouter: LlmFailoverRouter
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository = settingsRepository,
                keyVaultRepository = keyVaultRepository,
                cooldownTracker = cooldownTracker,
                failoverRouter = failoverRouter
            ) as T
        }
    }
}
