package com.salik.agent

import android.app.Application
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.GeminiAgentModelGateway
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.tools.DelegateToAgentTool
import com.salik.agent.core.agent.tools.DeviceStatusTool
import com.salik.agent.core.agent.tools.ExtractFileTextTool
import com.salik.agent.core.agent.tools.GeneratePdfTool
import com.salik.agent.core.agent.tools.GetScreenUiTreeTool
import com.salik.agent.core.agent.tools.GlobalNavTool
import com.salik.agent.core.agent.tools.InspectZipTool
import com.salik.agent.core.agent.tools.ListApprovedMemoryTool
import com.salik.agent.core.agent.tools.OpenAppTool
import com.salik.agent.core.agent.tools.OpenDeeplinkTool
import com.salik.agent.core.agent.tools.OpenUrlTool
import com.salik.agent.core.agent.tools.ProposeMemoryFactTool
import com.salik.agent.core.agent.tools.ReadScreenTool
import com.salik.agent.core.agent.tools.SaveMemoryTool
import com.salik.agent.core.agent.tools.SearchMemoryTool
import com.salik.agent.core.agent.tools.SwipeScrollTool
import com.salik.agent.core.agent.tools.TakeScreenshotTool
import com.salik.agent.core.agent.tools.TapNodeTool
import com.salik.agent.core.agent.tools.TapTool
import com.salik.agent.core.agent.tools.TypeTextTool
import com.salik.agent.core.agent.tools.WaitForElementTool
import com.salik.agent.core.agent.tools.WaitMsTool
import com.salik.agent.core.agent.tools.WebFetchTool
import com.salik.agent.core.agent.tools.WebSearchTool
import com.salik.agent.core.crypto.AndroidKeystoreCipherEngine
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.LiveSessionStore
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.ChatRepository
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.local.db.WorkspaceRepository
import com.salik.agent.data.local.salikKeyVaultDataStore
import com.salik.agent.data.local.salikSettingsDataStore
import com.salik.agent.data.remote.KeyCooldownTracker
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.service.FloatingAssistantBubble
import com.salik.agent.service.FloatingStopOverlay
import com.salik.agent.service.ScreenSnapshotHolder
import com.salik.agent.service.alwayson.AgentHealthStore
import com.salik.agent.service.live.GeminiLiveClient
import com.salik.agent.service.live.GeminiTranscribeClient
import com.salik.agent.service.live.GeminiTtsEngine
import com.salik.agent.service.telegram.TelegramBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Lightweight dependency holder scoped to the application lifecycle.
 * Keeps screen ViewModels decoupled from Context and avoids a god container.
 */
class AppGraph(val app: Application) {
    val cipherEngine: CipherEngine = AndroidKeystoreCipherEngine()
    private val database: SalikDatabase = SalikDatabase.getInstance(app)

    val settingsRepository: SettingsRepository = SettingsRepository(
        dataStore = app.salikSettingsDataStore
    )

    val keyVaultRepository: KeyVaultRepository = KeyVaultRepository(
        dataStore = app.salikKeyVaultDataStore,
        cipherEngine = cipherEngine
    )

    val servicesStore: com.salik.agent.data.local.ServicesStore =
        com.salik.agent.data.local.ServicesStore(
            dataStore = app.salikKeyVaultDataStore,
            cipherEngine = cipherEngine
        )

    val liveSessionStore: LiveSessionStore = LiveSessionStore(
        dataStore = app.salikSettingsDataStore
    )

    val healthStore: AgentHealthStore = AgentHealthStore(
        dataStore = app.salikSettingsDataStore
    )

    val chatRepository: ChatRepository = ChatRepository(database.chatDao())
    val agentRepository: AgentRepository = AgentRepository(database.agentDao())
    val workspaceRepository: WorkspaceRepository = WorkspaceRepository(database.workspaceDao())
    val memoryRepository: com.salik.agent.data.local.db.MemoryRepository =
        com.salik.agent.data.local.db.MemoryRepository(database.workspaceDao())
    val workflowMacroRepository: com.salik.agent.data.local.db.WorkflowMacroRepository =
        com.salik.agent.data.local.db.WorkflowMacroRepository(database.workspaceDao())
    val telegramRepository: com.salik.agent.data.local.db.TelegramRepository =
        com.salik.agent.data.local.db.TelegramRepository(database.telegramDao())
    val voiceCommandHistoryRepository: com.salik.agent.data.local.db.VoiceCommandHistoryRepository =
        com.salik.agent.data.local.db.VoiceCommandHistoryRepository(database.voiceCommandHistoryDao())
    val zariaEndpointPreferences: com.salik.agent.data.local.ZariaEndpointPreferences =
        com.salik.agent.data.local.ZariaEndpointPreferences(
            settingsDataStore = app.salikSettingsDataStore,
            vaultDataStore = app.salikKeyVaultDataStore,
            cipherEngine = cipherEngine
        )
    val zariaCloudWebhookClient: com.salik.agent.data.remote.ZariaCloudWebhookClient =
        com.salik.agent.data.remote.ZariaCloudWebhookClient()

