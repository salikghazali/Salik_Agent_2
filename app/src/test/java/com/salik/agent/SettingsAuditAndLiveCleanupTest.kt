package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.feature.settings.BlueprintSettingsHost
import com.salik.agent.feature.settings.OfflineModelsScreen
import com.salik.agent.feature.settings.SettingsCategory
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.live.LiveScreen
import com.salik.agent.ui.live.LiveViewModel
import com.salik.agent.ui.settings.PersonalityScreen
import com.salik.agent.ui.settings.SettingsViewModel
import com.salik.agent.ui.settings.VoiceAudioSettingsSection
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class SettingsAuditAndLiveCleanupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun personalityScreen_showsOnlyPersonaAndVoiceShortcut_noGeneralLanguageOrTheme() {
        var voiceOpened = false
        var backClicked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    PersonalityScreen(
                        preferences = UserPreferences(language = AppLanguage.ENGLISH),
                        onOpenVoiceSettings = { voiceOpened = true },
                        onBack = { backClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("personality_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("assistant_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("save_persona_button").assertIsDisplayed()
        composeRule.onNodeWithTag("bp_settings_lang_en").assertDoesNotExist()

        composeRule.onNodeWithTag("personality_open_voice_button").performClick()
        assertTrue(voiceOpened)
        composeRule.onNodeWithTag("personality_screen_back").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun offlineModelsScreen_showsDownloadSectionAndCloudServicesLink_noCloudProviderPresets() {
        var openServices = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    OfflineModelsScreen(
                        preferences = UserPreferences(language = AppLanguage.ENGLISH),
                        onOpenCloudServices = { openServices = true },
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("offline_models_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("import_local_model_button").assertExists()
        composeRule.onNodeWithText("Free Cloud Providers (Optional Key)").assertDoesNotExist()
        composeRule.onNodeWithTag("offline_models_screen")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("offline_models_open_services"))
        composeRule.onNodeWithTag("offline_models_open_services").performClick()
        assertTrue(openServices)
    }

    @Test
    fun generalCategory_excludesPersonaSection_andMemoryPersonalizationIncludesIt() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val vm = SettingsViewModel(
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository,
            cooldownTracker = app.appGraph.cooldownTracker,
            failoverRouter = app.appGraph.failoverRouter
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    BlueprintSettingsHost(
                        viewModel = vm,
                        initialCategory = SettingsCategory.GENERAL
                    )
                }
            }
        }
        composeRule.waitUntil(5_000L) {
            runCatching {
                composeRule.onNodeWithTag("bp_settings_lang_en").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("assistant_name_input").assertDoesNotExist()
    }

    @Test
    fun memoryPersonalizationCategory_containsPersonaSection() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val vm = SettingsViewModel(
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository,
            cooldownTracker = app.appGraph.cooldownTracker,
            failoverRouter = app.appGraph.failoverRouter
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    BlueprintSettingsHost(
                        viewModel = vm,
                        initialCategory = SettingsCategory.MEMORY_PERSONALIZATION
                    )
                }
            }
        }
        composeRule.waitUntil(5_000L) {
            runCatching {
                composeRule.onNodeWithTag("assistant_name_input").assertExists()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("assistant_name_input").assertExists()
    }

    @Test
    fun liveScreen_andVoiceSettings_omitManualBluetoothAndAudioRouteButtons() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        val liveVm = LiveViewModel(
            appContext = app,
            liveClient = app.appGraph.liveClient,
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    LiveScreen(
                        viewModel = liveVm,
                        onOpenSettings = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_route_speaker").assertDoesNotExist()
        composeRule.onNodeWithTag("live_route_bluetooth").assertDoesNotExist()
        composeRule.onNodeWithTag("live_route_earpiece").assertDoesNotExist()
        composeRule.onNodeWithTag("live_adjust_timeout_button").assertDoesNotExist()
    }

    @Test
    fun voiceAudioSettings_omitsAudioRouteAndLiveModelToggles() {
        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    VoiceAudioSettingsSection(
                        preferences = UserPreferences(),
                        onSelectLiveModel = {},
                        onSelectVoice = {},
                        onSelectAudioRoute = {},
                        onSelectTimeout = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("default_route_speaker").assertDoesNotExist()
        composeRule.onNodeWithTag("default_route_bluetooth").assertDoesNotExist()
        composeRule.onNodeWithTag("default_route_earpiece").assertDoesNotExist()
        composeRule.onNodeWithTag("live_model_chip_${UserPreferences.DEFAULT_LIVE_MODEL}").assertDoesNotExist()
        composeRule.onNodeWithTag("voice_option_puck").assertExists()
    }
}
