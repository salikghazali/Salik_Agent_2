package com.salik.agent.ui.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.salik.agent.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class SpeechLocaleOption(
    val languageTag: String,
    val labelEn: String,
    val labelUr: String,
    val labelHi: String
) {
    URDU("ur-PK", "Urdu (ur-PK)", "اردو (ur-PK)", "उर्दू (ur-PK)"),
    ENGLISH("en-US", "English (en-US)", "انگلش (en-US)", "अंग्रेज़ी (en-US)"),
    BILINGUAL("ur-PK", "Auto (Urdu + EN)", "آٹو (اردو + EN)", "ऑटो (उर्दू + EN)");

    fun labelFor(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> labelUr
        AppLanguage.HINDI -> labelHi
        AppLanguage.ENGLISH -> labelEn
    }

    fun toAppLanguage(): AppLanguage = when (this) {
        URDU -> AppLanguage.URDU
        ENGLISH -> AppLanguage.ENGLISH
        BILINGUAL -> AppLanguage.URDU
    }
}

sealed interface VoiceCommandIntent {
    data object OpenSettings : VoiceCommandIntent
    data object OpenChat : VoiceCommandIntent
    data class SwitchLanguage(val language: AppLanguage) : VoiceCommandIntent
    data class ToggleAutoSpeak(val enabled: Boolean) : VoiceCommandIntent
    data object StopListening : VoiceCommandIntent
    data class GeneralQuery(val text: String) : VoiceCommandIntent
}

/**
 * Recognizes hands-free Urdu (script + Roman Urdu) and English voice commands
 * while forwarding general dictation cleanly.
 */
object BilingualVoiceCommandParser {

    fun parse(rawTranscript: String): VoiceCommandIntent {
        val text = rawTranscript.trim()
        val lower = text.lowercase(Locale.ROOT)
        if (text.isEmpty()) return VoiceCommandIntent.GeneralQuery("")

        if (lower.contains("stop listening") || lower.contains("stop voice") ||
            lower.contains("sunna band") || text.contains("سننا بند") ||
            text.contains("آواز بند") || text.contains("بند کرو")
        ) {
            return VoiceCommandIntent.StopListening
        }

        if (lower.contains("switch to urdu") || lower.contains("urdu mode") ||
            lower.contains("urdu karo") || text.contains("اردو کرو") ||
            text.contains("اردو میں")
        ) {
            return VoiceCommandIntent.SwitchLanguage(AppLanguage.URDU)
        }

        if (lower.contains("switch to english") || lower.contains("english mode") ||
            lower.contains("english karo") || text.contains("انگلش کرو") ||
            text.contains("انگریزی میں")
        ) {
            return VoiceCommandIntent.SwitchLanguage(AppLanguage.ENGLISH)
        }

        if (lower.contains("open settings") || lower.contains("settings kholo") ||
            text.contains("سیٹنگز کھولو") || text.contains("سیٹنگ کھولو")
        ) {
            return VoiceCommandIntent.OpenSettings
        }

        if (lower.contains("open chat") || lower.contains("chat kholo") ||
            text.contains("چیٹ کھولو")
        ) {
            return VoiceCommandIntent.OpenChat
        }

        if (lower.contains("mute voice") || lower.contains("mute replies") ||
            lower.contains("awaz band") || text.contains("جواب خاموش")
        ) {
            return VoiceCommandIntent.ToggleAutoSpeak(false)
        }

        if (lower.contains("unmute voice") || lower.contains("speak replies") ||
            lower.contains("awaz chalu") || text.contains("جواب بول کر")
        ) {
            return VoiceCommandIntent.ToggleAutoSpeak(true)
        }

        return VoiceCommandIntent.GeneralQuery(text)
    }
}

data class HandsFreeSpeechState(
    val isAvailable: Boolean = false,
    val isListening: Boolean = false,
    val continuousMode: Boolean = true,
    val selectedLocale: SpeechLocaleOption = SpeechLocaleOption.URDU,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val normalizedLevel: Float = 0f,
    val errorCode: Int? = null,
    val errorMessage: String? = null
)

/**
 * Lifecycle-safe wrapper around Android's `SpeechRecognizer` API supporting
 * continuous hands-free voice commands in both Urdu (`ur-PK`) and English (`en-US`).
 */
