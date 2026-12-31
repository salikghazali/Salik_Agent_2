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
import com.salik.agent.ui.settings.SettingsScreen
import com.salik.agent.ui.settings.SettingsViewModel
import com.salik.agent.ui.settings.ToolManagementScreen
import com.salik.agent.ui.tasks.TasksScreen
import com.salik.agent.ui.tasks.TasksViewModel
import com.salik.agent.ui.telegram.TelegramScreen
import com.salik.agent.ui.theme.AuroraLavenderBottom
import com.salik.agent.ui.theme.AuroraLavenderTop
import com.salik.agent.ui.theme.LocalGlassTokens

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
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onOpenTelegram = { navController.navigate(SalikDestination.TELEGRAM.route) },
                            onOpenTools = { navController.navigate(SalikDestination.TOOLS.route) },
                            onOpenKeyVault = { navController.navigate(SalikDestination.KEY_VAULT.route) },
                            onOpenVoiceVisualizer = { navController.navigate(SalikDestination.VOICE_VISUALIZER.route) },
                            onOpenFinance = { navController.navigate(SalikDestination.FINANCE.route) },
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) },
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
                                memoryRepository = appGraph.memoryRepository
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
                        PluginStoreScreen(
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
                                }
                            }
                        )
                    }
                    composable(SalikDestination.ROOM.route) {
                        BotRoomScreen(
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) },
                            onOpenLive = { navController.navigate(SalikDestination.LIVE.route) },
                            onOpenAgents = { navController.navigate(SalikDestination.AGENTS.route) },
                            onOpenTasks = { navController.navigate(SalikDestination.TASKS.route) },
                            onOpenTools = { navController.navigate(SalikDestination.TOOLS.route) },
                            onOpenTelegram = { navController.navigate(SalikDestination.TELEGRAM.route) },
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) }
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
                        AgentsScreen(
                            viewModel = vm,
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) }
                        )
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
                            onOpenSettings = { navController.navigate(SalikDestination.SETTINGS.route) }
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
                        SettingsScreen(
                            viewModel = vm,
                            onOpenServices = { navController.navigate(SalikDestination.SERVICES.route) },
                            onRunWorkflow = { prompt ->
                                pendingChatPrompt = prompt
                                navigateTo(SalikDestination.CHAT)
                            }
                        )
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
                            onOpenModels = { navController.navigate(SalikDestination.SETTINGS.route) }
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
            .height(64.dp),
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
