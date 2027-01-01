package com.salik.agent

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.ui.chat.AuroraComposerBar
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class ChatComposerClickTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compact360dp_allComposerButtonsHave48dpTargetsAndFireDistinctCallbacks() {
        var plusClicks = 0
        var attachClicks = 0
        var galleryClicks = 0
        var micClicks = 0
        var sendClicks = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        AuroraComposerBar(
                            text = "Hello Salik",
                            attachments = emptyList(),
                            isStreaming = false,
                            isDictating = false,
                            dictationRms = 0f,
                            dictationHint = null,
                            speechLanguage = SpeechLanguage.AUTO,
                            dictationAutoSend = false,
                            canSend = true,
                            modelBadge = "gemini-3.5-flash",
                            onTextChange = {},
                            onSend = { sendClicks++ },
                            onStop = {},
                            onOpenPlusSheet = { plusClicks++ },
                            onAttachFile = { attachClicks++ },
                            onAttachImage = { galleryClicks++ },
                            onRemoveAttachment = {},
                            onCycleSpeechLanguage = {},
                            onToggleAutoSend = {},
                            onMicDictateClick = { micClicks++ }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val expectedTags = listOf(
            "chat_plus_button",
            "chat_mic_dictate_button",
            "chat_send_button"
        )
        expectedTags.forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
                .performClick()
        }
        composeRule.onNodeWithTag("chat_attach_button").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_gallery_button").assertDoesNotExist()
        composeRule.waitForIdle()

        assertEquals(1, plusClicks)
        assertEquals(0, attachClicks)
        assertEquals(0, galleryClicks)
        assertEquals(1, micClicks)
        assertEquals(1, sendClicks)
    }

    @Test
    fun simulatedImeCompactViewport_dictatingComposerAndStopButtonStayClickable() {
        var plusClicks = 0
        var attachClicks = 0
        var galleryClicks = 0
        var micClicks = 0
        var stopClicks = 0
        var langClicks = 0
        var autoSendClicks = 0
        var settingsClicks = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    // Simulates a compact 360dp phone with keyboard open leaving reduced height
                    Column(
                        modifier = Modifier
                            .width(360.dp)
                            .height(340.dp)
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        AuroraComposerBar(
                            text = "Draft",
                            attachments = emptyList(),
                            isStreaming = true,
                            isDictating = true,
                            dictationRms = 0.6f,
                            dictationHint = "Mic permission blocked. Tap Settings to enable Microphone.",
                            speechLanguage = SpeechLanguage.URDU,
                            dictationAutoSend = true,
                            canSend = true,
                            modelBadge = "gemini-3.5-flash",
                            onTextChange = {},
                            onSend = {},
                            onStop = { stopClicks++ },
                            onOpenPlusSheet = { plusClicks++ },
                            onAttachFile = { attachClicks++ },
                            onAttachImage = { galleryClicks++ },
                            onRemoveAttachment = {},
                            onCycleSpeechLanguage = { langClicks++ },
                            onToggleAutoSend = { autoSendClicks++ },
                            onMicDictateClick = { micClicks++ },
                            showMicSettingsButton = true,
                            onOpenAppSettings = { settingsClicks++ }
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val composerTags = listOf(
            "chat_plus_button",
            "chat_mic_dictate_button",
            "chat_stop_button",
            "dictation_open_app_settings",
            "dictation_lang_chip",
            "dictation_autosend_chip"
        )
        composerTags.forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .performClick()
        }
        composeRule.onNodeWithTag("chat_attach_button").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_gallery_button").assertDoesNotExist()
        composeRule.waitForIdle()

        assertEquals(1, plusClicks)
        assertEquals(0, attachClicks)
        assertEquals(0, galleryClicks)
        assertEquals(1, micClicks)
        assertEquals(1, stopClicks)
        assertEquals(1, settingsClicks)
        assertEquals(1, langClicks)
        assertEquals(1, autoSendClicks)
    }
}
