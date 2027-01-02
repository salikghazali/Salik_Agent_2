package com.salik.agent.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.salik.agent.AppGraph
import com.salik.agent.ui.agents.AgentsScreen
import com.salik.agent.ui.agents.AgentsViewModel
import com.salik.agent.ui.chat.ChatScreen
import com.salik.agent.ui.chat.ChatViewModel
import com.salik.agent.ui.components.GlassBackdrop
import com.salik.agent.ui.explore.ExploreScreen
import com.salik.agent.ui.home.HomeDashboardScreen
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.live.LiveScreen
import com.salik.agent.ui.live.LiveViewModel
import com.salik.agent.ui.navigation.SalikDestination
import com.salik.agent.ui.plugins.PluginStoreScreen
import com.salik.agent.ui.plugins.PluginTarget
import com.salik.agent.ui.room.BotRoomScreen
import com.salik.agent.background.FcReminderWorker
import com.salik.agent.feature.calendar.CalendarScreen
import com.salik.agent.feature.dashboard.BlueprintDashboardHost
import com.salik.agent.feature.dashboard.DashboardSection
import com.salik.agent.feature.mail.MailConnectorScreen
import com.salik.agent.feature.plugins.TravelPlansScreen
import com.salik.agent.feature.plugins.UpdatesFeedScreen
import com.salik.agent.feature.settings.BlueprintSettingsHost
import com.salik.agent.feature.settings.SettingsCategory
import com.salik.agent.feature.tasks.DailyTasksScreen
import com.salik.agent.feature.voice.VoiceNotesScreen
import com.salik.agent.ui.settings.SettingsViewModel
import com.salik.agent.ui.settings.ToolManagementScreen
import com.salik.agent.ui.tasks.TasksScreen
import com.salik.agent.ui.tasks.TasksViewModel
import com.salik.agent.ui.telegram.TelegramScreen
import com.salik.agent.ui.theme.AuroraLavenderBottom
import com.salik.agent.ui.theme.AuroraLavenderTop
import com.salik.agent.ui.theme.LocalGlassTokens
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SalikShell(
    appGraph: AppGraph,
    onToggleLanguage: () -> Unit,
    startOnLive: Boolean = false,
    navController: NavHostController = rememberNavController()
) {
    val strings = LocalSalikStrings.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var pendingChatPrompt by remember { mutableStateOf<String?>(null) }
    var pendingDashboardSection by remember { mutableStateOf(DashboardSection.OVERVIEW) }
    var pendingSettingsCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var askSheetContext by remember { mutableStateOf<Pair<String, String>?>(null) }
    val shellScope = rememberCoroutineScope()

    val navigateTo: (SalikDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val safePopBack: () -> Unit = {
        if (!navController.popBackStack()) {
            navigateTo(SalikDestination.HOME)
        }
    }

    val currentRoute = currentDestination?.route
    val showFloatingNav = currentRoute == null ||
        (currentRoute != SalikDestination.CHAT.route &&
            SalikDestination.bottomBarTabs.any { it.route == currentRoute })

    GlassBackdrop {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = if (startOnLive) SalikDestination.LIVE.route else SalikDestination.HOME.route,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(SalikDestination.HOME.route) {
                        HomeDashboardScreen(
                            onOpenChat = { navigateTo(SalikDestination.CHAT) },
                            onOpenLive = { navController.navigate(SalikDestination.LIVE.route) },
                            onOpenTasks = { navController.navigate(SalikDestination.TASKS.route) },
                            onOpenRoom = { navigateTo(SalikDestination.ROOM) },
                            onOpenSettings = {
                                pendingSettingsCategory = null
                                navController.navigate(SalikDestination.SETTINGS.route)
                            },
                            onOpenTelegram = { navController.navigate(SalikDestination.TELEGRAM.route) },
                            onOpenTools = { navController.navigate(SalikDestination.TOOLS.route) },
                            onOpenKeyVault = { navController.navigate(SalikDestination.KEY_VAULT.route) },
                            onOpenVoiceVisualizer = { navController.navigate(SalikDestination.VOICE_VISUALIZER.route) },
                            onOpenFinance = { navController.navigate(SalikDestination.FINANCE.route) },
                            onOpenSuperSms = { navController.navigate(SalikDestination.SUPER_SMS.route) },
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) },
                            onOpenApprovals = { navController.navigate(SalikDestination.APPROVALS.route) },
                            onOpenDashboard = {
                                pendingDashboardSection = DashboardSection.TASK_CENTER
                                navController.navigate(SalikDestination.BLUEPRINT_DASHBOARD.route)
                            },
                            onOpenPinnedPlugin = { pluginId ->
                                when (pluginId) {
                                    "custom_news" -> navController.navigate(SalikDestination.CUSTOM_NEWS.route)
                                    "sports_updates" -> navController.navigate(SalikDestination.SPORTS_UPDATES.route)
                                    "artist_updates" -> navController.navigate(SalikDestination.ARTIST_UPDATES.route)
                                    "travel_plans" -> navController.navigate(SalikDestination.TRAVEL_PLANS.route)
                                    "mail_connector" -> navController.navigate(SalikDestination.MAIL_CONNECTOR.route)
                                    "calendar" -> navController.navigate(SalikDestination.CALENDAR.route)
                                    "voice_notes" -> navController.navigate(SalikDestination.VOICE_NOTES.route)
                                    else -> navController.navigate(SalikDestination.PLUGINS.route)
                                }
                            },
                            onRunVoicePrompt = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            }
                        )
                    }
                    composable(SalikDestination.EXPLORE.route) {
                        ExploreScreen(
                            onRunPrompt = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            },
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onOpenTasks = { navController.navigate(SalikDestination.TASKS.route) }
                        )
                    }
                    composable(SalikDestination.CHAT.route) {
                        val vm: ChatViewModel = viewModel(
                            factory = ChatViewModel.Factory(
                                settingsRepository = appGraph.settingsRepository,
                                keyVaultRepository = appGraph.keyVaultRepository,
                                chatRepository = appGraph.chatRepository,
                                failoverRouter = appGraph.failoverRouter,
                                toolRegistry = appGraph.toolRegistry,
                                policyEngine = appGraph.policyEngine,
                                modelGateway = appGraph.modelGateway,
                                appContext = appGraph.app,
                                autonomousRunner = appGraph.autonomousRunner,
                                memoryRepository = appGraph.memoryRepository,
                                universalExecutorProvider = appGraph::buildUniversalExecutor,
                                universalEnabledProvider = { appGraph.currentSyncState().universalUiEngineEnabled }
                            )
                        )
                        ChatScreen(
                            viewModel = vm,
                            onBack = { navigateTo(SalikDestination.HOME) },
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) },
                            onOpenLive = { navController.navigate(SalikDestination.LIVE.route) },
                            onOpenTasks = { navController.navigate(SalikDestination.TASKS.route) },
                            initialPrompt = pendingChatPrompt,
                            onInitialPromptConsumed = { pendingChatPrompt = null }
                        )
                    }
                    composable(SalikDestination.PLUGINS.route) {
                        val savedIds by appGraph.fcPluginStore.savedPluginIds.collectAsStateWithLifecycle()
                        PluginStoreScreen(
                            persistedSavedIds = savedIds,
                            onToggleSaved = { id -> appGraph.fcPluginStore.togglePluginSaved(id) },
                            onOpenTarget = { target ->
                                when (target) {
                                    PluginTarget.LIVE -> navController.navigate(SalikDestination.LIVE.route)
                                    PluginTarget.AGENTS -> navController.navigate(SalikDestination.AGENTS.route)
                                    PluginTarget.TASKS -> navController.navigate(SalikDestination.TASKS.route)
                                    PluginTarget.SETTINGS -> navController.navigate(SalikDestination.SETTINGS.route)
                                    PluginTarget.TOOLS -> navController.navigate(SalikDestination.TOOLS.route)
                                    PluginTarget.CHAT -> navigateTo(SalikDestination.CHAT)
                                    PluginTarget.FINANCE -> navController.navigate(SalikDestination.FINANCE.route)
                                    PluginTarget.SERVICES -> navController.navigate(SalikDestination.SERVICES.route)
                                    PluginTarget.DASHBOARD -> {
                                        pendingDashboardSection = DashboardSection.TASK_CENTER
                                        navController.navigate(SalikDestination.BLUEPRINT_DASHBOARD.route)
                                    }
                                    PluginTarget.MAIL_CONNECTOR -> navController.navigate(SalikDestination.MAIL_CONNECTOR.route)
                                    PluginTarget.CALENDAR -> navController.navigate(SalikDestination.CALENDAR.route)
                                    PluginTarget.DAILY_TASKS -> navController.navigate(SalikDestination.DAILY_TASKS.route)
                                    PluginTarget.VOICE_NOTES -> navController.navigate(SalikDestination.VOICE_NOTES.route)
                                    PluginTarget.TRAVEL_PLANS -> navController.navigate(SalikDestination.TRAVEL_PLANS.route)
                                    PluginTarget.CUSTOM_NEWS -> navController.navigate(SalikDestination.CUSTOM_NEWS.route)
                                    PluginTarget.SPORTS_UPDATES -> navController.navigate(SalikDestination.SPORTS_UPDATES.route)
                                    PluginTarget.ARTIST_UPDATES -> navController.navigate(SalikDestination.ARTIST_UPDATES.route)
                                }
                            }
                        )
                    }
                    composable(SalikDestination.ROOM.route) {
                        BotRoomScreen(
                            onOpenSettings = {
                                pendingSettingsCategory = null
                                navController.navigate(SalikDestination.SETTINGS.route)
                            },
                            onOpenLive = {
                                pendingSettingsCategory = SettingsCategory.VOICE_AUDIO
                                navController.navigate(SalikDestination.SETTINGS.route)
                            },
                            onOpenAgents = { navController.navigate(SalikDestination.AGENTS.route) },
                            onOpenTasks = { navController.navigate(SalikDestination.TASKS.route) },
                            onOpenTools = { navController.navigate(SalikDestination.TOOLS.route) },
                            onOpenTelegram = { navController.navigate(SalikDestination.TELEGRAM.route) },
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) },
                            onOpenDashboard = {
                                pendingDashboardSection = DashboardSection.TASK_CENTER
                                navController.navigate(SalikDestination.BLUEPRINT_DASHBOARD.route)
                            },
                            onOpenPersonality = {
                                navController.navigate(SalikDestination.PERSONALITY.route)
                            },
                            onOpenModelSelection = {
                                navController.navigate(SalikDestination.MODEL_SELECTION.route)
                            }
                        )
                    }
                    composable(SalikDestination.MODEL_SELECTION.route) {
                        val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(
                            com.salik.agent.data.model.UserPreferences()
                        )
                        com.salik.agent.feature.settings.OfflineModelsScreen(
                            preferences = prefs,
                            onOpenCloudServices = { navController.navigate(SalikDestination.SERVICES.route) },
                            onBack = safePopBack,
                            language = prefs.language
                        )
                    }
                    composable(SalikDestination.PERSONALITY.route) {
                        val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(
                            com.salik.agent.data.model.UserPreferences()
                        )
                        com.salik.agent.ui.settings.PersonalityScreen(
                            preferences = prefs,
                            onOpenVoiceSettings = {
                                pendingSettingsCategory = SettingsCategory.VOICE_AUDIO
                                navController.navigate(SalikDestination.SETTINGS.route)
                            },
                            onBack = safePopBack
                        )
                    }
                    composable(SalikDestination.LIVE.route) {
                        val vm: LiveViewModel = viewModel(
                            factory = LiveViewModel.Factory(
                                appContext = appGraph.app,
                                liveClient = appGraph.liveClient,
                                settingsRepository = appGraph.settingsRepository,
                                keyVaultRepository = appGraph.keyVaultRepository
                            )
                        )
                        val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(
                            com.salik.agent.data.model.UserPreferences()
                        )
                        LiveScreen(
                            viewModel = vm,
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onBack = safePopBack,
                            onRunVoicePrompt = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            },
                            initialLanguage = prefs.language
                        )
                    }
                    composable(SalikDestination.AGENTS.route) {
                        val vm: AgentsViewModel = viewModel(
                            factory = AgentsViewModel.Factory(
                                workspaceRepository = appGraph.workspaceRepository,
                                toolRegistry = appGraph.toolRegistry,
                                agentRuntime = appGraph.agentRuntime
                            )
                        )
                        // >>>>>>>>>> CHANGE_START: Wire language and example runner into AgentsScreen >>>>>>>>>>
                        val agentPrefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(
                            com.salik.agent.data.model.UserPreferences()
                        )
                        AgentsScreen(
                            viewModel = vm,
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            language = agentPrefs.language,
                            onRunExample = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            }
                        )
                        // <<<<<<<<<< CHANGE_END <<<<<<<<<<
                    }
                    composable(SalikDestination.TASKS.route) {
                        val vm: TasksViewModel = viewModel(
                            factory = TasksViewModel.Factory(
                                agentRuntime = appGraph.agentRuntime,
                                agentRepository = appGraph.agentRepository,
                                keyVaultRepository = appGraph.keyVaultRepository
                            )
                        )
                        TasksScreen(
                            viewModel = vm,
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onOpenApprovals = { navController.navigate(SalikDestination.APPROVALS.route) }
                        )
                    }
                    composable(SalikDestination.SETTINGS.route) {
                        val vm: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.Factory(
                                settingsRepository = appGraph.settingsRepository,
                                keyVaultRepository = appGraph.keyVaultRepository,
                                cooldownTracker = appGraph.cooldownTracker,
                                failoverRouter = appGraph.failoverRouter
                            )
                        )
                        BlueprintSettingsHost(
                            viewModel = vm,
                            initialCategory = pendingSettingsCategory,
                            onExitSettings = {
                                pendingSettingsCategory = null
                                safePopBack()
                            },
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) },
                            onOpenKeyVault = { navController.navigate(SalikDestination.KEY_VAULT.route) },
                            onOpenAgents = { navController.navigate(SalikDestination.AGENTS.route) },
                            onOpenTools = { navController.navigate(SalikDestination.TOOLS.route) },
                            onOpenTelegram = { navController.navigate(SalikDestination.TELEGRAM.route) },
                            onOpenApprovals = { navController.navigate(SalikDestination.APPROVALS.route) },
                            onOpenDashboard = {
                                pendingDashboardSection = DashboardSection.TASK_CENTER
                                navController.navigate(SalikDestination.BLUEPRINT_DASHBOARD.route)
                            },
                            onOpenChat = { navigateTo(SalikDestination.CHAT) },
                            onRunWorkflow = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            }
                        )
                    }
                    composable(SalikDestination.BLUEPRINT_DASHBOARD.route) {
                        BlueprintDashboardHost(
                            appGraph = appGraph,
                            initialSection = pendingDashboardSection,
                            onBack = safePopBack
                        )
                    }
                    composable(SalikDestination.MAIL_CONNECTOR.route) {
                        val accounts by appGraph.fcPluginStore.mailAccounts.collectAsStateWithLifecycle()
                        val mails by appGraph.fcPluginStore.mailItems.collectAsStateWithLifecycle()
                        var selectedMail by remember { mutableStateOf<com.salik.agent.feature.plugins.FcMailItem?>(null) }
                        var mailAiAnswer by remember { mutableStateOf<String?>(null) }
                        var mailAiLoading by remember { mutableStateOf(false) }
                        val pendingApprovals by appGraph.agentRepository.pendingApprovalsFlow.collectAsStateWithLifecycle(emptyList())
                        MailConnectorScreen(
                            accounts = accounts,
                            mailItems = mails,
                            selectedMail = selectedMail,
                            aiAnswer = mailAiAnswer,
                            aiLoading = mailAiLoading,
                            pendingApprovalCount = pendingApprovals.size,
                            onBack = safePopBack,
                            onAddMailbox = { email, provider ->
                                appGraph.fcPluginStore.addMailAccount(email, provider)
                            },
                            onSelectMail = { item ->
                                selectedMail = item
                                if (item != null) appGraph.fcPluginStore.markMailRead(item.id, true)
                            },
                            onAskAboutMail = { question ->
                                mailAiLoading = true
                                shellScope.launch {
                                    val ctx = selectedMail?.let { "From: ${it.from}\nSubject: ${it.subject}\n${it.body}" }
                                        ?: "Total accounts: ${accounts.size}, messages: ${mails.size}"
                                    mailAiAnswer = appGraph.pluginActionBridge.askContextQuestion(
                                        contextLabel = "Mail",
                                        contextBody = ctx,
                                        userQuestion = question,
                                        failoverRouter = appGraph.failoverRouter
                                    )
                                    mailAiLoading = false
                                }
                            },
                            onApproveDraftSend = { mailItem, draftBody ->
                                shellScope.launch {
                                    appGraph.pluginActionBridge.requestMailReplyApproval(
                                        taskId = "mail_${mailItem.id}",
                                        stepId = "reply_${System.currentTimeMillis()}",
                                        draftBody = draftBody
                                    )
                                    mailAiAnswer = "Draft queued in Approval Inbox for secure SHA-256 verification before send."
                                }
                            },
                            onOpenApprovals = { navController.navigate(SalikDestination.APPROVALS.route) },
                            onMascotClick = {
                                val summary = selectedMail?.let { "${it.subject}: ${it.summary}" }
                                    ?: "Accounts: ${accounts.size}, Messages: ${mails.size}"
                                askSheetContext = "Mail" to summary
                            }
                        )
                    }
                    composable(SalikDestination.CALENDAR.route) {
                        val events by appGraph.fcPluginStore.calendarEvents.collectAsStateWithLifecycle()
                        CalendarScreen(
                            events = events,
                            onBack = safePopBack,
                            onAddEvent = { title, date, time, category, reminder, note ->
                                val ev = appGraph.fcPluginStore.addCalendarEvent(
                                    title = title,
                                    date = date,
                                    timeLabel = time,
                                    category = category,
                                    reminderEnabled = reminder,
                                    automationNote = note
                                )
                                if (reminder) {
                                    FcReminderWorker.scheduleCalendarReminder(appGraph.app, ev.id, ev.title)
                                }
                            },
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onMascotClick = {
                                val summary = if (events.isEmpty()) "No calendar events scheduled."
                                else events.take(10).joinToString("\n") { "${it.date} ${it.timeLabel}: ${it.title}" }
                                askSheetContext = "Calendar" to summary
                            }
                        )
                    }
                    composable(SalikDestination.DAILY_TASKS.route) {
                        val taskItems by appGraph.fcPluginStore.dailyTasks.collectAsStateWithLifecycle()
                        DailyTasksScreen(
                            tasks = taskItems,
                            onBack = safePopBack,
                            onAddTask = { title, date -> appGraph.fcPluginStore.addDailyTask(title, date) },
                            onToggleTask = { id -> appGraph.fcPluginStore.toggleDailyTask(id) },
                            onMascotClick = {
                                val summary = if (taskItems.isEmpty()) "No daily tasks added yet."
                                else taskItems.take(12).joinToString("\n") { "${if (it.completed) "[Done]" else "[Open]"} ${it.title}" }
                                askSheetContext = "Daily Tasks" to summary
                            }
                        )
                    }
                    composable(SalikDestination.VOICE_NOTES.route) {
                        val notes by appGraph.fcPluginStore.voiceNotes.collectAsStateWithLifecycle()
                        VoiceNotesScreen(
                            notes = notes,
                            onBack = safePopBack,
                            onSaveRecording = { title, path, durationSec ->
                                appGraph.fcPluginStore.addVoiceNote(title, path, durationSec, "General")
                            },
                            onDeleteNote = { id -> appGraph.fcPluginStore.deleteVoiceNote(id) },
                            onAskAboutNote = { note, question ->
                                askSheetContext = "Voice Note: ${note.title}" to "Transcript: ${note.transcript.ifBlank { "No transcript yet." }}\nQuestion: $question"
                            },
                            onAskFoneClaw = {
                                val summary = if (notes.isEmpty()) "No voice notes saved yet."
                                else notes.take(10).joinToString("\n") { "- ${it.title} (${it.durationSec}s)" }
                                askSheetContext = "Voice Notes" to summary
                            }
                        )
                    }
                    composable(SalikDestination.TRAVEL_PLANS.route) {
                        val trips by appGraph.fcPluginStore.tripPlans.collectAsStateWithLifecycle()
                        val mutedFeeds by appGraph.fcPluginStore.mutedFeedKeys.collectAsStateWithLifecycle()
                        TravelPlansScreen(
                            trips = trips,
                            alertsMuted = "travel_plans" in mutedFeeds,
                            onToggleAlerts = { appGraph.fcPluginStore.toggleFeedMuted("travel_plans") },
                            onAddTrip = { title, dest, dates, summary, checklist ->
                                appGraph.fcPluginStore.addTripPlan(title, dest, dates, summary, checklist)
                            },
                            onToggleChecklistItem = { tripId, item ->
                                appGraph.fcPluginStore.toggleTripChecklistItem(tripId, item)
                            },
                            onAskFoneClaw = { summary -> askSheetContext = "Travel plans" to summary },
                            onBack = safePopBack
                        )
                    }
                    composable(SalikDestination.CUSTOM_NEWS.route) {
                        val updates by appGraph.fcPluginStore.feedUpdates.collectAsStateWithLifecycle()
                        val mutedFeeds by appGraph.fcPluginStore.mutedFeedKeys.collectAsStateWithLifecycle()
                        UpdatesFeedScreen(
                            feedKey = "custom_news",
                            title = "Custom News",
                            rightTabLabel = "My news",
                            updates = updates,
                            muted = "custom_news" in mutedFeeds,
                            onToggleMute = { appGraph.fcPluginStore.toggleFeedMuted("custom_news") },
                            onMarkAllRead = { appGraph.fcPluginStore.markFeedAllRead("custom_news") },
                            onToggleRead = { id -> appGraph.fcPluginStore.toggleFeedRead(id) },
                            onAddTask = { FcReminderWorker.scheduleFeedFetch(appGraph.app, "custom_news", "Custom News") },
                            onAskFoneClaw = { summary -> askSheetContext = "Custom News" to summary },
                            onBack = safePopBack
                        )
                    }
                    composable(SalikDestination.SPORTS_UPDATES.route) {
                        val updates by appGraph.fcPluginStore.feedUpdates.collectAsStateWithLifecycle()
                        val mutedFeeds by appGraph.fcPluginStore.mutedFeedKeys.collectAsStateWithLifecycle()
                        UpdatesFeedScreen(
                            feedKey = "sports_updates",
                            title = "Sports updates",
                            rightTabLabel = "My teams",
                            updates = updates,
                            muted = "sports_updates" in mutedFeeds,
                            onToggleMute = { appGraph.fcPluginStore.toggleFeedMuted("sports_updates") },
                            onMarkAllRead = { appGraph.fcPluginStore.markFeedAllRead("sports_updates") },
                            onToggleRead = { id -> appGraph.fcPluginStore.toggleFeedRead(id) },
                            onAddTask = { FcReminderWorker.scheduleFeedFetch(appGraph.app, "sports_updates", "Sports updates") },
                            onAskFoneClaw = { summary -> askSheetContext = "Sports updates" to summary },
                            onBack = safePopBack
                        )
                    }
                    composable(SalikDestination.ARTIST_UPDATES.route) {
                        val updates by appGraph.fcPluginStore.feedUpdates.collectAsStateWithLifecycle()
                        val mutedFeeds by appGraph.fcPluginStore.mutedFeedKeys.collectAsStateWithLifecycle()
                        UpdatesFeedScreen(
                            feedKey = "artist_updates",
                            title = "Artist updates",
                            rightTabLabel = "My news",
                            updates = updates,
                            muted = "artist_updates" in mutedFeeds,
                            onToggleMute = { appGraph.fcPluginStore.toggleFeedMuted("artist_updates") },
                            onMarkAllRead = { appGraph.fcPluginStore.markFeedAllRead("artist_updates") },
                            onToggleRead = { id -> appGraph.fcPluginStore.toggleFeedRead(id) },
                            onAddTask = { FcReminderWorker.scheduleFeedFetch(appGraph.app, "artist_updates", "Artist updates") },
                            onAskFoneClaw = { summary -> askSheetContext = "Artist updates" to summary },
                            onBack = safePopBack
                        )
                    }
                    composable(SalikDestination.APPROVALS.route) {
                        com.salik.agent.ui.approvals.ApprovalInboxScreen(onBack = safePopBack)
                    }
                    composable(SalikDestination.TOOLS.route) {
                        ToolManagementScreen(onBack = safePopBack)
                    }
                    composable(SalikDestination.TELEGRAM.route) {
                        TelegramScreen(onBack = safePopBack)
                    }
                    composable(SalikDestination.KEY_VAULT.route) {
                        val vm: SettingsViewModel = viewModel(
                            factory = SettingsViewModel.Factory(
                                settingsRepository = appGraph.settingsRepository,
                                keyVaultRepository = appGraph.keyVaultRepository,
                                cooldownTracker = appGraph.cooldownTracker,
                                failoverRouter = appGraph.failoverRouter
                            )
                        )
                        com.salik.agent.ui.settings.ApiKeyVaultScreen(
                            viewModel = vm,
                            onBack = safePopBack,
                            onOpenTelegram = { navController.navigate(SalikDestination.TELEGRAM.route) }
                        )
                    }
                    composable(SalikDestination.VOICE_VISUALIZER.route) {
                        val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(
                            com.salik.agent.data.model.UserPreferences()
                        )
                        com.salik.agent.ui.voice.VoiceVisualizerScreen(
                            initialLanguage = prefs.language,
                            onBack = safePopBack,
                            onRunCommand = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            }
                        )
                    }
                    composable(SalikDestination.SERVICES.route) {
                        com.salik.agent.ui.settings.ServicesManagerScreen(
                            onBack = safePopBack,
                            onOpenModels = { navController.navigate(SalikDestination.MODEL_SELECTION.route) }
                        )
                    }
                    composable(SalikDestination.FINANCE.route) {
                        com.salik.agent.ui.finance.FinanceDashboardScreen(
                            onBack = safePopBack,
                            onAskSalik = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            }
                        )
                    }
                    composable(SalikDestination.SUPER_SMS.route) {
                        val smsPrefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(
                            com.salik.agent.data.model.UserPreferences()
                        )
                        val vm: com.salik.agent.feature.sms.SuperSmsViewModel = viewModel(
                            factory = com.salik.agent.feature.sms.SuperSmsViewModel.Factory(
                                smsDao = appGraph.smsDao,
                                processor = appGraph.smsProcessor,
                                settingsStore = appGraph.smsSettingsStore
                            )
                        )
                        com.salik.agent.feature.sms.SuperSmsScreen(
                            viewModel = vm,
                            onBack = safePopBack,
                            onAskSalik = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            },
                            language = smsPrefs.language
                        )
                    }
                }

                // Floating Pill Navigation Bar matching Aurora Pro mockups
                if (showFloatingNav) {
                    FloatingPillNavBar(
                        currentDestination = currentDestination,
                        onSelect = navigateTo,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 22.dp, vertical = 12.dp)
                    )
                }

                askSheetContext?.let { (label, summary) ->
                    AskFoneClawSheet(
                        contextLabel = label,
                        contextSummary = summary,
                        onAsk = { question ->
                            appGraph.pluginActionBridge.askContextQuestion(
                                contextLabel = label,
                                contextBody = summary,
                                userQuestion = question,
                                failoverRouter = appGraph.failoverRouter
                            )
                        },
                        onDismiss = { askSheetContext = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingPillNavBar(
    currentDestination: androidx.navigation.NavDestination?,
    onSelect: (SalikDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(80.dp),
        shape = RoundedCornerShape(999.dp),
        color = glass.cardFill,
        shadowElevation = if (glass.isDark) 0.dp else 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SalikDestination.bottomBarTabs.forEach { dest ->
                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                val label = dest.label(strings)

                if (dest.isCenterHero) {
                    Surface(
                        onClick = { onSelect(dest) },
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(50.dp)
                            .shadow(10.dp, CircleShape, ambientColor = AuroraLavenderBottom.copy(alpha = 0.55f))
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(AuroraLavenderTop, AuroraLavenderBottom)
                                ),
                                shape = CircleShape
                            )
                            .testTag(dest.testTag)
                            .semantics { contentDescription = label }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = dest.selectedIcon,
                                contentDescription = label,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = { onSelect(dest) },
                        shape = CircleShape,
                        color = if (selected) glass.ctaFill else Color.Transparent,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(dest.testTag)
                            .semantics { contentDescription = label }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = label,
                                tint = if (selected) glass.ctaContent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
