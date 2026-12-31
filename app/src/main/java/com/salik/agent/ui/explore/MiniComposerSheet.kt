package com.salik.agent.ui.explore

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.ui.chat.MarkdownText
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.theme.AuroraBase
import com.salik.agent.ui.theme.AuroraBorderMint
import com.salik.agent.ui.theme.AuroraBorderPeach
import com.salik.agent.ui.theme.AuroraBorderSky
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.DarkSurface
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.voice.VoiceListeningOverlay
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

private data class MiniChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val modelLabel: String = "",
    val isStreaming: Boolean = false,
    val errorText: String? = null
)

private data class MiniModelOption(
    val id: String,
    val displayLabel: String,
    val subtitle: String
)

/**
 * Expandable Aurora Pro Mini-Composer Bottom Sheet for previewing, editing, speaking,
 * and running "What I Can Do" task templates without leaving ExploreScreen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MiniComposerSheet(
    template: PromptTemplate,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onExpandToChat: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val appGraph = remember(context) { (context.applicationContext as SalikApp).appGraph }
    val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(UserPreferences())
    val glass = LocalGlassTokens.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    var draft by remember(template.id, language) { mutableStateOf(template.prompt(language)) }
    val messages = remember(template.id) { mutableStateListOf<MiniChatMessage>() }
    var isStreaming by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var showModelMenu by remember { mutableStateOf(false) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var showVoiceOverlay by remember { mutableStateOf(false) }
    var voiceOutputEnabled by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var lastFailedPrompt by remember { mutableStateOf<String?>(null) }

    // Android TextToSpeech for real Voice Output toggle (guarded against missing TTS engines)
    val ttsHolder = remember(context) {
        runCatching {
            TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                }
            }
        }.getOrNull()
    }

    fun speakText(text: String) {
        val engine = ttsHolder ?: return
        if (!ttsReady || text.isBlank()) return
        val locale = when (language) {
            AppLanguage.URDU -> Locale("ur", "PK")
            AppLanguage.HINDI -> Locale("hi", "IN")
            AppLanguage.ENGLISH -> Locale.US
        }
        runCatching {
            engine.language = locale
            val clean = text.replace(Regex("[*`#>]+"), " ").take(1200)
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "salik_mini_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        runCatching { ttsHolder?.stop() }
    }

    DisposableEffect(ttsHolder) {
        onDispose {
            activeJob?.cancel()
            runCatching {
                ttsHolder?.stop()
                ttsHolder?.shutdown()
            }
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val modelOptions = remember {
        buildList {
            add(
                MiniModelOption(
                    id = UserPreferences.DEFAULT_TEXT_MODEL,
                    displayLabel = "Gemini 3.5 Flash Lite",
                    subtitle = "Fast · Recommended"
                )
            )
            add(
                MiniModelOption(
                    id = UserPreferences.DEFAULT_PRO_MODEL,
                    displayLabel = "Gemini 2.5 Pro",
                    subtitle = "Deep reasoning"
                )
            )
            LocalModelCatalog.models.forEach { spec ->
                add(
                    MiniModelOption(
                        id = spec.modelKey,
                        displayLabel = spec.displayName,
                        subtitle = "Free Offline · ${spec.approxSizeMb} MB"
                    )
                )
            }
        }
    }

    val activeModelLabel = remember(prefs.textModel, modelOptions) {
        val match = modelOptions.firstOrNull { it.id == prefs.textModel }
        when {
            match == null -> "Salik Agent"
            match.id.startsWith(LocalModelCatalog.LOCAL_MODEL_PREFIX) -> "Salik Offline"
            else -> "Salik Agent"
        }
    }

    fun sendPrompt(promptToRun: String) {
        val clean = promptToRun.trim()
        if (clean.isEmpty() || isStreaming) return
        stopSpeaking()
        lastFailedPrompt = null

        val historyBefore = messages
            .filter { it.errorText == null && it.text.isNotBlank() }
            .map { ChatTurn(role = if (it.isUser) "user" else "model", text = it.text) } +
            ChatTurn(role = "user", text = clean)

        messages.add(MiniChatMessage(isUser = true, text = clean))
        val assistantId = UUID.randomUUID().toString()
        messages.add(
            MiniChatMessage(
                id = assistantId,
                isUser = false,
                text = "",
                isStreaming = true
            )
        )
        draft = ""
        isStreaming = true

        val systemGuide = buildString {
            append("You are Salik Agent, a calm, accurate, privacy-first Android assistant. ")
            append("Always respond in the same language the user writes in (Urdu, Hindi, or English). ")
            append("STRICT SAFETY & ASK-FIRST RULE: Whenever required details are missing or unclear, ask concise clarifying questions BEFORE acting or assuming. ")
            if (template.isGuidedSetup) {
                append("GUIDED SETUP ONLY: Explain clearly how to enable and use the Floating Window feature in Salik Agent. Do NOT claim you took a screenshot or analyzed the screen.")
            }
        }

        activeJob = scope.launch {
            val acc = StringBuilder()
            var usedModel = ""
            appGraph.failoverRouter.streamChat(
                systemInstruction = systemGuide,
                history = historyBefore
            ).catch { err ->
                lastFailedPrompt = clean
                val idx = messages.indexOfFirst { it.id == assistantId }
                if (idx >= 0) {
                    messages[idx] = messages[idx].copy(
                        text = acc.toString(),
                        isStreaming = false,
                        errorText = err.message ?: when (language) {
                            AppLanguage.URDU -> "جواب حاصل کرنے میں دشواری پیش آئی۔"
                            AppLanguage.HINDI -> "उत्तर प्राप्त करने में त्रुटि हुई।"
                            AppLanguage.ENGLISH -> "Could not reach the selected model."
                        }
                    )
                }
                isStreaming = false
            }.collect { event ->
                val idx = messages.indexOfFirst { it.id == assistantId }
                when (event) {
                    is LlmStreamEvent.Delta -> {
                        acc.append(event.text)
                        usedModel = event.model
                        if (idx >= 0) {
                            messages[idx] = messages[idx].copy(
                                text = acc.toString(),
                                modelLabel = event.providerLabel.ifBlank { event.model },
                                isStreaming = true
                            )
                        }
                    }
                    is LlmStreamEvent.Completed -> {
                        usedModel = event.model
                        if (idx >= 0) {
                            messages[idx] = messages[idx].copy(
                                text = acc.toString(),
                                modelLabel = event.providerLabel.ifBlank { usedModel },
                                isStreaming = false
                            )
                        }
                        isStreaming = false
                        if (voiceOutputEnabled && acc.isNotBlank()) {
                            speakText(acc.toString())
                        }
                    }
                    is LlmStreamEvent.FailoverNotice -> Unit
                }
            }
            if (isStreaming) {
                val idx = messages.indexOfFirst { it.id == assistantId }
                if (idx >= 0) {
                    messages[idx] = messages[idx].copy(isStreaming = false)
                }
                isStreaming = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopSpeaking()
            activeJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (glass.isDark) DarkSurface else AuroraBase,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            // =========================================================================
            // Header Row: [ < ]  [ Salik Agent v ]   [ NewChat | TTS | Expand ]
            // =========================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Circular Back button
                Surface(
                    onClick = {
                        stopSpeaking()
                        activeJob?.cancel()
                        onDismiss()
                    },
                    shape = CircleShape,
                    color = glass.cardFill,
                    border = BorderStroke(0.75.dp, glass.cardBorder),
                    shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("mini_composer_back")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Single-line Model Selector Pill
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        onClick = { showModelMenu = true },
                        shape = RoundedCornerShape(999.dp),
                        color = glass.cardFill,
                        border = BorderStroke(0.75.dp, glass.cardBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mini_composer_model_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = activeModelLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Select model",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showModelMenu,
                        onDismissRequest = { showModelMenu = false }
                    ) {
                        modelOptions.forEach { option ->
                            val isSelected = prefs.textModel == option.id
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = option.displayLabel,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = option.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = AuroraLavender,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showModelMenu = false
                                    scope.launch {
                                        appGraph.settingsRepository.setTextModel(option.id)
                                    }
                                }
                            )
                        }
                    }
                }

                // Right Frosted Toolbar Pill: New Chat | TTS Toggle | Expand Full Chat
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = glass.cardFill,
                    border = BorderStroke(0.75.dp, glass.cardBorder),
                    shadowElevation = if (glass.isDark) 0.dp else 2.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                activeJob?.cancel()
                                stopSpeaking()
                                isStreaming = false
                                messages.clear()
                                draft = template.prompt(language)
                            },
                            modifier = Modifier.testTag("mini_composer_new_chat")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddComment,
                                contentDescription = when (language) {
                                    AppLanguage.URDU -> "نئی چیٹ"
                                    AppLanguage.HINDI -> "नई चैट"
                                    AppLanguage.ENGLISH -> "New chat"
                                },
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                voiceOutputEnabled = !voiceOutputEnabled
                                if (!voiceOutputEnabled) {
                                    stopSpeaking()
                                } else {
                                    val lastReply = messages.lastOrNull { !it.isUser && it.text.isNotBlank() }?.text
                                    if (lastReply != null) speakText(lastReply)
                                }
                            },
                            modifier = Modifier.testTag("mini_composer_tts_toggle")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (voiceOutputEnabled) AuroraLavender.copy(alpha = 0.22f)
                                        else Color.Transparent
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (voiceOutputEnabled) {
                                        Icons.AutoMirrored.Outlined.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Outlined.VolumeOff
                                    },
                                    contentDescription = when (language) {
                                        AppLanguage.URDU -> "آواز میں جواب"
                                        AppLanguage.HINDI -> "आवाज़ में उत्तर"
                                        AppLanguage.ENGLISH -> "Voice output"
                                    },
                                    tint = if (voiceOutputEnabled) AuroraLavender else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                stopSpeaking()
                                activeJob?.cancel()
                                val handoff = draft.trim().ifBlank {
                                    messages.lastOrNull { it.isUser }?.text.orEmpty()
                                }.ifBlank { template.prompt(language) }
                                onDismiss()
                                onExpandToChat(handoff)
                            },
                            modifier = Modifier.testTag("mini_composer_expand")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OpenInFull,
                                contentDescription = when (language) {
                                    AppLanguage.URDU -> "مکمل چیٹ کھولیں"
                                    AppLanguage.HINDI -> "पूरी चैट खोलें"
                                    AppLanguage.ENGLISH -> "Open full chat"
                                },
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // Scrollable Mini Conversation Area
            // =========================================================================
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = glass.cardFill,
                            border = BorderStroke(0.75.dp, glass.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    SalikMiniAvatar(size = 42.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = template.title(language),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = template.category.label(language),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AuroraLavender
                                        )
                                    }
                                }

                                Text(
                                    text = template.description(language),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // Precision badge (Ask-First or Guided Setup)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (template.isGuidedSetup) PastelLavenderBg else PastelMintBg
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (template.isGuidedSetup) Icons.Outlined.Shield else Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = if (template.isGuidedSetup) PastelLavenderInk else PastelMintInk,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (template.isGuidedSetup) {
                                                when (language) {
                                                    AppLanguage.URDU -> "صرف رہنمائی · کوئی اسکرین شاٹ نہیں"
                                                    AppLanguage.HINDI -> "केवल मार्गदर्शन · कोई स्क्रीनशॉट नहीं"
                                                    AppLanguage.ENGLISH -> "Guided setup · No screenshots"
                                                }
                                            } else {
                                                when (language) {
                                                    AppLanguage.URDU -> "تفصیل کم ہو تو پہلے پوچھے گا"
                                                    AppLanguage.HINDI -> "विवरण कम होने पर पहले पूछेगा"
                                                    AppLanguage.ENGLISH -> "Asks first if details are missing"
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (template.isGuidedSetup) PastelLavenderInk else PastelMintInk
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        MiniChatBubbleRow(
                            message = msg,
                            language = language,
                            onCopy = { clipboard.setText(AnnotatedString(msg.text)) },
                            onSpeak = { speakText(msg.text) },
                            onRetry = {
                                lastFailedPrompt?.let { failed ->
                                    messages.removeAll { it.id == msg.id }
                                    sendPrompt(failed)
                                }
                            }
                        )
                    }
                }
            }

            // =========================================================================
            // Bottom Aurora Pro Composer (Pastel Gradient Border + Single Mic + Black Send)
            // =========================================================================
            val composerShape = RoundedCornerShape(26.dp)
            val borderBrush = Brush.linearGradient(
                colors = listOf(AuroraBorderSky, AuroraBorderPeach, AuroraBorderMint)
            )
            val textDir = if (language == AppLanguage.URDU || draft.any { it in '\u0600'..'\u06FF' }) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .border(width = 1.5.dp, brush = borderBrush, shape = composerShape)
                    .clip(composerShape)
                    .background(if (glass.isDark) Color(0xFF1B2335) else Color.White)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides textDir) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp, max = 128.dp)
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = when (language) {
                                        AppLanguage.URDU -> "پرامپٹ میں ترمیم کریں یا سوال پوچھیں…"
                                        AppLanguage.HINDI -> "प्रॉम्प्ट संपादित करें या पूछें…"
                                        AppLanguage.ENGLISH -> "Edit prompt or ask Salik Agent…"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(AuroraLavender),
                                minLines = 2,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mini_composer_input")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left + shortcut menu
                        Box {
                            IconButton(
                                onClick = { showPlusMenu = true },
                                modifier = Modifier.testTag("mini_composer_plus")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Quick actions",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showPlusMenu,
                                onDismissRequest = { showPlusMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Smartphone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = {
                                        Text(
                                            when (language) {
                                                AppLanguage.URDU -> "فون کی حالت چیک کریں"
                                                AppLanguage.HINDI -> "फ़ोन स्थिति जांचें"
                                                AppLanguage.ENGLISH -> "Check Phone Status"
                                            }
                                        )
                                    },
                                    onClick = {
                                        showPlusMenu = false
                                        val statusTpl = WhatICanDoCatalog.templates.firstOrNull { it.id == "phone_status_check" }
                                        if (statusTpl != null) draft = statusTpl.prompt(language)
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = {
                                        Text(
                                            when (language) {
                                                AppLanguage.URDU -> "آواز سے لکھیں"
                                                AppLanguage.HINDI -> "आवाज़ से लिखें"
                                                AppLanguage.ENGLISH -> "Dictate with Voice"
                                            }
                                        )
                                    },
                                    onClick = {
                                        showPlusMenu = false
                                        showVoiceOverlay = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    text = {
                                        Text(
                                            when (language) {
                                                AppLanguage.URDU -> "سیٹنگز اور ماڈلز"
                                                AppLanguage.HINDI -> "सेटिंग्स और मॉडल"
                                                AppLanguage.ENGLISH -> "Settings & Models"
                                            }
                                        )
                                    },
                                    onClick = {
                                        showPlusMenu = false
                                        onDismiss()
                                        onOpenSettings()
                                    }
                                )
                            }
                        }

                        // Right: SINGLE monochrome Mic + solid jet-black circular Send/Stop
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { showVoiceOverlay = true },
                                modifier = Modifier.testTag("mini_composer_mic")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Mic,
                                    contentDescription = "Voice input",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Surface(
                                onClick = {
                                    if (isStreaming) {
                                        activeJob?.cancel()
                                        isStreaming = false
                                    } else {
                                        sendPrompt(draft)
                                    }
                                },
                                shape = CircleShape,
                                color = glass.ctaFill,
                                enabled = isStreaming || draft.isNotBlank(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("mini_composer_send")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isStreaming) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = if (isStreaming) "Stop" else "Send",
                                        tint = glass.ctaContent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Footer disclaimer
            Text(
                text = when (language) {
                    AppLanguage.URDU -> "اے آئی کے جوابات صرف رہنمائی کے لیے ہیں۔"
                    AppLanguage.HINDI -> "एआई के उत्तर केवल संदर्भ के लिए हैं।"
                    AppLanguage.ENGLISH -> "AI-generated answers are for reference only."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 10.dp)
            )
        }
    }

    if (showVoiceOverlay) {
        VoiceListeningOverlay(
            initialLanguage = language,
            onDismiss = { showVoiceOverlay = false },
            onCommandReady = { transcript ->
                draft = if (draft.isBlank()) transcript else "$draft\n$transcript"
                showVoiceOverlay = false
            }
        )
    }
}

@Composable
private fun MiniChatBubbleRow(
    message: MiniChatMessage,
    language: AppLanguage,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onRetry: () -> Unit
) {
    val glass = LocalGlassTokens.current

    if (message.isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 6.dp
                ),
                color = glass.userBubbleFill,
                modifier = Modifier.fillMaxWidth(0.84f)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.userBubbleText,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SalikMiniAvatar(size = 30.dp, modifier = Modifier.padding(top = 2.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        topEnd = 20.dp,
                        bottomStart = 20.dp,
                        bottomEnd = 20.dp
                    ),
                    color = glass.cardFill,
                    border = BorderStroke(0.75.dp, glass.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.text.isNotBlank()) {
                            MarkdownText(markdown = message.text)
                        }
                        if (message.isStreaming) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = AuroraLavender
                                )
                                Text(
                                    text = when (language) {
                                        AppLanguage.URDU -> "سوچ رہا ہوں…"
                                        AppLanguage.HINDI -> "सोच रहा हूँ…"
                                        AppLanguage.ENGLISH -> "Thinking…"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (message.errorText != null) {
                            Text(
                                text = message.errorText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // Action icons cleanly BELOW the bubble (never overlapping!)
                if (!message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (message.text.isNotBlank()) {
                            IconButton(onClick = onCopy) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            IconButton(onClick = onSpeak) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                    contentDescription = "Read aloud",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (message.errorText != null) {
                            IconButton(onClick = onRetry) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Retry",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (message.modelLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = message.modelLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
