package com.salik.agent

import com.salik.agent.core.i18n.SmsAppStrings
import com.salik.agent.core.i18n.SmsStrKey
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.service.live.GeminiLiveClient
import com.salik.agent.service.live.LiveSetupBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLive1007FixTest {

    @Test
    fun wsUrl_neverContainsKeyQueryParam_andUsesV1BetaEndpoint() {
        val url = LiveSetupBuilder.buildWsUrl("AIzaSyDummyTestKey123456")
        assertTrue(url.contains("v1beta.GenerativeService.BidiGenerateContent"))
        assertFalse("WebSocket URL must NOT include ?key= query param", url.contains("?key="))
        assertFalse("WebSocket URL must NOT leak API key", url.contains("AIzaSy"))

        val headers = LiveSetupBuilder.buildHandshakeHeaders("AIzaSyDummyTestKey123456")
        assertEquals("AIzaSyDummyTestKey123456", headers["x-goog-api-key"])
        assertEquals("application/json", headers["Content-Type"])
    }

    @Test
    fun apiKeyValidation_requiresAIzaPrefix() {
        assertTrue(GeminiLiveClient.isValidApiKeyFormat("AIzaSyDummyTestKey123456"))
        assertFalse(GeminiLiveClient.isValidApiKeyFormat(""))
        assertFalse(GeminiLiveClient.isValidApiKeyFormat("sk-1234567890"))
        assertFalse(GeminiLiveClient.isValidApiKeyFormat("AIza"))
    }

    @Test
    fun resolveSafeLiveModel_rejectsInvalidModelsAndFallsBackToFlashExp() {
        assertEquals("gemini-2.0-flash-exp", GeminiLiveClient.resolveSafeLiveModel("gemini-4-live"))
        assertEquals("gemini-2.0-flash-exp", GeminiLiveClient.resolveSafeLiveModel("gemini-2.0-flash-live"))
        assertEquals("gemini-2.0-flash-exp", GeminiLiveClient.resolveSafeLiveModel("gemini-live-1"))
        assertEquals("gemini-2.0-flash-exp", GeminiLiveClient.resolveSafeLiveModel("gemini-2.0-flash-exp"))
        assertEquals(
            "gemini-2.5-flash-native-audio-preview-09-2025",
            GeminiLiveClient.resolveSafeLiveModel("models/gemini-2.5-flash-native-audio-preview-09-2025")
        )
    }

    @Test
    fun errorMapping_handles1007AndDoesNotRetryOnInvalidKey() {
        assertFalse(
            GeminiLiveClient.shouldRetryWithAlternateModel(
                isFatal = true,
                setupCompleted = false,
                code = 1007,
                alreadyOverridden = false
            )
        )
        assertFalse(
            GeminiLiveClient.shouldRetryWithAlternateModel(
                isFatal = true,
                setupCompleted = false,
                code = 403,
                alreadyOverridden = false
            )
        )
        assertTrue(
            GeminiLiveClient.shouldRetryWithAlternateModel(
                isFatal = true,
                setupCompleted = false,
                code = 1008,
                alreadyOverridden = false
            )
        )

        val msg1007 = GeminiLiveClient.classifyLiveError(1007, "API key not valid")
        assertTrue(msg1007.contains("API key not valid", ignoreCase = true))

        val ur = SmsAppStrings.get(SmsStrKey.LIVE_ERR_1007, AppLanguage.URDU)
        val hi = SmsAppStrings.get(SmsStrKey.LIVE_ERR_1007, AppLanguage.HINDI)
        val en = SmsAppStrings.get(SmsStrKey.LIVE_ERR_1007, AppLanguage.ENGLISH)
        assertTrue(ur.contains("سیٹنگز"))
        assertTrue(hi.contains("सेटिंग्स"))
        assertTrue(en.contains("Settings"))
    }
}
