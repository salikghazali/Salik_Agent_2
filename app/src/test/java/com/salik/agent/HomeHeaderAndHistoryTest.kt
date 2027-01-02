package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.automation.AutomationDebugLog
import com.salik.agent.core.logging.EncryptedLogExporter
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.home.HomeDashboardScreen
import com.salik.agent.ui.home.HomeHistorySheet
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class HomeHeaderAndHistoryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetLogs() {
        AutomationDebugLog.clear()
    }

    @Test
    fun homeDashboard_geminiLiveButton_isHorizontallyCentered() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    HomeDashboardScreen(
                        onOpenChat = {},
                        onOpenLive = {},
                        onOpenTasks = {},
                        onOpenRoom = {},
                        onOpenSettings = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val liveBounds = composeRule.onNodeWithTag("home_live_voice_card").getUnclippedBoundsInRoot()
        val fullWidthBounds = composeRule.onNodeWithTag("home_ask_salik_button").getUnclippedBoundsInRoot()

        val liveCenterX = (liveBounds.left.value + liveBounds.right.value) / 2f
        val containerCenterX = (fullWidthBounds.left.value + fullWidthBounds.right.value) / 2f

        assertTrue(
            "Expected Gemini Live pill ($liveCenterX dp) to be centered with container ($containerCenterX dp)",
            abs(liveCenterX - containerCenterX) <= 2f
        )
    }

    @Test
    fun homeDashboard_topLeftButton_opensHistorySheetInsteadOfRoom() {
        val marker = "history-audit-marker-${System.nanoTime()}"
        EncryptedLogExporter.record("Audit", marker)
        AutomationDebugLog.live("WS", "Connected live frame")
        var roomOpened = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    HomeDashboardScreen(
                        onOpenChat = {},
                        onOpenLive = {},
                        onOpenTasks = {},
                        onOpenRoom = { roomOpened = true },
                        onOpenSettings = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Open History").assertIsDisplayed()
        composeRule.onNodeWithTag("home_menu_button").performClick()
        composeRule.waitForIdle()

        assertFalse("Top-left History button must not open Bot Room/Settings", roomOpened)
        composeRule.onNodeWithTag("home_history_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_filter_chats").assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_filter_tasks").assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_filter_logs").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(marker).assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_close_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun homeHistorySheet_localizesToHindiAndUrdu() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.HINDI)) {
                SalikTheme(language = AppLanguage.HINDI) {
                    HomeHistorySheet(
                        appGraph = app.appGraph,
                        language = AppLanguage.HINDI,
                        onOpenChat = {},
                        onOpenTasks = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("इतिहास").assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_filter_logs").assertIsDisplayed()
    }

    @Test
    fun homeHistorySheet_localizesToUrdu() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.URDU)) {
                SalikTheme(language = AppLanguage.URDU) {
                    HomeHistorySheet(
                        appGraph = app.appGraph,
                        language = AppLanguage.URDU,
                        onOpenChat = {},
                        onOpenTasks = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ہسٹری").assertIsDisplayed()
        composeRule.onNodeWithTag("home_history_filter_chats").assertIsDisplayed()
    }
}
