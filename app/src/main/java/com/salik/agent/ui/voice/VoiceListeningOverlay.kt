package com.salik.agent.ui.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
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
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Refresh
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
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.theme.AuroraBase
import com.salik.agent.ui.theme.AuroraGlowMint
import com.salik.agent.ui.theme.AuroraGlowPeach
import com.salik.agent.ui.theme.AuroraGlowSky
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens

/**
 * Full-screen OPAQUE Aurora Pro bilingual voice command overlay.
 * - Solid opaque base surface (zero bleed-through from underlying screen)
 * - Auto-suppresses FloatingAssistantBubble while open
 * - Safe statusBarsPadding() + navigationBarsPadding() (zero overlap)
 * - Horizontally scrollable LazyRow suggestion chips (zero clipping)
 * - Real-time reactive voice frequency waveform directly below the Salik Robot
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

    // Suppress floating assistant bubble while voice overlay is visible
    DisposableEffect(appGraph) {
        appGraph?.assistantBubble?.setOverlaySuppressed(true)
        onDispose {
            appGraph?.assistantBubble?.setOverlaySuppressed(false)
        }
    }

    var selectedLang by remember { mutableStateOf(initialLanguage) }
    var isListening by remember { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var partialText by remember { mutableStateOf("") }
    var finalText by remember { mutableStateOf("") }
    var statusError by remember { mutableStateOf<String?>(null) }
    var audioLevel by remember { mutableFloatStateOf(0f) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    fun startListeningInternal(lang: AppLanguage) {
        if (recognizer == null) {
            statusError = "Speech recognition service is unavailable on this device."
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
        }
        runCatching {
            recognizer.startListening(intent)
            isListening = true
        }.onFailure { err ->
            statusError = err.message ?: "Could not start voice listener."
            isListening = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) startListeningInternal(selectedLang)
        else statusError = "Microphone permission is required for real-time voice transcription."
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                statusError = null
            }

            override fun onBeginningOfSpeech() {
                isListening = true
            }

            override fun onRmsChanged(rmsdB: Float) {
                audioLevel = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                audioLevel = 0f
            }

            override fun onError(error: Int) {
                isListening = false
                audioLevel = 0f
                statusError = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> when (selectedLang) {
                        AppLanguage.URDU -> "آواز واضح نہیں آئی، دوبارہ کوشش کریں۔"
                        AppLanguage.HINDI -> "आवाज़ स्पष्ट नहीं मिली, पुनः प्रयास करें।"
                        AppLanguage.ENGLISH -> "Didn't catch that. Tap Listen Now to try again."
                    }
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Network needed for speech model. Check connection or tap a chip below."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        "Microphone permission denied."
                    else -> null
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                audioLevel = 0f
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!best.isNullOrBlank()) {
                    finalText = best
                    partialText = ""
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

    val activeTranscript = (if (finalText.isNotBlank()) finalText else partialText).trim()
    val transcriptDir = if (selectedLang == AppLanguage.URDU || activeTranscript.any { it in '\u0600'..'\u06FF' }) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val solidBase = if (glass.isDark) Color(0xFF0F1420) else AuroraBase
    val chips = remember(selectedLang) {
        when (selectedLang) {
            AppLanguage.URDU -> listOf("بیٹری اسٹیٹس", "ابھی کا وقت", "فون کی حالت", "ٹارچ آن کریں")
            AppLanguage.HINDI -> listOf("बैटरी स्टेटस", "अभी का समय", "फ़ोन स्थिति", "फ़्लैशलाइट चालू करें")
            AppLanguage.ENGLISH -> listOf("Battery status", "Current time", "Device status", "Turn on flashlight")
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Strictly OPAQUE solid base fill underneath pastel radial glow (ZERO bleed-through!)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(solidBase)
                .background(
                    if (glass.isDark) {
                        Brush.verticalGradient(
                            listOf(Color(0xFF0F1420), Color(0xFF161F32), Color(0xFF0F1420))
                        )
                    } else {
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFF8FBFF),
                                Color(0xFFEDF6FF),
                                Color(0xFFECFBF6),
                                Color(0xFFFFF4EE)
                            )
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
                // Header with close button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (selectedLang) {
                            AppLanguage.URDU -> "آواز سے حکم دیں"
                            AppLanguage.HINDI -> "आवाज़ से कमांड दें"
                            AppLanguage.ENGLISH -> "Voice Command"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        onClick = onDismiss,
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                        modifier = Modifier.size(48.dp).testTag("voice_overlay_close")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close voice overlay",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Trilingual language switcher pills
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
                                if (hasPermission) {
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

                // Center hero Salik Orb Pod + real-time reactive voice frequency waveform directly below
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AuroraRobotOrb(
                        size = 168.dp,
                        mood = when {
                            isListening -> RobotMood.LISTENING
                            activeTranscript.isNotBlank() -> RobotMood.SUCCESS
                            statusError != null -> RobotMood.WAITING_APPROVAL
                            else -> RobotMood.IDLE
                        },
                        audioLevel = audioLevel,
                        onOrbClick = {
                            if (hasPermission) startListeningInternal(selectedLang)
                            else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    )

                    AuroraVoiceWaveform(
                        isActive = isListening,
                        audioLevel = if (isListening) audioLevel.coerceAtLeast(0.28f) else 0.14f,
                        barCount = 17,
                        maxBarHeight = 48.dp,
                        barWidth = 5.dp
                    )

                    Text(
                        text = when {
                            !hasPermission -> "Tap Listen Now to enable microphone"
                            isListening && selectedLang == AppLanguage.URDU -> "سن رہا ہوں… اردو یا انگریزی میں بولیں"
                            isListening && selectedLang == AppLanguage.HINDI -> "सुन रहा हूँ… बोलिए"
                            isListening -> "Listening… Speak in English or Urdu"
                            activeTranscript.isNotBlank() -> "Ready to run"
                            else -> "Tap Listen Now to speak"
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (isListening) AuroraLavender else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                // Live transcription glass card with scrollable LazyRow chips (ZERO clipping!)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = glass.cardFill,
                    border = BorderStroke(
                        1.5.dp,
                        if (isListening) AuroraLavender else MaterialTheme.colorScheme.outlineVariant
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
                                    activeTranscript.isNotBlank() -> activeTranscript
                                    statusError != null -> statusError.orEmpty()
                                    selectedLang == AppLanguage.URDU -> "مثال: \"بیٹری کتنی ہے؟\" یا \"ابھی کا وقت کیا ہے؟\""
                                    selectedLang == AppLanguage.HINDI -> "उदाहरण: \"बैटरी कितनी है?\" या \"अभी का समय क्या है?\""
                                    else -> "Try: \"Check battery status\" or \"Current time\""
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = when {
                                    activeTranscript.isNotBlank() -> MaterialTheme.colorScheme.onSurface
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
                                        finalText = chip
                                        statusError = null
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

                // Bottom action row — safely above system nav bar!
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            finalText = ""
                            partialText = ""
                            statusError = null
                            if (hasPermission) startListeningInternal(selectedLang)
                            else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 52.dp).weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Outlined.Stop else Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isListening) "Stop" else "Retry",
                            modifier = Modifier.padding(start = 6.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            if (activeTranscript.isNotBlank()) {
                                recognizer?.stopListening()
                                onCommandReady(activeTranscript)
                                onDismiss()
                            } else if (!hasPermission) {
                                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                startListeningInternal(selectedLang)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glass.ctaFill,
                            contentColor = glass.ctaContent
                        ),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .weight(1.3f)
                            .testTag("voice_overlay_primary_button")
                    ) {
                        Icon(
                            imageVector = if (activeTranscript.isNotBlank()) Icons.AutoMirrored.Outlined.Send else Icons.Outlined.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (activeTranscript.isNotBlank()) "Run Command" else "Listen Now",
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
