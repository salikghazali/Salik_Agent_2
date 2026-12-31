package com.salik.agent.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SalikShellViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = settingsRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences()
        )

    fun toggleLanguage() {
        val next = when (preferences.value.language) {
            AppLanguage.ENGLISH -> AppLanguage.URDU
            AppLanguage.URDU -> AppLanguage.HINDI
            AppLanguage.HINDI -> AppLanguage.ENGLISH
        }
        viewModelScope.launch {
            settingsRepository.setLanguage(next)
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SalikShellViewModel(settingsRepository) as T
        }
    }
}
