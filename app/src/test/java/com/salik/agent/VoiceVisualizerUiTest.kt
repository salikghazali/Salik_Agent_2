package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import com.salik.agent.ui.voice.VoiceVisualizerScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class VoiceVisualizerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun initialState_disablesSendUntilTranscriptExists_andDemoToggleShowsSimulatedBadge() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    VoiceVisualizerScreen(
                        initialLanguage = AppLanguage.ENGLISH,
                        onBack = {},
                        onRunCommand = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Voice Visualizer").assertIsDisplayed()
        composeRule.onNodeWithTag("visualizer_run_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("visualizer_demo_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("SIMULATED").assertIsDisplayed()
        composeRule.onNodeWithText("Play Demo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun selectingSamplePhrase_enablesSendAndInvokesCallback() {
        var sentCommand: String? = null
        var backClicked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    VoiceVisualizerScreen(
                        initialLanguage = AppLanguage.ENGLISH,
                        onBack = { backClicked = true },
                        onRunCommand = { sentCommand = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("visualizer_chip_0").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("visualizer_run_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals("Check my battery, RAM, storage, and current time", sentCommand)

        composeRule.onNodeWithTag("visualizer_back_button").performScrollTo().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun switchingToUrdu_updatesHeaderAndSupportsRtl() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    VoiceVisualizerScreen(
                        initialLanguage = AppLanguage.ENGLISH,
                        onBack = {},
                        onRunCommand = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("اردو (RTL)").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("وائس ویو فارم").assertIsDisplayed()
        composeRule.onNodeWithText("تیار").assertIsDisplayed()
    }
}
