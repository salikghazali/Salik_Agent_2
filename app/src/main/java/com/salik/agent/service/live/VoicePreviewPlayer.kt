package com.salik.agent.service.live

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.GeminiTtsModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Gemini-First voice preview & read-aloud player.
 * Uses Gemini 3.8 TTS (via GeminiTtsEngine) whenever a Gemini API key is configured so every
 * Male/Female voice sounds genuinely distinct. Android TextToSpeech is used STRICTLY as a
 * labeled "Offline Fallback" when no key is available or the device is offline.
 */
class VoicePreviewPlayer(
    private val context: Context,
    private val geminiTtsEngine: GeminiTtsEngine = GeminiTtsEngine()
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _engineLabel = MutableStateFlow("")
    val engineLabel: StateFlow<String> = _engineLabel.asStateFlow()

    private val _activeVoiceName = MutableStateFlow<String?>(null)
    val activeVoiceName: StateFlow<String?> = _activeVoiceName.asStateFlow()

    val ttsState: StateFlow<TtsPlaybackState> = geminiTtsEngine.state

    private fun ensureOfflineTtsInit(onReady: (TextToSpeech) -> Unit) {
        val current = tts
        if (current != null && isReady) {
            onReady(current)
            return
        }
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                mainHandler.post {
                    isReady = (status == TextToSpeech.SUCCESS)
                    val engine = tts
                    if (isReady && engine != null) {
                        onReady(engine)
                    }
                }
            }
        }
    }

    /**
     * Previews a Gemini voice. When [apiKey] is non-blank, calls Gemini 3.8 TTS directly
     * and never invokes Android TextToSpeech unless the network request fails.
     */
    fun preview(
        voice: GeminiLiveVoice,
        language: AppLanguage = AppLanguage.ENGLISH,
        apiKey: String? = null,
        ttsModel: String = GeminiTtsModel.FAST.modelId
    ) {
        val sample = previewSampleText(voice, language)
        speakText(
            text = sample,
            voice = voice,
            language = language,
            apiKey = apiKey,
            ttsModel = ttsModel,
            utteranceId = "salik_preview_${voice.voiceName}"
        )
    }

    fun speakText(
        text: String,
        voice: GeminiLiveVoice,
        language: AppLanguage = AppLanguage.ENGLISH,
        apiKey: String? = null,
        ttsModel: String = GeminiTtsModel.FAST.modelId,
        utteranceId: String = "salik_speak_${System.currentTimeMillis()}",
        onComplete: (() -> Unit)? = null
    ) {
        val cleanKey = apiKey?.trim().orEmpty()
        _activeVoiceName.value = voice.voiceName
        if (cleanKey.isNotEmpty()) {
            stopOfflineTts()
            _engineLabel.value = "Gemini 3.8 TTS"
            geminiTtsEngine.speak(
                text = text,
                voiceName = voice.voiceName,
                modelId = ttsModel,
                apiKey = cleanKey,
                utteranceId = utteranceId,
                onComplete = {
                    _activeVoiceName.value = null
                    mainHandler.post { onComplete?.invoke() }
                },
                onErrorFallback = {
                    // Fallback strictly on network/API failure
                    _engineLabel.value = "Offline Fallback"
                    speakOfflineFallback(text, voice, language, utteranceId, onComplete)
                }
            )
            return
        }
        _engineLabel.value = "Offline Fallback"
        speakOfflineFallback(text, voice, language, utteranceId, onComplete)
    }

    private fun speakOfflineFallback(
        text: String,
        voice: GeminiLiveVoice,
        language: AppLanguage,
        utteranceId: String,
        onComplete: (() -> Unit)? = null
    ) {
        ensureOfflineTtsInit { engine ->
            applyVoiceProfile(engine, voice, language)
            runCatching {
                if (onComplete != null) {
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) = Unit
                        override fun onDone(id: String?) {
                            mainHandler.post {
                                _activeVoiceName.value = null
                                onComplete()
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(id: String?) {
                            mainHandler.post {
                                _activeVoiceName.value = null
                                onComplete()
                            }
                        }
                    })
                }
                engine.speak(
                    GeminiTtsEngine.stripMarkdownForSpeech(text),
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    utteranceId
                )
            }.onFailure {
                _activeVoiceName.value = null
                mainHandler.post { onComplete?.invoke() }
            }
        }
    }

    fun applyVoiceProfile(engine: TextToSpeech, voice: GeminiLiveVoice, language: AppLanguage) {
        runCatching {
            val candidates = offlineLocaleCandidates(language)
            var matchedLocale = Locale.forLanguageTag("en-IN")
            for (candidate in candidates) {
                val langRes = engine.setLanguage(candidate)
                if (langRes != TextToSpeech.LANG_MISSING_DATA && langRes != TextToSpeech.LANG_NOT_SUPPORTED) {
                    matchedLocale = candidate
                    break
                }
            }
            val matching = engine.voices?.firstOrNull { v ->
                val name = v.name.lowercase(Locale.ROOT)
                v.locale.language == matchedLocale.language && if (voice.isMale) {
                    name.contains("male") || name.contains("-m-") || name.contains("iom") || name.contains("iol")
                } else {
                    name.contains("female") || name.contains("-f-") || name.contains("iob") || name.contains("iog")
                }
            }
            if (matching != null) {
                engine.voice = matching
            }
            val pitch = when (voice) {
                GeminiLiveVoice.CHARON -> 0.80f
                GeminiLiveVoice.FENRIR -> 0.88f
                GeminiLiveVoice.ORUS -> 0.92f
                GeminiLiveVoice.PUCK -> 0.98f
                GeminiLiveVoice.KORE -> 1.08f
                GeminiLiveVoice.AOEDE -> 1.14f
                GeminiLiveVoice.LEDA -> 1.22f
                GeminiLiveVoice.ZEPHYR -> 1.18f
            }
            engine.setPitch(pitch)
            engine.setSpeechRate(if (voice == GeminiLiveVoice.CHARON) 0.94f else 1.0f)
        }
    }

    private fun stopOfflineTts() {
        runCatching { tts?.stop() }
    }

    fun stop() {
        geminiTtsEngine.stop()
        stopOfflineTts()
        _activeVoiceName.value = null
    }

    fun release() {
        geminiTtsEngine.release()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
        _activeVoiceName.value = null
    }

    companion object {
        fun offlineLocaleCandidates(language: AppLanguage): List<Locale> = when (language) {
            AppLanguage.URDU -> listOf(
                Locale.forLanguageTag("ur-IN"),
                Locale.forLanguageTag("ur-PK"),
                Locale.forLanguageTag("hi-IN"),
                Locale.forLanguageTag("en-IN")
            )
            AppLanguage.HINDI -> listOf(
                Locale.forLanguageTag("hi-IN"),
                Locale.forLanguageTag("en-IN")
            )
            AppLanguage.ENGLISH -> listOf(
                Locale.forLanguageTag("en-IN"),
                Locale.US,
                Locale.UK
            )
        }

        fun previewSampleText(voice: GeminiLiveVoice, language: AppLanguage): String = when (language) {
            AppLanguage.URDU -> "السلام علیکم، میں سالک ہوں۔ یہ میری ${voice.voiceName} آواز کا نمونہ ہے۔"
            AppLanguage.HINDI -> "नमस्ते, मैं सालिक हूँ। यह मेरी ${voice.voiceName} आवाज़ का नमूना है।"
            AppLanguage.ENGLISH -> "Hello, I am Salik. This is a preview of my ${voice.voiceName} voice."
        }
    }
}
