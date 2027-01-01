package com.salik.agent.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.BuildConfig
import com.salik.agent.SalikApp
import com.salik.agent.core.logging.CrashLogStore
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.data.remote.ServicesCatalog
import com.salik.agent.service.SalikAccessibilityService
import com.salik.agent.service.notifications.SalikNotificationListenerService
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.SalikLoadingView
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.LocalGlassTokens

enum class SettingsCategory(
    val title: String,
    val tag: String,
    val icon: ImageVector,
    val enabled: Boolean = true
) {
    LANGUAGE("General & Language", "settings_cat_language", Icons.Outlined.Language),
    APPEARANCE("Appearance & Theme", "settings_cat_appearance", Icons.Outlined.Palette),
    MODELS("AI Models & Providers", "settings_cat_models", Icons.Outlined.Memory),
    KEY_VAULT("API Keys & Vault", "settings_cat_key_vault", Icons.Outlined.Key),
    VOICE("Voice & Audio", "settings_cat_voice", Icons.Outlined.GraphicEq),
    PERMISSIONS("Mobile Control & Permissions", "settings_cat_permissions", Icons.Outlined.Security),
    AGENTS("Agents & Teams", "settings_cat_agents", Icons.Outlined.SmartToy),
    TOOLS("Skills & Tool Permissions", "settings_cat_tools", Icons.Outlined.Build),
    MEMORY("Personal Memory", "settings_cat_memory", Icons.Outlined.Psychology),
    ROUTINES("Automations & Schedules", "settings_cat_routines", Icons.Outlined.Schedule),
    WORKFLOWS("1-Tap Workflow Macros", "settings_cat_workflows", Icons.Outlined.AutoAwesome),
    ALWAYS_ON("Integrations & Always-On", "settings_cat_always_on", Icons.Outlined.Schedule),
    WORKSPACE("Workspace & Files", "settings_cat_workspace", Icons.Outlined.FolderOff, enabled = false),
    SECURITY("Security & Privacy", "settings_cat_security", Icons.Outlined.Shield),
    NOTIFICATIONS("Notifications", "settings_cat_notifications", Icons.Outlined.Notifications),
    DIAGNOSTICS("Diagnostics & About", "settings_cat_diagnostics", Icons.Outlined.BugReport)
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenServices: () -> Unit = {},
    onOpenKeyVault: () -> Unit = {},
    onOpenAgents: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenTelegram: () -> Unit = {},
    onOpenApprovals: () -> Unit = {},
    onRunWorkflow: (String) -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as? SalikApp)?.appGraph }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelListState by viewModel.modelListState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var showAddKeyDialog by remember { mutableStateOf(false) }
    var pendingDeleteKey by remember { mutableStateOf<KeyEntrySummary?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showEmergencyStopDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
    }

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
                val accessOk by SalikAccessibilityService.isConnected.collectAsStateWithLifecycle()
                val notifListenerOk by SalikNotificationListenerService.isConnected.collectAsStateWithLifecycle()
                val micOk = runCatching {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                }.getOrDefault(false)
                val overlayOk = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
                val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching {
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED
                    }.getOrDefault(false)
                } else true
                val grantedCount = listOf(accessOk, micOk, overlayOk, notifOk).count { it }
                val servicesCount = remember { ServicesCatalog.allProviders.size }
                val hasCrash = remember(context) { CrashLogStore.readLastCrash(context) != null }

                val settingsScrollState = rememberScrollState()
                LaunchedEffect(activeCategory) {
                    settingsScrollState.scrollTo(0)
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    val selectedCat = activeCategory
                    if (selectedCat != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 640.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    onClick = { activeCategory = null },
                                    shape = CircleShape,
                                    color = glass.cardFill,
                                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                                    modifier = Modifier.size(48.dp).testTag("settings_sub_back")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                            contentDescription = "Back to Settings",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = selectedCat.title,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(settingsScrollState)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 640.dp)
                                .padding(bottom = 116.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (selectedCat == null) {
                                Text(
                                    text = strings.settingsTitle,
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                Text(
                                    text = strings.v110.settingsHubSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )

                                SettingsCategoryRow(
                                    category = SettingsCategory.LANGUAGE,
                                    subtitle = when (prefs.language) {
                                        AppLanguage.URDU -> "اردو (Jameel Noori Nastaleeq · RTL)"
                                        AppLanguage.HINDI -> "हिन्दी (Noto Sans Devanagari)"
                                        AppLanguage.ENGLISH -> "English"
                                    },
                                    onClick = { activeCategory = SettingsCategory.LANGUAGE }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.APPEARANCE,
                                    subtitle = "${prefs.themeMode.name.lowercase().replaceFirstChar { it.uppercase() }} · ${prefs.themePalette.storageKey.replace('_', ' ')}",
                                    onClick = { activeCategory = SettingsCategory.APPEARANCE }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.MODELS,
                                    subtitle = "${prefs.textModel} · $servicesCount providers",
                                    onClick = { activeCategory = SettingsCategory.MODELS }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.KEY_VAULT,
                                    subtitle = "${current.vault.activeGeminiKeyCount} active Gemini key(s)",
                                    onClick = onOpenKeyVault
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.VOICE,
                                    subtitle = "TTS 3.8 · ${prefs.speechLanguage.labelShort} · Voice: ${prefs.liveVoiceName}",
                                    onClick = { activeCategory = SettingsCategory.VOICE }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.PERMISSIONS,
                                    subtitle = "$grantedCount / 4 core permissions granted",
                                    onClick = { activeCategory = SettingsCategory.PERMISSIONS }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.AGENTS,
                                    subtitle = "Manage specialized agents & teams",
                                    onClick = onOpenAgents
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.TOOLS,
                                    subtitle = "Tool registry & execution permissions",
                                    onClick = onOpenTools
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.MEMORY,
                                    subtitle = "100% private on-device facts & preferences",
                                    onClick = { activeCategory = SettingsCategory.MEMORY }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.ROUTINES,
                                    subtitle = "Recurring & one-time scheduled tasks",
                                    onClick = { activeCategory = SettingsCategory.ROUTINES }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.WORKFLOWS,
                                    subtitle = "Starter macros & custom 1-tap workflows",
                                    onClick = { activeCategory = SettingsCategory.WORKFLOWS }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.ALWAYS_ON,
                                    subtitle = "Background service, floating orb, Telegram & backup",
                                    onClick = { activeCategory = SettingsCategory.ALWAYS_ON }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.WORKSPACE,
                                    subtitle = strings.v110.settingsWorkspaceDisabledNote,
                                    onClick = {}
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.SECURITY,
                                    subtitle = "Approval inbox, policy rules & emergency stop",
                                    onClick = { activeCategory = SettingsCategory.SECURITY }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.NOTIFICATIONS,
                                    subtitle = if (notifOk && notifListenerOk) {
                                        "Notifications & listener active"
                                    } else {
                                        "Post: ${if (notifOk) "OK" else "Missing"} · Listener: ${if (notifListenerOk) "OK" else "Off"}"
                                    },
                                    onClick = { activeCategory = SettingsCategory.NOTIFICATIONS }
                                )
                                SettingsCategoryRow(
                                    category = SettingsCategory.DIAGNOSTICS,
                                    subtitle = String.format(
                                        strings.v110.settingsAboutVersionFormat,
                                        BuildConfig.VERSION_NAME,
                                        BuildConfig.VERSION_CODE
                                    ) + if (hasCrash) " · 1 crash log" else " · Healthy",
                                    onClick = { activeCategory = SettingsCategory.DIAGNOSTICS }
                                )
                            } else {
                                when (selectedCat) {
                                SettingsCategory.MODELS -> {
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
                                    SettingsModelsSection(
                                        preferences = prefs,
                                        modelListState = modelListState,
                                        hasActiveGeminiKey = current.vault.activeGeminiKeyCount > 0,
                                        onLoadModelsFromApi = viewModel::loadModelsFromApi,
                                        onSaveModels = viewModel::saveModels,
                                        onResetModels = viewModel::resetModels,
                                        onSelectTimeout = viewModel::setLiveIdleTimeout
                                    )
                                    Text(
                                        text = "Backup / Offline Providers",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                                    )
                                    Button(
                                        onClick = onOpenServices,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .testTag("settings_open_services_button")
                                    ) {
                                        Text(
                                            text = String.format(strings.v110.settingsBackupProvidersFormat, servicesCount),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FreeOfflineModelsSection(preferences = prefs)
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
                                SettingsCategory.MEMORY -> {
                                    PersonalMemorySection()
                                }
                                SettingsCategory.ROUTINES -> {
                                    RoutinesSection()
                                }
                                SettingsCategory.WORKFLOWS -> {
                                    WorkflowMacrosSection(onRunMacro = onRunWorkflow)
                                }
                                SettingsCategory.LANGUAGE -> {
                                    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Text(
                                                text = "Select App Language",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = "Salik Agent strictly supports Urdu (RTL), Hindi (Devanagari), and English.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("settings_lang_${lang.code}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                                        if (selected) {
                                                            Text("Active", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    AssistantPersonaSection(preferences = prefs)
                                }
                                SettingsCategory.VOICE -> {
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
                                SettingsCategory.APPEARANCE -> {
                                    SettingsAppearanceSection(
                                        preferences = prefs,
                                        onSelectTheme = viewModel::setThemeMode,
                                        onSelectPalette = viewModel::setThemePalette,
                                        onToggleDynamicColor = viewModel::setDynamicColor,
                                        onSelectLanguage = viewModel::setLanguage
                                    )
                                }
                                SettingsCategory.PERMISSIONS -> {
                                    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                                        Text(
                                            text = "Policy Note: Accessibility automation is intended strictly for owner-initiated personal assistance (private sideload use). Google Play Store builds restrict broad Accessibility automation.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    PermissionsOnboardingSection()
                                }
                                SettingsCategory.ALWAYS_ON -> {
                                    OutlinedButton(
                                        onClick = onOpenTelegram,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_open_telegram_button")
                                    ) {
                                        Text(strings.v110.navTelegram, maxLines = 1, softWrap = false)
                                    }
                                    AlwaysOnSchedulesSection()
                                    IntegrationsBackupSection()
                                }
                                SettingsCategory.SECURITY -> {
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
                                                    .testTag("settings_open_approvals_button")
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
                                                    .testTag("settings_emergency_stop_button")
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
                                SettingsCategory.DIAGNOSTICS -> {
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
                                                text = "Encrypted Diagnostic Logs",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                            )
                                            Text(
                                                text = "Export AES-encrypted runtime diagnostics from Always-On → Export Logs (AES) to troubleshoot safely without leaking keys.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                SettingsCategory.KEY_VAULT,
                                SettingsCategory.AGENTS,
                                SettingsCategory.TOOLS,
                                SettingsCategory.WORKSPACE -> Unit
                            }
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
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_delete_key_button")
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
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_clear_all_button")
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
                        showEmergencyStopDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_emergency_stop_button")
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

@Composable
private fun SettingsCategoryRow(
    category: SettingsCategory,
    subtitle: String,
    onClick: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val enabled = category.enabled
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = if (enabled) glass.cardFill else glass.cardFill.copy(alpha = 0.55f),
        shadowElevation = if (glass.isDark || !enabled) 0.dp else 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .testTag(category.tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .background(
                        if (enabled) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = category.icon,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (enabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "Open ${category.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
