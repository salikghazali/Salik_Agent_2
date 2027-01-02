package com.salik.agent

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.tools.MediaControlTool
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.localai.ThinkTagParser
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.service.live.GeminiLiveClient
import com.salik.agent.service.live.VoicePreviewPlayer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PatchFixesTest {

    @Test
    fun thinkTagParser_clampsMaxTokensToModelCacheEncodedInFilename() {
        assertEquals(1280, ThinkTagParser.clampToModelCache(2048, "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"))
        assertEquals(1024, ThinkTagParser.clampToModelCache(1024, "deepseek_q8_ekv1280.task"))
        assertEquals(2048, ThinkTagParser.clampToModelCache(2048, "gemma3-1b-it-int4.task"))
        assertEquals(1536, ThinkTagParser.clampToModelCache(1536, "custom_EKV4096.litertlm"))
    }

    @Test
    fun localModelCatalog_qwen05bUsesEkv1280TaskAnd547Mb() {
        val spec = LocalModelCatalog.findById("qwen2.5-0.5b-instruct")
        assertEquals("Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task", spec?.fileName)
        assertEquals(547L, spec?.approxSizeMb)
        assertTrue(spec?.downloadUrl.orEmpty().endsWith("ekv1280.task"))
    }

    @Test
    fun mediaControlTool_hasExpectedSchemaAndHandlesUnsupportedActionSafely() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tool = MediaControlTool(ctx)
        assertEquals("control_music", tool.name)

        val badResult = tool.execute(JSONObject().put("action", "explode"), ToolExecutionContext(""))
        assertFalse(badResult.success)

        // Ensure pause/resume/next/previous never throw ClassCastException on AudioManager lookup
        val pauseResult = tool.execute(JSONObject().put("action", "pause"), ToolExecutionContext(""))
        assertTrue(pauseResult.outputText.isNotBlank())
    }

    @Test
    fun geminiLiveClient_retriesOnceWithAlternateModelExceptOnInvalidKey() {
        assertFalse(GeminiLiveClient.shouldRetryWithAlternateModel(isFatal = true, setupCompleted = false, code = 1007, alreadyOverridden = false))
        assertTrue(GeminiLiveClient.shouldRetryWithAlternateModel(isFatal = true, setupCompleted = false, code = 1008, alreadyOverridden = false))
        assertFalse(GeminiLiveClient.shouldRetryWithAlternateModel(isFatal = true, setupCompleted = false, code = 401, alreadyOverridden = false))
        assertFalse(GeminiLiveClient.shouldRetryWithAlternateModel(isFatal = true, setupCompleted = false, code = 403, alreadyOverridden = false))
        assertFalse(GeminiLiveClient.shouldRetryWithAlternateModel(isFatal = true, setupCompleted = true, code = 1008, alreadyOverridden = false))
        assertFalse(GeminiLiveClient.shouldRetryWithAlternateModel(isFatal = true, setupCompleted = false, code = 1008, alreadyOverridden = true))

        assertEquals(
            UserPreferences.FALLBACK_LIVE_MODEL,
            GeminiLiveClient.chooseAlternateLiveModel(UserPreferences.DEFAULT_LIVE_MODEL)
        )
        assertEquals(
            UserPreferences.DEFAULT_LIVE_MODEL,
            GeminiLiveClient.chooseAlternateLiveModel(UserPreferences.FALLBACK_LIVE_MODEL)
        )
    }

    @Test
    fun voicePreviewPlayer_usesIndianPreferredOfflineLocaleOrder() {
        val urduTags = VoicePreviewPlayer.offlineLocaleCandidates(AppLanguage.URDU).map { it.toLanguageTag() }
        assertEquals(listOf("ur-IN", "ur-PK", "hi-IN", "en-IN"), urduTags)
        val hindiTags = VoicePreviewPlayer.offlineLocaleCandidates(AppLanguage.HINDI).map { it.toLanguageTag() }
        assertEquals(listOf("hi-IN", "en-IN"), hindiTags)
    }
}
