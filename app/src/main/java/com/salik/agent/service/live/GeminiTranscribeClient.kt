package com.salik.agent.service.live

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.model.SpeechLanguage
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
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

enum class TranscribeState {
    IDLE,
    CONNECTING,
    LISTENING,
    PROCESSING,
    ERROR
}

data class TranscribeUiState(
    val state: TranscribeState = TranscribeState.IDLE,
    val interimText: String = "",
    val finalText: String = "",
    val rmsLevel: Float = 0f,
    val engineLabel: String = "Gemini Transcribe",
    val error: String? = null
)

/**
 * Gemini-powered Speech Recognition & Transcription engine.
 * - Captures 16 kHz mono PCM16 using MediaRecorder.AudioSource.VOICE_RECOGNITION
 *   with hardware NoiseSuppressor + AcousticEchoCanceler when available.
 * - Primary streaming path: gemini-transcribe-live-1 over BidiGenerateContent WebSocket
 *   with SMART transcription mode and interim + final input transcriptions.
 * - Reliable fallback: sends recorded 16 kHz WAV audio to gemini-transcribe-1
 *   (and gemini-3.5-flash-lite if unavailable).
 */
class GeminiTranscribeClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var audioRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var webSocket: WebSocket? = null
    private var recordJob: Job? = null

    private val recordedPcm = ByteArrayOutputStream()
    private val recordedLock = Any()

    @Volatile
    private var activeApiKey: String = ""

    @Volatile
    private var activeLanguage: SpeechLanguage = SpeechLanguage.AUTO

    @Volatile
    private var onFinalCallback: ((String) -> Unit)? = null

    @Volatile
    private var liveWsAccepted = false

    @Volatile
    private var finalizedOnce = false

    @Volatile
    private var stopRequested = false

    private val _uiState = MutableStateFlow(TranscribeUiState())
    val uiState: StateFlow<TranscribeUiState> = _uiState.asStateFlow()

    @SuppressLint("MissingPermission")
    fun start(
        apiKey: String,
        speechLanguage: SpeechLanguage = SpeechLanguage.AUTO,
        onFinalTranscript: (String) -> Unit,
        onFallbackNeeded: (String) -> Unit = {}
    ) {
        stopRecordingInternal(sendAudio = false)
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            _uiState.value = TranscribeUiState(
                state = TranscribeState.ERROR,
                engineLabel = "Offline Fallback",
                error = "No Gemini API key configured."
            )
            onFallbackNeeded("No Gemini API key configured.")
            return
        }

        activeApiKey = cleanKey
        activeLanguage = speechLanguage
        onFinalCallback = onFinalTranscript
        liveWsAccepted = false
        finalizedOnce = false
        stopRequested = false
        synchronized(recordedLock) { recordedPcm.reset() }

        _uiState.value = TranscribeUiState(
            state = TranscribeState.CONNECTING,
            engineLabel = TRANSCRIBE_LIVE_MODEL
        )

        val rawMin = runCatching {
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        }.getOrDefault(-1)
        if (rawMin <= 0) {
            val msg = "Microphone audio format unsupported on this device."
            _uiState.value = TranscribeUiState(state = TranscribeState.ERROR, error = msg)
            onFallbackNeeded(msg)
            return
        }

        val bufferSize = maxOf(rawMin, 4_096) * 2
        val recorder = createAudioRecorderWithFallback(bufferSize)
        if (recorder == null) {
            val msg = "Microphone unavailable or permission denied. Check Microphone permission in App Settings."
            _uiState.value = TranscribeUiState(state = TranscribeState.ERROR, error = msg)
            onFallbackNeeded(msg)
            return
        }

        if (runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false)) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false)) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
        }

        val started = runCatching {
            recorder.startRecording()
            true
        }.getOrElse { err ->
            runCatching { recorder.release() }
            releaseAudioFx()
            val msg = err.message ?: "Unable to start microphone."
            _uiState.value = TranscribeUiState(state = TranscribeState.ERROR, error = msg)
            onFallbackNeeded(msg)
            false
        }
        if (!started) return

        audioRecord = recorder
        _uiState.value = TranscribeUiState(
            state = TranscribeState.LISTENING,
            engineLabel = TRANSCRIBE_LIVE_MODEL
        )

        // Open BidiGenerateContent streaming session for gemini-transcribe-live-1
        openLiveTranscribeSocket(cleanKey, speechLanguage)

        recordJob = scope.launch {
            val buffer = ByteArray(CHUNK_BYTES)
            while (isActive && !stopRequested) {
                val read = runCatching { recorder.read(buffer, 0, buffer.size) }.getOrDefault(-1)
                if (read > 0) {
                    val rms = computeRmsNormalized(buffer, read)
                    _uiState.value = _uiState.value.copy(rmsLevel = rms)
                    synchronized(recordedLock) {
                        if (recordedPcm.size() < MAX_RECORDED_BYTES) {
                            recordedPcm.write(buffer, 0, read)
                        }
                    }
                    if (liveWsAccepted) {
                        val b64 = Base64.getEncoder().encodeToString(buffer.copyOf(read))
                        webSocket?.send(LiveSetupBuilder.buildRealtimeAudioFrame(b64).toString())
                    }
                } else if (read < 0) {
                    break
                }
            }
        }
    }

    fun stopAndTranscribe() {
        if (stopRequested) return
        stopRequested = true
        val pcmSnapshot = stopRecordingInternal(sendAudio = true)

        if (liveWsAccepted) {
            // Tell streaming server the audio stream ended and wait briefly, or use accumulated transcript
            val currentInterim = _uiState.value.interimText.trim()
            val currentFinal = _uiState.value.finalText.trim()
            runCatching {
                webSocket?.send(
                    JSONObject().put(
                        "realtimeInput",
                        JSONObject().put("audioStreamEnd", true)
                    ).toString()
                )
            }
            if (currentFinal.isNotBlank() || currentInterim.isNotBlank()) {
                val merged = currentFinal.ifBlank { currentInterim }
                deliverFinalTranscript(merged)
                closeSocket()
                return
            }
            closeSocket()
        }

        if (pcmSnapshot.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                state = TranscribeState.ERROR,
                rmsLevel = 0f,
                error = "No microphone audio captured (0 bytes). Check mic permission or try speaking closer."
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            state = TranscribeState.PROCESSING,
            rmsLevel = 0f,
            engineLabel = TRANSCRIBE_BATCH_MODEL
        )
        val key = activeApiKey
        val lang = activeLanguage
        scope.launch {
            val result = transcribeWavBytes(
                pcm16kBytes = pcmSnapshot,
                apiKey = key,
                speechLanguage = lang
            )
            result.fold(
                onSuccess = { text ->
                    if (text.isNotBlank()) {
                        deliverFinalTranscript(text)
                    } else {
                        _uiState.value = _uiState.value.copy(
                            state = TranscribeState.IDLE,
                            error = "Didn't catch clear speech. Try again."
                        )
                    }
                },
                onFailure = { err ->
                    val safe = KeyMasker.redactSecrets(err.message ?: "Transcription failed")
                    _uiState.value = _uiState.value.copy(
                        state = TranscribeState.ERROR,
                        error = safe
                    )
                }
            )
        }
    }

    fun cancel() {
        stopRequested = true
        stopRecordingInternal(sendAudio = false)
        closeSocket()
        _uiState.value = TranscribeUiState(state = TranscribeState.IDLE)
    }

    suspend fun transcribeWavBytes(
        pcm16kBytes: ByteArray,
        apiKey: String,
        speechLanguage: SpeechLanguage
    ): Result<String> {
        val wavBytes = buildWavBytesFromPcm16k(pcm16kBytes)
        return transcribeAudioBytes(
            audioBytes = wavBytes,
            mimeType = "audio/wav",
            apiKey = apiKey,
            speechLanguage = speechLanguage
        )
    }

    /**
     * Transcribes arbitrary encoded audio (e.g. WAV, Telegram `.ogg`/Opus, MP3, M4A)
     * directly using Gemini multimodal `inlineData` with Urdu-first language bias.
     */
    suspend fun transcribeAudioBytes(
        audioBytes: ByteArray,
        mimeType: String,
        apiKey: String,
        speechLanguage: SpeechLanguage = SpeechLanguage.AUTO
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (audioBytes.isEmpty()) throw IllegalArgumentException("Audio payload is empty.")
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) throw IllegalStateException("No Gemini API key configured.")
            val audioBase64 = Base64.getEncoder().encodeToString(audioBytes)
            val payload = buildBatchTranscribeRequestJson(audioBase64, speechLanguage, mimeType).toString()

            val candidates = listOf(TRANSCRIBE_FALLBACK_MODEL, TRANSCRIBE_BATCH_MODEL)
            var lastError = "Transcription failed"
            for (modelId in candidates) {
                val url = buildGenerateContentUrl(modelId, cleanKey)
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = parseBatchTranscript(body)
                        if (parsed != null) return@runCatching parsed
                        lastError = "Empty transcript returned by $modelId"
                    } else {
                        lastError = "HTTP ${resp.code}: ${KeyMasker.redactSecrets(body.take(160))}"
                    }
                }
            }
            throw IllegalStateException(lastError)
        }
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecorderWithFallback(bufferSize: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val rec = runCatching {
                AudioRecord(
                    src,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull() ?: continue
            if (rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec
            }
            runCatching { rec.release() }
        }
        return null
    }

    private fun openLiveTranscribeSocket(apiKey: String, speechLanguage: SpeechLanguage) {
        val setupFrame = buildTranscribeLiveSetupJson(speechLanguage)
        val request = Request.Builder()
            .url(LiveSetupBuilder.buildWsUrl(apiKey))
            .build()

        webSocket = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    ws.send(setupFrame.toString())
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    val root = runCatching { JSONObject(text) }.getOrNull() ?: return
                    if (root.has("setupComplete")) {
                        liveWsAccepted = true
                        _uiState.value = _uiState.value.copy(
                            state = TranscribeState.LISTENING,
                            engineLabel = TRANSCRIBE_LIVE_MODEL
                        )
                    }
                    val parsed = parseLiveTranscribeMessage(root)
                    if (parsed.interim.isNotBlank()) {
                        _uiState.value = _uiState.value.copy(interimText = parsed.interim)
                    }
                    if (parsed.final.isNotBlank()) {
                        _uiState.value = _uiState.value.copy(finalText = parsed.final)
                    }
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    // Gracefully keep recording so stopAndTranscribe() runs batch WAV via gemini-transcribe-1
                    liveWsAccepted = false
                    if (!stopRequested) {
                        _uiState.value = _uiState.value.copy(engineLabel = TRANSCRIBE_BATCH_MODEL)
                    }
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    liveWsAccepted = false
                }
            }
        )
    }

    private fun deliverFinalTranscript(text: String) {
        if (finalizedOnce) return
        finalizedOnce = true
        val cleaned = text.trim()
        _uiState.value = _uiState.value.copy(
            state = TranscribeState.IDLE,
            interimText = "",
            finalText = cleaned,
            rmsLevel = 0f,
            error = null
        )
        val cb = onFinalCallback
        onFinalCallback = null
        if (cleaned.isNotBlank() && cb != null) {
            scope.launch(Dispatchers.Main) { cb(cleaned) }
        }
    }

    private fun stopRecordingInternal(sendAudio: Boolean): ByteArray {
        recordJob?.cancel()
        recordJob = null
        releaseAudioFx()
        val recorder = audioRecord
        audioRecord = null
        if (recorder != null) {
            runCatching {
                recorder.stop()
                recorder.release()
            }
        }
        return if (sendAudio) {
            synchronized(recordedLock) { recordedPcm.toByteArray() }
        } else {
            synchronized(recordedLock) { recordedPcm.reset() }
            ByteArray(0)
        }
    }

    private fun releaseAudioFx() {
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
    }

    private fun closeSocket() {
        runCatching { webSocket?.close(1000, "Done") }
        webSocket = null
        liveWsAccepted = false
    }

    private fun computeRmsNormalized(buffer: ByteArray, length: Int): Float {
        var sum = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val low = buffer[i].toInt() and 0xFF
            val high = buffer[i + 1].toInt()
            val sample = (high shl 8) or low
            sum += sample.toDouble() * sample.toDouble()
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        return (sqrt(sum / samples) / 10_000.0).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        const val TRANSCRIBE_LIVE_MODEL = "gemini-transcribe-live-1"
        const val TRANSCRIBE_BATCH_MODEL = "gemini-transcribe-1"
        const val TRANSCRIBE_FALLBACK_MODEL = "gemini-3.5-flash-lite"
        const val SAMPLE_RATE_HZ = 16_000
        private const val CHUNK_BYTES = 3_200 // 100ms PCM16 @ 16kHz
        private const val MAX_RECORDED_BYTES = 16_000 * 2 * 60 // 60 seconds cap
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        fun buildGenerateContentUrl(modelId: String, apiKey: String): String {
            val cleanModel = modelId.trim().removePrefix("models/")
            val encodedKey = runCatching { URLEncoder.encode(apiKey.trim(), "UTF-8") }
                .getOrDefault(apiKey.trim())
            return "$BASE_URL/$cleanModel:generateContent?key=$encodedKey"
        }

        fun buildTranscribeLiveSetupJson(speechLanguage: SpeechLanguage): JSONObject {
            val inputTranscription = JSONObject().put("mode", "SMART")
            if (speechLanguage.bcp47Hint.isNotBlank()) {
                inputTranscription.put("languageCodes", JSONArray().put(speechLanguage.bcp47Hint))
            }
            val setup = JSONObject()
                .put("model", "models/$TRANSCRIBE_LIVE_MODEL")
                .put(
                    "generationConfig",
                    JSONObject().put("responseModalities", JSONArray().put("TEXT"))
                )
                .put("inputAudioTranscription", inputTranscription)
                .put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(
                            JSONObject().put("text", "Transcribe user speech cleanly. ${speechLanguage.promptHint}")
                        )
                    )
                )
            return JSONObject().put("setup", setup)
        }

        fun buildBatchTranscribeRequestJson(
            audioBase64: String,
            speechLanguage: SpeechLanguage,
            mimeType: String = "audio/wav"
        ): JSONObject {
            val languageBias = when (speechLanguage) {
                SpeechLanguage.AUTO -> "${speechLanguage.promptHint} Primary language is likely Urdu, Hindi, or English (with code-switching). Prefer exact Urdu/Hindi/English transcription rather than mishearing Urdu as another language."
                SpeechLanguage.URDU -> "${speechLanguage.promptHint} Transcribe accurately in Urdu script (or Roman Urdu if clearly requested)."
                SpeechLanguage.HINDI -> "${speechLanguage.promptHint} Transcribe accurately in Hindi Devanagari script."
                else -> speechLanguage.promptHint
            }
            val prompt = buildString {
                append("Transcribe the spoken audio verbatim with clean punctuation. ")
                append("Output ONLY the transcript text with no commentary or quotes. ")
                append(languageBias)
            }
            val parts = JSONArray()
                .put(JSONObject().put("text", prompt))
                .put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", mimeType)
                            .put("data", audioBase64)
                    )
                )
            return JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts)
                )
            )
        }

        fun parseBatchTranscript(jsonBody: String): String? {
            val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
            val parts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts") ?: return null
            val builder = StringBuilder()
            for (i in 0 until parts.length()) {
                val text = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (text.isNotBlank()) {
                    if (builder.isNotEmpty()) builder.append(' ')
                    builder.append(text.trim())
                }
            }
            return builder.toString().trim().takeIf { it.isNotEmpty() }
        }

        data class ParsedLiveTranscript(val interim: String = "", val final: String = "")

        fun parseLiveTranscribeMessage(root: JSONObject): ParsedLiveTranscript {
            val sc = root.optJSONObject("serverContent") ?: return ParsedLiveTranscript()
            val inputTrans = sc.optJSONObject("inputTranscription")
            val text = inputTrans?.optString("text")?.trim().orEmpty()
            val finished = inputTrans?.optBoolean("finished", false) ?: sc.optBoolean("turnComplete", false)
            return if (text.isNotEmpty()) {
                if (finished) ParsedLiveTranscript(final = text) else ParsedLiveTranscript(interim = text)
            } else {
                ParsedLiveTranscript()
            }
        }

        /**
         * Wraps raw 16 kHz, 16-bit signed mono PCM bytes into a valid 44-byte RIFF/WAVE container.
         */
        fun buildWavBytesFromPcm16k(pcmBytes: ByteArray): ByteArray {
            val sampleRate = SAMPLE_RATE_HZ
            val channels = 1
            val bitsPerSample = 16
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val dataSize = pcmBytes.size
            val chunkSize = 36 + dataSize

            val out = ByteArray(44 + dataSize)
            // RIFF header
            out[0] = 'R'.code.toByte(); out[1] = 'I'.code.toByte()
            out[2] = 'F'.code.toByte(); out[3] = 'F'.code.toByte()
            writeLeInt(out, 4, chunkSize)
            out[8] = 'W'.code.toByte(); out[9] = 'A'.code.toByte()
            out[10] = 'V'.code.toByte(); out[11] = 'E'.code.toByte()
            // fmt chunk
            out[12] = 'f'.code.toByte(); out[13] = 'm'.code.toByte()
            out[14] = 't'.code.toByte(); out[15] = ' '.code.toByte()
            writeLeInt(out, 16, 16)
            writeLeShort(out, 20, 1) // PCM format
            writeLeShort(out, 22, channels)
            writeLeInt(out, 24, sampleRate)
            writeLeInt(out, 28, byteRate)
            writeLeShort(out, 32, blockAlign)
            writeLeShort(out, 34, bitsPerSample)
            // data chunk
            out[36] = 'd'.code.toByte(); out[37] = 'a'.code.toByte()
            out[38] = 't'.code.toByte(); out[39] = 'a'.code.toByte()
            writeLeInt(out, 40, dataSize)
            System.arraycopy(pcmBytes, 0, out, 44, dataSize)
            return out
        }

        private fun writeLeInt(dest: ByteArray, offset: Int, value: Int) {
            dest[offset] = (value and 0xFF).toByte()
            dest[offset + 1] = ((value shr 8) and 0xFF).toByte()
            dest[offset + 2] = ((value shr 16) and 0xFF).toByte()
            dest[offset + 3] = ((value shr 24) and 0xFF).toByte()
        }

        private fun writeLeShort(dest: ByteArray, offset: Int, value: Int) {
            dest[offset] = (value and 0xFF).toByte()
            dest[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }
    }
}