    val smsDao: com.salik.agent.data.local.dao.SmsDao = database.smsDao()

    val smsSettingsStore: com.salik.agent.feature.sms.SmsSettingsStore by lazy {
        com.salik.agent.feature.sms.SmsSettingsStore(app)
    }

    private val smsGeminiClient: com.salik.agent.data.remote.GeminiApiClient by lazy {
        com.salik.agent.data.remote.GeminiApiClient()
    }

    val smsProcessor: com.salik.agent.feature.sms.SmsProcessor by lazy {
        com.salik.agent.feature.sms.SmsProcessor(
            context = app,
            smsDao = smsDao,
            reader = com.salik.agent.feature.sms.TelephonySmsReader(app),
            parser = com.salik.agent.feature.sms.SmsParserEngine(
                aiParser = { sender, body, timestamp ->
                    val apiKey = getActiveGeminiApiKey() ?: return@SmsParserEngine null
                    val payload = com.salik.agent.feature.sms.SmsAiPromptBuilder.buildUserPayload(
                        sender = sender,
                        body = body,
                        timestamp = timestamp
                    )
                    val out = StringBuilder()
                    smsGeminiClient.streamChat(
                        apiKey = apiKey,
                        model = com.salik.agent.data.model.UserPreferences.DEFAULT_TEXT_MODEL,
                        systemInstruction = com.salik.agent.feature.sms.SmsAiPromptBuilder.SYSTEM_PROMPT,
                        history = listOf(com.salik.agent.data.remote.ChatTurn(role = "user", text = payload))
                    ).collect { event ->
                        if (event is com.salik.agent.data.remote.LlmStreamEvent.Delta) {
                            out.append(event.text)
                        }
                    }
                    out.toString().takeIf { it.isNotBlank() }
                }
            ),
            calendarHelper = com.salik.agent.feature.sms.SmsCalendarHelper(app),
            settingsStore = smsSettingsStore,
            pluginStore = fcPluginStore
        )
    }

    val cooldownTracker: KeyCooldownTracker = KeyCooldownTracker()

    val localModelDownloader: com.salik.agent.data.localai.LocalModelDownloader =
        com.salik.agent.data.localai.LocalModelDownloader(
            context = app,
            authTokenProvider = { url ->
                if (url.contains("huggingface.co", ignoreCase = true)) {
                    servicesStore.getDecryptedApiKey(com.salik.agent.data.remote.ServicesCatalog.ID_HUGGINGFACE)
                } else {
                    null
                }
            }
        )

    val settingsSyncValidator: com.salik.agent.feature.settings.SettingsSyncValidator by lazy {
        com.salik.agent.feature.settings.SettingsSyncValidator(app)
    }

    val localLlmClient: com.salik.agent.data.localai.LocalLlmClient =
        com.salik.agent.data.localai.LocalLlmClient(app, localModelDownloader, settingsSyncValidator)

    val failoverRouter: LlmFailoverRouter = LlmFailoverRouter(
        keyVaultRepository = keyVaultRepository,
        settingsRepository = settingsRepository,
        cooldownTracker = cooldownTracker,
        localLlmClient = localLlmClient,
        servicesStore = servicesStore
    )

    val researchPdfPipeline: com.salik.agent.core.agent.ResearchPdfPipeline =
        com.salik.agent.core.agent.ResearchPdfPipeline(
            context = app,
            failoverRouter = failoverRouter
        )

    lateinit var agentRuntime: AgentRuntime
        private set

