package com.salik.agent.service.live

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.model.GeminiTtsModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.TimeUnit

data class DecodedTtsAudio(
    val pcmBytes: ByteArray,
    val sampleRateHz: Int,
    val mimeType: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecodedTtsAudio) return false
        return sampleRateHz == other.sampleRateHz &&
            mimeType == other.mimeType &&
            pcmBytes.contentEquals(other.pcmBytes)
    }

    override fun hashCode(): Int {
        var result = pcmBytes.contentHashCode()
        result = 31 * result + sampleRateHz
        result = 31 * result + mimeType.hashCode()
        return result
    }
}

data class TtsPlaybackState(
    val activeUtteranceId: String? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val activeVoiceName: String? = null,
    val activeEngineLabel: String = "",
    val lastError: String? = null
)

/**
 * Official Gemini 3.8 Text-to-Speech engine using direct generateContent REST audio synthesis.
 * Decodes WAV (with RIFF header) or raw L16 PCM at 24 kHz mono and streams through AudioTrack
 * so every prebuilt voice (Puck, Charon, Fenrir, Orus, Kore, Aoede, Leda, Zephyr) sounds distinct.
 */
class GeminiTtsEngine(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private var activeTrack: AudioTrack? = null

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    fun speak(
        text: String,
        voiceName: String,
        modelId: String = TTS_MODEL_FAST,
        apiKey: String,
        utteranceId: String,
        onComplete: () -> Unit = {},
        onErrorFallback: (String) -> Unit = {}
    ) {
        val cleanText = stripMarkdownForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete()
            return
        }
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            onErrorFallback("No Gemini API key configured.")
            return
        }

        stop()
        val chosenModel = GeminiTtsModel.normalize(modelId)
        val cleanVoice = voiceName.trim().ifEmpty { "Puck" }
        _state.value = TtsPlaybackState(
            activeUtteranceId = utteranceId,
            isLoading = true,
            isPlaying = false,
            activeVoiceName = cleanVoice,
            activeEngineLabel = "Gemini 3.8 TTS"
        )

        activeJob = scope.launch {
            try {
                val audioResult = synthesizeAudio(
                    text = cleanText,
                    voiceName = cleanVoice,
                    modelId = chosenModel,
                    apiKey = cleanKey
                )
                val decoded = audioResult.getOrElse { err ->
                    val fallbackModel = if (chosenModel == TTS_MODEL_STUDIO) TTS_MODEL_FAST else null
                    if (fallbackModel != null) {
                        synthesizeAudio(cleanText, cleanVoice, fallbackModel, cleanKey).getOrThrow()
                    } else {
                        throw err
                    }
                }
                if (!isActive) return@launch
                _state.value = TtsPlaybackState(
                    activeUtteranceId = utteranceId,
                    isLoading = false,
                    isPlaying = true,
                    activeVoiceName = cleanVoice,
                    activeEngineLabel = "Gemini 3.8 TTS"
                )
                playPcm(decoded)
                if (isActive) {
                    _state.value = TtsPlaybackState(
                        activeEngineLabel = "Gemini 3.8 TTS"
                    )
                    withContext(Dispatchers.Main) { onComplete() }
                }
            } catch (_: CancellationException) {
                // Stopped cleanly by user
            } catch (err: Throwable) {
                val safeMsg = KeyMasker.redactSecrets(err.message ?: "Gemini TTS request failed")
                _state.value = TtsPlaybackState(
                    lastError = safeMsg,
                    activeEngineLabel = "Offline Fallback"
                )
                withContext(Dispatchers.Main) { onErrorFallback(safeMsg) }
            }
        }
    }

    suspend fun synthesizeAudio(
        text: String,
        voiceName: String,
        modelId: String = TTS_MODEL_FAST,
        apiKey: String
    ): Result<DecodedTtsAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildTtsRequestJson(text, voiceName).toString()
            val url = buildTtsUrl(modelId, apiKey)
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val safeBody = KeyMasker.redactSecrets(bodyStr.take(240))
                    throw IllegalStateException("HTTP ${response.code}: $safeBody")
                }
                parseTtsAudio(bodyStr)
                    ?: throw IllegalStateException("Gemini TTS response contained no audio payload.")
            }
        }
    }

    private suspend fun playPcm(decoded: DecodedTtsAudio) = withContext(Dispatchers.IO) {
        if (decoded.pcmBytes.isEmpty()) return@withContext
        val sampleRate = decoded.sampleRateHz.coerceIn(8_000, 48_000)
        val rawMin = runCatching {
            AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        }.getOrDefault(4_800)
        val bufSize = maxOf(rawMin, 4_800)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufSize * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return@withContext

        activeTrack = track
        try {
            track.play()
            var offset = 0
            val chunkSize = 4_096
            while (offset < decoded.pcmBytes.size && kotlinx.coroutines.currentCoroutineContext().isActive) {
                val len = minOf(chunkSize, decoded.pcmBytes.size - offset)
                val written = track.write(decoded.pcmBytes, offset, len)
                if (written <= 0) break
                offset += written
            }
            // Wait briefly for trailing audio buffer flush so the final syllable is not cut off
            if (kotlinx.coroutines.currentCoroutineContext().isActive) {
                val totalMs = ((decoded.pcmBytes.size / 2L) * 1000L / sampleRate).coerceIn(120L, 400L)
                kotlinx.coroutines.delay(totalMs)
            }
        } finally {
            runCatching {
                track.pause()
                track.flush()
                track.release()
            }
            if (activeTrack === track) activeTrack = null
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        val track = activeTrack
        activeTrack = null
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.release()
            }
        }
        if (_state.value.isPlaying || _state.value.isLoading || _state.value.activeUtteranceId != null) {
            _state.value = _state.value.copy(
                activeUtteranceId = null,
                isLoading = false,
                isPlaying = false
            )
        }
    }

    fun release() {
        stop()
    }

    companion object {
        const val TTS_MODEL_FAST = "gemini-3.8-flash-lite-tts"
        const val TTS_MODEL_STUDIO = "gemini-3.8-flash-tts"
        const val DEFAULT_SAMPLE_RATE_HZ = 24_000
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        fun buildTtsUrl(modelId: String, apiKey: String): String {
            val cleanModel = modelId.trim().removePrefix("models/").ifEmpty { TTS_MODEL_FAST }
            val encodedKey = runCatching { URLEncoder.encode(apiKey.trim(), "UTF-8") }
                .getOrDefault(apiKey.trim())
            return "$BASE_URL/$cleanModel:generateContent?key=$encodedKey"
        }

        /**
         * Builds the official Gemini 3.8 TTS payload.
         * Strictly omits temperature, topP, topK, and systemInstruction as required.
         */
        fun buildTtsRequestJson(text: String, voiceName: String): JSONObject {
            val cleanVoice = voiceName.trim().ifEmpty { "Puck" }
            val part = JSONObject().put("text", text)
            val content = JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(part))
            val prebuilt = JSONObject().put("voiceName", cleanVoice)
            val speechConfig = JSONObject().put(
                "voiceConfig",
                JSONObject().put("prebuiltVoiceConfig", prebuilt)
            )
            val generationConfig = JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", speechConfig)
            return JSONObject()
                .put("contents", JSONArray().put(content))
                .put("generationConfig", generationConfig)
        }

        /**
         * Decodes base64 inlineData from a Gemini TTS response (supports RIFF WAV or raw audio/l16 PCM).
         */
        fun parseTtsAudio(jsonBody: String): DecodedTtsAudio? {
            val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
            val candidates = root.optJSONArray("candidates") ?: return null
            for (c in 0 until candidates.length()) {
                val parts = candidates.optJSONObject(c)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: continue
                for (p in 0 until parts.length()) {
                    val inlineData = parts.optJSONObject(p)?.optJSONObject("inlineData") ?: continue
                    val mime = inlineData.optString("mimeType").ifBlank { "audio/l16;rate=$DEFAULT_SAMPLE_RATE_HZ" }
                    val b64 = inlineData.optString("data")
                    if (b64.isBlank()) continue
                    val rawBytes = runCatching {
                        Base64.getMimeDecoder().decode(b64)
                    }.getOrNull() ?: continue
                    if (rawBytes.isEmpty()) continue
                    return decodeAudioBytes(rawBytes, mime)
                }
            }
            return null
        }

        fun decodeAudioBytes(rawBytes: ByteArray, mimeType: String): DecodedTtsAudio {
            val lowerMime = mimeType.lowercase()
            val hasRiffHeader = rawBytes.size >= 44 &&
                rawBytes[0] == 'R'.code.toByte() &&
                rawBytes[1] == 'I'.code.toByte() &&
                rawBytes[2] == 'F'.code.toByte() &&
                rawBytes[3] == 'F'.code.toByte()

            return if (hasRiffHeader) {
                val parsedRate = readLittleEndianInt(rawBytes, 24).takeIf { it in 8_000..48_000 }
                    ?: DEFAULT_SAMPLE_RATE_HZ
                val pcmOffset = findWavDataOffset(rawBytes)
                val pcmBytes = rawBytes.copyOfRange(pcmOffset, rawBytes.size)
                DecodedTtsAudio(pcmBytes = pcmBytes, sampleRateHz = parsedRate, mimeType = mimeType)
            } else {
                val rateMatch = Regex("""rate=(\d+)""").find(lowerMime)
                val sampleRate = rateMatch?.groupValues?.get(1)?.toIntOrNull()
                    ?.takeIf { it in 8_000..48_000 }
                    ?: DEFAULT_SAMPLE_RATE_HZ
                DecodedTtsAudio(pcmBytes = rawBytes, sampleRateHz = sampleRate, mimeType = mimeType)
            }
        }

        private fun findWavDataOffset(bytes: ByteArray): Int {
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val isData = bytes[pos] == 'd'.code.toByte() &&
                    bytes[pos + 1] == 'a'.code.toByte() &&
                    bytes[pos + 2] == 't'.code.toByte() &&
                    bytes[pos + 3] == 'a'.code.toByte()
                val chunkSize = readLittleEndianInt(bytes, pos + 4)
                if (isData) {
                    return (pos + 8).coerceAtMost(bytes.size)
                }
                if (chunkSize <= 0) break
                pos += 8 + chunkSize
            }
            return 44.coerceAtMost(bytes.size)
        }

        private fun readLittleEndianInt(bytes: ByteArray, offset: Int): Int {
            if (offset + 4 > bytes.size) return 0
            return (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)
        }

        fun stripMarkdownForSpeech(raw: String): String {
            return raw
                .replace(Regex("```[\\s\\S]*?```"), " code block omitted. ")
                .replace(Regex("`([^`]*)`"), "$1")
                .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
                .replace(Regex("\\*([^*]+)\\*"), "$1")
                .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(1_600)
        }
    }
}
