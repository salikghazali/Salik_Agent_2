package com.salik.agent.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.core.agent.ResearchPdfPipeline
import com.salik.agent.core.text.MessageFormatter
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.localai.ThinkTagParser
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.ScriptTypography
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AuroraMessageRow(
    message: MessageEntity,
    displayBody: String = message.content,
    pdfCardMeta: ResearchPdfPipeline.Companion.PdfCardMeta? = null,
    isSpeaking: Boolean,
    isTtsLoading: Boolean = false,
    showReasoning: Boolean = false,
    language: AppLanguage = AppLanguage.ENGLISH,
    onToggleSpeak: () -> Unit,
    onOpenPdf: (ResearchPdfPipeline.Companion.PdfCardMeta) -> Unit = {},
    onSharePdf: (ResearchPdfPipeline.Companion.PdfCardMeta) -> Unit = {},
    onSwitchFastOfflineModel: () -> Unit = {},
    onShare: () -> Unit,
    onRetry: () -> Unit
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val clipboard = LocalClipboardManager.current
    val isUser = message.role == MessageEntity.ROLE_USER
    val timeLabel = remember(message.createdAtMs) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(message.createdAtMs))
    }

    if (isUser) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleSpeak,
                    modifier = Modifier.testTag("chat_speak_user_button_${message.id}")
                ) {
                    if (isTtsLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = if (isSpeaking) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = if (isSpeaking) "Stop speaking" else "Listen to message",
                            tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier.widthIn(max = 264.dp),
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
                    color = glass.userBubbleFill
                ) {
                    CompositionLocalProvider(
                        LocalLayoutDirection provides ScriptTypography.layoutDirectionFor(displayBody)
                    ) {
                        Text(
                            text = displayBody,
                            style = ScriptTypography.styleFor(displayBody, MaterialTheme.typography.bodyMedium),
                            color = glass.userBubbleText,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(glass.ctaFill, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "U",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = glass.ctaContent
                    )
                }
            }
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 36.dp)
            )
        }
    } else {
        val (visibleAnswer, reasoningText) = remember(displayBody) {
            ThinkTagParser.splitThinkingAndAnswer(displayBody)
        }
        val effectiveAnswer = visibleAnswer.ifBlank {
            if (reasoningText.isBlank()) displayBody else ""
        }
        var reasoningExpanded by remember(message.id) { mutableStateOf(false) }

        val mentionsOom = (message.errorMessage.orEmpty() + " " + displayBody).let {
            it.contains("out of memory", ignoreCase = true) ||
                it.contains("Switch to Qwen 0.5B", ignoreCase = true) ||
                it.contains("Low available RAM", ignoreCase = true)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SalikMiniAvatar(
                size = 30.dp,
                stateOverride = if (message.status == MessageEntity.STATUS_FAILED) {
                    RobotState.ERROR
                } else {
                    RobotState.IDLE
                },
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                    border = if (message.status == MessageEntity.STATUS_FAILED) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    } else null
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showReasoning && reasoningText.isNotBlank()) {
                            CollapsibleReasoningBlock(
                                messageId = message.id,
                                reasoningText = reasoningText,
                                expanded = reasoningExpanded,
                                language = language,
                                onToggle = { reasoningExpanded = !reasoningExpanded }
                            )
                        }
                        if (effectiveAnswer.isNotEmpty()) {
                            MarkdownText(
                                markdown = effectiveAnswer,
                                textColor = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (pdfCardMeta != null) {
                            Surface(
                                onClick = { onOpenPdf(pdfCardMeta) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("chat_pdf_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = "PDF file",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pdfCardMeta.fileName,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Tap to open · ${pdfCardMeta.location}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSharePdf(pdfCardMeta) },
                                        modifier = Modifier.testTag("chat_pdf_share_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Share,
                                            contentDescription = "Share PDF",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (mentionsOom) {
                            OutlinedButton(
                                onClick = onSwitchFastOfflineModel,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("chat_switch_qwen_fast_pill")
                            ) {
                                Text(
                                    text = "Switch to Qwen 0.5B (Fast)",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        when (message.status) {
                            MessageEntity.STATUS_STREAMING -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = strings.chatStreamingLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            MessageEntity.STATUS_CANCELLED -> {
                                Text(
                                    text = strings.chatCancelledLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            MessageEntity.STATUS_FAILED -> {
                                val errText = if (message.errorMessage == "NO_KEYS_CONFIGURED") {
                                    strings.chatErrorNoKey
                                } else {
                                    "${message.errorMessage ?: ""}\n${strings.chatErrorGenericNextStep}".trim()
                                }
                                Text(
                                    text = errText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                TextButton(
                                    onClick = onRetry,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("chat_retry_button")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(strings.chatRetryButton, modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                            else -> Unit
                        }
                    }
                }

                if (effectiveAnswer.isNotBlank() && message.status != MessageEntity.STATUS_STREAMING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onToggleSpeak,
                                modifier = Modifier.testTag("chat_speak_button_${message.id}")
                            ) {
                                if (isTtsLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                                        contentDescription = if (isSpeaking) "Stop speaking" else "Speak response",
                                        tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(MessageFormatter.cleanPlainText(effectiveAnswer))) },
                                modifier = Modifier.testTag("chat_copy_button_${message.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = strings.chatCopyCode,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = onRetry,
                                modifier = Modifier.testTag("chat_regen_button_${message.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Regenerate",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(
                                onClick = onShare,
                                modifier = Modifier.testTag("chat_share_button_${message.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = "Share response",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleReasoningBlock(
    messageId: String,
    reasoningText: String,
    expanded: Boolean,
    language: AppLanguage,
    onToggle: () -> Unit
) {
    val label = when (language) {
        AppLanguage.URDU -> if (expanded) "سوچ چھپائیں" else "سوچ دیکھیں"
        AppLanguage.HINDI -> if (expanded) "तर्क छिपाएं" else "तर्क देखें"
        AppLanguage.ENGLISH -> if (expanded) "Hide reasoning" else "Show reasoning"
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("chat_reasoning_toggle_$messageId"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides ScriptTypography.layoutDirectionFor(reasoningText)
                ) {
                    Text(
                        text = reasoningText,
                        style = ScriptTypography.styleFor(reasoningText, MaterialTheme.typography.bodySmall),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                            .testTag("chat_reasoning_content_$messageId")
                    )
                }
            }
        }
    }
}