    val toolRegistry: ToolRegistry = ToolRegistry().apply {
        registerAll(
            listOf(
                DeviceStatusTool(app),
                com.salik.agent.core.agent.tools.GetCurrentTimeTool(),
                com.salik.agent.core.agent.tools.GetBatteryInfoTool(app),
                com.salik.agent.core.agent.tools.GetStorageInfoTool(app),
                com.salik.agent.core.agent.tools.GetNetworkInfoTool(app),
                com.salik.agent.core.agent.tools.ToggleFlashlightTool(app),
                com.salik.agent.core.agent.tools.SetAlarmTool(app),
                com.salik.agent.core.agent.tools.AddCalendarEventTool(app),
                com.salik.agent.core.agent.tools.DialContactTool(app),
                com.salik.agent.core.agent.tools.ComposeSmsTool(app),
                com.salik.agent.core.agent.tools.ShareTextTool(app),
                com.salik.agent.core.agent.tools.OpenDeviceSettingsTool(app),
                com.salik.agent.core.agent.tools.MediaControlTool(app),
                ReadScreenTool(),
                GetScreenUiTreeTool(),
                TakeScreenshotTool(),
                WaitForElementTool(),
                WaitMsTool(),
                TapTool(longPress = false),
                TapTool(longPress = true),
                TapNodeTool(),
                SwipeScrollTool(isScroll = true),
                SwipeScrollTool(isScroll = false),
                TypeTextTool(),
                GlobalNavTool.back(),
                GlobalNavTool.home(),
                GlobalNavTool.recents(),
                GlobalNavTool.notifications(),
                OpenAppTool(app),
                OpenUrlTool(app),
                OpenDeeplinkTool(app),
                InspectZipTool(app),
                ExtractFileTextTool(app),
                GeneratePdfTool(app),
                ListApprovedMemoryTool(workspaceRepository),
                ProposeMemoryFactTool(workspaceRepository),
                SaveMemoryTool(memoryRepository),
                SearchMemoryTool(memoryRepository),
                DelegateToAgentTool(workspaceRepository) { agentRuntime },
                WebFetchTool(),
                WebSearchTool()
            )
        )
    }

    val policyEngine: PolicyEngine = PolicyEngine()

    val modelGateway: GeminiAgentModelGateway = GeminiAgentModelGateway(
        keyVaultRepository = keyVaultRepository,
        settingsRepository = settingsRepository,
        cooldownTracker = cooldownTracker
    )

    val assistantBubble: FloatingAssistantBubble = FloatingAssistantBubble(
        context = app,
        onToggleMute = { if (::liveClient.isInitialized) liveClient.toggleMute() },
        onToggleScreenVision = { if (::liveClient.isInitialized) liveClient.toggleScreenSharing() },
        onStopLive = {
            if (::liveClient.isInitialized) liveClient.stopSession()
            com.salik.agent.service.live.LiveVoiceService.stop(app)
        }
    )

    val autonomousRunner: com.salik.agent.core.agent.AutonomousPhoneTaskRunner =
        com.salik.agent.core.agent.AutonomousPhoneTaskRunner(
            driver = com.salik.agent.core.agent.AccessibilityPhoneDriver(app)
        )

    val actionApprovalBridge: com.salik.agent.automation.ActionApprovalBridge by lazy {
        com.salik.agent.automation.ActionApprovalBridge(context = app)
    }

    val fileSearchEngine: com.salik.agent.automation.FileSearchEngine by lazy {
        com.salik.agent.automation.FileSearchEngine(app)
    }

    @Volatile
    private var cachedSyncState: com.salik.agent.feature.settings.SettingsSyncState =
        com.salik.agent.feature.settings.SettingsSyncState()

    fun currentSyncState(): com.salik.agent.feature.settings.SettingsSyncState = cachedSyncState

    fun buildUniversalExecutor(): com.salik.agent.automation.UniversalAgentExecutor? {
        val engine = com.salik.agent.service.SalikAccessibilityService.instance
            ?.takeIf { it.isUniversalEngineReady() }
            ?.universalEngine
            ?: return null
        return com.salik.agent.automation.UniversalAgentExecutor(
            engine = engine,
            files = fileSearchEngine,
            approvalCallback = { label, details ->
                actionApprovalBridge.requestApproval(label, details)
            },
            isPackageAllowed = { pkg ->
                pkg !in cachedSyncState.disabledAutomationPackages
            },
            whatsAppSmartFallbackEnabled = {
                cachedSyncState.whatsAppSmartSearchFallback
            }
        )
    }

    private val stopOverlay: FloatingStopOverlay = FloatingStopOverlay(
        context = app,
        onStopRequested = {
            if (::agentRuntime.isInitialized) {
                agentRuntime.cancelAllJobs()
            }
            autonomousRunner.cancel()
            actionApprovalBridge.cancelActive("stop_overlay")
        }
    )

