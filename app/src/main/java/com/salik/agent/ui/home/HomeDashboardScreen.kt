package com.salik.agent.ui.home

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.data.local.db.AgentTaskEntity
import com.salik.agent.data.local.db.ApprovalRequestEntity
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.data.remote.ServicesCatalog
import com.salik.agent.service.SalikAccessibilityService
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.AuroraVoiceWaveform
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.PastelIconBadge
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.components.SalikPointerTracker
import com.salik.agent.ui.components.salikLookAtSurface
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.SalikStrings
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.LocalSalikMoodColor
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.theme.PastelPinkBg
import com.salik.agent.ui.theme.PastelPinkInk
import com.salik.agent.ui.theme.PastelSkyBg
import com.salik.agent.ui.theme.PastelSkyInk
import com.salik.agent.ui.voice.VoiceListeningOverlay
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    onOpenChat: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenRoom: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTelegram: () -> Unit = onOpenSettings,
    onOpenTools: () -> Unit = onOpenRoom,
    onOpenKeyVault: () -> Unit = onOpenSettings,
    onOpenVoiceVisualizer: () -> Unit = {},
    onOpenFinance: () -> Unit = {},
    onOpenServices: () -> Unit = onOpenSettings,
    onOpenApprovals: () -> Unit = onOpenTasks,
    onOpenDashboard: () -> Unit = {},
    onRunVoicePrompt: (String) -> Unit = { onOpenChat() }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val strings = LocalSalikStrings.current
    val glass = LocalGlassTokens.current
    val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(UserPreferences())
    val vault by appGraph.keyVaultRepository.vaultFlow.collectAsStateWithLifecycle(VaultSnapshot())
    val tgState by appGraph.telegramBridge.state.collectAsStateWithLifecycle()
    val hasAccessibility by SalikAccessibilityService.isConnected.collectAsStateWithLifecycle()
    val tasks by appGraph.agentRepository.tasksFlow.collectAsStateWithLifecycle(emptyList())
    val pendingApprovals by appGraph.agentRepository.pendingApprovalsFlow.collectAsStateWithLifecycle(emptyList())
    val enabledHomeWidgets by appGraph.homeWidgetPreferences.enabledWidgets.collectAsStateWithLifecycle(emptySet())
    var showVoiceOverlay by remember { mutableStateOf(false) }
    val moodColor = LocalSalikMoodColor.current
    val lookTracker = remember { SalikPointerTracker() }

    var batteryPercent by remember(context) { mutableStateOf(readBatteryPercentage(context)) }
    var hasOverlay by remember(context) { mutableStateOf(canDrawOverlaysSafe(context)) }
    var hasMic by remember(context) { mutableStateOf(hasMicPermission(context)) }
    var hasNotif by remember(context) { mutableStateOf(hasNotificationPermission(context)) }
    var lastCheckedAtMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryPercent = readBatteryPercentage(context)
                hasOverlay = canDrawOverlaysSafe(context)
                hasMic = hasMicPermission(context)
                hasNotif = hasNotificationPermission(context)
                lastCheckedAtMs = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val toolCount = remember(appGraph) { appGraph.toolRegistry.listAll().size }
    val servicesCount = remember { ServicesCatalog.allProviders.size }
    val hasKey = vault.activeGeminiKeyCount > 0 || (prefs.openAiEnabled && vault.hasOpenAiKey)
    val activeTasks = remember(tasks) {
        tasks.filter {
            it.status == TaskStatus.RUNNING.name || it.status == TaskStatus.WAITING_APPROVAL.name
        }
    }
    val checkedTimeText = remember(lastCheckedAtMs) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(lastCheckedAtMs))
    }

    val initials = remember(prefs.assistantName) {
        val parts = prefs.assistantName.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 && parts[0].length >= 2 -> parts[0].take(2).uppercase()
            else -> "SA"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .salikLookAtSurface(lookTracker),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar with circular white buttons and black avatar pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenRoom,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                    modifier = Modifier.size(48.dp).testTag("home_menu_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Menu,
                            contentDescription = "Open Bot Room",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onOpenTasks,
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                        modifier = Modifier.size(48.dp).testTag("home_tasks_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Open Tasks",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        color = glass.ctaFill,
                        modifier = Modifier.size(48.dp).testTag("home_settings_avatar")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = glass.ctaContent
                            )
                        }
                    }
                }
            }

            // Brand pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = glass.cardFill,
                shadowElevation = if (glass.isDark) 0.dp else 4.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SalikMiniAvatar(size = 24.dp)
                    Text(
                        text = "${prefs.assistantName} Agent",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Hero greeting
            val greeting = when (prefs.language) {
                AppLanguage.URDU -> buildAnnotatedString {
                    append("خوش آمدید، ${prefs.assistantName} آپ کے ")
                    withStyle(SpanStyle(color = moodColor.accent)) { append("اینڈرائیڈ فون") }
                    append(" کا رہنما")
                }
                AppLanguage.HINDI -> buildAnnotatedString {
                    append("नमस्ते, ${prefs.assistantName} आपके ")
                    withStyle(SpanStyle(color = moodColor.accent)) { append("Android फ़ोन") }
                    append(" का गाइड")
                }
                AppLanguage.ENGLISH -> buildAnnotatedString {
                    append("Hi ${prefs.assistantName}, AI Guides\nYour ")
                    withStyle(SpanStyle(color = moodColor.accent)) { append("Android Phone") }
                }
            }
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 34.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            // Animated glowing speech-bubble Salik Bot Icon + live voice wave animation
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AuroraRobotOrb(
                    size = 156.dp,
                    mood = if (hasKey) RobotMood.IDLE else RobotMood.LISTENING,
                    onBadgeClick = { showVoiceOverlay = true },
                    onOrbClick = { showVoiceOverlay = true }
                )
                Surface(
                    onClick = { showVoiceOverlay = true },
                    shape = RoundedCornerShape(999.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("home_voice_wave_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AuroraVoiceWaveform(
                            isActive = true,
                            audioLevel = 0.45f,
                            barCount = 9,
                            maxBarHeight = 22.dp,
                            barWidth = 3.dp
                        )
                        Text(
                            text = when (prefs.language) {
                                AppLanguage.URDU -> "بول کر حکم دیں"
                                AppLanguage.HINDI -> "बोलकर कमांड दें"
                                AppLanguage.ENGLISH -> "Tap to Speak"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Phone Overview Card with Semicircular Readiness Gauge
            GlassCard(
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (prefs.language) {
                            AppLanguage.URDU -> "فون کا جائزہ"
                            AppLanguage.HINDI -> "फ़ोन अवलोकन"
                            AppLanguage.ENGLISH -> "Phone Overview"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        onClick = onOpenTasks,
                        shape = CircleShape,
                        color = glass.ctaFill,
                        modifier = Modifier.size(48.dp).testTag("home_overview_open")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.NorthEast,
                                contentDescription = "Open Tasks",
                                tint = glass.ctaContent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Live individual setup signals (replaces synthetic weighted readiness score)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .testTag("home_setup_signals_section"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.v110.homeSetupSignalsTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(strings.v110.homeLastCheckedFormat, checkedTimeText),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SetupSignalChip(
                            label = strings.v110.homeSignalApiKey,
                            statusText = if (hasKey) strings.v110.homeSignalOk else strings.v110.homeSignalNeedsAttention,
                            isReady = hasKey,
                            testTag = "home_signal_api_key"
                        )
                        SetupSignalChip(
                            label = strings.v110.homeSignalAccessibility,
                            statusText = if (hasAccessibility) strings.v110.homeSignalOk else strings.v110.homeSignalNeedsAttention,
                            isReady = hasAccessibility,
                            testTag = "home_signal_accessibility"
                        )
                        SetupSignalChip(
                            label = strings.v110.homeSignalOverlay,
                            statusText = if (hasOverlay) strings.v110.homeSignalOk else strings.v110.homeSignalNeedsAttention,
                            isReady = hasOverlay,
                            testTag = "home_signal_overlay"
                        )
                        SetupSignalChip(
                            label = strings.v110.homeSignalMic,
                            statusText = if (hasMic) strings.v110.homeSignalOk else strings.v110.homeSignalNeedsAttention,
                            isReady = hasMic,
                            testTag = "home_signal_mic"
                        )
                        SetupSignalChip(
                            label = strings.v110.homeSignalNotifications,
                            statusText = if (hasNotif) strings.v110.homeSignalOk else strings.v110.homeSignalNeedsAttention,
                            isReady = hasNotif,
                            testTag = "home_signal_notifications"
                        )
                        SetupSignalChip(
                            label = strings.v110.homeSignalBattery,
                            statusText = batteryPercent?.let { "$it%" } ?: strings.v110.homeSignalUnavailable,
                            isReady = (batteryPercent ?: -1) >= 20,
                            isUnavailable = batteryPercent == null,
                            testTag = "home_signal_battery"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 3 Pastel Stat Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PastelStatTile(
                        title = when (prefs.language) {
                            AppLanguage.URDU -> "بیٹری"
                            AppLanguage.HINDI -> "बैटरी"
                            AppLanguage.ENGLISH -> "Battery"
                        },
                        value = batteryPercent?.toString() ?: strings.v110.homeBatteryUnavailable,
                        unit = if (batteryPercent != null) "%" else "",
                        icon = Icons.Outlined.BatteryChargingFull,
                        bgColor = if (glass.isDark) Color(0xFF3A1E2D) else PastelPinkBg,
                        iconTint = PastelPinkInk,
                        modifier = Modifier.weight(1f).testTag("home_battery_tile")
                    )
                    PastelStatTile(
                        title = when (prefs.language) {
                            AppLanguage.URDU -> "ٹولز"
                            AppLanguage.HINDI -> "टूल्स"
                            AppLanguage.ENGLISH -> "Tools"
                        },
                        value = "$toolCount",
                        unit = "on",
                        icon = Icons.Outlined.Memory,
                        bgColor = if (glass.isDark) Color(0xFF28234A) else PastelLavenderBg,
                        iconTint = PastelLavenderInk,
                        modifier = Modifier.weight(1f)
                    )
                    PastelStatTile(
                        title = when (prefs.language) {
                            AppLanguage.URDU -> "تحفظ"
                            AppLanguage.HINDI -> "सुरक्षा"
                            AppLanguage.ENGLISH -> "Safety"
                        },
                        value = "R0-R5",
                        unit = "",
                        icon = Icons.Outlined.Shield,
                        bgColor = if (glass.isDark) Color(0xFF173428) else PastelMintBg,
                        iconTint = PastelMintInk,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Live Active Task banner (with per-task Stop & Stop All)
            if (activeTasks.isNotEmpty()) {
                ActiveTaskBannerCard(
                    activeTasks = activeTasks,
                    strings = strings,
                    onStopTask = { taskId -> appGraph.agentRuntime.cancelTask(taskId) },
                    onStopAll = { appGraph.agentRuntime.cancelAllJobs() },
                    onOpenTasks = onOpenTasks
                )
            }

            // Live Pending Approvals banner
            if (pendingApprovals.isNotEmpty()) {
                ApprovalsWaitingBannerCard(
                    approvals = pendingApprovals,
                    strings = strings,
                    onReview = onOpenApprovals
                )
            }

            // Quick Gemini Live Voice launcher card
            Surface(
                onClick = onOpenLive,
                shape = RoundedCornerShape(22.dp),
                color = glass.cardFill,
                shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .testTag("home_live_voice_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PastelIconBadge(
                        icon = Icons.Outlined.GraphicEq,
                        backgroundColor = if (glass.isDark) Color(0xFF1C2E4A) else PastelSkyBg,
                        iconTint = PastelSkyInk
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (prefs.language) {
                                AppLanguage.URDU -> "جیمنائی لائیو آواز"
                                AppLanguage.HINDI -> "Gemini लाइव आवाज़"
                                AppLanguage.ENGLISH -> "Gemini Live Voice"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when (prefs.language) {
                                AppLanguage.URDU -> "ریئل ٹائم دوطرفہ گفتگو اور اسکرین شیئر"
                                AppLanguage.HINDI -> "रीयल-टाइम दो-तरफ़ा बातचीत और स्क्रीन शेयर"
                                AppLanguage.ENGLISH -> "Full-duplex voice & live screen sharing"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.NorthEast,
                        contentDescription = null,
                        tint = AuroraLavender,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Quick Controls: Phone, Local Apps, Cloud & Telegram
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { showVoiceOverlay = true },
                    shape = RoundedCornerShape(20.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.weight(1f).heightIn(min = 78.dp).testTag("quick_phone_control")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PastelIconBadge(
                            icon = Icons.Outlined.GraphicEq,
                            backgroundColor = if (glass.isDark) Color(0xFF1C2E4A) else PastelSkyBg,
                            iconTint = PastelSkyInk,
                            size = 34.dp
                        )
                        Text(
                            text = when (prefs.language) {
                                AppLanguage.URDU -> "فون کنٹرول"
                                AppLanguage.HINDI -> "फ़ोन कंट्रोल"
                                AppLanguage.ENGLISH -> "Phone"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onOpenTools,
                    shape = RoundedCornerShape(20.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.weight(1f).heightIn(min = 78.dp).testTag("quick_local_apps_control")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PastelIconBadge(
                            icon = Icons.Outlined.Memory,
                            backgroundColor = if (glass.isDark) Color(0xFF28234A) else PastelLavenderBg,
                            iconTint = PastelLavenderInk,
                            size = 34.dp
                        )
                        Text(
                            text = when (prefs.language) {
                                AppLanguage.URDU -> "لوکل ایپس"
                                AppLanguage.HINDI -> "लोकल ऐप्स"
                                AppLanguage.ENGLISH -> "Local Apps"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onOpenTelegram,
                    shape = RoundedCornerShape(20.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.weight(1f).heightIn(min = 78.dp).testTag("quick_cloud_telegram_control")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PastelIconBadge(
                            icon = Icons.Outlined.AutoAwesome,
                            backgroundColor = if (glass.isDark) Color(0xFF173428) else PastelMintBg,
                            iconTint = PastelMintInk,
                            size = 34.dp
                        )
                        Text(
                            text = if (tgState.running) "Telegram On" else "Cloud / Bot",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            // Private Finance & AI Services row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onOpenFinance,
                    shape = RoundedCornerShape(20.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.weight(1f).heightIn(min = 66.dp).testTag("home_open_finance")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PastelIconBadge(
                            icon = Icons.Outlined.Shield,
                            backgroundColor = if (glass.isDark) Color(0xFF173428) else PastelMintBg,
                            iconTint = PastelMintInk,
                            size = 34.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Finance", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                            Text("Local SMS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                Surface(
                    onClick = onOpenServices,
                    shape = RoundedCornerShape(20.dp),
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                    modifier = Modifier.weight(1f).heightIn(min = 66.dp).testTag("home_open_services")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PastelIconBadge(
                            icon = Icons.Outlined.AutoAwesome,
                            backgroundColor = if (glass.isDark) Color(0xFF28234A) else PastelLavenderBg,
                            iconTint = PastelLavenderInk,
                            size = 34.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.v110.navServices, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                            Text(
                                text = String.format(strings.v110.homeServicesProvidersFormat, servicesCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Real-Time System, Local Automations & Cloud Services Status Card
            LiveSystemCloudStatusCard(
                context = context,
                language = prefs.language,
                toolCount = toolCount,
                activeGeminiKeys = vault.activeGeminiKeyCount,
                totalGeminiKeys = vault.geminiKeys.size,
                telegramRunning = tgState.running,
                onOpenKeyVault = onOpenKeyVault,
                onOpenVoiceVisualizer = onOpenVoiceVisualizer
            )

            // Quick Actions 2x4 Dashboard Grid (Call, SMS, Flashlight, Alarm, Status, Smart Home, Calendar, Voice)
            QuickActionsDashboardGrid(
                context = context,
                language = prefs.language,
                onVoiceCommand = { showVoiceOverlay = true },
                onRunPrompt = onRunVoicePrompt
            )

            // Recent Activity Logs Card (live telemetry + agent status)
            RecentActivityLogsCard(
                language = prefs.language,
                onOpenTasks = onOpenTasks
            )

            // Progressive disclosure advanced widgets (all 9 hidden by default until toggled in Settings -> General)
            if (enabledHomeWidgets.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_enabled_widgets_section"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.salik.agent.feature.home.HomeWidgetType.entries
                        .filter { it in enabledHomeWidgets }
                        .forEach { widget ->
                            Surface(
                                onClick = onOpenDashboard,
                                shape = RoundedCornerShape(20.dp),
                                color = glass.cardFill,
                                shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .testTag("home_widget_card_${widget.key}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = widget.titleFor(prefs.language),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.NorthEast,
                                        contentDescription = widget.titleFor(prefs.language),
                                        tint = AuroraLavender,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                }
            }

            // Bottom clearance for floating pill navigation bar
            Spacer(modifier = Modifier.height(116.dp))
        }
    }

    if (showVoiceOverlay) {
        VoiceListeningOverlay(
            initialLanguage = prefs.language,
            onDismiss = { showVoiceOverlay = false },
            onCommandReady = onRunVoicePrompt
        )
    }
}

@Composable
internal fun SetupSignalChip(
    label: String,
    statusText: String,
    isReady: Boolean,
    isUnavailable: Boolean = false,
    testTag: String
) {
    val bgColor = when {
        isUnavailable -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        isReady -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
        else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.68f)
    }
    val dotColor = when {
        isUnavailable -> MaterialTheme.colorScheme.onSurfaceVariant
        isReady -> PastelMintInk
        else -> MaterialTheme.colorScheme.error
    }
    val textColor = when {
        isUnavailable -> MaterialTheme.colorScheme.onSurfaceVariant
        isReady -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = "$label · $statusText",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ActiveTaskBannerCard(
    activeTasks: List<AgentTaskEntity>,
    strings: SalikStrings,
    onStopTask: (String) -> Unit,
    onStopAll: () -> Unit,
    onOpenTasks: () -> Unit
) {
    val topTask = activeTasks.first()
    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_active_task_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.v110.homeActiveTaskTitle} (${activeTasks.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onOpenTasks,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(strings.navTasks, maxLines = 1, softWrap = false)
                }
            }
            Text(
                text = topTask.goal,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${topTask.status} · ${topTask.stepsUsed}/${topTask.maxSteps} steps",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onStopTask(topTask.id) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("home_stop_task_button")
                ) {
                    Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.v110.homeStopTaskButton, maxLines = 1, softWrap = false)
                }
                if (activeTasks.size > 1) {
                    OutlinedButton(
                        onClick = onStopAll,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("home_stop_all_button")
                    ) {
                        Text(
                            text = strings.v110.homeStopAllButton,
                            color = MaterialTheme.colorScheme.error,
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
internal fun ApprovalsWaitingBannerCard(
    approvals: List<ApprovalRequestEntity>,
    strings: SalikStrings,
    onReview: () -> Unit
) {
    val first = approvals.first()
    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_approvals_waiting_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PastelIconBadge(
                icon = Icons.Outlined.Shield,
                backgroundColor = MaterialTheme.colorScheme.errorContainer,
                iconTint = MaterialTheme.colorScheme.error
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${strings.v110.homeApprovalsWaitingTitle} (${approvals.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "${first.toolName} · ${first.targetSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onReview,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("home_review_approvals_button")
            ) {
                Text(strings.v110.homeReviewApprovalsButton, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun PastelStatTile(
    title: String,
    value: String,
    unit: String,
    icon: ImageVector,
    bgColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = bgColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(iconTint.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun RecentActivityLogsCard(
    language: AppLanguage,
    onOpenTasks: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val allEntries by com.salik.agent.core.logging.EncryptedLogExporter.entriesFlow.collectAsStateWithLifecycle()
    val entries = remember(allEntries) { allEntries.asReversed().take(5) }
    val timeFmt = remember { java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()) }

    GlassCard(
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(18.dp),
        modifier = Modifier.fillMaxWidth().testTag("home_recent_activity_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (language) {
                        AppLanguage.URDU -> "حالیہ سرگرمیاں اور لاگز"
                        AppLanguage.HINDI -> "हाल की गतिविधि लॉग"
                        AppLanguage.ENGLISH -> "Recent Activity Logs"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    onClick = onOpenTasks,
                    shape = RoundedCornerShape(999.dp),
                    color = if (glass.isDark) Color(0xFF232C42) else PastelLavenderBg,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("home_activity_view_all")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (language) {
                                AppLanguage.URDU -> "ٹاسکس"
                                AppLanguage.HINDI -> "टास्क्स"
                                AppLanguage.ENGLISH -> "View All"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PastelLavenderInk
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                Text(
                    text = when (language) {
                        AppLanguage.URDU -> "ابھی تک کوئی حالیہ لاگ نہیں۔ ایجنٹ تیار ہے۔"
                        AppLanguage.HINDI -> "अभी कोई हालिया लॉग नहीं है। एजेंट तैयार है।"
                        AppLanguage.ENGLISH -> "No recent activity logged yet. Salik Agent is ready."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                entries.forEach { entry ->
                    val badgeColor = when (entry.level.uppercase()) {
                        "WARN", "ERROR" -> PastelPinkInk
                        else -> PastelMintInk
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(badgeColor, CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.message,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.component} · ${timeFmt.format(java.util.Date(entry.timestampMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun readBatteryPercentage(context: Context): Int? = runCatching {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else null
}.getOrNull()

private fun canDrawOverlaysSafe(context: Context): Boolean = runCatching {
    Settings.canDrawOverlays(context)
}.getOrDefault(false)

private fun hasMicPermission(context: Context): Boolean = runCatching {
    ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
}.getOrDefault(false)

private fun hasNotificationPermission(context: Context): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    runCatching {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
} else {
    true
}
