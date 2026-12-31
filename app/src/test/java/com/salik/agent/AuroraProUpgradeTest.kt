package com.salik.agent

import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.chat.ChatViewModel
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.i18n.HindiStrings
import com.salik.agent.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuroraProUpgradeTest {

    @Test
    fun normalizeTextModel_migratesLegacyInvalidModel() {
        assertEquals("gemini-3.5-flash-lite", UserPreferences.normalizeTextModel("gemini-3.8-flash"))
        assertEquals("gemini-3.5-flash-lite", UserPreferences.normalizeTextModel("gemini-2." + "5-flash"))
        assertEquals("gemini-3.5-flash-lite", UserPreferences.normalizeTextModel("models/gemini-2." + "5-flash"))
        assertEquals("gemini-3.5-flash-lite", UserPreferences.normalizeTextModel("gemini-2." + "5-pro"))
        assertEquals("gemini-3.5-flash-lite", UserPreferences.normalizeTextModel(""))
        assertEquals("gemini-3.5-flash-lite", UserPreferences.normalizeTextModel("   "))
        assertEquals("gemini-4-neon", UserPreferences.normalizeTextModel("gemini-4-neon"))
        assertEquals("gemini-helium", UserPreferences.normalizeTextModel("gemini-helium"))
        assertEquals("gemini-4-carbon", UserPreferences.normalizeTextModel("gemini-4-carbon"))
    }

    @Test
    fun normalizeLiveModel_migratesLegacyInvalidModel() {
        assertEquals(
            UserPreferences.DEFAULT_LIVE_MODEL,
            UserPreferences.normalizeLiveModel("gemini-2.5-flash-native-audio-preview-12-2025")
        )
        assertEquals(
            UserPreferences.DEFAULT_LIVE_MODEL,
            UserPreferences.normalizeLiveModel("")
        )
        assertEquals(
            "gemini-live-1",
            UserPreferences.normalizeLiveModel("gemini-live-1")
        )
        assertEquals(
            "gemini-4-live",
            UserPreferences.normalizeLiveModel("gemini-4-live")
        )
    }

    @Test
    fun defaults_useAuroraLightAndValidModels() {
        val prefs = UserPreferences()
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
        assertEquals("gemini-3.5-flash-lite", prefs.textModel)
        assertEquals("gemini-live-1", prefs.liveModel)
    }

    @Test
    fun languages_areStrictlyThreeAndHindiStringsResolve() {
        assertEquals(
            listOf(AppLanguage.ENGLISH, AppLanguage.URDU, AppLanguage.HINDI),
            AppLanguage.entries
        )
        assertTrue(stringsFor(AppLanguage.HINDI) === HindiStrings)
        assertTrue(HindiStrings.navHome.isNotBlank())
        assertTrue(HindiStrings.navPlugins.isNotBlank())
    }

    @Test
    fun formatActionableError_returnsHelpfulGuidance() {
        assertEquals(
            "NO_KEYS_CONFIGURED",
            ChatViewModel.formatActionableError(IllegalStateException("NO_KEYS_CONFIGURED"))
        )
        assertTrue(
            ChatViewModel.formatActionableError(IllegalStateException("HTTP 404 model not found"))
                .contains("gemini-3.5-flash-lite")
        )
        assertTrue(
            ChatViewModel.formatActionableError(IllegalStateException("HTTP 401 API_KEY_INVALID"))
                .contains("Settings")
        )
        assertTrue(
            ChatViewModel.formatActionableError(IllegalStateException("HTTP 429 quota exceeded"))
                .contains("Rate limit")
        )
    }

    @Test
    fun robotMood_containsAllElevenLiveStates() {
        assertEquals(11, RobotMood.entries.size)
    }
}
