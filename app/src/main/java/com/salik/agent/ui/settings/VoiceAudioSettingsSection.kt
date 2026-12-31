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
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.service.live.VoicePreviewPlayer
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AuroraLavender

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAudioSettingsSection(
    preferences: UserPreferences,
    onSelectLiveModel: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSelectAudioRoute: (String) -> Unit,
    onSelectTimeout: (LiveIdleTimeout) -> Unit
) {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val previewPlayer = remember(context) { VoicePreviewPlayer(context) }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.release() }
    }

    val selectedVoice = GeminiLiveVoice.fromName(preferences.liveVoiceName)

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    text = "Male Voices (Gemini Live)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            GeminiLiveVoice.maleVoices.forEach { voice ->
                VoiceOptionRow(
                    voice = voice,
                    selected = selectedVoice == voice,
                    onSelect = { onSelectVoice(voice.voiceName) },
                    onPreview = { previewPlayer.preview(voice, preferences.language) }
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
                    text = "Female Voices (Gemini Live)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            GeminiLiveVoice.femaleVoices.forEach { voice ->
                VoiceOptionRow(
                    voice = voice,
                    selected = selectedVoice == voice,
                    onSelect = { onSelectVoice(voice.voiceName) },
                    onPreview = { previewPlayer.preview(voice, preferences.language) }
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
        }
    }
}

@Composable
private fun VoiceOptionRow(
    voice: GeminiLiveVoice,
    selected: Boolean,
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
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("Preview", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
