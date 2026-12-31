package com.salik.agent.ui.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.salik.agent.SalikApp
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.theme.AuroraBase
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

private enum class VoicePhase { LISTENING, THINKING, SPEAKING, MUTED }

/**
 * True Hands-Free Continuous Live Voice Conversation Overlay.
 * - Zero manual "Run Command" clicks: auto-sends on end-of-speech (VAD silence detection).
 * - Executes real instant device tools (battery/time/flashlight/status) or streams AI replies.
 * - Speaks reply aloud via Android TextToSpeech (ur-PK/ur-IN, hi-IN, en-US) synced with RobotMood.SPEAKING.
 * - Automatically resumes LISTENING after speaking until End or Mute.
 * - Instant barge-in: tapping the robot orb interrupts TTS and listens immediately.
 */
@Composable
fun VoiceListeningOverlay(
    initialLanguage: AppLanguage,
    onDismiss: () -> Unit,
    onCommandReady: (String) -> Unit
) {
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as? SalikApp)?.appGraph }
    val glass = LocalGlassTokens.current
    val scope = rememberCoroutineScope()

    DisposableEffect(appGraph) {
        appGraph?.assistantBubble?.setOverlaySuppressed(true)
        onDispose { appGraph?.assistantBubble?.setOverlaySuppressed(false) }
    }

    var selectedLang by remember { mutableStateOf(initialLanguage) }
    var phase by remember { mutableStateOf(VoicePhase.LISTENING) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var partialText by remember { mutableStateOf("") }
    var lastUserText by remember { mutableStateOf("") }
    var replyText by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }
    var audioLevel by remember { mutableFloatStateOf(0f) }
    var isMuted by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<ChatTurn>>(emptyList()) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    var startListeningRef by remember { mutableStateOf<((AppLanguage) -> Unit)>({}) }

    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        instance
    }

    fun applyTtsLocale(lang: AppLanguage) {
        val candidates = when (lang) {
            AppLanguage.URDU -> listOf(Locale("ur", "PK"), Locale("ur", "IN"), Locale("hi", "IN"))
            AppLanguage.HINDI -> listOf(Locale("hi", "IN"), Locale.US)
            AppLanguage.ENGLISH -> listOf(Locale.US, Locale.UK)
        }
        for (loc in candidates) {
            val res = tts.setLanguage(loc)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                break
            }
        }
    }

    fun speakAndResume(text: String, lang: AppLanguage) {
        val clean = text.replace(Regex("[*#_`]+"), "").trim()
        if (!ttsReady || clean.isBlank() || isMuted) {
            if (!isMuted) {
                scope.launch {
                    delay(900L)
                    startListeningRef(lang)
                }
            }
            return
        }
        phase = VoicePhase.SPEAKING
        applyTtsLocale(lang)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                phase = VoicePhase.SPEAKING
            }

            override fun onDone(utteranceId: String?) {
                if (!isMuted) {
                    scope.launch {
                        delay(250L)
                        startListeningRef(selectedLang)
                    }
                } else {
                    phase = VoicePhase.MUTED
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (!isMuted) {
                    scope.launch { startListeningRef(selectedLang) }
                }
            }
        })
        tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "salik_voice_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        runCatching { tts.stop() }
    }

    fun executeLiveTurn(spokenText: String) {
        val prompt = spokenText.trim()
        if (prompt.isBlank()) {
            if (!isMuted) startListeningRef(selectedLang)
            return
        }
        lastUserText = prompt
        partialText = ""
        statusError = null
        phase = VoicePhase.THINKING

        scope.launch {
            // 1. Check fast local device tools first for zero-latency execution
            val lower = prompt.lowercase(Locale.ROOT)
            val toolResult = tryInstantVoiceTool(appGraph, lower)
            if (toolResult != null) {
                replyText = toolResult
                history = (history + ChatTurn("user", prompt) + ChatTurn("model", toolResult)).takeLast(10)
                speakAndResume(toolResult, selectedLang)
                return@launch
            }

            // 2. Otherwise stream through LlmFailoverRouter (cloud or offline local AI)
            val router = appGraph?.failoverRouter
            if (router == null) {
                onCommandReady(prompt)
                onDismiss()
                return@launch
            }
            val turnHistory = (history + ChatTurn("user", prompt)).takeLast(10)
            val sb = StringBuilder()
            var failedMsg: String? = null
            router.streamChat(
                systemInstruction = "Keep your reply concise (1 to 3 short natural spoken sentences) suitable for live voice conversation.",
                history = turnHistory
            ).catch { err ->
                failedMsg = err.message ?: "Unable to reach AI provider."
            }.collect { event ->
                when (event) {
                    is LlmStreamEvent.Delta -> {
                        sb.append(event.text)
                        replyText = sb.toString()
                    }
                    else -> Unit
                }
            }

            val finalReply = sb.toString().trim()
            if (failedMsg != null && finalReply.isEmpty()) {
                statusError = failedMsg
                phase = VoicePhase.MUTED
                replyText = ""
                if (!isMuted) {
                    delay(1800L)
                    startListeningRef(selectedLang)
                }
            } else {
                val spoken = finalReply.ifBlank { "Done." }
                replyText = spoken
                history = (turnHistory + ChatTurn("model", spoken)).takeLast(10)
                speakAndResume(spoken, selectedLang)
            }
        }
    }

    fun startListeningInternal(lang: AppLanguage) {
        if (isMuted) {
            phase = VoicePhase.MUTED
            return
        }
        stopSpeaking()
        if (recognizer == null) {
            statusError = "Speech recognition service is unavailable on this device."
            phase = VoicePhase.MUTED
            return
        }
        statusError = null
        partialText = ""
        val localeTag = when (lang) {
            AppLanguage.URDU -> "ur-PK"
            AppLanguage.HINDI -> "hi-IN"
            AppLanguage.ENGLISH -> "en-US"
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
        }
        runCatching {
            recognizer.startListening(intent)
            phase = VoicePhase.LISTENING
        }.onFailure { err ->
            statusError = err.message ?: "Could not start voice listener."
            phase = VoicePhase.MUTED
        }
    }
    startListeningRef = ::startListeningInternal

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) startListeningInternal(selectedLang)
        else {
            statusError = "Microphone permission is required for hands-free voice chat."
            phase = VoicePhase.MUTED
        }
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                phase = VoicePhase.LISTENING
                statusError = null
            }

            override fun onBeginningOfSpeech() {
                phase = VoicePhase.LISTENING
            }

            override fun onRmsChanged(rmsdB: Float) {
                audioLevel = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                audioLevel = 0f
                if (phase == VoicePhase.LISTENING) phase = VoicePhase.THINKING
            }

            override fun onError(error: Int) {
                audioLevel = 0f
                if (isMuted) return
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        scope.launch {
                            delay(350L)
                            if (!isMuted && phase != VoicePhase.SPEAKING && phase != VoicePhase.THINKING) {
                                startListeningInternal(selectedLang)
                            }
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        statusError = "Microphone permission denied."
                        phase = VoicePhase.MUTED
                    }
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        statusError = "Network needed for speech recognition. Tap a quick chip below."
                        phase = VoicePhase.MUTED
                    }
                    else -> {
                        scope.launch {
                            delay(400L)
                            if (!isMuted && phase == VoicePhase.LISTENING) startListeningInternal(selectedLang)
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                audioLevel = 0f
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!best.isNullOrBlank()) {
                    executeLiveTurn(best)
                } else if (!isMuted) {
                    startListeningInternal(selectedLang)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) partialText = partial
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
            runCatching {
                recognizer?.stopListening()
                recognizer?.cancel()
                recognizer?.destroy()
            }
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && recognizer != null) {
            startListeningInternal(selectedLang)
        } else if (!hasPermission) {
            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val solidBase = if (glass.isDark) Color(0xFF0F1420) else AuroraBase
    val displayTranscript = when {
        partialText.isNotBlank() -> partialText
        phase == VoicePhase.SPEAKING && replyText.isNotBlank() -> replyText
        replyText.isNotBlank() -> replyText
        lastUserText.isNotBlank() -> lastUserText
        else -> ""
    }
    val transcriptDir = if (selectedLang == AppLanguage.URDU || displayTranscript.any { it in '\u0600'..'\u06FF' }) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }
    val chips = remember(selectedLang) {
        when (selectedLang) {
            AppLanguage.URDU -> listOf("بیٹری اسٹیٹس", "ابھی کا وقت", "فون کی حالت", "ٹارچ آن کریں")
            AppLanguage.HINDI -> listOf("बैटरी स्टेटस", "अभी का समय", "फ़ोन स्थिति", "फ़्लैशलाइट चालू करें")
            AppLanguage.ENGLISH -> listOf("Battery status", "Current time", "Device status", "Turn on flashlight")
        }
    }

    Dialog(
        onDismissRequest = {
            stopSpeaking()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(solidBase)
                .background(
                    if (glass.isDark) {
                        Brush.verticalGradient(listOf(Color(0xFF0F1420), Color(0xFF161F32), Color(0xFF0F1420)))
                    } else {
                        Brush.verticalGradient(
                            listOf(Color(0xFFF8FBFF), Color(0xFFEDF6FF), Color(0xFFECFBF6), Color(0xFFFFF4EE))
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = when (selectedLang) {
                                AppLanguage.URDU -> "لائیو آواز گفتگو"
                                AppLanguage.HINDI -> "लाइव वॉइस बातचीत"
                                AppLanguage.ENGLISH -> "Hands-Free Live Voice"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = when (phase) {
                                VoicePhase.LISTENING -> "Auto-send on pause · continuous loop"
                                VoicePhase.THINKING -> "Thinking & checking tools…"
                                VoicePhase.SPEAKING -> "Speaking · tap robot to interrupt"
                                VoicePhase.MUTED -> "Paused"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AuroraLavender
                        )
                    }
                    Surface(
                        onClick = {
                            stopSpeaking()
                            onDismiss()
                        },
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                        modifier = Modifier.size(48.dp).testTag("voice_overlay_close")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close live voice")
                        }
                    }
                }

                // Trilingual switcher pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        AppLanguage.URDU to "اردو (RTL)",
                        AppLanguage.ENGLISH to "English",
                        AppLanguage.HINDI to "हिन्दी"
                    ).forEach { (lang, label) ->
                        val active = selectedLang == lang
                        Surface(
                            onClick = {
                                selectedLang = lang
                                stopSpeaking()
                                if (hasPermission && !isMuted) {
                                    recognizer?.cancel()
                                    startListeningInternal(lang)
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) glass.ctaFill else glass.cardFill,
                            shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) glass.ctaContent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Center Salik Robot Orb (tap to barge-in/interrupt TTS and listen immediately)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AuroraRobotOrb(
                        size = 172.dp,
                        mood = when (phase) {
                            VoicePhase.LISTENING -> RobotMood.LISTENING
                            VoicePhase.THINKING -> RobotMood.THINKING
                            VoicePhase.SPEAKING -> RobotMood.SPEAKING
                            VoicePhase.MUTED -> RobotMood.IDLE
                        },
                        audioLevel = when (phase) {
                            VoicePhase.SPEAKING -> 0.72f
                            VoicePhase.LISTENING -> audioLevel
                            else -> 0.1f
                        },
                        onOrbClick = {
                            // Barge-in: immediately interrupt TTS and listen!
                            isMuted = false
                            stopSpeaking()
                            if (hasPermission) startListeningInternal(selectedLang)
                            else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )

                    AuroraVoiceWaveform(
                        isActive = phase == VoicePhase.LISTENING || phase == VoicePhase.SPEAKING,
                        audioLevel = when (phase) {
                            VoicePhase.SPEAKING -> 0.72f
                            VoicePhase.LISTENING -> audioLevel.coerceAtLeast(0.32f)
                            else -> 0.12f
                        },
                        barCount = 19,
                        maxBarHeight = 52.dp,
                        barWidth = 5.dp
                    )

                    Text(
                        text = when (phase) {
                            VoicePhase.LISTENING -> when (selectedLang) {
                                AppLanguage.URDU -> "سن رہا ہوں… بولیں، خاموش ہوتے ہی خود بھیجوں گا"
                                AppLanguage.HINDI -> "सुन रहा हूँ… बोलिए, रुकते ही अपने आप भेजूँगा"
                                AppLanguage.ENGLISH -> "Listening… just speak naturally"
                            }
                            VoicePhase.THINKING -> "Running Salik…"
                            VoicePhase.SPEAKING -> "Tap robot to interrupt & speak"
                            VoicePhase.MUTED -> "Muted — tap Resume to continue"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (phase == VoicePhase.MUTED) MaterialTheme.colorScheme.onSurfaceVariant else AuroraLavender,
                        textAlign = TextAlign.Center
                    )
                }

                // Transcript + quick one-tap live chips (auto-execute hands-free!)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = glass.cardFill,
                    border = BorderStroke(
                        1.5.dp,
                        if (phase == VoicePhase.LISTENING || phase == VoicePhase.SPEAKING) AuroraLavender else MaterialTheme.colorScheme.outlineVariant
                    ),
                    shadowElevation = if (glass.isDark) 0.dp else 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides transcriptDir) {
                            Text(
                                text = when {
                                    displayTranscript.isNotBlank() -> displayTranscript
                                    statusError != null -> statusError.orEmpty()
                                    selectedLang == AppLanguage.URDU -> "مثال: \"بیٹری کتنی ہے؟\" یا \"ابھی کا وقت کیا ہے؟\""
                                    selectedLang == AppLanguage.HINDI -> "उदाहरण: \"बैटरी कितनी है?\" या \"अभी का समय क्या है?\""
                                    else -> "Try: \"Battery status\" or \"Current time\""
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = when {
                                    displayTranscript.isNotBlank() -> MaterialTheme.colorScheme.onSurface
                                    statusError != null -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp)
                            )
                        }

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(chips) { chip ->
                                Surface(
                                    onClick = {
                                        stopSpeaking()
                                        recognizer?.cancel()
                                        executeLiveTurn(chip)
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (glass.isDark) Color(0xFF232C42) else Color(0xFFF1F5F9),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = chip,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom hands-free controls: Mute/Resume + End
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            isMuted = !isMuted
                            if (isMuted) {
                                stopSpeaking()
                                recognizer?.cancel()
                                phase = VoicePhase.MUTED
                            } else if (hasPermission) {
                                startListeningInternal(selectedLang)
                            } else {
                                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 52.dp).weight(1f).testTag("voice_overlay_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isMuted) "Resume" else "Mute",
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            stopSpeaking()
                            recognizer?.cancel()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .weight(1.2f)
                            .testTag("voice_overlay_primary_button")
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "End Live",
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

private suspend fun tryInstantVoiceTool(
    appGraph: com.salik.agent.AppGraph?,
    lowerPrompt: String
): String? {
    val registry = appGraph?.toolRegistry ?: return null
    val toolId = when {
        listOf("battery", "بیٹری", "बैटरी").any { it in lowerPrompt } -> "get_battery_info"
        listOf("current time", "what time", "ابھی کا وقت", "وقت", "समय").any { it in lowerPrompt } -> "get_current_time"
        listOf("device status", "phone status", "فون کی حالت", "اسٹیٹس", "स्थिति").any { it in lowerPrompt } -> "get_device_status"
        listOf("flashlight on", "turn on flashlight", "ٹارچ آن", "फ़्लैशलाइट चालू").any { it in lowerPrompt } -> "toggle_flashlight"
        listOf("flashlight off", "turn off flashlight", "ٹارچ آف", "फ़्लैशलाइट बंद").any { it in lowerPrompt } -> "toggle_flashlight"
        else -> return null
    }
    val tool = registry.get(toolId) ?: return null
    val args = if (toolId == "toggle_flashlight") {
        val turnOn = !listOf("off", "آف", "بند", "बंद").any { it in lowerPrompt }
        JSONObject().put("enabled", turnOn)
    } else {
        JSONObject()
    }
    val res = runCatching {
        tool.execute(args, ToolExecutionContext(taskId = "voice_live"))
    }.getOrNull() ?: return null
    return res.outputText
}
