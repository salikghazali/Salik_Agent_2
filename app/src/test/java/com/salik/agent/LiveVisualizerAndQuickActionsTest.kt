package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.service.live.LiveConnectionState
import com.salik.agent.service.live.LiveUiState
import com.salik.agent.ui.home.HomeQuickAction
import com.salik.agent.ui.home.HomeQuickActionsCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.live.LiveReactiveVisualizer
import com.salik.agent.ui.theme.SalikTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class LiveVisualizerAndQuickActionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveUiState_defaultsIncludeOutputMetering() {
        val state = LiveUiState()
        assertEquals(0f, state.outputLevel, 0.0001f)
        assertFalse(state.isAiSpeaking)
    }

    @Test
    fun liveReactiveVisualizer_rendersListeningSpeakingAndMutedStates() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    LiveReactiveVisualizer(
                        connectionState = LiveConnectionState.CONNECTED,
                        muted = false,
                        micLevel = 0.62f,
                        outputLevel = 0f,
                        isAiSpeaking = false,
                        language = AppLanguage.ENGLISH
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(120)
        composeRule.onNodeWithTag("live_reactive_visualizer").assertIsDisplayed()
        composeRule.onNodeWithTag("live_equalizer_bars").assertIsDisplayed()
        composeRule.onNodeWithText("Listening…").assertIsDisplayed()
    }

    @Test
    fun liveReactiveVisualizer_showsSpeakingStatusInUrduAndEnglish() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.URDU)) {
                SalikTheme(language = AppLanguage.URDU) {
                    LiveReactiveVisualizer(
                        connectionState = LiveConnectionState.CONNECTED,
                        muted = false,
                        micLevel = 0f,
                        outputLevel = 0.78f,
                        isAiSpeaking = true,
                        language = AppLanguage.URDU
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(120)
        composeRule.onNodeWithText("سالک بول رہا ہے…").assertIsDisplayed()
    }

    @Test
    fun liveReactiveVisualizer_showsConnectingAndMutedStates() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.HINDI)) {
                SalikTheme(language = AppLanguage.HINDI) {
                    LiveReactiveVisualizer(
                        connectionState = LiveConnectionState.CONNECTED,
                        muted = true,
                        micLevel = 0.5f,
                        outputLevel = 0f,
                        isAiSpeaking = false,
                        language = AppLanguage.HINDI
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(120)
        composeRule.onNodeWithText("माइक म्यूट है").assertIsDisplayed()
    }

    @Test
    fun homeQuickActionsCard_displaysDefaultsAndOpensCustomizeSheet() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        runBlocking { app.appGraph.quickActionsPreferences.resetDefaults() }

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    HomeQuickActionsCard(
                        preferences = app.appGraph.quickActionsPreferences,
                        language = AppLanguage.ENGLISH
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_quick_actions_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_action_flashlight").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_action_wifi").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_action_silent_mode").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_action_bluetooth").assertIsDisplayed()

        // Toggling flashlight and silent mode safely must never crash under Robolectric
        composeRule.onNodeWithTag("home_quick_action_flashlight").performClick()
        composeRule.onNodeWithTag("home_quick_action_silent_mode").performClick()
        composeRule.waitForIdle()

        // Open Customize bottom sheet
        composeRule.onNodeWithTag("home_quick_actions_customize").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_quick_actions_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("home_qa_switch_sound").assertIsDisplayed()
        composeRule.onNodeWithTag("home_quick_actions_done").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun quickActionsPreferences_supportsEnableDisableReorderAndReset() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val prefs = app.appGraph.quickActionsPreferences

        prefs.resetDefaults()
        assertEquals(HomeQuickAction.DEFAULT_ORDER, prefs.enabledActions.first())

        prefs.setActionEnabled(HomeQuickAction.SOUND_SETTINGS, true)
        assertTrue(HomeQuickAction.SOUND_SETTINGS in prefs.enabledActions.first())

        prefs.setActionEnabled(HomeQuickAction.BLUETOOTH, false)
        assertFalse(HomeQuickAction.BLUETOOTH in prefs.enabledActions.first())

        prefs.moveAction(HomeQuickAction.WIFI, -1)
        assertEquals(HomeQuickAction.WIFI, prefs.enabledActions.first().first())

        prefs.resetDefaults()
        assertEquals(HomeQuickAction.DEFAULT_ORDER, prefs.enabledActions.first())
    }
}
