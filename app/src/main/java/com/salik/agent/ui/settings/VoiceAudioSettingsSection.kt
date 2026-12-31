package com.salik.agent.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Stop
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.GeminiTtsModel
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.service.live.VoicePreviewPlayer
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AuroraLavender
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAudioSettingsSection(
    preferences: UserPreferences,
    onSelectLiveModel: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSelectAudioRoute: (String) -> Unit,
    onSelectTimeout: (LiveIdleTimeout) -> Unit,
    onSelectTtsModel: (String) -> Unit = {},
    onSelectSpeechLanguage: (SpeechLanguage) -> Unit = {},
    onToggleAutoSpeakReplies: (Boolean) -> Unit = {},
    resolveApiKey: suspend () -> String? = { null }
) {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sharedTts = remember(context) {
        (context.applicationContext as? SalikApp)?.appGraph?.geminiTtsEngine
    }
    val previewPlayer = remember(context, sharedTts) {
        if (sharedTts != null) VoicePreviewPlayer(context, sharedTts) else VoicePreviewPlayer(context)
    }
    val engineLabel by previewPlayer.engineLabel.collectAsStateWithLifecycle()
    val ttsState by previewPlayer.ttsState.collectAsStateWithLifecycle()
    val activeVoice by previewPlayer.activeVoiceName.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }

    val selectedVoice = GeminiLiveVoice.fromName(preferences.liveVoiceName)

    fun previewVoice(voice: GeminiLiveVoice) {
        if (activeVoice == voice.voiceName && (ttsState.isPlaying || ttsState.isLoading)) {
            previewPlayer.stop()
            return
        }
        scope.launch {
            val apiKey = resolveApiKey()
            previewPlayer.preview(
                voice = voice,
                language = preferences.language,
                apiKey = apiKey,
                ttsModel = preferences.ttsModel
            )
        }
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Speech Recognition Language (4 modes)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    text = "Speech Language (Gemini Transcribe)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Used for Chat dictation, Live Voice, and gemini-transcribe-live-1.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeechLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = preferences.speechLanguage == lang,
                        onClick = { onSelectSpeechLanguage(lang) },
                        label = {
                            Text(
                                text = lang.labelFull,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("speech_lang_chip_${lang.storageKey}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Gemini 3.8 TTS Model selector
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = AuroraLavender, modifier = Modifier.size(20.dp))
                Text(
                    text = "Gemini 3.8 TTS Model",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GeminiTtsModel.entries.forEach { model ->
                    FilterChip(
                        selected = preferences.ttsModel == model.modelId,
                        onClick = { onSelectTtsModel(model.modelId) },
                        label = {
                            Text(
                                text = model.label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tts_model_chip_${model.modelId}")
                    )
                }
            }
            if (engineLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (engineLabel.contains("Gemini")) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                    }
                ) {
                    val statusSuffix = when {
                        ttsState.isLoading && activeVoice != null -> "Synthesizing $activeVoice…"
                        ttsState.isPlaying && activeVoice != null -> "Playing $activeVoice"
                        else -> "Last used"
                    }
                    Text(
                        text = "$engineLabel · $statusSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (engineLabel.contains("Gemini")) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("tts_engine_status_badge")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Live Model
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = AuroraLavender, modifier = Modifier.size(22.dp))
                Text(
                    text = "Live Model",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    UserPreferences.DEFAULT_LIVE_MODEL to "gemini-live-1 (Primary)",
                    UserPreferences.FALLBACK_LIVE_MODEL to "gemini-4-live (Fallback)"
                ).forEach { (modelId, label) ->
                    FilterChip(
                        selected = preferences.liveModel == modelId,
                        onClick = { onSelectLiveModel(modelId) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("live_model_chip_$modelId")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Male Voices
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    text = "Male Voices (Gemini 3.8 TTS & Live)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            GeminiLiveVoice.maleVoices.forEach { voice ->
                val isVoiceActive = activeVoice == voice.voiceName && (ttsState.isPlaying || ttsState.isLoading)
                VoiceOptionRow(
                    voice = voice,
                    selected = selectedVoice == voice,
                    isPlaying = isVoiceActive,
                    onSelect = { onSelectVoice(voice.voiceName) },
                    onPreview = { previewVoice(voice) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Female Voices
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.RecordVoiceOver, contentDescription = null, tint = AuroraLavender, modifier = Modifier.size(20.dp))
                Text(
                    text = "Female Voices (Gemini 3.8 TTS & Live)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            GeminiLiveVoice.femaleVoices.forEach { voice ->
                val isVoiceActive = activeVoice == voice.voiceName && (ttsState.isPlaying || ttsState.isLoading)
                VoiceOptionRow(
                    voice = voice,
                    selected = selectedVoice == voice,
                    isPlaying = isVoiceActive,
                    onSelect = { onSelectVoice(voice.voiceName) },
                    onPreview = { previewVoice(voice) }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Default Audio Route
            Text(
                text = "Default Audio Route",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("SPEAKER", "Speaker", Icons.AutoMirrored.Outlined.VolumeUp),
                    Triple("BLUETOOTH", "Bluetooth", Icons.Outlined.BluetoothAudio),
                    Triple("EARPIECE", "Earpiece", Icons.Outlined.Hearing)
                ).forEach { (key, label, icon) ->
                    val selected = preferences.defaultAudioRoute == key
                    Surface(
                        onClick = { onSelectAudioRoute(key) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("default_route_${key.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Idle Timeout
            Text(
                text = strings.settingsIdleTimeoutLabel,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    LiveIdleTimeout.OFF to strings.timeoutOff,
                    LiveIdleTimeout.TWO_MIN to strings.timeout2Min,
                    LiveIdleTimeout.FIVE_MIN to strings.timeout5Min,
                    LiveIdleTimeout.FIFTEEN_MIN to strings.timeout15Min
                ).forEach { (timeout, label) ->
                    FilterChip(
                        selected = preferences.liveIdleTimeout == timeout,
                        onClick = { onSelectTimeout(timeout) },
                        label = {
                            Text(
                                text = label,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("voice_timeout_${timeout.name.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Auto-Speak Replies toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Auto-Speak AI Replies",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Automatically read out each completed reply using your selected voice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.autoSpeakReplies,
                    onCheckedChange = onToggleAutoSpeakReplies,
                    modifier = Modifier.testTag("voice_auto_speak_switch")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Optional Downloadable Offline Voice Pack (zero APK bloat)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth().testTag("offline_voice_pack_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Offline Voice Pack (Optional)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Download compact offline Urdu, Hindi, and English voices from Android Speech Services when you have no internet. Keeps the app lightweight.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }.onFailure {
                                runCatching {
                                    context.startActivity(
                                        Intent("com.android.settings.TTS_SETTINGS").apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("offline_voice_pack_button")
                    ) {
                        Text(
                            text = "Manage / Download Offline Voices",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceOptionRow(
    voice: GeminiLiveVoice,
    selected: Boolean,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("voice_option_${voice.voiceName.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = voice.voiceName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${voice.genderLabel} · ${voice.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onPreview,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("voice_preview_${voice.voiceName.lowercase()}")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = if (isPlaying) "Stop" else "Preview",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
