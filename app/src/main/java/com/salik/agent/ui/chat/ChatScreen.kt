package com.salik.agent.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.NoticeBanner
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.SalikLoadingView
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.components.SalikPointerTracker
import com.salik.agent.ui.components.salikLookAtSurface
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.voice.VoiceListeningOverlay
import com.salik.agent.ui.theme.AuroraBorderMint
import com.salik.agent.ui.theme.AuroraBorderPeach
import com.salik.agent.ui.theme.AuroraBorderSky
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.LocalSalikMoodColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenServices: () -> Unit = onOpenSettings,
    onOpenLive: () -> Unit = {},
    onOpenTasks: () -> Unit = {},
    initialPrompt: String? = null,
    onInitialPromptConsumed: () -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    var showHistorySheet by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var showVoiceOverlay by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val currentMood = com.salik.agent.ui.components.SalikMoodController.state.value
        if (currentMood == com.salik.agent.ui.components.RobotState.ANGRY_POKE ||
            currentMood == com.salik.agent.ui.components.RobotState.ERROR
        ) {
            com.salik.agent.ui.components.SalikMoodController.setState(
                com.salik.agent.ui.components.RobotState.IDLE
            )
        }
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            viewModel.updateComposerText(initialPrompt)
            onInitialPromptConsumed()
        }
    }

    if (state.isLoading) {
        SalikLoadingView(label = strings.loadingText)
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.content?.length) {
        if (state.messages.isNotEmpty()) {
            listState.scrollToItem(state.messages.lastIndex)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(bottom = 8.dp)
        ) {
            // Single-line clean Aurora top bar (Back + History + Title + New Chat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("chat_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Surface(
                    onClick = { showHistorySheet = true },
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("chat_history_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = strings.chatHistoryDesc,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.activeConversationTitle?.takeIf { it.isNotBlank() } ?: "${state.preferences.assistantName} Agent",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        onClick = onOpenServices,
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        modifier = Modifier.testTag("chat_model_selector_pill")
                    ) {
                        Text(
                            text = "${state.preferences.textModel} · Switch",
                            style = MaterialTheme.typography.labelSmall,
                            color = AuroraLavender,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Surface(
                    onClick = viewModel::startNewConversation,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("chat_new_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.AddComment,
                            contentDescription = strings.chatNewConversationDesc,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            state.failoverAlert?.let { alert ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = glass.warningContainer,
                    border = BorderStroke(1.dp, glass.warningText.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = glass.warningText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = String.format(
                                strings.chatFailoverFormat,
                                alert.fromKeyLabel,
                                alert.statusCode,
                                alert.toTargetLabel
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.warningText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (state.vault.loadError != null) {
                NoticeBanner(
                    title = strings.statusCorrupted,
                    body = "${state.vault.loadError}\n${strings.errorTryAgain}",
                    isError = true,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Messages or AI Agent Hero empty state
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (state.messages.isEmpty()) {
                    AiAgentHeroEmptyState(
                        hasKey = state.hasCloudKey,
                        language = state.preferences.language,
                        onChipClick = { prompt ->
                            viewModel.sendDirectPrompt(prompt)
                        },
                        onOpenSettings = onOpenSettings
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("chat_messages_list"),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(state.messages, key = { it.id }) { message ->
                            AuroraMessageRow(
                                message = message,
                                onRetry = viewModel::retryLastTurn
                            )
                        }
                    }
                }
            }

            // Expandable "+" quick shortcuts row
            AnimatedVisibility(visible = showPlusMenu) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionPill("Live Voice", Icons.Outlined.GraphicEq) {
                        showPlusMenu = false
                        onOpenLive()
                    }
                    QuickActionPill("Run Phone Task", Icons.Outlined.AutoAwesome) {
                        showPlusMenu = false
                        onOpenTasks()
                    }
                    QuickActionPill("Model Settings", Icons.Outlined.SwapHoriz) {
                        showPlusMenu = false
                        onOpenSettings()
                    }
                }
            }

            // Intelligence Mode routing pills (Auto | Fast | Thinking | Research)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.salik.agent.data.model.AgentIntelligenceMode.entries.forEach { mode ->
                    val active = state.preferences.intelligenceMode == mode
                    val label = when (mode) {
                        com.salik.agent.data.model.AgentIntelligenceMode.AUTO -> "Auto"
                        com.salik.agent.data.model.AgentIntelligenceMode.FAST -> "Fast"
                        com.salik.agent.data.model.AgentIntelligenceMode.THINKING -> "Thinking"
                        com.salik.agent.data.model.AgentIntelligenceMode.DEEP_RESEARCH -> "Research"
                    }
                    Surface(
                        onClick = { viewModel.setIntelligenceMode(mode) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) glass.ctaFill else glass.cardFill,
                        shadowElevation = if (glass.isDark || active) 0.dp else 2.dp,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("chat_mode_${mode.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) glass.ctaContent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Signature Aurora Pro Pastel-Bordered Composer (ONLY ONE Mic button!)
            AuroraComposerBar(
                text = composerText,
                isStreaming = state.isStreaming,
                canSend = state.hasConfiguredProvider,
                modelBadge = state.preferences.textModel,
                onTextChange = viewModel::updateComposerText,
                onSend = viewModel::sendMessage,
                onStop = viewModel::stopStreaming,
                onTogglePlus = { showPlusMenu = !showPlusMenu },
                onMicClick = { showVoiceOverlay = true }
            )
        }
    }

    if (showVoiceOverlay) {
        VoiceListeningOverlay(
            initialLanguage = state.preferences.language,
            onDismiss = { showVoiceOverlay = false },
            onCommandReady = { transcript ->
                viewModel.sendDirectPrompt(transcript)
            }
        )
    }

    if (showHistorySheet) {
        ChatHistorySheet(
            conversations = state.conversations,
            activeConversationId = state.activeConversationId,
            searchQuery = state.searchQuery,
            showArchived = state.showArchived,
            onSearchChange = viewModel::updateSearchQuery,
            onToggleArchivedFilter = viewModel::setShowArchived,
            onSelectConversation = viewModel::selectConversation,
            onNewChat = viewModel::startNewConversation,
            onRename = viewModel::renameConversation,
            onArchiveToggle = viewModel::setConversationArchived,
            onDelete = viewModel::deleteConversation,
            onDismiss = { showHistorySheet = false }
        )
    }
}

@Composable
private fun AiAgentHeroEmptyState(
    hasKey: Boolean,
    language: AppLanguage,
    onChipClick: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val moodColor = LocalSalikMoodColor.current
    val lookTracker = remember { SalikPointerTracker() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .salikLookAtSurface(lookTracker)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AuroraRobotOrb(
            size = 158.dp,
            mood = if (hasKey) RobotMood.IDLE else RobotMood.WAITING_APPROVAL
        )
        Spacer(modifier = Modifier.height(22.dp))
        val heroTitle = when (language) {
            AppLanguage.URDU -> buildAnnotatedString {
                append("میں آج آپ کی ")
                withStyle(SpanStyle(color = moodColor.accent)) { append("کیسے مدد") }
                append(" کر سکتا ہوں؟")
            }
            AppLanguage.HINDI -> buildAnnotatedString {
                append("आज मैं आपकी ")
                withStyle(SpanStyle(color = moodColor.accent)) { append("कैसे मदद") }
                append(" करूँ?")
            }
            AppLanguage.ENGLISH -> buildAnnotatedString {
                append("How can I\n")
                withStyle(SpanStyle(color = moodColor.accent)) { append("help you") }
                append(" today?")
            }
        }
        Text(
            text = heroTitle,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Bold,
                lineHeight = 36.sp
            ),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val chips = when (language) {
                AppLanguage.URDU -> listOf("فون کا اسٹیٹس بتائیں", "آج کی خبریں تلاش کریں")
                AppLanguage.HINDI -> listOf("फ़ोन स्टेटस बताएं", "आज की खबरें खोजें")
                AppLanguage.ENGLISH -> listOf("Check phone status", "Search web with sources")
            }
            chips.forEach { label ->
                Surface(
                    onClick = { onChipClick(label) },
                    shape = RoundedCornerShape(999.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        if (!hasKey) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glass.ctaFill,
                    contentColor = glass.ctaContent
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("chat_open_settings_button")
            ) {
                Text("Download Free AI / Add Key")
            }
        }
    }
}

/**
 * Strict Column-based Aurora chat message row.
 * Action buttons sit cleanly BELOW and OUTSIDE the bubble — ZERO overlap ever.
 */
@Composable
private fun AuroraMessageRow(
    message: MessageEntity,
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
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = 280.dp),
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
                    color = glass.userBubbleFill
                ) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.userBubbleText,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SalikMiniAvatar(
                size = 30.dp,
                stateOverride = if (message.status == MessageEntity.STATUS_FAILED) {
                    com.salik.agent.ui.components.RobotState.ERROR
                } else {
                    com.salik.agent.ui.components.RobotState.IDLE
                },
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Pure bubble containing ONLY text / status / error
                Surface(
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                    border = if (message.status == MessageEntity.STATUS_FAILED) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    } else {
                        null
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.content.isNotEmpty()) {
                            MarkdownText(
                                markdown = message.content,
                                textColor = MaterialTheme.colorScheme.onSurface
                            )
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

                // Separate subtle monochrome action bar BELOW the bubble (NEVER overlapping!)
                if (message.content.isNotBlank() && message.status != MessageEntity.STATUS_STREAMING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(onClick = { clipboard.setText(AnnotatedString(message.content)) }) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = strings.chatCopyCode,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = {}) {
                                Icon(
                                    imageVector = Icons.Outlined.ThumbUp,
                                    contentDescription = "Helpful",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = {}) {
                                Icon(
                                    imageVector = Icons.Outlined.ThumbDown,
                                    contentDescription = "Not helpful",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = onRetry) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = strings.chatRetryButton,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val glass = LocalGlassTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = glass.cardFill,
        shadowElevation = if (glass.isDark) 0.dp else 2.dp,
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AuroraLavender, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun AuroraComposerBar(
    text: String,
    isStreaming: Boolean,
    canSend: Boolean,
    modelBadge: String,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onTogglePlus: () -> Unit,
    onMicClick: () -> Unit
) {
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val borderBrush = Brush.horizontalGradient(
        colors = listOf(AuroraBorderSky, AuroraBorderPeach, AuroraBorderMint)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .background(borderBrush, RoundedCornerShape(26.dp))
            .padding(2.dp)
    ) {
        // Subtle free & model header strip matching mockup
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "100% Free · Unlimited",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (glass.isDark) Color(0xFF0F172A) else Color(0xFF334155)
            )
            Text(
                text = modelBadge,
                style = MaterialTheme.typography.labelSmall,
                color = if (glass.isDark) Color(0xFF0F172A) else Color(0xFF334155),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Inner white rounded composer surface
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = glass.cardFill,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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

                // Bottom toolbar: +, Attach, Image, ONE Mic (no duplicate!) on left, Jet Black Send on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ComposerCircleIcon(Icons.Outlined.Add, "Quick actions", onTogglePlus)
                        ComposerCircleIcon(Icons.Outlined.AttachFile, "Attach file", onTogglePlus)
                        ComposerCircleIcon(Icons.Outlined.Image, "Attach image", onTogglePlus)
                        ComposerCircleIcon(Icons.Outlined.Mic, "Live Voice", onMicClick)
                    }

                    Surface(
                        onClick = if (isStreaming) onStop else onSend,
                        enabled = isStreaming || (canSend && text.isNotBlank()),
                        shape = CircleShape,
                        color = if (isStreaming) MaterialTheme.colorScheme.error else glass.ctaFill,
                        modifier = Modifier
                            .size(48.dp)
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
