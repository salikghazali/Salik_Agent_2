package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.salik.agent.data.localai.ThinkTagParser
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.settings.ModelOption
import com.salik.agent.feature.settings.ModelSelectionScreen
import com.salik.agent.service.live.GeminiLiveClient
import com.salik.agent.service.live.LiveConnectionState
import com.salik.agent.service.live.LiveMessageParser
import com.salik.agent.service.live.LiveServerEvent
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.room.BotRoomScreen
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class FiveFixesVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun modelSelectionScreen_rendersCloudAndLocalAndTriggersSelection() {
        var selected: ModelOption? = null
        var backClicked = false
        val cloud = listOf(
            ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite", "Fast cloud", isLocal = false, isInstalled = true)
        )
        val local = listOf(
            ModelOption("local:qwen25-05b", "Qwen 2.5 0.5B Instruct", "On-device", isLocal = true, isInstalled = true)
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ModelSelectionScreen(
                        cloudModels = cloud,
                        localModels = local,
                        selectedModelId = "gemini-3.5-flash-lite",
                        onSelectModel = { selected = it },
                        onBack = { backClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("model_selection_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Cloud Models").assertIsDisplayed()
        composeRule.onNodeWithText("On-Device (Offline) Models").assertIsDisplayed()
        composeRule.onNodeWithText("Qwen 2.5 0.5B Instruct").performClick()
        assertEquals("local:qwen25-05b", selected?.id)
        composeRule.onNodeWithTag("model_selection_back").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun botRoomScreen_omitsAllSettingsAndRoutesQuickItemsIndependently() {
        var modelSelectionClicked = false
        var personalityClicked = false
        var voiceLiveClicked = false
        var servicesClicked = false
        var toolsClicked = false
        var telegramClicked = false
        var dashboardClicked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    BotRoomScreen(
                        onOpenSettings = {},
                        onOpenLive = { voiceLiveClicked = true },
                        onOpenAgents = {},
                        onOpenTasks = {},
                        onOpenTools = { toolsClicked = true },
                        onOpenTelegram = { telegramClicked = true },
                        onOpenServices = { servicesClicked = true },
                        onOpenDashboard = { dashboardClicked = true },
                        onOpenPersonality = { personalityClicked = true },
                        onOpenModelSelection = { modelSelectionClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("All Settings").assertDoesNotExist()
        composeRule.onNodeWithTag("room_row_model_selection").performScrollTo().performClick()
        composeRule.onNodeWithTag("room_row_personality").performScrollTo().performClick()
        composeRule.onNodeWithTag("room_row_voice_live").performScrollTo().performClick()
        composeRule.onNodeWithTag("room_row_ai_services").performScrollTo().performClick()
        composeRule.onNodeWithTag("room_row_tools").performScrollTo().performClick()
        composeRule.onNodeWithTag("room_row_telegram").performScrollTo().performClick()
        composeRule.onNodeWithTag("room_row_dashboard").performScrollTo().performClick()

        assertTrue(modelSelectionClicked)
        assertTrue(personalityClicked)
        assertTrue(voiceLiveClicked)
        assertTrue(servicesClicked)
        assertTrue(toolsClicked)
        assertTrue(telegramClicked)
        assertTrue(dashboardClicked)
    }

    @Test
    fun liveProtocol_parsesErrorJsonAndClassifiesErrorsAndHasSetupSentState() {
        val states = LiveConnectionState.values().toSet()
        assertTrue(LiveConnectionState.SETUP_SENT in states)
        assertTrue(LiveConnectionState.ERROR in states)

        val errorJson = """{"error":{"code":403,"message":"API key not valid. Please pass a valid API key."}}"""
        val events = LiveMessageParser.parse(errorJson)
        assertTrue(events.any { it is LiveServerEvent.Error })
        val err = events.filterIsInstance<LiveServerEvent.Error>().first()
        assertEquals(403, err.code)

        val keyMsg = GeminiLiveClient.classifyLiveError(403, err.message)
        assertTrue(keyMsg.contains("API key", ignoreCase = true))

        val modelMsg = GeminiLiveClient.classifyLiveError(404, "model not found for bidiGenerateContent")
        assertTrue(modelMsg.contains("model", ignoreCase = true) || modelMsg.contains("Live", ignoreCase = true))

        val netMsg = GeminiLiveClient.classifyLiveError(null, "timeout waiting for handshake")
        assertTrue(netMsg.contains("timeout", ignoreCase = true) || netMsg.contains("network", ignoreCase = true))
    }

    @Test
    fun thinkTagParser_separatesReasoningAndBuildsFriendlyLocalizedFallbacks() {
        val (visibleClosed, reasoningClosed) = ThinkTagParser.splitThinkingAndAnswer(
            "<think>2 + 2 is 4</think>The answer is 4.<|im_end|>"
        )
        assertEquals("The answer is 4.", visibleClosed)
        assertEquals("2 + 2 is 4", reasoningClosed)

        val (visibleUnclosed, reasoningUnclosed) = ThinkTagParser.splitThinkingAndAnswer(
            "<think>Let me analyze step by step forever..."
        )
        assertEquals("", visibleUnclosed)
        assertTrue(reasoningUnclosed.contains("analyze"))

        assertEquals(1024, ThinkTagParser.recommendedMaxNewTokens(1_000L))
        assertEquals(1536, ThinkTagParser.recommendedMaxNewTokens(1_600L))
        assertEquals(2048, ThinkTagParser.recommendedMaxNewTokens(3_000L))
        assertEquals(0.6f, ThinkTagParser.DEFAULT_TEMPERATURE, 0.001f)
        assertEquals(0.3f, ThinkTagParser.RETRY_TEMPERATURE, 0.001f)

        val enFallback = ThinkTagParser.buildFriendlyFallback("hello", "DeepSeek-R1 1.5B")
        assertTrue(enFallback.contains("Qwen 2.5 0.5B Instruct"))
        assertFalse(enFallback.contains("raw tokens exhausted", ignoreCase = true))

        val urFallback = ThinkTagParser.buildFriendlyFallback("السلام علیکم", "DeepSeek-R1 1.5B")
        assertTrue(urFallback.contains("Qwen 2.5 0.5B Instruct"))
        assertTrue(urFallback.any { it in '\u0600'..'\u06FF' })

        val hiFallback = ThinkTagParser.buildFriendlyFallback("नमस्ते", "DeepSeek-R1 1.5B")
        assertTrue(hiFallback.contains("Qwen 2.5 0.5B Instruct"))
        assertTrue(hiFallback.any { it in '\u0900'..'\u097F' })
    }
}
