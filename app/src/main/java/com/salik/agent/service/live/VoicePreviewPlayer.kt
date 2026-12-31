package com.salik.agent.service.live

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import java.util.Locale

/**
 * Safe nullable Android TextToSpeech preview helper that matches Male/Female
 * Gemini Live prebuilt voices by pitch & system voice heuristics.
 * Used both for the Voice Preview button and as an offline fallback when no Gemini key is set.
 */
class VoicePreviewPlayer(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false

    private fun ensureInit(onReady: (TextToSpeech) -> Unit) {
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

    fun preview(voice: GeminiLiveVoice, language: AppLanguage = AppLanguage.ENGLISH) {
        val sample = when (language) {
            AppLanguage.URDU -> "السلام علیکم، میں سالک ہوں۔ یہ میری ${voice.voiceName} آواز کا نمونہ ہے۔"
            AppLanguage.HINDI -> "नमस्ते, मैं सालिक हूँ। यह मेरी ${voice.voiceName} आवाज़ का नमूना है।"
            AppLanguage.ENGLISH -> "Hello, I am Salik. This is a preview of my ${voice.voiceName} voice."
        }
        ensureInit { engine ->
            applyVoiceProfile(engine, voice, language)
            runCatching {
                engine.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "salik_preview_${voice.voiceName}")
            }
        }
    }

    fun applyVoiceProfile(engine: TextToSpeech, voice: GeminiLiveVoice, language: AppLanguage) {
        runCatching {
            val locale = when (language) {
                AppLanguage.URDU -> Locale("ur", "PK")
                AppLanguage.HINDI -> Locale("hi", "IN")
                AppLanguage.ENGLISH -> Locale.US
            }
            val langRes = engine.setLanguage(locale)
            if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            val matching = engine.voices?.firstOrNull { v ->
                val name = v.name.lowercase(Locale.ROOT)
                v.locale.language == locale.language && if (voice.isMale) {
                    name.contains("male") || name.contains("-m-") || name.contains("iom") || name.contains("iol")
                } else {
                    name.contains("female") || name.contains("-f-") || name.contains("iob") || name.contains("iog")
                }
            }
            if (matching != null) {
                engine.voice = matching
            }
            // Differentiate pitch gently per voice so Male/Female previews are clearly distinct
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

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
    }
}