class HandsFreeSpeechManager(
    context: Context,
    private val onCommandRecognized: (String, VoiceCommandIntent) -> Unit = { _, _ -> }
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var shouldRestart = false
    private var isReleased = false

    private val _state = MutableStateFlow(
        HandsFreeSpeechState(
            isAvailable = checkRecognitionAvailable()
        )
    )
    val state: StateFlow<HandsFreeSpeechState> = _state.asStateFlow()

    private val restartRunnable = Runnable {
        if (!isReleased && shouldRestart && _state.value.continuousMode) {
            startListeningInternal()
        }
    }

    fun hasRecordAudioPermission(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun setLocale(option: SpeechLocaleOption) {
        val wasListening = _state.value.isListening
        _state.update { it.copy(selectedLocale = option, errorMessage = null, errorCode = null) }
        if (wasListening) {
            mainHandler.post {
                runCatching { recognizer?.cancel() }
                startListeningInternal()
            }
        }
    }

    fun setContinuousMode(enabled: Boolean) {
        _state.update { it.copy(continuousMode = enabled) }
        if (!enabled) {
            mainHandler.removeCallbacks(restartRunnable)
        }
    }

    fun startListening(): Boolean {
        if (isReleased) return false
        if (!hasRecordAudioPermission()) {
            _state.update {
                it.copy(
                    isListening = false,
                    errorMessage = "Microphone permission is required for hands-free voice commands."
                )
            }
            return false
        }
        shouldRestart = _state.value.continuousMode
        _state.update { it.copy(errorMessage = null, errorCode = null, partialTranscript = "") }
        mainHandler.post { startListeningInternal() }
        return true
    }

    fun stopListening() {
        shouldRestart = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post {
            runCatching {
                recognizer?.stopListening()
                recognizer?.cancel()
            }
            _state.update { it.copy(isListening = false, normalizedLevel = 0f) }
        }
    }

    fun buildFallbackIntent(): Intent = buildRecognizerIntent(_state.value.selectedLocale)

    fun handleFallbackResult(spokenText: String) {
        val cleaned = spokenText.trim()
        if (cleaned.isEmpty()) return
        val command = BilingualVoiceCommandParser.parse(cleaned)
        _state.update {
            it.copy(
                finalTranscript = cleaned,
                partialTranscript = "",
                isListening = false,
                errorMessage = null,
                errorCode = null
            )
        }
        onCommandRecognized(cleaned, command)
    }

    fun release() {
        isReleased = true
        shouldRestart = false
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.post {
            runCatching {
                recognizer?.stopListening()
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
            _state.update { it.copy(isListening = false, normalizedLevel = 0f) }
        }
    }

    private fun startListeningInternal() {
        if (isReleased || !hasRecordAudioPermission()) return
        val active = ensureRecognizer()
        if (active == null) {
            _state.update {
                it.copy(
                    isAvailable = false,
                    isListening = false,
                    errorMessage = "SpeechRecognizer service is unavailable. Use system voice prompt."
                )
            }
            return
        }
        runCatching {
            active.startListening(buildRecognizerIntent(_state.value.selectedLocale))
            _state.update { it.copy(isListening = true, errorMessage = null, errorCode = null) }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isListening = false,
                    errorMessage = err.message ?: "Unable to start speech recognition."
                )
            }
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!checkRecognitionAvailable()) return null
        val created = runCatching {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }.getOrNull() ?: return null

        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                mainHandler.post {
                    _state.update { it.copy(isListening = true, errorMessage = null, errorCode = null) }
                }
            }

            override fun onBeginningOfSpeech() {
                mainHandler.post {
                    _state.update { it.copy(isListening = true) }
                }
            }

            override fun onRmsChanged(rmsdB: Float) {
                val level = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                mainHandler.post {
                    _state.update { it.copy(normalizedLevel = level) }
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                mainHandler.post {
                    _state.update { it.copy(normalizedLevel = 0f) }
                }
            }

            override fun onError(error: Int) {
                mainHandler.post {
                    _state.update { it.copy(normalizedLevel = 0f, errorCode = error) }
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            if (shouldRestart && _state.value.continuousMode && !isReleased) {
                                mainHandler.removeCallbacks(restartRunnable)
                                mainHandler.postDelayed(restartRunnable, 350L)
                            } else {
                                _state.update { it.copy(isListening = false) }
                            }
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            shouldRestart = false
                            _state.update {
                                it.copy(
                                    isListening = false,
                                    errorMessage = "Microphone permission denied. Grant permission to use voice commands."
                                )
                            }
                        }
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            shouldRestart = false
                            _state.update {
                                it.copy(
                                    isListening = false,
                                    errorMessage = "Network unavailable for speech recognition."
                                )
                            }
                        }
                        else -> {
                            shouldRestart = false
                            _state.update {
                                it.copy(
                                    isListening = false,
                                    errorMessage = "Voice recognition paused (code $error)."
                                )
                            }
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                mainHandler.post {
                    val best = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    _state.update {
                        it.copy(
                            normalizedLevel = 0f,
                            partialTranscript = "",
                            finalTranscript = best.ifEmpty { it.finalTranscript },
                            isListening = false
                        )
                    }
                    if (best.isNotEmpty()) {
                        val command = BilingualVoiceCommandParser.parse(best)
                        onCommandRecognized(best, command)
                        if (command is VoiceCommandIntent.StopListening) {
                            shouldRestart = false
                            return@post
                        }
                    }
                    if (shouldRestart && _state.value.continuousMode && !isReleased) {
                        mainHandler.removeCallbacks(restartRunnable)
                        mainHandler.postDelayed(restartRunnable, 450L)
                    }
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                mainHandler.post {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _state.update { it.copy(partialTranscript = partial) }
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        recognizer = created
        return created
    }

    private fun buildRecognizerIntent(option: SpeechLocaleOption): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, option.languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, option.languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            if (option == SpeechLocaleOption.BILINGUAL) {
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            }
        }
    }

    private fun checkRecognitionAvailable(): Boolean = runCatching {
        SpeechRecognizer.isRecognitionAvailable(appContext)
    }.getOrDefault(false)
}
