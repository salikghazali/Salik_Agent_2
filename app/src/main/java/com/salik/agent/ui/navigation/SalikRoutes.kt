package com.salik.agent.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.ui.graphics.vector.ImageVector
import com.salik.agent.ui.i18n.SalikStrings

enum class SalikDestination(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val showInBottomBar: Boolean = false,
    val isCenterHero: Boolean = false
) {
    HOME(
        route = "salik_home",
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_home",
        showInBottomBar = true
    ),
    EXPLORE(
        route = "salik_explore",
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_explore",
        showInBottomBar = true
    ),
    CHAT(
        route = "salik_chat",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_chat",
        showInBottomBar = true,
        isCenterHero = true
    ),
    PLUGINS(
        route = "salik_plugins",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_plugins",
        showInBottomBar = true
    ),
    ROOM(
        route = "salik_room",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_room",
        showInBottomBar = true
    ),
    // Secondary destinations reachable from Home, Chat, Room, and Plugin Store
    LIVE(
        route = "salik_live",
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_live"
    ),
    AGENTS(
        route = "salik_agents",
        selectedIcon = Icons.Filled.SmartToy,
        unselectedIcon = Icons.Outlined.SmartToy,
        testTag = "nav_agents"
    ),
    TASKS(
        route = "salik_tasks",
        selectedIcon = Icons.Filled.Checklist,
        unselectedIcon = Icons.Outlined.Checklist,
        testTag = "nav_tasks"
    ),
    SETTINGS(
        route = "salik_settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    ),
    TOOLS(
        route = "salik_tools",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tools"
    ),
    TELEGRAM(
        route = "salik_telegram",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_telegram"
    ),
    KEY_VAULT(
        route = "salik_key_vault",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_key_vault"
    ),
    VOICE_VISUALIZER(
        route = "salik_voice_visualizer",
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_voice_visualizer"
    ),
    SERVICES(
        route = "salik_services",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_services"
    ),
    FINANCE(
        route = "salik_finance",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_finance"
    );

    fun label(strings: SalikStrings): String = when (this) {
        HOME -> strings.navHome
        EXPLORE -> strings.navExplore
        CHAT -> strings.navChat
        PLUGINS -> strings.navPlugins
        ROOM -> strings.navRoom
        LIVE -> strings.navLive
        AGENTS -> strings.navAgents
        TASKS -> strings.navTasks
        SETTINGS -> strings.navSettings
        TOOLS -> strings.navTools
        TELEGRAM -> "Telegram"
        KEY_VAULT -> "API Key Vault"
        VOICE_VISUALIZER -> "Voice Visualizer"
        SERVICES -> "AI Services"
        FINANCE -> "Finance"
    }

    companion object {
        val bottomBarTabs: List<SalikDestination> = entries.filter { it.showInBottomBar }
    }
}
