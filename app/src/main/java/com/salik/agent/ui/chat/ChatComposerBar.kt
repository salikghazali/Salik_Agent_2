package com.salik.agent.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AuroraBorderMint
import com.salik.agent.ui.theme.AuroraBorderPeach
import com.salik.agent.ui.theme.AuroraBorderSky
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AuroraComposerBar(
    text: String,
    attachments: List<ChatAttachment>,
    isStreaming: Boolean,
    isDictating: Boolean,
    dictationRms: Float,
    dictationHint: String?,
    speechLanguage: SpeechLanguage,
    dictationAutoSend: Boolean,
    canSend: Boolean,
    modelBadge: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onOpenPlusSheet: () -> Unit,
    onAttachFile: () -> Unit,
    onAttachImage: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onCycleSpeechLanguage: () -> Unit,
    onToggleAutoSend: () -> Unit,
    onMicDictateClick: () -> Unit,
    showMicSettingsButton: Boolean = false,
    onOpenAppSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val borderBrush = Brush.horizontalGradient(
        colors = listOf(AuroraBorderSky, AuroraBorderPeach, AuroraBorderMint)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(2f)
            .testTag("chat_composer_bar")
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .background(borderBrush, RoundedCornerShape(26.dp))
            .padding(2.dp)
    ) {
        // Header strip with GUARANTEED spacing & ellipsis so labels never collide!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "100% Free · Unlimited",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color(0xFF1E293B),
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = modelBadge,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF334155),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).testTag("composer_model_badge")
            )
        }

        // Inner rounded composer surface
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = glass.cardFill,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Removable attachment chips (gallery thumbnails / filenames)
                AnimatedVisibility(visible = attachments.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(attachments, key = { it.id }) { att ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier.testTag("attachment_chip_${att.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (att.isImage) Icons.Outlined.Image else Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = att.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 120.dp)
                                    )
                                    IconButton(onClick = { onRemoveAttachment(att.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove attachment",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline dictation live waveform bar with Language pill & Auto-Send toggle
                AnimatedVisibility(visible = isDictating || !dictationHint.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isDictating) {
                                AuroraVoiceWaveform(
                                    isActive = true,
                                    audioLevel = dictationRms.coerceAtLeast(0.28f),
                                    barCount = 7,
                                    maxBarHeight = 18.dp,
                                    barWidth = 3.dp
                                )
                            }
                            Text(
                                text = dictationHint ?: "Listening…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (showMicSettingsButton) {
                                OutlinedButton(
                                    onClick = onOpenAppSettings,
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("dictation_open_app_settings")
                                ) {
                                    Text("Settings", maxLines = 1, softWrap = false)
                                }
                            }
                            Surface(
                                onClick = onCycleSpeechLanguage,
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("dictation_lang_chip")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(
                                        text = speechLanguage.labelShort,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Surface(
                                onClick = onToggleAutoSend,
                                shape = RoundedCornerShape(999.dp),
                                color = if (dictationAutoSend) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("dictation_autosend_chip")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                    Text(
                                        text = "Auto-Send",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (dictationAutoSend) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = AuroraLavender,
                        modifier = Modifier.padding(top = 2.dp).size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f).heightIn(min = 24.dp)) {
                        if (text.isEmpty()) {
                            Text(
                                text = if (canSend) strings.chatInputPlaceholder else strings.chatNoKeysBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChange,
                            enabled = canSend || isStreaming,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(AuroraLavender),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_composer_input")
                        )
                    }
                }

                // Clean composer actions: ONLY [+] (opens ModalBottomSheet), [Mic], and [Send/Stop]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ComposerCircleIcon(Icons.Outlined.Add, "Attach", "chat_plus_button", false, onOpenPlusSheet)
                        ComposerCircleIcon(
                            icon = if (isDictating) Icons.Outlined.Stop else Icons.Outlined.Mic,
                            description = if (isDictating) "Stop dictation" else "Dictate message",
                            testTag = "chat_mic_dictate_button",
                            highlighted = isDictating,
                            onClick = onMicDictateClick
                        )
                    }

                    val canSubmit = isStreaming || (canSend && (text.isNotBlank() || attachments.isNotEmpty()))
                    Surface(
                        onClick = if (isStreaming) onStop else onSend,
                        enabled = canSubmit,
                        shape = CircleShape,
                        color = if (isStreaming) MaterialTheme.colorScheme.error else glass.ctaFill,
                        modifier = Modifier
                            .size(48.dp)
                            .zIndex(1f)
                            .testTag(if (isStreaming) "chat_stop_button" else "chat_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isStreaming) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.Send,
                                contentDescription = if (isStreaming) strings.chatStopDesc else strings.chatSendDesc,
                                tint = if (isStreaming) Color.White else glass.ctaContent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerCircleIcon(
    icon: ImageVector,
    description: String,
    testTag: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .zIndex(1f)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(
                    if (highlighted) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (highlighted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
