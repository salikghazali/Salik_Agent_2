package com.salik.agent.ui.live

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.core.util.safeStartActivity
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.GeminiLiveVoice
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.service.live.AudioRouteMode
import com.salik.agent.service.live.LiveConnectionState
import com.salik.agent.service.live.VoicePreviewPlayer
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.LtrMonoText
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.ScriptTypography
import com.salik.agent.ui.voice.VoiceListeningOverlay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(
    viewModel: LiveViewModel,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit = {},
    onRunVoicePrompt: (String) -> Unit = {},
    initialLanguage: AppLanguage = AppLanguage.ENGLISH
) {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glass = LocalGlassTokens.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session
    var showHandsFreeFallback by remember { mutableStateOf(false) }
    var showVoicePickerSheet by remember { mutableStateOf(false) }
    var showDebugLogSheet by remember { mutableStateOf(false) }
    var micRequestedOnce by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val appGraph = remember(context) {
        (context.applicationContext as? SalikApp)?.appGraph
    }
    val sharedTts = appGraph?.geminiTtsEngine
    val pendingApproval by (appGraph?.actionApprovalBridge?.pendingRequest
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(null) }).collectAsStateWithLifecycle()
    val previewPlayer = remember(context, sharedTts) {
        if (sharedTts != null) VoicePreviewPlayer(context, sharedTts) else VoicePreviewPlayer(context)
    }
    val previewEngineLabel by previewPlayer.engineLabel.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }

    fun previewGeminiVoice(voice: GeminiLiveVoice) {
        scope.launch {
            val apiKey = viewModel.getActiveGeminiApiKey()
            previewPlayer.preview(
                voice = voice,
                language = state.language,
                apiKey = apiKey,
                ttsModel = state.ttsModel
            )
        }
    }

    fun checkMicGranted(): Boolean = runCatching {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    var hasMicPermission by remember { mutableStateOf(checkMicGranted()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = checkMicGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        micRequestedOnce = true
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true || checkMicGranted()
        hasMicPermission = micGranted
        if (micGranted && state.hasActiveGeminiKey) {
            viewModel.startLive()
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startMediaProjectionShare(result.resultCode, data)
        } else {
            // Fall back cleanly to Accessibility screenshot stream if enabled
            viewModel.toggleScreenSharing()
        }
    }

    fun launchScreenShare() {
        if (session.screenSharing) {
            viewModel.toggleScreenSharing()
            return
        }
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mgr != null) {
            runCatching { screenCaptureLauncher.launch(mgr.createScreenCaptureIntent()) }
                .onFailure { viewModel.toggleScreenSharing() }
        } else {
            viewModel.toggleScreenSharing()
        }
    }

    fun requestMicOrOpenSettings() {
        val activity = context.findActivity()
        val permanentlyDenied = micRequestedOnce && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO) &&
            !checkMicGranted()
        if (permanentlyDenied) {
            context.safeStartActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        } else {
            runCatching { permissionLauncher.launch(permissionsToRequest) }
        }
    }

    val isActive = session.connectionState == LiveConnectionState.CONNECTING ||
        session.connectionState == LiveConnectionState.SETUP_SENT ||
        session.connectionState == LiveConnectionState.CONNECTED ||
        session.connectionState == LiveConnectionState.RECONNECTING

    val timeoutLabel = when (state.idleTimeout) {
        LiveIdleTimeout.OFF -> strings.timeoutOff
        LiveIdleTimeout.TWO_MIN -> strings.timeout2Min
        LiveIdleTimeout.FIVE_MIN -> strings.timeout5Min
        LiveIdleTimeout.FIFTEEN_MIN -> strings.timeout15Min
    }

    val selectedVoice = GeminiLiveVoice.fromName(state.liveVoiceName)

    val (statusLabel, statusBg, statusFg) = when {
        session.muted && isActive -> Triple(
            strings.liveStatusMuted,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        session.connectionState == LiveConnectionState.CONNECTED -> Triple(
            strings.liveStatusConnected,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        session.connectionState == LiveConnectionState.SETUP_SENT -> Triple(
            "Handshake…",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        session.connectionState == LiveConnectionState.CONNECTING -> Triple(
            strings.liveStatusConnecting,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        session.connectionState == LiveConnectionState.RECONNECTING -> Triple(
            strings.liveStatusReconnecting,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        session.connectionState == LiveConnectionState.ERROR -> Triple(
            "Error",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        session.connectionState == LiveConnectionState.STOPPED -> Triple(
            strings.liveStatusStopped,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> Triple(
            strings.liveStatusIdle,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    val listState = rememberLazyListState()
    LaunchedEffect(session.captions.size) {
        if (session.captions.isNotEmpty()) {
            listState.animateScrollToItem(session.captions.lastIndex)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top navigation row with Back button & Voice Picker pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.size(48.dp).testTag("live_back_button")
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
                Text(
                    text = strings.liveTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    onClick = { showDebugLogSheet = true },
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("live_debug_log_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.BugReport,
                            contentDescription = "Open Debug Log",
                            tint = AuroraLavender,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Surface(
                    onClick = { showVoicePickerSheet = true },
                    shape = RoundedCornerShape(999.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 2.dp,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("live_voice_picker_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RecordVoiceOver,
                            contentDescription = "Select voice",
                            tint = AuroraLavender,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = selectedVoice.voiceName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Pending sensitive-action voice/notification approval banner
            pendingApproval?.let { req ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_pending_approval_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (state.language) {
                                AppLanguage.URDU -> "منظوری درکار ہے (بولیں: 'ہاں بھیج دو' یا 'نہیں')"
                                AppLanguage.HINDI -> "स्वीकृति चाहिए (बोलें: 'हाँ भेज दो' या 'नहीं')"
                                AppLanguage.ENGLISH -> "Approval required (say 'Yes, send it' or 'Cancel')"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = req.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    appGraph?.actionApprovalBridge?.resolveDecision(
                                        req.requestId, approved = false, expectedHash = req.argsHash, source = "live_ui"
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("live_approval_deny")
                            ) {
                                Text(
                                    text = when (state.language) {
                                        AppLanguage.URDU -> "منسوخ"
                                        AppLanguage.HINDI -> "रद्द करें"
                                        AppLanguage.ENGLISH -> "Deny"
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(
                                onClick = {
                                    appGraph?.actionApprovalBridge?.resolveDecision(
                                        req.requestId, approved = true, expectedHash = req.argsHash, source = "live_ui"
                                    )
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("live_approval_approve")
                            ) {
                                Text(
                                    text = when (state.language) {
                                        AppLanguage.URDU -> "منظور"
                                        AppLanguage.HINDI -> "स्वीकार"
                                        AppLanguage.ENGLISH -> "Approve"
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Header & status card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(statusBg, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = statusFg,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedVoice.voiceName} (${selectedVoice.genderLabel})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            LtrMonoText(
                                text = "${if (isActive) session.activeModelId else state.liveModel} · $timeoutLabel",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(shape = RoundedCornerShape(50), color = statusBg) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusFg,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (session.sessionResumed && isActive) {
                        Text(
                            text = strings.liveSessionResumedBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (session.reconnectCount > 0) {
                        Text(
                            text = String.format(strings.liveReconnectFormat, session.reconnectCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (session.idleTimedOut) {
                        Text(
                            text = strings.liveIdlePausedNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    session.fallbackNotice?.let { notice ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_fallback_notice")
                        ) {
                            Text(
                                text = notice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                    session.statusError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_error_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        if (session.lastCloseCode != null) append("Code ${session.lastCloseCode} · ")
                                        append(err)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                if (!isActive) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                if (hasMicPermission) viewModel.startLive()
                                                else requestMicOrOpenSettings()
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("live_retry_button")
                                        ) {
                                            Text("Retry", maxLines = 1, softWrap = false)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (hasMicPermission) showHandsFreeFallback = true
                                                else requestMicOrOpenSettings()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("live_error_fallback_button")
                                        ) {
                                            Text("Voice Fallback", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Salik Pod + reactive frequency waveform directly below
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AuroraRobotOrb(
                            size = 104.dp,
                            mood = when {
                                isActive && !session.muted -> RobotMood.LISTENING
                                session.connectionState == LiveConnectionState.CONNECTING ||
                                    session.connectionState == LiveConnectionState.RECONNECTING -> RobotMood.THINKING
                                else -> RobotMood.IDLE
                            },
                            audioLevel = if (session.muted || !isActive) 0f else session.micLevel
                        )
                        AuroraVoiceWaveform(
                            isActive = isActive && !session.muted,
                            audioLevel = if (session.muted || !isActive) 0.1f else session.micLevel.coerceAtLeast(0.24f),
                            barCount = 15,
                            maxBarHeight = 32.dp,
                            barWidth = 4.dp
                        )
                    }

                    // Live mic level bar
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.liveMicLevelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            progress = { if (session.muted || !isActive) 0f else session.micLevel },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    // Primary controls — NEVER bounce back when key/mic is missing
                    if (!state.hasActiveGeminiKey) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (hasMicPermission) showHandsFreeFallback = true
                                    else requestMicOrOpenSettings()
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("live_hands_free_fallback_button")
                            ) {
                                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (hasMicPermission) "Start Live Voice (Auto-VAD)" else "Enable Mic",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("live_open_settings_button")
                            ) {
                                Text(
                                    text = strings.actionOpenSettings,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else if (!hasMicPermission && !isActive) {
                        Button(
                            onClick = { requestMicOrOpenSettings() },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("live_grant_mic_button")
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Enable Mic",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isActive) {
                                Button(
                                    onClick = {
                                        if (hasMicPermission) viewModel.startLive()
                                        else requestMicOrOpenSettings()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("live_start_button")
                                ) {
                                    Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.liveStartButton,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = viewModel::toggleMute,
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("live_mute_button")
                                ) {
                                    Icon(
                                        imageVector = if (session.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (session.muted) strings.liveUnmuteButton else strings.liveMuteButton,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = viewModel::stopLive,
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("live_stop_button")
                                ) {
                                    Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = strings.liveStopButton,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Audio route selector (equal width at 360dp, zero clipping)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(AudioRouteMode.SPEAKER, strings.liveSpeakerLabel, Icons.AutoMirrored.Outlined.VolumeUp to "live_route_speaker"),
                            Triple(AudioRouteMode.BLUETOOTH, strings.liveBluetoothLabel, Icons.Outlined.BluetoothAudio to "live_route_bluetooth"),
                            Triple(AudioRouteMode.EARPIECE, strings.liveEarpieceLabel, Icons.Outlined.Hearing to "live_route_earpiece")
                        ).forEach { (mode, label, iconAndTag) ->
                            val selected = session.audioRoute == mode
                            Surface(
                                onClick = { viewModel.setAudioRoute(mode) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag(iconAndTag.second)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = iconAndTag.first,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Speech Language selector pill row (Auto / اردو / हिन्दी / EN)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpeechLanguage.entries.forEach { lang ->
                            val selected = state.speechLanguage == lang
                            Surface(
                                onClick = { viewModel.setSpeechLanguage(lang) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("live_speech_lang_${lang.storageKey}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = lang.labelShort,
                                        style = MaterialTheme.typography.labelSmall.copy(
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = session.screenSharing,
                            onClick = { launchScreenShare() },
                            enabled = isActive,
                            label = {
                                val srcSuffix = if (session.screenSharing && session.screenVisionSource.isNotBlank()) {
                                    " (${session.screenVisionSource})"
                                } else ""
                                Text(
                                    text = (if (session.screenSharing) strings.liveScreenShareOn else strings.liveScreenShareOff) + srcSuffix,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("live_screen_share_toggle")
                        )
                        TextButton(
                            onClick = onOpenSettings,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_adjust_timeout_button")
                        ) {
                            Text(
                                text = strings.liveActionAdjustTimeout,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Captions transcript card (bounded height inside verticalScroll so it never fights scrolling)
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 300.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.liveTranscriptTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (session.captions.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.liveTranscriptEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(session.captions, key = { it.id }) { line ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (line.speakerIsUser) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = if (line.speakerIsUser) strings.liveCaptionYou else strings.liveCaptionSalik,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        CompositionLocalProvider(
                                            LocalLayoutDirection provides ScriptTypography.layoutDirectionFor(line.text)
                                        ) {
                                            Text(
                                                text = line.text,
                                                style = ScriptTypography.styleFor(line.text, MaterialTheme.typography.bodyMedium),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(84.dp))
        }
    }

    if (showVoicePickerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showVoicePickerSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Choose Gemini Voice",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (previewEngineLabel.isNotBlank()) {
                        Text(
                            text = previewEngineLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "Male Voices",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                GeminiLiveVoice.maleVoices.forEach { voice ->
                    QuickVoiceRow(
                        voice = voice,
                        selected = selectedVoice == voice,
                        onSelect = {
                            viewModel.setLiveVoice(voice.voiceName)
                            showVoicePickerSheet = false
                        },
                        onPreview = { previewGeminiVoice(voice) }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Female Voices",
                    style = MaterialTheme.typography.labelLarge,
                    color = AuroraLavender
                )
                GeminiLiveVoice.femaleVoices.forEach { voice ->
                    QuickVoiceRow(
                        voice = voice,
                        selected = selectedVoice == voice,
                        onSelect = {
                            viewModel.setLiveVoice(voice.voiceName)
                            showVoicePickerSheet = false
                        },
                        onPreview = { previewGeminiVoice(voice) }
                    )
                }
            }
        }
    }

    if (showHandsFreeFallback) {
        VoiceListeningOverlay(
            initialLanguage = initialLanguage,
            onDismiss = { showHandsFreeFallback = false },
            onCommandReady = { prompt ->
                showHandsFreeFallback = false
                onRunVoicePrompt(prompt)
            }
        )
    }

    if (showDebugLogSheet) {
        com.salik.agent.ui.components.LiveAutomationDebugSheet(
            language = state.language,
            onDismiss = { showDebugLogSheet = false }
        )
    }
}

@Composable
private fun QuickVoiceRow(
    voice: GeminiLiveVoice,
    selected: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
        },
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag("live_quick_voice_${voice.voiceName.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = voice.voiceName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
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
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("Preview", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
