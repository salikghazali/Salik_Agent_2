package com.salik.agent

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.salik.agent.automation.ActionApprovalBridge
import com.salik.agent.automation.AutomationDebugLog
import com.salik.agent.automation.DebugLogCategory
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.settings.ContinuousLiveVadCard
import com.salik.agent.feature.settings.ModelOption
import com.salik.agent.feature.settings.ModelSelectionScreen
import com.salik.agent.feature.settings.SecurityGatesStatusCard
import com.salik.agent.feature.settings.SettingsSyncState
import com.salik.agent.ui.chat.AuroraMessageRow
import com.salik.agent.ui.components.LiveAutomationDebugSheet
import com.salik.agent.ui.home.localizedPinnedPluginLabel
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class NextUpgradeVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        AutomationDebugLog.clear()
    }

    @Test
    fun actionApprovalBridge_voiceClassifier_handlesUrduHindiEnglishAndDenyFirst() {
        assertEquals(true, ActionApprovalBridge.classifyVoiceDecision("Yes, send it"))
        assertEquals(true, ActionApprovalBridge.classifyVoiceDecision("ہاں بھیج دو"))
        assertEquals(true, ActionApprovalBridge.classifyVoiceDecision("हाँ भेज दो"))
        assertEquals(true, ActionApprovalBridge.classifyVoiceDecision("haan bhej do"))
        assertEquals(false, ActionApprovalBridge.classifyVoiceDecision("No, don't send it"))
        assertEquals(false, ActionApprovalBridge.classifyVoiceDecision("Cancel"))
        assertEquals(false, ActionApprovalBridge.classifyVoiceDecision("نہیں مت بھیجو"))
        assertEquals(false, ActionApprovalBridge.classifyVoiceDecision("नहीं रद्द करो"))
        assertNull(ActionApprovalBridge.classifyVoiceDecision("What is the weather tomorrow?"))
    }

    @Test
    fun actionApprovalBridge_timeoutFailsClosed_andValidHashApproves() = runBlocking {
        val bridge = ActionApprovalBridge(
            defaultTimeoutMs = 120L,
            notificationPoster = {},
            notificationCanceller = {}
        )
        val timedOut = bridge.requestApproval("send_message", "To Ali: Hello")
        assertFalse(timedOut)
        assertNull(bridge.pendingRequest.value)

        var capturedHash = ""
        val approvedDeferred = async {
            bridge.requestApproval("send_message", "To Ali: Hi", timeoutMs = 2_000L)
        }
        delay(50L)
        val pending = bridge.pendingRequest.value
        assertNotNull(pending)
        capturedHash = pending!!.argsHash
        val voiceResolved = bridge.resolveFromVoice("ہاں بھیج دو")
        assertEquals(true, voiceResolved)
        assertTrue(approvedDeferred.await())
        assertTrue(capturedHash.length == 64)
    }

    @Test
    fun actionApprovalBridge_rejectsHashMismatchFailClosed() = runBlocking {
        val bridge = ActionApprovalBridge(
            defaultTimeoutMs = 2_000L,
            notificationPoster = {},
            notificationCanceller = {}
        )
        val deferred = async {
            bridge.requestApproval("send_message", "To Ali: Hello")
        }
        delay(50L)
        val pending = bridge.pendingRequest.value!!
        bridge.resolveDecision(pending.requestId, approved = true, expectedHash = "tampered_hash", source = "test")
        assertFalse(deferred.await())
        assertNull(bridge.pendingRequest.value)
    }

    @Test
    fun automationDebugLog_enforcesBoundRedactsSecretsAndFilters() {
        repeat(AutomationDebugLog.MAX_ENTRIES + 25) { idx ->
            AutomationDebugLog.live("Frame", "msg #$idx")
        }
        assertEquals(AutomationDebugLog.MAX_ENTRIES, AutomationDebugLog.entries.value.size)

        AutomationDebugLog.approval("Bridge", "Approved send_message")
        AutomationDebugLog.error("Auth", "key=AIzaSySecretKey1234567890123456789012")
        assertEquals(1, AutomationDebugLog.filtered(DebugLogCategory.APPROVAL).size)
        val errText = AutomationDebugLog.filtered(DebugLogCategory.ERROR).first().message
        assertFalse(errText.contains("AIzaSySecretKey"))

        val clip = AutomationDebugLog.formatForClipboard(DebugLogCategory.APPROVAL)
        assertTrue(clip.contains("Approved send_message"))
        AutomationDebugLog.clear()
        assertTrue(AutomationDebugLog.entries.value.isEmpty())
    }

    @Test
    fun liveAutomationDebugSheet_filtersAndClearsEntries() {
        AutomationDebugLog.live("Socket", "SETUP_SENT ok")
        AutomationDebugLog.automation("Router", "WhatsApp OpenApp")
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    LiveAutomationDebugSheet(
                        language = AppLanguage.ENGLISH,
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_debug_log_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("SETUP_SENT ok").assertIsDisplayed()
        composeRule.onNodeWithTag("debug_log_filter_accessibility").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("WhatsApp OpenApp").assertIsDisplayed()
        composeRule.onNodeWithTag("debug_log_clear_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("debug_log_empty").assertIsDisplayed()
    }

    @Test
    fun auroraMessageRow_showsCollapsibleReasoningOnlyWhenEnabled() {
        val msg = MessageEntity(
            id = "m_reason_1",
            conversationId = "c1",
            role = MessageEntity.ROLE_MODEL,
            content = "<think>First check weather data.</think>It is sunny today.",
            status = MessageEntity.STATUS_COMPLETE,
            createdAtMs = 1_700_000_000_000L
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    AuroraMessageRow(
                        message = msg,
                        displayBody = msg.content,
                        isSpeaking = false,
                        showReasoning = true,
                        language = AppLanguage.ENGLISH,
                        onToggleSpeak = {},
                        onShare = {},
                        onRetry = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("It is sunny today.").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_reasoning_toggle_m_reason_1").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_reasoning_content_m_reason_1").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_reasoning_toggle_m_reason_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_reasoning_content_m_reason_1").assertIsDisplayed()
    }

    @Test
    fun localizedSettingsAndModelSelection_renderUrduAndHindiCleanly() {
        assertEquals("کسٹم خبریں", localizedPinnedPluginLabel("custom_news", AppLanguage.URDU))
        assertEquals("कस्टम न्यूज़", localizedPinnedPluginLabel("custom_news", AppLanguage.HINDI))
        assertEquals("Custom News", localizedPinnedPluginLabel("custom_news", AppLanguage.ENGLISH))

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.URDU)) {
                SalikTheme(language = AppLanguage.URDU) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        ContinuousLiveVadCard(
                            syncState = SettingsSyncState(),
                            onVadEnabledChange = {},
                            onVadStartChange = {},
                            onVadEndChange = {},
                            onSilenceDurationChange = {},
                            onInputTranscriptionChange = {},
                            onOutputTranscriptionChange = {},
                            language = AppLanguage.URDU
                        )
                        SecurityGatesStatusCard(language = AppLanguage.HINDI)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("مسلسل لائیو وائس (Auto-VAD)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("सक्रिय सुरक्षा गेट").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun modelSelectionScreen_localizesTitleToHindi() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.HINDI)) {
                SalikTheme(language = AppLanguage.HINDI) {
                    ModelSelectionScreen(
                        cloudModels = listOf(ModelOption("gemini-live-1", "Gemini Live 1", "Live", false, true, true)),
                        localModels = listOf(ModelOption("qwen2.5-0.5b", "Qwen 2.5 0.5B", "Offline", true, false, false)),
                        selectedModelId = "gemini-live-1",
                        onSelectModel = {},
                        language = AppLanguage.HINDI
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("मॉडल चयन").assertIsDisplayed()
        composeRule.onNodeWithText("क्लाउड मॉडल").assertIsDisplayed()
        composeRule.onNodeWithText("ऑन-डिवाइस (ऑफ़लाइन) मॉडल").assertIsDisplayed()
    }
}
