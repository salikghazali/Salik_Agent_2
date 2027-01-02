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
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Sms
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
    ),
    APPROVALS(
        route = "salik_approvals",
        selectedIcon = Icons.Filled.Checklist,
        unselectedIcon = Icons.Outlined.Checklist,
        testTag = "nav_approvals"
    ),
    BLUEPRINT_DASHBOARD(
        route = "salik_blueprint_dashboard",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_blueprint_dashboard"
    ),
    MAIL_CONNECTOR(
        route = "salik_mail_connector",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_mail_connector"
    ),
    CALENDAR(
        route = "salik_calendar",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_calendar"
    ),
    DAILY_TASKS(
        route = "salik_daily_tasks",
        selectedIcon = Icons.Filled.Checklist,
        unselectedIcon = Icons.Outlined.Checklist,
        testTag = "nav_daily_tasks"
    ),
    VOICE_NOTES(
        route = "salik_voice_notes",
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_voice_notes"
    ),
    TRAVEL_PLANS(
        route = "salik_travel_plans",
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_travel_plans"
    ),
    CUSTOM_NEWS(
        route = "salik_custom_news",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_custom_news"
    ),
    SPORTS_UPDATES(
        route = "salik_sports_updates",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_sports_updates"
    ),
    ARTIST_UPDATES(
        route = "salik_artist_updates",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_artist_updates"
    ),
    MODEL_SELECTION(
        route = "salik_model_selection",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_model_selection"
    ),
    PERSONALITY(
        route = "salik_personality",
        selectedIcon = Icons.Filled.SmartToy,
        unselectedIcon = Icons.Outlined.SmartToy,
        testTag = "nav_personality"
    ),
    SUPER_SMS(
        route = "salik_super_sms",
        selectedIcon = Icons.Filled.Sms,
        unselectedIcon = Icons.Outlined.Sms,
        testTag = "nav_super_sms"
    ),
    INFO_INBOX(
        route = "salik_info_inbox",
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView,
        testTag = "nav_info_inbox"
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
        TELEGRAM -> strings.v110.navTelegram
        KEY_VAULT -> strings.v110.navKeyVault
        VOICE_VISUALIZER -> strings.v110.navVoiceVisualizer
        SERVICES -> strings.v110.navServices
        FINANCE -> strings.v110.navFinance
        APPROVALS -> strings.v110.navApprovals
        BLUEPRINT_DASHBOARD -> "Dashboard"
        MAIL_CONNECTOR -> "Mail Connector"
        CALENDAR -> "Calendar"
        DAILY_TASKS -> "Daily Tasks"
        VOICE_NOTES -> "Voice Notes"
        TRAVEL_PLANS -> "Travel Plans"
        CUSTOM_NEWS -> "Custom News"
        SPORTS_UPDATES -> "Sports Updates"
        ARTIST_UPDATES -> "Artist Updates"
        MODEL_SELECTION -> "Offline Models"
        PERSONALITY -> "My Personality"
        SUPER_SMS -> "Super SMS"
        INFO_INBOX -> "Info Inbox"
    }

    companion object {
        val bottomBarTabs: List<SalikDestination> = entries.filter { it.showInBottomBar }
    }
}
