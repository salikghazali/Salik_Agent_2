package com.salik.agent

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.plugins.FcPluginStore
import com.salik.agent.feature.plugins.InfoInboxScreen
import com.salik.agent.ui.navigation.SalikDestination
import com.salik.agent.ui.plugins.PluginStoreScreen
import com.salik.agent.ui.plugins.PluginTarget
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CleanupAndCuratedPluginsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pluginStore_excludesCoreItemsAndRoutesInfoInboxToDedicatedScreen() {
        var openedTarget: PluginTarget? = null
        composeRule.setContent {
            SalikTheme {
                PluginStoreScreen(
                    onOpenTarget = { openedTarget = it }
                )
            }
        }

        // Removed core/Settings entries must not exist in Plugin Store
        listOf(
            "system_dashboard",
            "todo_center",
            "telegram_sync",
            "safety_tools",
            "live_voice",
            "enc_backup",
            "ai_services"
        ).forEach { removedId ->
            composeRule.onNodeWithTag("plugin_card_$removedId").assertDoesNotExist()
        }

        // Finance chip replaces Safety chip
        composeRule.onNodeWithTag("plugin_chip_Safety").assertDoesNotExist()
        composeRule.onAllNodes(hasScrollToIndexAction())[0]
            .performScrollToNode(hasTestTag("plugin_chip_Finance"))
        composeRule.onNodeWithTag("plugin_chip_Finance").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("plugin_card_private_finance").assertIsDisplayed()

        // Info Inbox opens dedicated INFO_INBOX target, never Settings
        composeRule.onAllNodes(hasScrollToIndexAction())[0]
            .performScrollToNode(hasTestTag("plugin_chip_Connectors"))
        composeRule.onNodeWithTag("plugin_chip_Connectors").performClick()
        composeRule.onNodeWithTag("plugin_card_info_inbox").assertIsDisplayed().performClick()
        assertEquals(PluginTarget.INFO_INBOX, openedTarget)
        assertEquals("salik_info_inbox", SalikDestination.INFO_INBOX.route)
    }

    @Test
    fun infoInboxScreen_rendersAndTogglesMutedCategory() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = FcPluginStore(context)
        val initialMuted = "custom_news" in store.mutedFeedKeys.value

        composeRule.setContent {
            SalikTheme {
                InfoInboxScreen(
                    pluginStore = store,
                    language = AppLanguage.ENGLISH,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("info_inbox_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("info_inbox_toggle_custom_news").performClick()
        assertTrue(("custom_news" in store.mutedFeedKeys.value) != initialMuted)
    }
}
