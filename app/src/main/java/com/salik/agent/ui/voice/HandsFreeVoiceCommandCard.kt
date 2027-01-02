package com.salik.agent.ui.voice

import android.Manifest
import android.app.Activity
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard

/**
 * Reusable hands-free Urdu & English Speech-to-Text command card powered by Android's
 * `SpeechRecognizer` API with runtime permission handling and system-intent fallback.
 */
@Composable
fun HandsFreeVoiceCommandCard(
    appLanguage: AppLanguage,
    onCommand: (String, VoiceCommandIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val speechManager = remember(context) {
        HandsFreeSpeechManager(
            context = context,
            onCommandRecognized = onCommand
        )
    }
    val speechState by speechManager.state.collectAsStateWithLifecycle()
    var hasMicPermission by remember(speechManager) {
        mutableStateOf(speechManager.hasRecordAudioPermission())
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            speechManager.startListening()
        }
    }

    val fallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                speechManager.handleFallbackResult(spoken)
            }
        }
    }

    DisposableEffect(speechManager) {
        onDispose { speechManager.release() }
    }

    val activeTranscript = speechState.partialTranscript.ifBlank { speechState.finalTranscript }
    val transcriptDirection = if (
        speechState.selectedLocale == SpeechLocaleOption.URDU ||
        activeTranscript.any { it in '\u0600'..'\u06FF' }
    ) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val haloColor by animateColorAsState(
        targetValue = if (speechState.isListening) {
            MaterialTheme.colorScheme.primary.copy(alpha = (0.18f + speechState.normalizedLevel * 0.35f).coerceIn(0.15f, 0.55f))
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        animationSpec = tween(220),
        label = "hf_mic_halo"
    )

    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("hands_free_voice_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (appLanguage) {
                            AppLanguage.URDU -> "ہینڈز فری وائس کمانڈز"
                            AppLanguage.HINDI -> "हैंड्स-फ़्री वॉइस कमांड्स"
                            AppLanguage.ENGLISH -> "Hands-Free Voice Commands"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (appLanguage) {
                            AppLanguage.URDU -> "Android SpeechRecognizer (اردو اور انگلش)"
                            AppLanguage.HINDI -> "Android SpeechRecognizer (उर्दू और अंग्रेज़ी)"
                            AppLanguage.ENGLISH -> "Android SpeechRecognizer (Urdu & English)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(haloColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (speechState.isListening) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                        contentDescription = null,
                        tint = if (speechState.isListening) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Interactive glowing orb & dynamic waveform reacting to mic amplitude
            GlowingVoiceOrbWidget(
                audioLevel = speechState.normalizedLevel,
                isListening = speechState.isListening,
                onToggleMic = {
                    if (!hasMicPermission) {
                        runCatching { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    } else if (speechState.isListening) {
                        speechManager.stopListening()
                    } else {
                        speechManager.startListening()
                    }
                },
                statusLabel = when {
                    !hasMicPermission -> when (appLanguage) {
                        AppLanguage.URDU -> "مائیک کی اجازت درکار ہے"
                        AppLanguage.HINDI -> "माइक की अनुमति चाहिए"
                        AppLanguage.ENGLISH -> "Tap orb to allow mic"
                    }
                    speechState.isListening -> when (appLanguage) {
                        AppLanguage.URDU -> "سن رہا ہوں..."
                        AppLanguage.HINDI -> "सुन रहा हूँ..."
                        AppLanguage.ENGLISH -> "Listening live..."
                    }
                    else -> when (appLanguage) {
                        AppLanguage.URDU -> "بولنے کے لیے آرب پر ٹیپ کریں"
                        AppLanguage.HINDI -> "बोलने के लिए ऑर्ब पर टैप करें"
                        AppLanguage.ENGLISH -> "Tap orb to speak"
                    }
                },
                orbSize = 132.dp,
                waveformHeight = 36.dp,
                testTagPrefix = "hands_free_voice_orb"
            )

            // Locale selector pills: Urdu / English / Auto
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeechLocaleOption.entries.forEach { option ->
                    val selected = speechState.selectedLocale == option
                    Surface(
                        onClick = { speechManager.setLocale(option) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hands_free_locale_${option.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = when (option) {
                                    SpeechLocaleOption.URDU -> "اردو"
                                    SpeechLocaleOption.ENGLISH -> "English"
                                    SpeechLocaleOption.BILINGUAL -> "Auto"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Continuous hands-free loop toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (appLanguage) {
                        AppLanguage.URDU -> "مسلسل ہینڈز فری سننا"
                        AppLanguage.HINDI -> "लगातार हैंड्स-फ़्री सुनना"
                        AppLanguage.ENGLISH -> "Continuous hands-free loop"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = speechState.continuousMode,
                    onCheckedChange = { speechManager.setContinuousMode(it) },
                    modifier = Modifier.testTag("hands_free_continuous_switch")
                )
            }

            // Transcript box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hands_free_transcript_box")
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides transcriptDirection) {
                    Text(
                        text = when {
                            activeTranscript.isNotBlank() -> activeTranscript
                            !speechState.errorMessage.isNullOrBlank() -> speechState.errorMessage.orEmpty()
                            appLanguage == AppLanguage.URDU -> "مثال: \"سیٹنگز کھولو\" یا \"Switch to English\""
                            appLanguage == AppLanguage.HINDI -> "उदाहरण: \"सेटिंग्स खोलो\" या \"Switch to Urdu\""
                            else -> "Try: \"Open settings\", \"Switch to Urdu\", or \"اردو کرو\""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            activeTranscript.isNotBlank() -> MaterialTheme.colorScheme.onSurface
                            !speechState.errorMessage.isNullOrBlank() -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (!hasMicPermission) {
                            runCatching { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                        } else if (speechState.isListening) {
                            speechManager.stopListening()
                        } else {
                            speechManager.startListening()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (speechState.isListening) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (speechState.isListening) {
                            MaterialTheme.colorScheme.onError
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hands_free_mic_toggle")
                ) {
                    Icon(
                        imageVector = if (speechState.isListening) Icons.Outlined.Stop else Icons.Outlined.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = when {
                            !hasMicPermission -> when (appLanguage) {
                                AppLanguage.URDU -> "مائیک اجازت"
                                AppLanguage.HINDI -> "माइक अनुमति"
                                AppLanguage.ENGLISH -> "Allow Mic"
                            }
                            speechState.isListening -> when (appLanguage) {
                                AppLanguage.URDU -> "روکیں"
                                AppLanguage.HINDI -> "रोकें"
                                AppLanguage.ENGLISH -> "Stop"
                            }
                            else -> when (appLanguage) {
                                AppLanguage.URDU -> "بولیں"
                                AppLanguage.HINDI -> "बोलें"
                                AppLanguage.ENGLISH -> "Start Voice"
                            }
                        },
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }

                if (!speechState.isAvailable) {
                    OutlinedButton(
                        onClick = {
                            runCatching { fallbackLauncher.launch(speechManager.buildFallbackIntent()) }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hands_free_fallback_button")
                    ) {
                        Text(
                            text = when (appLanguage) {
                                AppLanguage.URDU -> "سسٹم مائیک"
                                AppLanguage.HINDI -> "सिस्टम माइक"
                                AppLanguage.ENGLISH -> "System Mic"
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
