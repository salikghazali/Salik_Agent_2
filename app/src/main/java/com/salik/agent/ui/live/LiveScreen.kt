package com.salik.agent.ui.live

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BluetoothAudio
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.service.live.AudioRouteMode
import com.salik.agent.service.live.LiveConnectionState
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.LtrMonoText
import com.salik.agent.ui.i18n.LocalSalikStrings

import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.voice.VoiceListeningOverlay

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
    val glass = LocalGlassTokens.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = state.session
    var showHandsFreeFallback by remember { mutableStateOf(false) }

    var hasMicPermission by remember {
        mutableStateOf(
            runCatching {
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        )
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
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true
        hasMicPermission = micGranted
        if (micGranted && state.hasActiveGeminiKey) {
            viewModel.startLive()
        }
    }

    val isActive = session.connectionState == LiveConnectionState.CONNECTING ||
        session.connectionState == LiveConnectionState.CONNECTED ||
        session.connectionState == LiveConnectionState.RECONNECTING

    val timeoutLabel = when (state.idleTimeout) {
        LiveIdleTimeout.OFF -> strings.timeoutOff
        LiveIdleTimeout.TWO_MIN -> strings.timeout2Min
        LiveIdleTimeout.FIVE_MIN -> strings.timeout5Min
        LiveIdleTimeout.FIFTEEN_MIN -> strings.timeout15Min
    }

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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top navigation row with Back button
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
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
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
                            Column {
                                Text(
                                    text = strings.liveTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LtrMonoText(
                                    text = "${state.liveModel} · ${strings.liveTimeoutLabel}: $timeoutLabel",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(shape = RoundedCornerShape(50), color = statusBg) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusFg,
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
                    session.statusError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    // Live Salik Pod + reactive frequency waveform directly below
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.salik.agent.ui.components.AuroraRobotOrb(
                            size = 104.dp,
                            mood = when {
                                isActive && !session.muted -> com.salik.agent.ui.components.RobotMood.LISTENING
                                session.connectionState == LiveConnectionState.CONNECTING ||
                                    session.connectionState == LiveConnectionState.RECONNECTING -> com.salik.agent.ui.components.RobotMood.THINKING
                                else -> com.salik.agent.ui.components.RobotMood.IDLE
                            },
                            audioLevel = if (session.muted || !isActive) 0f else session.micLevel
                        )
                        com.salik.agent.ui.components.AuroraVoiceWaveform(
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
                                onClick = { showHandsFreeFallback = true },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("live_hands_free_fallback_button")
                            ) {
                                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (hasMicPermission) "Start Hands-Free Voice" else "Enable Microphone to Talk")
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("live_open_settings_button")
                            ) {
                                Text(strings.actionOpenSettings)
                            }
                        }
                    } else if (!hasMicPermission && !isActive) {
                        Button(
                            onClick = { runCatching { permissionLauncher.launch(permissionsToRequest) } },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("live_grant_mic_button")
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Enable Microphone to Talk")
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
                                        else permissionLauncher.launch(permissionsToRequest)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("live_start_button")
                                ) {
                                    Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.liveStartButton)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = viewModel::toggleMute,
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
                                    Text(if (session.muted) strings.liveUnmuteButton else strings.liveMuteButton)
                                }
                                Button(
                                    onClick = viewModel::stopLive,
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
                                    Text(strings.liveStopButton)
                                }
                            }
                        }
                    }

                    // Audio route selector (Speaker / Bluetooth / Earpiece)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = session.audioRoute == AudioRouteMode.SPEAKER,
                            onClick = { viewModel.setAudioRoute(AudioRouteMode.SPEAKER) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(strings.liveSpeakerLabel) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_route_speaker")
                        )
                        FilterChip(
                            selected = session.audioRoute == AudioRouteMode.BLUETOOTH,
                            onClick = { viewModel.setAudioRoute(AudioRouteMode.BLUETOOTH) },
                            leadingIcon = { Icon(Icons.Outlined.BluetoothAudio, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(strings.liveBluetoothLabel) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_route_bluetooth")
                        )
                        FilterChip(
                            selected = session.audioRoute == AudioRouteMode.EARPIECE,
                            onClick = { viewModel.setAudioRoute(AudioRouteMode.EARPIECE) },
                            leadingIcon = { Icon(Icons.Outlined.Hearing, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(strings.liveEarpieceLabel) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_route_earpiece")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = session.screenSharing,
                            onClick = viewModel::toggleScreenSharing,
                            enabled = isActive,
                            label = { Text(if (session.screenSharing) strings.liveScreenShareOn else strings.liveScreenShareOff) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_screen_share_toggle")
                        )
                        TextButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("live_adjust_timeout_button")
                        ) {
                            Text(strings.liveActionAdjustTimeout)
                        }
                    }
                }
            }

            // Captions transcript
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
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
                            modifier = Modifier.fillMaxSize(),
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
                            modifier = Modifier.fillMaxSize(),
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
                                        Text(
                                            text = line.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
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
}
