package com.salik.agent.ui.voice

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.salik.agent.SalikApp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.SalikFeedback
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelAmberInk
import kotlinx.coroutines.delay

/**
 * Interactive Voice Command Audio Visualizer Screen.
 * Supports REAL Android SpeechRecognizer transcription (Urdu ur-PK, English en-US,
 * Hindi hi-IN) by default, PLUS a clearly labeled optional "Demo Preview" toggle
 * for simulated bilingual Urdu/English transcription preview when mic/network is unavailable.
 */
@Composable
fun VoiceVisualizerScreen(
    initialLanguage: AppLanguage,
    onBack: () -> Unit,
    onRunCommand: (String) -> Unit
) {
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as? SalikApp)?.appGraph }
    val glass = LocalGlassTokens.current

    DisposableEffect(appGraph) {
        appGraph?.assistantBubble?.setOverlaySuppressed(true)
        onDispose { appGraph?.assistantBubble?.setOverlaySuppressed(false) }
    }

    var selectedLang by remember { mutableStateOf(initialLanguage) }
    var demoPreviewMode by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isSimulating by remember { mutableStateOf(false) }
    var audioLevel by remember { mutableFloatStateOf(0f) }
    var transcript by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var hasMicPermission by remember {
        mutableStateOf(
            runCatching {
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        )
    }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val intentSpeechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) transcript = spoken
        }
    }

    val demoPhrases = remember(selectedLang) {
        when (selectedLang) {
            AppLanguage.URDU -> listOf(
                "میرے فون کی بیٹری اور اسٹوریج اسٹیٹس بتائیں",
                "ابھی کا وقت اور تاریخ کیا ہے؟",
                "ٹارچ آن کر دیں",
                "کل صبح 7 بجے کا الارم لگائیں"
            )
            AppLanguage.HINDI -> listOf(
                "मेरे फ़ोन की बैटरी और स्टोरेज स्टेटस बताएं",
                "अभी का समय और तारीख़ क्या है?",
                "फ़्लैशलाइट चालू करें",
                "कल सुबह 7 बजे का अलार्म लगाएं"
            )
            AppLanguage.ENGLISH -> listOf(
                "Check my battery, RAM, storage, and current time",
                "What is the current local date and time?",
                "Turn on the flashlight",
                "Set an alarm for 7:00 AM"
            )
        }
    }

    // Stream simulated bilingual transcription characters ONLY when Demo Preview Mode is explicitly turned on
    var activeDemoPhrase by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeDemoPhrase) {
        val target = activeDemoPhrase ?: return@LaunchedEffect
        isSimulating = true
        transcript = ""
        val words = target.split(" ")
        for (i in words.indices) {
            audioLevel = 0.38f + ((i % 4) * 0.16f)
            transcript = words.take(i + 1).joinToString(" ")
            delay(220L)
        }
        audioLevel = 0f
        isSimulating = false
        activeDemoPhrase = null
    }

    fun ensureRecognizer(): SpeechRecognizer? {
        if (!hasMicPermission) return null
        recognizer?.let { return it }
        val available = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        if (!available) return null
        val created = runCatching {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        }.getOrNull() ?: return null
        runCatching {
            created.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    mainHandler.post { isListening = true; statusText = null }
                }
                override fun onBeginningOfSpeech() {
                    mainHandler.post { isListening = true }
                }
                override fun onRmsChanged(rmsdB: Float) {
                    mainHandler.post { audioLevel = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f) }
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    mainHandler.post { isListening = false; audioLevel = 0f }
                }
                override fun onError(error: Int) {
                    mainHandler.post {
                        isListening = false
                        audioLevel = 0f
                        statusText = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected — tap Listen or try a Demo Preview phrase."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                hasMicPermission = false
                                "Microphone permission required. Tap Listen Live to grant."
                            }
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Offline/network issue for speech recognition. Try Demo Preview below."
                            else -> "Microphone error ($error). Try again or enable Demo Preview."
                        }
                    }
                }
                override fun onResults(results: Bundle?) {
                    mainHandler.post {
                        isListening = false
                        audioLevel = 0f
                        val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!best.isNullOrBlank()) transcript = best
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    mainHandler.post {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!partial.isNullOrBlank()) transcript = partial
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
        recognizer = created
        return created
    }

    fun startRealListening(lang: AppLanguage) {
        if (!hasMicPermission) {
            statusText = "Microphone permission required. Tap Listen Live to grant."
            return
        }
        statusText = null
        transcript = ""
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        val activeRecognizer = ensureRecognizer()
        if (activeRecognizer == null) {
            runCatching { intentSpeechLauncher.launch(intent) }
                .onFailure {
                    statusText = "Speech service unavailable — switch on Demo Preview to test visualizer."
                }
            return
        }
        runCatching {
            SalikFeedback.triggerForState(context, com.salik.agent.ui.components.RobotState.LISTENING)
            activeRecognizer.startListening(intent)
            isListening = true
        }.onFailure {
            isListening = false
            statusText = it.message ?: "Unable to start microphone listener."
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) startRealListening(selectedLang)
        else statusText = "Microphone permission denied. You can enable Demo Preview to test visually."
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                recognizer?.stopListening()
                recognizer?.cancel()
                recognizer?.destroy()
            }
            recognizer = null
        }
    }

    val isActiveWave = isListening || isSimulating
    val statusLabel = when {
        isSimulating -> "Demo Preview"
        isListening -> when (selectedLang) {
            AppLanguage.URDU -> "سن رہا ہوں…"
            AppLanguage.HINDI -> "सुन रहा हूँ…"
            AppLanguage.ENGLISH -> "Listening Live"
        }
        transcript.isNotBlank() -> when (selectedLang) {
            AppLanguage.URDU -> "حکم تیار ہے"
            AppLanguage.HINDI -> "कमांड तैयार"
            AppLanguage.ENGLISH -> "Command Ready"
        }
        else -> when (selectedLang) {
            AppLanguage.URDU -> "تیار"
            AppLanguage.HINDI -> "तैयार"
            AppLanguage.ENGLISH -> "Standby"
        }
    }
    val statusColor = when {
        isSimulating -> PastelAmberInk
        isListening -> AuroraLavender
        transcript.isNotBlank() -> FreeGreen
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val transcriptDir = if (selectedLang == AppLanguage.URDU || transcript.any { it in '\u0600'..'\u06FF' }) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("visualizer_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                }
                Text(
                    text = when (selectedLang) {
                        AppLanguage.URDU -> "وائس ویو فارم"
                        AppLanguage.HINDI -> "वॉइस विज़ुअलाइज़र"
                        AppLanguage.ENGLISH -> "Voice Visualizer"
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(statusColor, CircleShape)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Language selector
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    AppLanguage.URDU to "اردو (RTL)",
                    AppLanguage.ENGLISH to "English",
                    AppLanguage.HINDI to "हिन्दी"
                ).forEach { (lang, label) ->
                    val active = selectedLang == lang
                    Surface(
                        onClick = {
                            selectedLang = lang
                            if (isListening) {
                                recognizer?.cancel()
                                startRealListening(lang)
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

            // Hero Robot + smooth audio-reactive particle physics Canvas + 21-bar live reactive waveform
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp),
                contentAlignment = Alignment.Center
            ) {
                AudioParticleField(
                    isActive = isActiveWave,
                    audioLevel = if (isActiveWave) audioLevel.coerceAtLeast(0.30f) else 0.12f,
                    modifier = Modifier.fillMaxSize()
                )
                AuroraRobotOrb(
                    size = 162.dp,
                    mood = when {
                        isActiveWave -> RobotMood.LISTENING
                        transcript.isNotBlank() -> RobotMood.SUCCESS
                        else -> RobotMood.IDLE
                    },
                    audioLevel = audioLevel,
                    onOrbClick = {
                        if (demoPreviewMode) {
                            activeDemoPhrase = demoPhrases.random()
                        } else if (hasMicPermission) {
                            startRealListening(selectedLang)
                        } else {
                            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                )
            }

            AuroraVoiceWaveform(
                isActive = isActiveWave,
                audioLevel = if (isActiveWave) audioLevel.coerceAtLeast(0.30f) else 0.12f,
                barCount = 21,
                maxBarHeight = 58.dp,
                barWidth = 4.5.dp
            )

            // Transcription card
            GlassCard(
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = if (demoPreviewMode) PastelAmberInk else AuroraLavender,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (demoPreviewMode) "Demo Preview Transcript" else "Live Speech Transcript",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (demoPreviewMode) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = PastelAmberInk.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "SIMULATED",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = PastelAmberInk,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides transcriptDir) {
                    Text(
                        text = when {
                            transcript.isNotBlank() -> transcript
                            statusText != null -> statusText.orEmpty()
                            selectedLang == AppLanguage.URDU -> "بولنے کے لیے مائیک دبائیں یا ڈیمو پریویو چلائیں۔"
                            selectedLang == AppLanguage.HINDI -> "बोलने के लिए माइक दबाएं या डेमो प्रीव्यू चलाएं।"
                            else -> "Tap Listen Live to speak, or enable Demo Preview to test bilingual waves."
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = when {
                            transcript.isNotBlank() -> MaterialTheme.colorScheme.onSurface
                            statusText != null -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = if (transcriptDir == LayoutDirection.Rtl) TextAlign.End else TextAlign.Start,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                }

                // Explicit Demo Preview Toggle
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (glass.isDark) Color(0xFF1F283D) else Color(0xFFF3F6FC),
                    border = if (demoPreviewMode) BorderStroke(1.dp, PastelAmberInk.copy(alpha = 0.5f)) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (selectedLang) {
                                    AppLanguage.URDU -> "ڈیمو ٹرانسکرپشن موڈ (Mock Preview)"
                                    AppLanguage.HINDI -> "डेमो ट्रांसक्रिप्शन मोड (Preview)"
                                    AppLanguage.ENGLISH -> "Bilingual Demo Preview (Mock)"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Preview animated waves without a live microphone",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = demoPreviewMode,
                            onCheckedChange = { enabled ->
                                demoPreviewMode = enabled
                                if (enabled && isListening) {
                                    recognizer?.cancel()
                                    isListening = false
                                }
                                statusText = null
                            },
                            modifier = Modifier.testTag("visualizer_demo_switch")
                        )
                    }
                }
            }

            // Bilingual sample command chips (horizontalScroll avoids nested Lazy inside verticalScroll)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                demoPhrases.forEachIndexed { index, phrase ->
                    Surface(
                        onClick = {
                            if (demoPreviewMode) {
                                activeDemoPhrase = phrase
                            } else {
                                transcript = phrase
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("visualizer_chip_$index")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = AuroraLavender, modifier = Modifier.size(16.dp))
                            Text(
                                text = phrase,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (isListening) {
                            recognizer?.stopListening()
                            isListening = false
                        } else if (demoPreviewMode) {
                            activeDemoPhrase = demoPhrases.random()
                        } else if (hasMicPermission) {
                            startRealListening(selectedLang)
                        } else {
                            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("visualizer_listen_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when {
                            isListening -> "Stop"
                            demoPreviewMode -> "Play Demo"
                            else -> "Listen Live"
                        },
                        modifier = Modifier.padding(start = 6.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Button(
                    onClick = {
                        val cmd = transcript.trim()
                        if (cmd.isNotEmpty()) {
                            SalikFeedback.triggerTap(context)
                            onRunCommand(cmd)
                        }
                    },
                    enabled = transcript.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glass.ctaFill,
                        contentColor = glass.ctaContent
                    ),
                    modifier = Modifier.weight(1.2f).heightIn(min = 52.dp).testTag("visualizer_run_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Send to Chat",
                        modifier = Modifier.padding(start = 6.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioParticleField(
    isActive: Boolean,
    audioLevel: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "voice_particles")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(durationMillis = 5600, easing = androidx.compose.animation.core.LinearEasing)
        ),
        label = "particle_phase"
    )
    val palette = listOf(
        AuroraLavender,
        Color(0xFF7DD3FC),
        Color(0xFF86EFAC),
        Color(0xFFFDBA74)
    )
    val energy = audioLevel.coerceIn(0f, 1f)
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseRadius = size.minDimension * 0.42f
        val count = 24
        for (i in 0 until count) {
            val angleBase = (i.toFloat() / count) * (Math.PI * 2.0).toFloat()
            val angle = angleBase + phase * if (i % 2 == 0) 1f else -0.7f
            val wave = kotlin.math.sin(((phase * 2f) + (i * 0.9f)).toDouble()).toFloat()
            val radiusBoost = if (isActive) energy * 26.dp.toPx() * (0.5f + 0.5f * wave) else 4.dp.toPx() * wave
            val r = baseRadius + radiusBoost
            val x = cx + (kotlin.math.cos(angle.toDouble()).toFloat() * r)
            val y = cy + (kotlin.math.sin(angle.toDouble()).toFloat() * r * 0.72f)
            val dotRadius = if (isActive) (2.5f + energy * 4.5f + (i % 3)).dp.toPx() else (2.2f + (i % 2)).dp.toPx()
            drawCircle(
                color = palette[i % palette.size].copy(alpha = if (isActive) 0.35f + energy * 0.45f else 0.22f),
                radius = dotRadius,
                center = androidx.compose.ui.geometry.Offset(x, y)
            )
        }
    }
}
