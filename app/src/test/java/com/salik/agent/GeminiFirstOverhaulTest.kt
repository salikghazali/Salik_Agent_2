package com.salik.agent

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.GeminiTtsModel
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.service.live.GeminiTranscribeClient
import com.salik.agent.service.live.GeminiTtsEngine
import com.salik.agent.service.live.LiveSetupBuilder
import com.salik.agent.service.live.VoicePreviewPlayer
import com.salik.agent.ui.theme.DetectedScript
import com.salik.agent.ui.theme.JameelNooriNastaleeqFontFamily
import com.salik.agent.ui.theme.NotoSansDevanagariFontFamily
import com.salik.agent.ui.theme.PlusJakartaSansFontFamily
import com.salik.agent.ui.theme.ScriptTypography
import com.salik.agent.ui.theme.salikTypography
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GeminiFirstOverhaulTest {

    @Test
    fun geminiTts_buildsOfficialPayload_withoutSamplingOrSystemInstruction() {
        val allVoices = listOf("Puck", "Charon", "Fenrir", "Orus", "Kore", "Aoede", "Leda", "Zephyr")
        assertEquals(4, GeminiLiveVoice.maleVoices.size)
        assertEquals(4, GeminiLiveVoice.femaleVoices.size)

        for (voice in allVoices) {
            val payload = GeminiTtsEngine.buildTtsRequestJson("Salam from Salik", voice)
            assertFalse("Must omit systemInstruction", payload.has("systemInstruction"))
            val genCfg = payload.getJSONObject("generationConfig")
            assertFalse("Must omit temperature", genCfg.has("temperature"))
            assertFalse("Must omit topP", genCfg.has("topP"))
            assertFalse("Must omit topK", genCfg.has("topK"))
            assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
            val sentVoice = genCfg
                .getJSONObject("speechConfig")
                .getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig")
                .getString("voiceName")
            assertEquals(voice, sentVoice)
            val role = payload.getJSONArray("contents").getJSONObject(0).getString("role")
            assertEquals("user", role)
        }

        val fastUrl = GeminiTtsEngine.buildTtsUrl(GeminiTtsModel.FAST.modelId, "test-key-123")
        assertTrue(fastUrl.contains("/models/gemini-3.8-flash-lite-tts:generateContent?key=test-key-123"))
        val studioUrl = GeminiTtsEngine.buildTtsUrl(GeminiTtsModel.STUDIO.modelId, "test-key-123")
        assertTrue(studioUrl.contains("/models/gemini-3.8-flash-tts:generateContent?key=test-key-123"))
    }

    @Test
    fun geminiTts_decodesWavAndRawPcmAudioPayloads() {
        val rawPcm = byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08)
        val wavBytes = GeminiTranscribeClient.buildWavBytesFromPcm16k(rawPcm)
        val wavB64 = Base64.getEncoder().encodeToString(wavBytes)
        val wavJson = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "audio/wav")
                                    .put("data", wavB64)
                            )
                        )
                    )
                )
            )
        ).toString()

        val decodedWav = GeminiTtsEngine.parseTtsAudio(wavJson)
        assertNotNull(decodedWav)
        assertEquals(16_000, decodedWav!!.sampleRateHz)
        assertArrayEquals(rawPcm, decodedWav.pcmBytes)

        val l16B64 = Base64.getEncoder().encodeToString(rawPcm)
        val l16Json = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "audio/l16;rate=24000")
                                    .put("data", l16B64)
                            )
                        )
                    )
                )
            )
        ).toString()
        val decodedL16 = GeminiTtsEngine.parseTtsAudio(l16Json)
        assertNotNull(decodedL16)
        assertEquals(24_000, decodedL16!!.sampleRateHz)
        assertArrayEquals(rawPcm, decodedL16.pcmBytes)
    }

    @Test
    fun voicePreviewPlayer_usesGeminiTtsAndBypassesOfflineTts_whenKeyConfigured() {
        var capturedUrl = ""
        var capturedBody = ""
        val samplePcmB64 = Base64.getEncoder().encodeToString(ByteArray(32))
        val fakeResponseJson = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject()
                                    .put("mimeType", "audio/l16;rate=24000")
                                    .put("data", samplePcmB64)
                            )
                        )
                    )
                )
            )
        ).toString()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                capturedUrl = req.url.toString()
                val buf = Buffer()
                req.body?.writeTo(buf)
                capturedBody = buf.readUtf8()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(fakeResponseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val engine = GeminiTtsEngine(httpClient = mockClient)
        val synthResult = runBlocking {
            engine.synthesizeAudio(
                text = "Hello Salik",
                voiceName = GeminiLiveVoice.AOEDE.voiceName,
                modelId = GeminiTtsModel.FAST.modelId,
                apiKey = "fake-active-key"
            )
        }
        assertTrue(synthResult.isSuccess)
        assertTrue(capturedUrl.contains("gemini-3.8-flash-lite-tts"))
        assertTrue(capturedBody.contains("\"voiceName\":\"Aoede\""))

        val context = RuntimeEnvironment.getApplication()
        val player = VoicePreviewPlayer(context, engine)
        player.preview(
            voice = GeminiLiveVoice.CHARON,
            language = AppLanguage.URDU,
            apiKey = "fake-active-key",
            ttsModel = GeminiTtsModel.FAST.modelId
        )
        assertEquals("Gemini 3.8 TTS", player.engineLabel.value)
        player.stop()
    }

    @Test
    fun geminiTranscribe_buildsLiveSetup_batchWav_andParsesTranscriptsForAll4Languages() {
        val pcm = byteArrayOf(10, 0, -10, 0, 20, 0, -20, 0)
        val wav = GeminiTranscribeClient.buildWavBytesFromPcm16k(pcm)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
        assertEquals("data", String(wav, 36, 4))

        for (lang in SpeechLanguage.entries) {
            val setup = GeminiTranscribeClient.buildTranscribeLiveSetupJson(lang).getJSONObject("setup")
            assertEquals("models/gemini-transcribe-live-1", setup.getString("model"))
            val inputTrans = setup.getJSONObject("inputAudioTranscription")
            assertEquals("SMART", inputTrans.getString("mode"))
            if (lang == SpeechLanguage.AUTO) {
                assertFalse(inputTrans.has("languageCodes"))
            } else {
                assertEquals(lang.bcp47Hint, inputTrans.getJSONArray("languageCodes").getString(0))
            }

            val batch = GeminiTranscribeClient.buildBatchTranscribeRequestJson("AAA=", lang)
            val promptText = batch.getJSONArray("contents").getJSONObject(0)
                .getJSONArray("parts").getJSONObject(0).getString("text")
            assertTrue(promptText.contains(lang.promptHint))
        }

        val interimJson = JSONObject().put(
            "serverContent",
            JSONObject().put(
                "inputTranscription",
                JSONObject().put("text", "Assalam o").put("finished", false)
            )
        )
        val interim = GeminiTranscribeClient.parseLiveTranscribeMessage(interimJson)
        assertEquals("Assalam o", interim.interim)
        assertEquals("", interim.final)

        val finalJson = JSONObject().put(
            "serverContent",
            JSONObject().put(
                "inputTranscription",
                JSONObject().put("text", "Assalam o Alaikum").put("finished", true)
            )
        )
        val finalRes = GeminiTranscribeClient.parseLiveTranscribeMessage(finalJson)
        assertEquals("Assalam o Alaikum", finalRes.final)

        val batchResp = JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "آج موسم کیسا ہے؟"))
                    )
                )
            )
        ).toString()
        assertEquals("آج موسم کیسا ہے؟", GeminiTranscribeClient.parseBatchTranscript(batchResp))
    }

    @Test
    fun scriptTypography_appliesJameelNastaleeqForUrdu_DevanagariForHindi_andSansForEnglish() {
        val base = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontFamily = PlusJakartaSansFontFamily)

        val urduText = "السلام علیکم، سالک ایجنٹ"
        assertEquals(DetectedScript.URDU, ScriptTypography.detectScript(urduText))
        assertEquals(LayoutDirection.Rtl, ScriptTypography.layoutDirectionFor(urduText))
        val urduStyle = ScriptTypography.styleFor(urduText, base)
        assertEquals(JameelNooriNastaleeqFontFamily, urduStyle.fontFamily)
        assertEquals(16f, urduStyle.fontSize.value, 0.01f)
        assertTrue(urduStyle.lineHeight.value >= urduStyle.fontSize.value * 1.80f)

        val hindiText = "नमस्ते, सालिक एजेंट"
        assertEquals(DetectedScript.HINDI, ScriptTypography.detectScript(hindiText))
        assertEquals(LayoutDirection.Ltr, ScriptTypography.layoutDirectionFor(hindiText))
        val hindiStyle = ScriptTypography.styleFor(hindiText, base)
        assertEquals(NotoSansDevanagariFontFamily, hindiStyle.fontFamily)
        assertTrue(hindiStyle.lineHeight.value >= hindiStyle.fontSize.value * 1.40f)

        val enText = "Hello Salik Agent"
        assertEquals(DetectedScript.LATIN, ScriptTypography.detectScript(enText))
        assertEquals(LayoutDirection.Ltr, ScriptTypography.layoutDirectionFor(enText))
        val enStyle = ScriptTypography.styleFor(enText, base)
        assertEquals(PlusJakartaSansFontFamily, enStyle.fontFamily)

        assertEquals(JameelNooriNastaleeqFontFamily, salikTypography(AppLanguage.URDU).bodyMedium.fontFamily)
        assertEquals(NotoSansDevanagariFontFamily, salikTypography(AppLanguage.HINDI).bodyMedium.fontFamily)
        assertEquals(PlusJakartaSansFontFamily, salikTypography(AppLanguage.ENGLISH).bodyMedium.fontFamily)
    }

    @Test
    fun liveSetupBuilder_includesModelVoiceAndSpeechLanguageHint() {
        val frame = LiveSetupBuilder.buildSetupFrame(
            modelId = "gemini-live-1",
            systemInstruction = "You are Salik.",
            resumptionHandle = null,
            voiceName = "Kore",
            speechLanguageHint = SpeechLanguage.URDU.promptHint
        )
        val setup = frame.getJSONObject("setup")
        assertEquals("models/gemini-live-1", setup.getString("model"))
        val voiceName = setup.getJSONObject("generationConfig")
            .getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")
        assertEquals("Kore", voiceName)
        val sysText = setup.getJSONObject("systemInstruction")
            .getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(sysText.contains("ur-PK"))
    }
}
