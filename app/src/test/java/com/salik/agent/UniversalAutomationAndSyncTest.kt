package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.salik.agent.automation.AgentTool
import com.salik.agent.automation.AppPackages
import com.salik.agent.automation.CommandRouter
import com.salik.agent.feature.settings.ContinuousLiveVadCard
import com.salik.agent.feature.settings.LocalModelEngineTuningCard
import com.salik.agent.feature.settings.SecurityGatesStatusCard
import com.salik.agent.feature.settings.SettingsSyncSpec
import com.salik.agent.feature.settings.SettingsSyncState
import com.salik.agent.feature.settings.SyncedPluginsFeedsCard
import com.salik.agent.feature.settings.UniversalMobileControlCard
import com.salik.agent.service.live.LiveMessageParser
import com.salik.agent.service.live.LiveServerEvent
import com.salik.agent.service.live.LiveSetupBuilder
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import okio.ByteString.Companion.encodeUtf8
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
class UniversalAutomationAndSyncTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveSetupBuilder_includesAutomaticVadAndRespectsTranscriptionFlags() {
        val frame = LiveSetupBuilder.buildSetupFrame(
            modelId = "gemini-live-1",
            systemInstruction = "Be helpful",
            resumptionHandle = null,
            vadEnabled = true,
            vadStartSensitivity = "START_SENSITIVITY_HIGH",
            vadEndSensitivity = "END_SENSITIVITY_LOW",
            vadPrefixPaddingMs = 300,
            vadSilenceDurationMs = 800,
            inputTranscriptionEnabled = true,
            outputTranscriptionEnabled = false
        )
        val setup = frame.getJSONObject("setup")
        val vad = setup.getJSONObject("realtimeInputConfig").getJSONObject("automaticActivityDetection")
        assertFalse(vad.getBoolean("disabled"))
        assertEquals("START_SENSITIVITY_HIGH", vad.getString("startOfSpeechSensitivity"))
        assertEquals("END_SENSITIVITY_LOW", vad.getString("endOfSpeechSensitivity"))
        assertEquals(300, vad.getInt("prefixPaddingMs"))
        assertEquals(800, vad.getInt("silenceDurationMs"))
        assertTrue(setup.has("inputAudioTranscription"))
        assertFalse(setup.has("outputAudioTranscription"))
    }

    @Test
    fun binaryWebSocketSetupCompleteFrame_parsesViaUtf8Decode() {
        val binary = """{"setupComplete":{}}""".encodeUtf8()
        val events = LiveMessageParser.parse(binary.utf8())
        assertTrue(events.any { it is LiveServerEvent.SetupComplete })
    }

    @Test
    fun commandRouter_handlesUrduRomanUrduHindiAndEnglish() {
        val waSend = CommandRouter.route("واٹس ایپ پر Ali کو Hello بھیجو").first()
        assertTrue(waSend is AgentTool.SendMessage)
        assertEquals("Ali", (waSend as AgentTool.SendMessage).target)
        assertEquals("Hello", waSend.message)

        val yt = CommandRouter.route("YouTube par quran urdu search").first()
        assertTrue(yt is AgentTool.YouTubeSearch)

        val google = CommandRouter.route("گوگل پر weather Lahore سرچ کرو").first()
        assertTrue(google is AgentTool.GoogleSearch)

        val files = CommandRouter.route("report.pdf file dhoond").first()
        assertTrue(files is AgentTool.SearchFiles)

        val openWa = CommandRouter.route("WhatsApp کھولو").first()
        assertTrue(openWa is AgentTool.OpenApp)
        assertEquals("com.whatsapp", (openWa as AgentTool.OpenApp).packageName)

        assertEquals("com.google.android.youtube", AppPackages.resolve("यूट्यूब"))
        assertTrue(CommandRouter.route("واپس").first() is AgentTool.PressBack)
        assertTrue(CommandRouter.route("home").first() is AgentTool.PressHome)
        assertTrue(CommandRouter.route("scroll down").first() is AgentTool.Scroll)
    }

    @Test
    fun settingsSyncSpec_excludesDeprecatedModesAndNormalizesVad() {
        assertEquals(listOf("CONTINUOUS_LIVE"), SettingsSyncSpec.allowedVoiceModes)
        assertTrue("handsfree_enabled" in SettingsSyncSpec.deprecatedKeys)
        assertTrue("push_to_talk_enabled" in SettingsSyncSpec.deprecatedKeys)
        assertTrue("show_attachment_icons" in SettingsSyncSpec.deprecatedKeys)
        assertTrue("show_all_settings_row" in SettingsSyncSpec.deprecatedKeys)
        assertFalse("gemini-2.0-flash-exp" in SettingsSyncSpec.allowedLiveModels)
        assertEquals("START_SENSITIVITY_LOW", SettingsSyncSpec.normalizeVadStart("LOW"))
        assertEquals("START_SENSITIVITY_HIGH", SettingsSyncSpec.normalizeVadStart("anything"))
        assertEquals("END_SENSITIVITY_HIGH", SettingsSyncSpec.normalizeVadEnd("HIGH"))
        assertEquals("END_SENSITIVITY_LOW", SettingsSyncSpec.normalizeVadEnd(null))
    }

    @Test
    fun syncedContinuousLiveVadCard_omitsSeparateHandsFreeAndPushToTalkToggles() {
        var vadToggled = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ContinuousLiveVadCard(
                        syncState = SettingsSyncState(),
                        onVadEnabledChange = { vadToggled = true },
                        onVadStartChange = {},
                        onVadEndChange = {},
                        onSilenceDurationChange = {},
                        onInputTranscriptionChange = {},
                        onOutputTranscriptionChange = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("synced_continuous_live_vad_card").assertIsDisplayed()
        composeRule.onNodeWithText("Push-to-Talk").assertDoesNotExist()
        composeRule.onNodeWithText("Tap to Speak").assertDoesNotExist()
        composeRule.onNodeWithTag("sync_vad_enabled_switch").performClick()
        assertTrue(vadToggled)
    }

    @Test
    fun syncedSecurityGatesAndMobileControlAndLocalTuning_renderCleanly() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        SecurityGatesStatusCard()
                        SyncedPluginsFeedsCard(
                            enabledPluginIds = setOf("voice_notes"),
                            pinnedPluginIds = emptySet(),
                            onToggleEnabled = {},
                            onTogglePinnedOnHome = { _, _ -> }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Approval Hash Invalidation").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("DNS Rebinding Guard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Path Traversal / ZIP Slip Guard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Stale Snapshot Guard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Custom News").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Voice Notes").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun universalMobileControlAndLocalEngineCards_renderCleanly() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        LocalModelEngineTuningCard(
                            syncState = SettingsSyncState(),
                            onReasoningFilterChange = {},
                            onMaxTokensChange = {},
                            onContextSizeChange = {},
                            onTemperatureChange = {},
                            onTopPChange = {},
                            onShowReasoningChange = {},
                            onFallbackModelChange = {}
                        )
                        UniversalMobileControlCard(
                            accessibilityEnabled = true,
                            syncState = SettingsSyncState(),
                            onUniversalUiEngineChange = {},
                            onWhatsAppFallbackChange = {},
                            onContinuousLiveVadChange = {},
                            onTogglePackage = { _, _ -> }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reasoning Filter (<think> strip)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Universal Screen Understanding").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WhatsApp Smart Search Fallback").performScrollTo().assertIsDisplayed()
    }
}