    val blueprintContainer: com.salik.agent.di.BlueprintContainer by lazy {
        com.salik.agent.di.BlueprintContainer(database = database)
    }

    val homeWidgetPreferences: com.salik.agent.feature.home.HomeWidgetPreferences by lazy {
        com.salik.agent.feature.home.HomeWidgetPreferences(app)
    }

    val quickActionsPreferences: com.salik.agent.ui.home.QuickActionsPreferences by lazy {
        com.salik.agent.ui.home.QuickActionsPreferences(app)
    }

    val fcPluginStore: com.salik.agent.feature.plugins.FcPluginStore by lazy {
        com.salik.agent.feature.plugins.FcPluginStore(app)
    }

    val pluginActionBridge: com.salik.agent.domain.engine.PluginActionBridge by lazy {
        com.salik.agent.domain.engine.PluginActionBridge(
            orchestrator = blueprintContainer.safeTaskOrchestrator,
            gateway = blueprintContainer.multiProviderGateway
        )
    }

    init {
        agentRuntime = AgentRuntime(
            toolRegistry = toolRegistry,
            policyEngine = policyEngine,
            modelGateway = modelGateway,
            agentRepository = agentRepository,
            contextProvider = {
                val snap = ScreenSnapshotHolder.latestSnapshot
                ToolExecutionContext(
                    taskId = "",
                    activePackageName = snap.packageName,
                    activeScreenText = snap.combinedText,
                    hasPasswordField = snap.hasPasswordField
                )
            },
            onControlStateChanged = { isControlling ->
                stopOverlay.setVisible(isControlling)
            }
        )
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            keyVaultRepository.seedBuildConfigGeminiKeyIfNeeded(BuildConfig.GEMINI_API_KEY)
            runCatching { workflowMacroRepository.ensureStarterMacrosSeeded() }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            settingsSyncValidator.stateFlow.collect { state ->
                cachedSyncState = state
            }
        }
        com.salik.agent.feature.sms.SmsProcessorLocator.processor = smsProcessor
    }

    lateinit var liveClient: GeminiLiveClient
        private set

    init {
        liveClient = GeminiLiveClient(
            context = app,
            keyVaultRepository = keyVaultRepository,
            settingsRepository = settingsRepository,
            liveSessionStore = liveSessionStore,
            toolRegistry = toolRegistry,
            agentRuntime = agentRuntime,
            settingsSyncValidator = settingsSyncValidator,
            actionApprovalBridge = actionApprovalBridge
        )
    }

    val geminiTtsEngine: GeminiTtsEngine = GeminiTtsEngine()

    val geminiTranscribeClient: GeminiTranscribeClient = GeminiTranscribeClient()

    suspend fun getActiveGeminiApiKey(): String? {
        val vault = keyVaultRepository.vaultFlow.first()
        val eligible = vault.geminiKeys.filter {
            it.enabled && it.status == com.salik.agent.data.model.KeyHealthStatus.READY
        }
        return eligible.firstNotNullOfOrNull { entry ->
            keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrNull()?.takeIf { it.isNotBlank() }
        }
    }

    val telegramBridge: TelegramBridge = TelegramBridge(
        keyVaultRepository = keyVaultRepository,
        agentRuntime = agentRuntime,
        context = app,
        settingsRepository = settingsRepository,
        chatRepository = chatRepository,
        failoverRouter = failoverRouter,
        autonomousRunner = autonomousRunner,
        telegramRepository = telegramRepository,
        geminiTranscribeClient = geminiTranscribeClient,
        geminiTtsEngine = geminiTtsEngine,
        researchPdfPipeline = researchPdfPipeline,
        universalExecutorProvider = ::buildUniversalExecutor,
        universalEnabledProvider = { cachedSyncState.universalUiEngineEnabled }
    )
}

class SalikApp : Application() {
    lateinit var appGraph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        com.salik.agent.core.logging.CrashLogStore.install(this)
        com.salik.agent.core.logging.EncryptedLogExporter.record("App", "Salik Agent initialized")
        appGraph = AppGraph(this)
        appGraph.agentRuntime.reconcileInterruptedTasksOnStartup()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { appGraph.settingsSyncValidator.migrateDeprecatedKeys() }
        }
        runCatching { com.salik.agent.background.TaskRecoveryWorker.enqueueOneTime(this) }
    }
}
