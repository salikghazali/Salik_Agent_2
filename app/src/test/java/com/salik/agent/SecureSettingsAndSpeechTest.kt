package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.crypto.AesGcmCrypto
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.settings.SecureSettingsPanel
import com.salik.agent.ui.theme.SalikTheme
import com.salik.agent.ui.voice.BilingualVoiceCommandParser
import com.salik.agent.ui.voice.HandsFreeSpeechManager
import com.salik.agent.ui.voice.VoiceCommandIntent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class SecureSettingsAndSpeechTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestAesGcmCipherEngine(private val key: SecretKey) : CipherEngine {
        override val providerLabel: String = "Test AES-256-GCM"
        override fun encrypt(plainText: String): String = AesGcmCrypto.encrypt(plainText, key)
        override fun decrypt(encodedPayload: String): String = AesGcmCrypto.decrypt(encodedPayload, key)
    }

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun bilingualParser_recognizesUrduRomanAndEnglishCommands() {
        assertEquals(VoiceCommandIntent.OpenSettings, BilingualVoiceCommandParser.parse("سیٹنگز کھولو"))
        assertEquals(VoiceCommandIntent.OpenSettings, BilingualVoiceCommandParser.parse("settings kholo"))
        assertEquals(VoiceCommandIntent.OpenSettings, BilingualVoiceCommandParser.parse("Open settings please"))

        assertEquals(
            VoiceCommandIntent.SwitchLanguage(AppLanguage.URDU),
            BilingualVoiceCommandParser.parse("اردو کرو")
        )
        assertEquals(
            VoiceCommandIntent.SwitchLanguage(AppLanguage.URDU),
            BilingualVoiceCommandParser.parse("urdu karo")
        )
        assertEquals(
            VoiceCommandIntent.SwitchLanguage(AppLanguage.URDU),
            BilingualVoiceCommandParser.parse("Switch to Urdu")
        )

        assertEquals(
            VoiceCommandIntent.SwitchLanguage(AppLanguage.ENGLISH),
            BilingualVoiceCommandParser.parse("انگلش کرو")
        )
        assertEquals(
            VoiceCommandIntent.SwitchLanguage(AppLanguage.ENGLISH),
            BilingualVoiceCommandParser.parse("Switch to English")
        )

        assertEquals(VoiceCommandIntent.StopListening, BilingualVoiceCommandParser.parse("سننا بند کرو"))
        assertEquals(VoiceCommandIntent.StopListening, BilingualVoiceCommandParser.parse("Stop listening"))
        assertEquals(VoiceCommandIntent.ToggleAutoSpeak(false), BilingualVoiceCommandParser.parse("Mute voice"))
        assertEquals(VoiceCommandIntent.ToggleAutoSpeak(true), BilingualVoiceCommandParser.parse("Speak replies"))
        assertEquals(
            VoiceCommandIntent.GeneralQuery("Today weather in Lahore"),
            BilingualVoiceCommandParser.parse("Today weather in Lahore")
        )
    }

    @Test
    fun handsFreeSpeechManager_guardsPermissionAndReleasesCleanly() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val manager = HandsFreeSpeechManager(app)

        // Robolectric default does not grant RECORD_AUDIO
        assertFalse(manager.hasRecordAudioPermission())
        assertFalse(manager.startListening())
        assertTrue(manager.state.value.errorMessage?.contains("permission", ignoreCase = true) == true)

        manager.stopListening()
        manager.release()
        assertFalse(manager.state.value.isListening)
    }

    @Test
    fun secureSettingsPanel_encryptsKeyInDataStore_andUpdatesPreferencesAndVoiceLocales() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val vaultFile = tempFolder.newFile("secure_panel_vault.preferences_pb")
            val settingsFile = tempFolder.newFile("secure_panel_settings.preferences_pb")
            val vaultDs = PreferenceDataStoreFactory.create(scope = scope) { vaultFile }
            val settingsDs = PreferenceDataStoreFactory.create(scope = scope) { settingsFile }

            val keyVaultRepo = KeyVaultRepository(vaultDs, TestAesGcmCipherEngine(generateKey()))
            val settingsRepo = SettingsRepository(settingsDs)
            val rawSecret = "AIzaSySecureSettingsPanelTestKey_987654"

            composeRule.setContent {
                val prefs by settingsRepo.preferencesFlow.collectAsStateWithLifecycle(UserPreferences())
                val vault by keyVaultRepo.vaultFlow.collectAsStateWithLifecycle(VaultSnapshot())
                CompositionLocalProvider(LocalSalikStrings provides stringsFor(prefs.language)) {
                    SalikTheme(language = prefs.language) {
                        androidx.compose.foundation.layout.Column(
                            modifier = androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())
                        ) {
                            SecureSettingsPanel(
                                preferences = prefs,
                                vault = vault,
                                settingsRepository = settingsRepo,
                                keyVaultRepository = keyVaultRepo
                            )
                        }
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("secure_datastore_settings_panel").assertIsDisplayed()

            // Validation rejects short key
            composeRule.onNodeWithTag("secure_key_label_input").performTextInput("Short")
            composeRule.onNodeWithTag("secure_key_value_input").performTextInput("12345")
            composeRule.onNodeWithTag("secure_save_key_button").performClick()
            composeRule.waitUntil(5_000L) {
                runCatching {
                    composeRule.onNodeWithTag("secure_settings_status").assertExists()
                    true
                }.getOrDefault(false)
            }

            // Valid key encrypts into DataStore
            composeRule.onNodeWithTag("secure_key_label_input").performTextClearance()
            composeRule.onNodeWithTag("secure_key_label_input").performTextInput("Primary Key")
            composeRule.onNodeWithTag("secure_key_value_input").performTextClearance()
            composeRule.onNodeWithTag("secure_key_value_input").performTextInput(rawSecret)
            composeRule.onNodeWithTag("secure_save_key_button").performClick()

            composeRule.waitUntil(5_000L) {
                runBlocking {
                    keyVaultRepo.vaultFlow.first().activeGeminiKeyCount == 1
                }
            }

            val rawJson = runBlocking {
                vaultDs.data.first()[stringPreferencesKey("gemini_keys_json")].orEmpty()
            }
            assertTrue("Vault JSON should be populated", rawJson.isNotBlank())
            assertFalse("Plaintext API key must never appear in DataStore", rawJson.contains(rawSecret))

            // DataStore preference switch + language selection
            composeRule.onNodeWithTag("secure_pref_autospeak_switch").performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                runBlocking { settingsRepo.preferencesFlow.first().autoSpeakReplies }
            }

            composeRule.onNodeWithTag("secure_pref_lang_urdu").performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                runBlocking { settingsRepo.preferencesFlow.first().language == AppLanguage.URDU }
            }

            // Hands-Free SpeechRecognizer card controls exist and switch locale
            composeRule.onNodeWithTag("hands_free_locale_english").performScrollTo().performClick()
            composeRule.onNodeWithTag("hands_free_locale_urdu").performScrollTo().performClick()
            composeRule.onNodeWithTag("hands_free_mic_toggle").performScrollTo().assertExists()
        } finally {
            scope.cancel()
        }
    }
}
