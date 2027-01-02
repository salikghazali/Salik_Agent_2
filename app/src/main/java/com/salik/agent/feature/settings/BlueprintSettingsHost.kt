package com.salik.agent.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.BuildConfig
import com.salik.agent.SalikApp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.data.remote.ServicesCatalog
import com.salik.agent.service.SalikAccessibilityService
import com.salik.agent.service.notifications.SalikNotificationListenerService
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.SalikLoadingView
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.settings.AddApiKeyDialog
import com.salik.agent.ui.settings.AlwaysOnSchedulesSection
import com.salik.agent.ui.settings.AssistantPersonaSection
import com.salik.agent.ui.settings.CrashDiagnosticsSection
import com.salik.agent.ui.settings.CustomModelLibrarySection
import com.salik.agent.ui.settings.FreeOfflineModelsSection
import com.salik.agent.ui.settings.IntegrationsBackupSection
import com.salik.agent.ui.settings.PermissionsOnboardingSection
import com.salik.agent.ui.settings.PersonalMemorySection
import com.salik.agent.ui.settings.RoutinesSection
import com.salik.agent.ui.settings.SecureSettingsPanel
import com.salik.agent.ui.settings.SettingsApiKeysSection
import com.salik.agent.ui.settings.SettingsAppearanceSection
import com.salik.agent.ui.settings.SettingsEvent
import com.salik.agent.ui.settings.SettingsModelsSection
import com.salik.agent.ui.settings.SettingsOpenAiSection
import com.salik.agent.ui.settings.SettingsUiState
import com.salik.agent.ui.settings.SettingsViewModel
import com.salik.agent.ui.settings.VoiceAudioSettingsSection
import com.salik.agent.ui.settings.WorkflowMacrosSection
import com.salik.agent.ui.settings.ZariaCloudWebhookCard

/**
 * Live 15-category Settings host using the single [SettingsRootNavGraph]
 * (`settings_home` -> `settings/{categoryKey}` -> back) while reusing existing
 * section composables and keeping legacy SettingsScreen.kt untouched for tests.
 */
