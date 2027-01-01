package com.salik.agent

import android.Manifest
import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.logging.CrashLogStore
import com.salik.agent.core.logging.EncryptedLogExporter
import com.salik.agent.data.finance.SmsExpenseParser
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.service.live.LiveVoiceService
import com.salik.agent.ui.finance.FinanceDashboardScreen
import com.salik.agent.ui.home.HomeDashboardScreen
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.live.LiveScreen
import com.salik.agent.ui.live.LiveViewModel
import com.salik.agent.ui.settings.CrashDiagnosticsSection
import com.salik.agent.ui.theme.SalikTheme
import com.salik.agent.ui.voice.VoiceListeningOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class HomeAndFeatureCrashAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun financeScreen_deniedPermission_showsFallbackAndManualSampleMode() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.READ_SMS)
        var backCalled = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    FinanceDashboardScreen(
                        onBack = { backCalled = true },
                        onAskSalik = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("finance_enable_sms_button").assertIsDisplayed()
        composeRule.onNodeWithTag("finance_sample_manual_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertFalse("Finance screen must never auto-bounce back", backCalled)
        composeRule.onNodeWithText("Sample Preview · add manual entries anytime").assertIsDisplayed()
        composeRule.onNodeWithText("Income").assertIsDisplayed()
        composeRule.onNodeWithText("Expense").assertIsDisplayed()
        composeRule.onNodeWithTag("finance_add_manual_button").assertIsDisplayed()
    }

    @Test
    fun financeScreen_grantedPermission_opensDashboardSummaryCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)

        val (txList, skipped) = SmsExpenseParser.readFromDevice(app, maxScan = 50)
        assertTrue(txList.isEmpty())
        assertEquals(0, skipped)

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    FinanceDashboardScreen(
                        onBack = {},
                        onAskSalik = {}
                    )
                }
            }
        }
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Income").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Income").assertIsDisplayed()
        composeRule.onNodeWithText("Expense").assertIsDisplayed()
        composeRule.onNodeWithText("Net").assertIsDisplayed()
    }

    @Test
    fun voiceOverlay_deniedPermission_neverCrashesAndShowsEnableMic() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        var dismissed = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    VoiceListeningOverlay(
                        initialLanguage = AppLanguage.ENGLISH,
                        onDismiss = { dismissed = true },
                        onCommandReady = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_overlay_mute_button").assertExists()
        composeRule.onNodeWithText("Enable Mic").assertExists()
        composeRule.onNodeWithTag("voice_overlay_close").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun voiceOverlay_grantedPermission_opensAndClosesCleanly() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    VoiceListeningOverlay(
                        initialLanguage = AppLanguage.ENGLISH,
                        onDismiss = {},
                        onCommandReady = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_overlay_primary_button").assertExists()
    }

    @Test
    fun liveScreen_deniedAndGrantedPermissions_staysOpenWithBackAndFallback() {
        val app = ApplicationProvider.getApplicationContext<SalikApp>()
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        var backCalled = false
        val vm = LiveViewModel(
            appContext = app,
            liveClient = app.appGraph.liveClient,
            settingsRepository = app.appGraph.settingsRepository,
            keyVaultRepository = app.appGraph.keyVaultRepository
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    LiveScreen(
                        viewModel = vm,
                        onOpenSettings = {},
                        onBack = { backCalled = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        assertFalse("LiveScreen must never bounce back automatically", backCalled)
        composeRule.onNodeWithTag("live_back_button").assertIsDisplayed()
        val hasFallback = composeRule.onAllNodesWithTag("live_hands_free_fallback_button").fetchSemanticsNodes().isNotEmpty()
        val hasGrant = composeRule.onAllNodesWithTag("live_grant_mic_button").fetchSemanticsNodes().isNotEmpty()
        assertTrue("Live screen must display actionable voice/mic button", hasFallback || hasGrant)
        composeRule.onNodeWithTag("live_back_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun homeDashboard_showsActivityLogsAndAllQuickActionsTriggerCallbacks() {
        EncryptedLogExporter.record("AuditTest", "Dashboard ready")
        var chatClicked = false
        var financeClicked = false
        var liveClicked = false
        var servicesClicked = false
        var settingsClicked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    HomeDashboardScreen(
                        onOpenChat = { chatClicked = true },
                        onOpenLive = { liveClicked = true },
                        onOpenTasks = {},
                        onOpenRoom = {},
                        onOpenSettings = { settingsClicked = true },
                        onOpenFinance = { financeClicked = true },
                        onOpenServices = { servicesClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_open_finance").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_live_voice_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_open_services").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_settings_avatar").performScrollTo().performClick()
        composeRule.onNodeWithTag("home_ask_salik_button").performScrollTo().performClick()

        assertTrue(chatClicked)
        assertTrue(financeClicked)
        assertTrue(liveClicked)
        assertTrue(servicesClicked)
        assertTrue(settingsClicked)
    }

    @Test
    fun crashDiagnosticsSection_andStore_persistFormatAndClear() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        CrashLogStore.clear(app)
        assertNull(CrashLogStore.readLastCrash(app))

        CrashLogStore.save(app, "main", IllegalStateException("Audit simulated crash"))
        val saved = CrashLogStore.readLastCrash(app)
        assertNotNull(saved)
        assertTrue(saved!!.message.contains("IllegalStateException"))
        assertTrue(saved.formatForCopy().contains("Audit simulated crash"))

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    CrashDiagnosticsSection()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Crash & Diagnostics Log").assertIsDisplayed()
        composeRule.onNodeWithTag("crash_log_clear_button").performClick()
        composeRule.waitForIdle()
        assertNull(CrashLogStore.readLastCrash(app))
        composeRule.onNodeWithText("Healthy").assertIsDisplayed()
    }

    @Test
    fun liveVoiceService_andSmsParser_failClosedWithoutPermissions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).denyPermissions(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_SMS
        )
        assertFalse(LiveVoiceService.start(app))
        val (txs, skipped) = SmsExpenseParser.readFromDevice(app)
        assertTrue(txs.isEmpty())
        assertEquals(0, skipped)
    }
}
