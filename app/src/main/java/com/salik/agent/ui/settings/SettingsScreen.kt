package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.ui.components.SalikLoadingView
import com.salik.agent.ui.i18n.LocalSalikStrings

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenServices: () -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelListState by viewModel.modelListState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddKeyDialog by remember { mutableStateOf(false) }
    var pendingDeleteKey by remember { mutableStateOf<KeyEntrySummary?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel, strings) {
        viewModel.events.collect { event ->
            val msg = when (event) {
                SettingsEvent.KEY_SAVED -> strings.msgKeySavedEncrypted
                SettingsEvent.KEY_DELETED -> strings.msgKeyDeleted
                SettingsEvent.ALL_KEYS_CLEARED -> strings.msgAllKeysCleared
                SettingsEvent.MODELS_SAVED -> strings.msgModelsSaved
                SettingsEvent.MODELS_RESET -> strings.msgModelsReset
                SettingsEvent.MODELS_LOADED -> String.format(
                    strings.settingsModelsLoadedFormat,
                    modelListState.models.size
                )
                SettingsEvent.MODELS_LOAD_FAILED -> strings.settingsModelsLoadFailed
                SettingsEvent.OPENAI_SAVED -> strings.msgOpenAiSaved
                SettingsEvent.OPENAI_KEY_SAVED -> strings.msgOpenAiKeySaved
                SettingsEvent.OPENAI_KEY_REMOVED -> strings.msgOpenAiKeyRemoved
                SettingsEvent.VAULT_FAILED -> strings.msgVaultActionFailed
                SettingsEvent.INVALID_URL -> strings.settingsOpenAiUrlError
                SettingsEvent.KEY_TOO_SHORT -> strings.addKeyErrorTooShort
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = state) {
            SettingsUiState.Loading -> SalikLoadingView(label = strings.loadingText)
            is SettingsUiState.Ready -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 640.dp)
                            .padding(bottom = 116.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = strings.settingsTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Button(
                            onClick = onOpenServices,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("settings_open_services_button")
                        ) {
                            Text("Manage AI Services (18 Providers & Failover)")
                        }

                        SettingsApiKeysSection(
                            vault = current.vault,
                            cooldowns = current.cooldowns,
                            onAddKeyClick = { showAddKeyDialog = true },
                            onToggleKey = viewModel::setKeyEnabled,
                            onMoveUp = viewModel::moveKeyUp,
                            onMoveDown = viewModel::moveKeyDown,
                            onDeleteRequest = { entry -> pendingDeleteKey = entry },
                            onClearAllRequest = { showClearAllDialog = true }
                        )

                        FreeOfflineModelsSection(preferences = current.preferences)

                        SettingsModelsSection(
                            preferences = current.preferences,
                            modelListState = modelListState,
                            hasActiveGeminiKey = current.vault.activeGeminiKeyCount > 0,
                            onLoadModelsFromApi = viewModel::loadModelsFromApi,
                            onSaveModels = viewModel::saveModels,
                            onResetModels = viewModel::resetModels,
                            onSelectTimeout = viewModel::setLiveIdleTimeout
                        )

                        AssistantPersonaSection(preferences = current.preferences)

                        CustomModelLibrarySection(
                            preferences = current.preferences,
                            validateUrl = viewModel::isValidHttpsUrl
                        )

                        PermissionsOnboardingSection()

                        AlwaysOnSchedulesSection()

                        IntegrationsBackupSection()

                        SettingsOpenAiSection(
                            preferences = current.preferences,
                            vault = current.vault,
                            validateUrl = viewModel::isValidHttpsUrl,
                            onSaveEndpoint = viewModel::saveOpenAiEndpoint,
                            onSaveKey = viewModel::saveOpenAiKey,
                            onRemoveKey = viewModel::removeOpenAiKey
                        )

                        SettingsAppearanceSection(
                            preferences = current.preferences,
                            onSelectTheme = viewModel::setThemeMode,
                            onSelectPalette = viewModel::setThemePalette,
                            onToggleDynamicColor = viewModel::setDynamicColor,
                            onSelectLanguage = viewModel::setLanguage
                        )

                        CrashDiagnosticsSection()
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }

    if (showAddKeyDialog) {
        AddApiKeyDialog(
            onDismiss = { showAddKeyDialog = false },
            onSave = viewModel::addGeminiKey
        )
    }

    pendingDeleteKey?.let { keyToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteKey = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text(strings.settingsDeleteKeyConfirmTitle) },
            text = {
                Text("${strings.settingsDeleteKeyConfirmBody}\n\n${keyToDelete.label} (${keyToDelete.maskedPreview})")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteKey(keyToDelete.id)
                        pendingDeleteKey = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_key_button")
                ) {
                    Text(strings.actionDelete)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteKey = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel)
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(strings.settingsClearAllConfirmTitle) },
            text = { Text(strings.settingsClearAllConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllKeys()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_clear_all_button")
                ) {
                    Text(strings.actionClearAll)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel)
                }
            }
        )
    }
}