@Composable
fun BlueprintSettingsHost(
    viewModel: SettingsViewModel,
    initialCategory: SettingsCategory? = null,
    onExitSettings: () -> Unit = {},
    onOpenServices: () -> Unit = {},
    onOpenKeyVault: () -> Unit = {},
    onOpenAgents: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenTelegram: () -> Unit = {},
    onOpenApprovals: () -> Unit = {},
    onOpenDashboard: () -> Unit = {},
    onOpenChat: () -> Unit = {},
    onRunWorkflow: (String) -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as? SalikApp)?.appGraph }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelListState by viewModel.modelListState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val enabledWidgetsFlow = remember(appGraph) {
        appGraph?.homeWidgetPreferences?.enabledWidgets
            ?: kotlinx.coroutines.flow.flowOf(emptySet())
    }
    val enabledWidgets by enabledWidgetsFlow.collectAsStateWithLifecycle(emptySet())
    val syncStateFlow = remember(appGraph) {
        appGraph?.settingsSyncValidator?.stateFlow
            ?: kotlinx.coroutines.flow.flowOf(SettingsSyncState())
    }
    val syncState by syncStateFlow.collectAsStateWithLifecycle(SettingsSyncState())
    val enabledPluginIdsFlow = remember(appGraph) {
        appGraph?.fcPluginStore?.enabledPluginIds
            ?: kotlinx.coroutines.flow.flowOf(emptySet())
    }
    val enabledPluginIds by enabledPluginIdsFlow.collectAsStateWithLifecycle(emptySet())

    var showAddKeyDialog by remember { mutableStateOf(false) }
    var pendingDeleteKey by remember { mutableStateOf<KeyEntrySummary?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showEmergencyStopDialog by remember { mutableStateOf(false) }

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
                val prefs = current.preferences
                val notifListenerOk by SalikNotificationListenerService.isConnected.collectAsStateWithLifecycle()
                val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching {
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED
                    }.getOrDefault(false)
                } else true
                val accessOk by SalikAccessibilityService.isConnected.collectAsStateWithLifecycle()
                val overlayOk = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
                val servicesCount = remember { ServicesCatalog.allProviders.size }

                SettingsRootNavGraph(
                    language = prefs.language,
                    initialCategory = initialCategory,
                    onExitSettings = onExitSettings
                ) { category ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 12.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (category) {
                            SettingsCategory.GENERAL -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            text = "Language",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        listOf(
                                            AppLanguage.ENGLISH to "English (LTR)",
                                            AppLanguage.URDU to "اردو (RTL)",
                                            AppLanguage.HINDI to "हिन्दी (Devanagari)"
                                        ).forEach { (lang, label) ->
                                            val selected = prefs.language == lang
                                            Surface(
                                                onClick = { viewModel.setLanguage(lang) },
                                                shape = RoundedCornerShape(16.dp),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 52.dp)
                                                    .testTag("bp_settings_lang_${lang.code}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                                    if (selected) {
                                                        Text(
                                                            text = "Active",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                SettingsAppearanceSection(
                                    preferences = prefs,
                                    onSelectTheme = viewModel::setThemeMode,
                                    onSelectPalette = viewModel::setThemePalette,
                                    onToggleDynamicColor = viewModel::setDynamicColor,
                                    onSelectLanguage = viewModel::setLanguage
                                )
                            }

                            SettingsCategory.AI_MODELS_PROVIDERS -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = when (prefs.language) {
                                                AppLanguage.URDU -> "کلاؤڈ API کیز اور ماڈل کا انتخاب"
                                                AppLanguage.HINDI -> "क्लाउड API कुंजी और मॉडल चयन"
                                                AppLanguage.ENGLISH -> "Cloud API Keys & Model Selection"
                                            },
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = when (prefs.language) {
                                                AppLanguage.URDU -> "اپنی API Key درج کریں اور وہیں پر اپنا کلاؤڈ ماڈل منتخب کریں۔"
                                                AppLanguage.HINDI -> "अपनी API Key दर्ज करें और वहीं पर अपना क्लाउड मॉडल चुनें।"
                                                AppLanguage.ENGLISH -> "Enter your API key and pick your cloud model together in one place."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onOpenServices,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_open_services_button")
                                        ) {
                                            Text(
                                                text = String.format(strings.v110.settingsBackupProvidersFormat, servicesCount),
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                FreeOfflineModelsSection(preferences = prefs)
                                LocalModelEngineTuningCard(
                                    syncState = syncState,
                                    onReasoningFilterChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalReasoningFilterEnabled(v) } },
                                    onMaxTokensChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalMaxTokens(v) } },
                                    onContextSizeChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalContextSize(v) } },
                                    onTemperatureChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalTemperature(v) } },
                                    onTopPChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalTopP(v) } },
                                    onShowReasoningChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalShowReasoning(v) } },
                                    onFallbackModelChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setLocalFallbackModelId(v) } },
                                    language = prefs.language
                                )
                                CustomModelLibrarySection(
                                    preferences = prefs,
                                    validateUrl = viewModel::isValidHttpsUrl
                                )
                                SettingsOpenAiSection(
                                    preferences = prefs,
                                    vault = current.vault,
                                    validateUrl = viewModel::isValidHttpsUrl,
                                    onSaveEndpoint = viewModel::saveOpenAiEndpoint,
                                    onSaveKey = viewModel::saveOpenAiKey,
                                    onRemoveKey = viewModel::removeOpenAiKey
                                )
                            }

                            SettingsCategory.API_KEYS_VAULT -> {
                                appGraph?.let { graph ->
                                    SecureSettingsPanel(
                                        preferences = prefs,
                                        vault = current.vault,
                                        settingsRepository = graph.settingsRepository,
                                        keyVaultRepository = graph.keyVaultRepository,
                                        voiceCommandHistoryRepository = graph.voiceCommandHistoryRepository,
                                        onOpenChat = onOpenChat
                                    )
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
                                OutlinedButton(
                                    onClick = onOpenKeyVault,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("bp_open_key_vault_button")
                                ) {
                                    Text(strings.v110.navKeyVault, maxLines = 1, softWrap = false)
                                }
                            }

                            SettingsCategory.VOICE_AUDIO -> {
                                ContinuousLiveVadCard(
                                    syncState = syncState,
                                    onVadEnabledChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setContinuousLiveVadEnabled(v) } },
                                    onVadStartChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setVadStartSensitivity(v) } },
                                    onVadEndChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setVadEndSensitivity(v) } },
                                    onSilenceDurationChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setVadSilenceDurationMs(v) } },
                                    onInputTranscriptionChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setInputTranscriptionEnabled(v) } },
                                    onOutputTranscriptionChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setOutputTranscriptionEnabled(v) } },
                                    language = prefs.language
                                )
                                VoiceAudioSettingsSection(
                                    preferences = prefs,
                                    onSelectLiveModel = { model -> viewModel.saveModels(prefs.textModel, model) },
                                    onSelectVoice = viewModel::setLiveVoiceName,
                                    onSelectAudioRoute = viewModel::setDefaultAudioRoute,
                                    onSelectTimeout = viewModel::setLiveIdleTimeout,
                                    onSelectTtsModel = viewModel::setTtsModel,
                                    onSelectSpeechLanguage = viewModel::setSpeechLanguage,
                                    onToggleAutoSpeakReplies = viewModel::setAutoSpeakReplies,
                                    resolveApiKey = viewModel::getActiveGeminiApiKey
                                )
                            }

                            SettingsCategory.MOBILE_CONTROL -> {
                                UniversalMobileControlCard(
                                    accessibilityEnabled = accessOk,
                                    syncState = syncState,
                                    onUniversalUiEngineChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setUniversalUiEngineEnabled(v) } },
                                    onWhatsAppFallbackChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setWhatsAppSmartSearchFallback(v) } },
                                    onContinuousLiveVadChange = { v -> scope.launch { appGraph?.settingsSyncValidator?.setContinuousLiveVadEnabled(v) } },
                                    onTogglePackage = { pkg, enabled -> scope.launch { appGraph?.settingsSyncValidator?.setAutomationPackageEnabled(pkg, enabled) } },
                                    language = prefs.language
                                )
                                PermissionsOnboardingSection()
                            }

                            SettingsCategory.AGENTS_TEAMS -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "Specialized Agents & Teams",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "Configure agent roles, model assignments, and execution boundaries.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onOpenAgents,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_open_agents_button")
                                        ) {
                                            Text(strings.navAgents, maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = onOpenDashboard,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_open_dashboard_button")
                                        ) {
                                            Text("Open System Dashboard", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }

                            SettingsCategory.SKILLS_PERMISSIONS -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "Skills & Tool Permissions",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "Manage allowed tools, risk tiers, and per-skill execution approvals.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onOpenTools,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_open_tools_button")
                                        ) {
                                            Text(strings.navTools, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }

                            SettingsCategory.MEMORY_PERSONALIZATION -> {
                                AssistantPersonaSection(preferences = prefs)
                                PersonalMemorySection()
                            }

                            SettingsCategory.AUTOMATIONS_SCHEDULES -> {
                                // >>>>>>>>>> CHANGE_START: Show ready workflow templates >>>>>>>>>>
                                WorkflowTemplatesCard(
                                    language = prefs.language,
                                    onRunTemplate = onRunWorkflow
                                )
                                // <<<<<<<<<< CHANGE_END <<<<<<<<<<
                                RoutinesSection()
                                WorkflowMacrosSection(onRunMacro = onRunWorkflow)
                                AlwaysOnSchedulesSection()
                            }

                            SettingsCategory.INTEGRATIONS -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "Connected Integrations",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Button(
                                            onClick = onOpenTelegram,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_open_telegram_button")
                                        ) {
                                            Text(strings.v110.navTelegram, maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = onOpenServices,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_integrations_services_button")
                                        ) {
                                            Text(strings.v110.navServices, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                SyncedPluginsFeedsCard(
                                    enabledPluginIds = enabledPluginIds,
                                    pinnedPluginIds = syncState.homePinnedPluginIds,
                                    onToggleEnabled = { id -> appGraph?.fcPluginStore?.togglePluginEnabled(id) },
                                    onTogglePinnedOnHome = { id, pinned -> scope.launch { appGraph?.settingsSyncValidator?.setPluginPinnedOnHome(id, pinned) } },
                                    language = prefs.language
                                )
                                appGraph?.let { graph ->
                                    ZariaCloudWebhookCard(
                                        preferences = graph.zariaEndpointPreferences,
                                        client = graph.zariaCloudWebhookClient,
                                        language = prefs.language
                                    )
                                    SyncedSmsSettingsSection(
                                        settingsStore = graph.smsSettingsStore,
                                        language = prefs.language
                                    )
                                }
                            }

                            SettingsCategory.WORKSPACE_FILES -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Sandboxed Workspace Storage",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = strings.v110.settingsWorkspaceDisabledNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Path traversal and Zip Slip protection remain active for PDF generation and archive tools.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            SettingsCategory.SECURITY_PRIVACY -> {
                                SecurityGatesStatusCard(language = prefs.language)
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = strings.v110.approvalsTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = strings.v110.approvalsEmptyBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onOpenApprovals,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_open_approvals_button")
                                        ) {
                                            Text(strings.v110.approvalsOpenButton, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = strings.v110.settingsEmergencyStopTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = strings.v110.settingsEmergencyStopConfirmBody,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = { showEmergencyStopDialog = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_emergency_stop_button")
                                        ) {
                                            Text(strings.v110.settingsEmergencyStopButton, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }

                            SettingsCategory.NOTIFICATIONS -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "Notification Permissions",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "POST_NOTIFICATIONS: ${if (notifOk) "Granted" else "Missing"}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = "Notification Listener Service: ${if (notifListenerOk) "Connected" else "Disconnected"}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                                PermissionsOnboardingSection()
                            }

                            SettingsCategory.BACKUP_RESTORE -> {
                                IntegrationsBackupSection()
                            }

                            SettingsCategory.DIAGNOSTICS_ABOUT -> {
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Salik Agent",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = String.format(
                                                strings.v110.settingsAboutVersionFormat,
                                                BuildConfig.VERSION_NAME,
                                                BuildConfig.VERSION_CODE
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                CrashDiagnosticsSection()
                                GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "System Monitors & Dashboard",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text(
                                            text = "All 9 advanced monitors (Model Monitor, Phone Monitor, Agent Teams, Research Center, Automation Center, Activity Logs, Diagnostics, Usage Metrics, Workspace) live here to keep Home clean.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onOpenDashboard,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bp_diagnostics_open_dashboard_button")
                                        ) {
                                            Text("Open System Dashboard (12 Sections)", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                HomeWidgetTogglesSection(
                                    enabledWidgets = enabledWidgets,
                                    language = prefs.language,
                                    onToggle = { widget, enabled ->
                                        appGraph?.let { graph ->
                                            scope.launch {
                                                graph.homeWidgetPreferences.setWidgetEnabled(widget, enabled)
                                            }
                                        }
                                    }
                                )
                            }
                        }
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
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionDelete, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteKey = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel, maxLines = 1, softWrap = false)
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
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionClearAll, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAllDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel, maxLines = 1, softWrap = false)
                }
            }
        )
    }

    if (showEmergencyStopDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyStopDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(strings.v110.settingsEmergencyStopConfirmTitle) },
            text = { Text(strings.v110.settingsEmergencyStopConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        appGraph?.agentRuntime?.cancelAllJobs()
                        appGraph?.autonomousRunner?.cancel()
                        showEmergencyStopDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.v110.homeStopAllButton, maxLines = 1, softWrap = false)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmergencyStopDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.actionCancel, maxLines = 1, softWrap = false)
                }
            }
        )
    }
}
