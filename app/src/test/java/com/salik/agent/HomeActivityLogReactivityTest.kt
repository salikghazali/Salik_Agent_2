package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.salik.agent.core.logging.EncryptedLogExporter
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.home.RecentActivityLogsCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class HomeActivityLogReactivityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recentActivityLogsCard_updatesLiveWhenNewTelemetryEntryRecorded() {
        val uniqueMarker = "Live log check ${System.nanoTime()}"

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    RecentActivityLogsCard(
                        language = AppLanguage.ENGLISH,
                        onOpenTasks = {}
                    )
                }
            }
        }

        EncryptedLogExporter.record("AuditTest", uniqueMarker, level = "INFO")
        composeRule.waitForIdle()

        composeRule.onNodeWithText(uniqueMarker).assertIsDisplayed()
    }
}
