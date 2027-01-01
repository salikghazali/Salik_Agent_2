package com.salik.agent.ui.chat

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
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
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.core.agent.ResearchPdfPipeline
import com.salik.agent.core.text.MessageFormatter
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.model.AgentIntelligenceMode
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.service.live.GeminiTranscribeClient
import com.salik.agent.service.live.TranscribeState
import com.salik.agent.service.live.VoicePreviewPlayer
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.components.NoticeBanner
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.SalikLoadingView
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.components.SalikPointerTracker
import com.salik.agent.ui.components.salikLookAtSurface
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AuroraBorderMint
import com.salik.agent.ui.theme.AuroraBorderPeach
import com.salik.agent.ui.theme.AuroraBorderSky
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.LocalSalikMoodColor
import com.salik.agent.ui.theme.ScriptTypography
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val composerText by viewModel.composerText.collectAsStateWithLifecycle()
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()

    var showHistorySheet by remember { mutableStateOf(false) }
    var showPlusSheet by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val showError: (String) -> Unit = remember(coroutineScope, snackbarHostState) {
        { message ->
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }
    val appGraph = remember(context) { (context.applicationContext as? SalikApp)?.appGraph }
    val transcribeClient = remember(appGraph) { appGraph?.geminiTranscribeClient ?: GeminiTranscribeClient() }
    val transcribeState by transcribeClient.uiState.collectAsStateWithLifecycle()
    val ttsPlayer = remember(context, appGraph) {
        val engine = appGraph?.geminiTtsEngine
        if (engine != null) VoicePreviewPlayer(context, engine) else VoicePreviewPlayer(context)
    }
    val ttsPlayback by ttsPlayer.ttsState.collectAsStateWithLifecycle()

    // Inline Speech-to-Text dictation state (Gemini Transcribe primary, Android SpeechRecognizer offline fallback)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var isDictating by remember { mutableStateOf(false) }
    var dictationRms by remember { mutableFloatStateOf(0f) }
    var dictationHint by remember { mutableStateOf<String?>(null) }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var activeTranscribeMode by remember { mutableStateOf("gemini") }

    fun handleDictatedResult(spoken: String) {
        if (spoken.isBlank()) return
        viewModel.appendDictationText(spoken)
        dictationHint = null
        if (state.preferences.dictationAutoSend) {
            viewModel.sendMessage()
        }
    }

    val fallbackSpeechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isDictating = false
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                handleDictatedResult(spoken)
            }
        }
    }

    fun buildDictationIntent(lang: SpeechLanguage, appLang: AppLanguage): Intent {
        val localeTag = lang.bcp47Hint.ifBlank {
            when (appLang) {
                AppLanguage.URDU -> "ur-PK"
                AppLanguage.HINDI -> "hi-IN"
                AppLanguage.ENGLISH -> "en-US"
            }
        }
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
    }

    fun startOfflineSpeechFallback(
        speechLang: SpeechLanguage,
        appLang: AppLanguage,
        fallbackReason: String? = null
    ) {
        activeTranscribeMode = "offline"
        isDictating = false
        dictationRms = 0f
        val available = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        if (!available) {
            runCatching { fallbackSpeechLauncher.launch(buildDictationIntent(speechLang, appLang)) }
                .onFailure {
                    dictationHint = fallbackReason?.takeIf { reason -> reason.isNotBlank() }
                        ?: "Speech-to-text unavailable on this device."
                }
            return
        }
        val rec = speechRecognizer ?: runCatching {
            SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        }.getOrNull()?.also { created ->
            created.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    mainHandler.post { isDictating = true; dictationHint = "Offline Fallback · Listening…" }
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    mainHandler.post { dictationRms = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f) }
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    mainHandler.post { isDictating = false; dictationRms = 0f }
                }
                override fun onError(error: Int) {
                    mainHandler.post {
                        isDictating = false
                        dictationRms = 0f
                        dictationHint = if (error == SpeechRecognizer.ERROR_NO_MATCH) {
                            "Didn't catch that. Tap mic to try again."
                        } else null
                    }
                }
                override fun onResults(results: Bundle?) {
                    mainHandler.post {
                        isDictating = false
                        dictationRms = 0f
                        val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!best.isNullOrBlank()) handleDictatedResult(best)
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    mainHandler.post {
                        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!partial.isNullOrBlank()) dictationHint = partial
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            speechRecognizer = created
        }

        if (rec == null) {
            runCatching { fallbackSpeechLauncher.launch(buildDictationIntent(speechLang, appLang)) }
            return
        }
        runCatching {
            rec.startListening(buildDictationIntent(speechLang, appLang))
            isDictating = true
        }.onFailure {
            isDictating = false
            runCatching { fallbackSpeechLauncher.launch(buildDictationIntent(speechLang, appLang)) }
        }
    }

    fun stopDictation() {
        if (activeTranscribeMode == "gemini") {
            transcribeClient.stopAndTranscribe()
            isDictating = false
            dictationRms = 0f
        } else {
            isDictating = false
            dictationRms = 0f
            runCatching { speechRecognizer?.stopListening() }
        }
    }

    fun startInlineDictation(lang: AppLanguage) {
        if (isDictating || transcribeState.state == TranscribeState.LISTENING || transcribeState.state == TranscribeState.CONNECTING) {
            stopDictation()
            return
        }
        dictationHint = null
        val speechLang = state.preferences.speechLanguage
        coroutineScope.launch {
            val apiKey = viewModel.getActiveGeminiApiKey()
            if (!apiKey.isNullOrBlank()) {
                activeTranscribeMode = "gemini"
                isDictating = true
                transcribeClient.start(
                    apiKey = apiKey,
                    speechLanguage = speechLang,
                    onFinalTranscript = { transcript ->
                        isDictating = false
                        dictationRms = 0f
                        handleDictatedResult(transcript)
                    },
                    onFallbackNeeded = { reason ->
                        mainHandler.post {
                            isDictating = false
                            dictationRms = 0f
                            startOfflineSpeechFallback(speechLang, lang, reason)
                        }
                    }
                )
            } else {
                startOfflineSpeechFallback(speechLang, lang)
            }
        }
    }

    val effectiveIsDictating = isDictating ||
        transcribeState.state == TranscribeState.LISTENING ||
        transcribeState.state == TranscribeState.CONNECTING
    val effectiveDictationRms = if (activeTranscribeMode == "gemini") transcribeState.rmsLevel else dictationRms
    val effectiveDictationHint = when {
        activeTranscribeMode == "gemini" && transcribeState.state == TranscribeState.PROCESSING ->
            "Transcribing via Gemini…"
        activeTranscribeMode == "gemini" && transcribeState.interimText.isNotBlank() ->
            transcribeState.interimText
        activeTranscribeMode == "gemini" && transcribeState.state == TranscribeState.LISTENING ->
            "Listening (${state.preferences.speechLanguage.labelShort} · Gemini Transcribe)…"
        activeTranscribeMode == "gemini" && !transcribeState.error.isNullOrBlank() ->
            transcribeState.error
        else -> dictationHint
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var micPermanentlyDenied by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                micGranted = nowGranted
                if (nowGranted) {
                    micPermanentlyDenied = false
                    if (dictationHint?.contains("permission", ignoreCase = true) == true) {
                        dictationHint = null
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
        if (granted) {
            micPermanentlyDenied = false
            startInlineDictation(state.preferences.language)
        } else {
            val activity = context as? Activity
            val canAskAgain = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.RECORD_AUDIO)
            } ?: true
            micPermanentlyDenied = !canAskAgain
            dictationHint = if (micPermanentlyDenied) {
                "Mic permission blocked. Tap Settings to enable Microphone."
            } else {
                "Allow microphone permission to dictate."
            }
        }
    }

    // Track last completed AI message for optional Auto-Speak (never re-speaks loaded history)
    var lastAutoSpokenId by remember(state.activeConversationId) {
        mutableStateOf(state.messages.lastOrNull()?.id)
    }
    val latestMsg = state.messages.lastOrNull()
    LaunchedEffect(latestMsg?.id, latestMsg?.status, state.preferences.autoSpeakReplies) {
        if (state.preferences.autoSpeakReplies &&
            latestMsg != null &&
            latestMsg.role == MessageEntity.ROLE_MODEL &&
            latestMsg.status == MessageEntity.STATUS_COMPLETE &&
            latestMsg.content.isNotBlank() &&
            latestMsg.id != lastAutoSpokenId
        ) {
            lastAutoSpokenId = latestMsg.id
            val apiKey = viewModel.getActiveGeminiApiKey()
            val cleanText = MessageFormatter.toPlainReadable(ResearchPdfPipeline.parsePdfCard(latestMsg.content).first)
            if (cleanText.isNotBlank()) {
                ttsPlayer.speakText(
                    text = cleanText,
                    voice = GeminiLiveVoice.fromName(state.preferences.liveVoiceName),
                    language = state.preferences.language,
                    apiKey = apiKey,
                    ttsModel = state.preferences.ttsModel,
                    utteranceId = latestMsg.id
                )
            }
        }
    }

    // Real Android Photo Picker (zero storage permission!) with GetContent fallback
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(context, uri)
        }
    }
    val imageFallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.attachImageFromUri(context, uri)
    }

    // Real Android Document Picker (PDF, TXT, DOC, CSV, audio, etc.)
    val docPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.attachDocumentFromUri(context, uri)
        }
    }

    // Camera quick photo capture
    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) viewModel.attachCameraBitmap(bitmap)
    }

    val launchGallery: () -> Unit = {
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            runCatching { imageFallbackLauncher.launch("image/*") }
                .onFailure { showError("Unable to open gallery on this device.") }
        }
    }

    val launchFilePicker: () -> Unit = {
        runCatching {
            docPickerLauncher.launch(
                arrayOf(
                    "application/pdf",
                    "text/*",
                    "application/msword",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                )
            )
        }.onFailure {
            runCatching { docPickerLauncher.launch(arrayOf("*/*")) }
                .onFailure { showError("No file picker app available on this device.") }
        }
    }

    val launchZipPicker: () -> Unit = {
        runCatching {
            docPickerLauncher.launch(
                arrayOf("application/zip", "application/x-zip-compressed", "application/x-tar", "application/gzip")
            )
        }.onFailure {
            runCatching { docPickerLauncher.launch(arrayOf("*/*")) }
                .onFailure { showError("No file picker app available on this device.") }
        }
    }

    val launchAudioPicker: () -> Unit = {
        runCatching {
            docPickerLauncher.launch(arrayOf("audio/*"))
        }.onFailure {
            runCatching { docPickerLauncher.launch(arrayOf("*/*")) }
                .onFailure { showError("No audio picker app available on this device.") }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            transcribeClient.cancel()
            ttsPlayer.stop()
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
    }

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
            // Clean Aurora top bar: Back + History + Title/Model + Dedicated Live Voice + New Chat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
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
                        .padding(horizontal = 4.dp),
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
                        color = if (state.isLocalModelActive) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        } else Color.Transparent,
                        modifier = Modifier.testTag("chat_model_selector_pill")
                    ) {
                        Text(
                            text = if (state.isLocalModelActive) {
                                "Offline · On-Device · ${state.preferences.textModel.removePrefix(LocalModelCatalog.LOCAL_MODEL_PREFIX)}"
                            } else {
                                "${state.preferences.textModel} · Switch"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isLocalModelActive) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else AuroraLavender,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // Dedicated Live Voice Session button (separate from inline dictation Mic!)
                Surface(
                    onClick = onOpenLive,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("chat_topbar_live_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = "Start Live Voice Session",
                            tint = AuroraLavender,
                            modifier = Modifier.size(20.dp)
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
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("chat_failover_badge"),
                    shape = RoundedCornerShape(999.dp),
                    color = glass.warningContainer,
                    border = BorderStroke(1.dp, glass.warningText.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = glass.warningText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Switched to backup model · ${alert.toTargetLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = glass.warningText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                        onChipClick = { prompt -> viewModel.sendDirectPrompt(prompt) },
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
                            val isThisActive = ttsPlayback.activeUtteranceId == message.id
                            val isThisLoading = isThisActive && ttsPlayback.isLoading
                            val isThisSpeaking = isThisActive && (ttsPlayback.isPlaying || ttsPlayback.isLoading)
                            val (bodyWithoutCard, pdfMeta) = remember(message.content) {
                                ResearchPdfPipeline.parsePdfCard(message.content)
                            }
                            AuroraMessageRow(
                                message = message,
                                displayBody = bodyWithoutCard,
                                pdfCardMeta = pdfMeta,
                                isSpeaking = isThisSpeaking,
                                isTtsLoading = isThisLoading,
                                onToggleSpeak = {
                                    if (isThisSpeaking) {
                                        ttsPlayer.stop()
                                    } else {
                                        coroutineScope.launch {
                                            val apiKey = viewModel.getActiveGeminiApiKey()
                                            val speakText = MessageFormatter.toPlainReadable(bodyWithoutCard)
                                            ttsPlayer.speakText(
                                                text = speakText.ifBlank { message.content },
                                                voice = GeminiLiveVoice.fromName(state.preferences.liveVoiceName),
                                                language = state.preferences.language,
                                                apiKey = apiKey,
                                                ttsModel = state.preferences.ttsModel,
                                                utteranceId = message.id
                                            )
                                        }
                                    }
                                },
                                onOpenPdf = { meta ->
                                    val targetUri = resolvePdfContentUri(context, meta.uriString)
                                    if (targetUri == null) {
                                        showError("PDF file is unavailable on this device.")
                                    } else {
                                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(targetUri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching { context.startActivity(openIntent) }.onFailure {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/pdf"
                                                putExtra(Intent.EXTRA_STREAM, targetUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(share, "Open or Share PDF"))
                                            }.onFailure { shareErr ->
                                                showError(
                                                    shareErr.message?.takeIf { it.isNotBlank() }
                                                        ?.let { "No PDF viewer available: $it" }
                                                        ?: "No PDF viewer or share app available."
                                                )
                                            }
                                        }
                                    }
                                },
                                onSharePdf = { meta ->
                                    val targetUri = resolvePdfContentUri(context, meta.uriString)
                                    if (targetUri == null) {
                                        showError("PDF file is unavailable to share.")
                                    } else {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, targetUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(share, "Share PDF"))
                                        }.onFailure { err ->
                                            showError(
                                                err.message?.takeIf { it.isNotBlank() }
                                                    ?.let { "Unable to share PDF: $it" }
                                                    ?: "No app available to share this PDF."
                                            )
                                        }
                                    }
                                },
                                onSwitchFastOfflineModel = viewModel::switchToFastOfflineModel,
                                onShare = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, MessageFormatter.cleanPlainText(bodyWithoutCard))
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(sendIntent, "Share response"))
                                    }.onFailure { showError("No app available to share this message.") }
                                },
                                onRetry = viewModel::retryLastTurn
                            )
                        }
                    }
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .zIndex(1f)
                        .testTag("chat_snackbar_host")
                )
            }

            // Pending confirmation gate for autonomous WhatsApp / sensitive actions
            state.pendingConfirmation?.let { conf ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("chat_approval_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = glass.cardFill,
                    border = BorderStroke(1.5.dp, AuroraLavender)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = conf.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "To: ${conf.recipient}\n\"${conf.message}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = viewModel::denyPendingPhoneAction,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chat_approval_deny")
                            ) {
                                Text("Deny", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            Button(
                                onClick = viewModel::approvePendingPhoneAction,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = glass.ctaFill, contentColor = glass.ctaContent),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("chat_approval_approve")
                            ) {
                                Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Intelligence Mode routing pills (Auto | Fast | Thinking | Research)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AgentIntelligenceMode.entries) { mode ->
                    val active = state.preferences.intelligenceMode == mode
                    val label = when (mode) {
                        AgentIntelligenceMode.AUTO -> "Auto"
                        AgentIntelligenceMode.FAST -> "Fast"
                        AgentIntelligenceMode.THINKING -> "Thinking"
                        AgentIntelligenceMode.DEEP_RESEARCH -> "Research"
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
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Signature Aurora Pro Pastel-Bordered Composer with separate actions!
            AuroraComposerBar(
                text = composerText,
                attachments = attachments,
                isStreaming = state.isStreaming,
                isDictating = effectiveIsDictating,
                dictationRms = effectiveDictationRms,
                dictationHint = effectiveDictationHint,
                speechLanguage = state.preferences.speechLanguage,
                dictationAutoSend = state.preferences.dictationAutoSend,
                canSend = state.hasConfiguredProvider,
                modelBadge = state.preferences.textModel,
                onTextChange = viewModel::updateComposerText,
                onSend = viewModel::sendMessage,
                onStop = viewModel::stopStreaming,
                onOpenPlusSheet = { showPlusSheet = true },
                onAttachFile = launchFilePicker,
                onAttachImage = launchGallery,
                onRemoveAttachment = viewModel::removeAttachment,
                onCycleSpeechLanguage = {
                    val all = SpeechLanguage.entries
                    val next = all[(all.indexOf(state.preferences.speechLanguage) + 1) % all.size]
                    viewModel.setSpeechLanguage(next)
                },
                onToggleAutoSend = {
                    viewModel.setDictationAutoSend(!state.preferences.dictationAutoSend)
                },
                onMicDictateClick = {
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                    micGranted = granted
                    when {
                        granted -> startInlineDictation(state.preferences.language)
                        micPermanentlyDenied -> {
                            val appSettingsIntent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                            runCatching { context.startActivity(appSettingsIntent) }
                        }
                        else -> runCatching { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                            .onFailure { showError("Could not request microphone permission.") }
                    }
                },
                showMicSettingsButton = micPermanentlyDenied && !micGranted,
                onOpenAppSettings = {
                    val appSettingsIntent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    runCatching { context.startActivity(appSettingsIntent) }
                }
            )
        }
    }

    // Compact "+" Modal Bottom Sheet with 6 distinct actions
    if (showPlusSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPlusSheet = false },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = glass.cardFill
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
                    .testTag("chat_plus_sheet"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Add to message",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                PlusSheetRow(Icons.Outlined.AttachFile, "File / Document", "PDF, DOCX, TXT, CSV", "plus_file") {
                    showPlusSheet = false
                    launchFilePicker()
                }
                PlusSheetRow(Icons.Outlined.Image, "Photo / Gallery", "Zero-permission Photo Picker", "plus_gallery") {
                    showPlusSheet = false
                    launchGallery()
                }
                PlusSheetRow(Icons.Outlined.CameraAlt, "Camera", "Capture with camera", "plus_camera") {
                    showPlusSheet = false
                    runCatching { cameraPreviewLauncher.launch(null) }
                        .onFailure { showError("Camera is unavailable on this device.") }
                }
                PlusSheetRow(Icons.Outlined.FolderZip, "ZIP / Archive", "Inspect compressed archives", "plus_zip") {
                    showPlusSheet = false
                    launchZipPicker()
                }
                PlusSheetRow(Icons.Outlined.AudioFile, "Audio", "Pick voice or audio clip", "plus_audio") {
                    showPlusSheet = false
                    launchAudioPicker()
                }
                PlusSheetRow(Icons.Outlined.GraphicEq, "Start Live Voice Session", "Hands-free Gemini Live audio", "plus_live") {
                    showPlusSheet = false
                    onOpenLive()
                }
                PlusSheetRow(Icons.Outlined.PhoneAndroid, "Run Phone Task", "Verified multi-step automation", "plus_task") {
                    showPlusSheet = false
                    onOpenTasks()
                }
                PlusSheetRow(Icons.Outlined.SwapHoriz, "Switch Model", "Choose cloud or local AI", "plus_model") {
                    showPlusSheet = false
                    onOpenServices()
                }
            }
        }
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
private fun PlusSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
            size = 152.dp,
            mood = if (hasKey) RobotMood.IDLE else RobotMood.WAITING_APPROVAL
        )
        Spacer(modifier = Modifier.height(20.dp))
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
        Spacer(modifier = Modifier.height(16.dp))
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
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (!hasKey) {
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = glass.ctaFill,
                    contentColor = glass.ctaContent
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("chat_open_settings_button")
            ) {
                Text("Download Free AI / Add Key", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AuroraMessageRow(
    message: MessageEntity,
    displayBody: String = message.content,
    pdfCardMeta: ResearchPdfPipeline.Companion.PdfCardMeta? = null,
    isSpeaking: Boolean,
    isTtsLoading: Boolean = false,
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
                        if (displayBody.isNotEmpty()) {
                            MarkdownText(
                                markdown = displayBody,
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

                if (displayBody.isNotBlank() && message.status != MessageEntity.STATUS_STREAMING) {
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
                                onClick = { clipboard.setText(AnnotatedString(MessageFormatter.cleanPlainText(displayBody))) },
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

private fun resolvePdfContentUri(context: android.content.Context, uriString: String): Uri? {
    val parsedUri = uriString.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    return when {
        parsedUri == null -> null
        parsedUri.scheme == "file" -> parsedUri.path?.let { path ->
            runCatching {
                com.salik.agent.core.agent.tools.GeneratePdfTool.fileToContentUri(
                    context,
                    java.io.File(path)
                )
            }.getOrNull()
        }
        else -> parsedUri
    }
}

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

                // Inline dictation live waveform bar with Language pill & Auto-Send toggle (wraps cleanly on 360dp)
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
