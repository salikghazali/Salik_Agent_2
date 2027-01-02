package com.salik.agent.ui.room

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.salik.agent.core.util.safeStartActivity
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.components.AuroraRobotOrb
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMiniAvatar
import com.salik.agent.ui.components.SalikMoodController
import com.salik.agent.ui.components.SalikPointerTracker
import com.salik.agent.ui.components.salikLookAtSurface
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.LocalSalikMoodColor
import com.salik.agent.ui.theme.PastelLavenderBg

@Composable
fun BotRoomScreen(
    onOpenSettings: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenAgents: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenTelegram: () -> Unit = onOpenSettings,
    onOpenServices: () -> Unit = onOpenSettings,
    onOpenDashboard: () -> Unit = onOpenTasks,
    onOpenPersonality: () -> Unit = onOpenSettings,
    onOpenModelSelection: () -> Unit = onOpenSettings
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val glass = LocalGlassTokens.current

    val prefs by appGraph.settingsRepository.preferencesFlow.collectAsStateWithLifecycle(UserPreferences())
    val bubbleEnabled by appGraph.assistantBubble.isEnabled.collectAsStateWithLifecycle()
    val memories by appGraph.workspaceRepository.memoriesFlow.collectAsStateWithLifecycle(emptyList())
    var mood by remember { mutableStateOf(RobotMood.IDLE) }
    val moodColor = LocalSalikMoodColor.current
    val lookTracker = remember { SalikPointerTracker() }

    val personaLabel = when (prefs.language) {
        AppLanguage.URDU -> prefs.persona.labelUr
        else -> prefs.persona.labelEn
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
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SalikMiniAvatar(size = 28.dp)
                    Text(
                        text = buildAnnotatedString {
                            append("Bot ")
                            withStyle(SpanStyle(color = moodColor.accent)) { append("Room") }
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onOpenTasks,
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Tasks", modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(
                        onClick = onOpenSettings,
                        shape = CircleShape,
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier.size(48.dp).testTag("room_open_settings")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Settings", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // Interactive 3D Salik Pod Hero + Reactive Voice Waveform during Listening/Speaking
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AuroraRobotOrb(
                    size = 162.dp,
                    mood = mood,
                    onMoodChanged = { newState ->
                        mood = RobotMood.entries.firstOrNull { it.toRobotState() == newState } ?: RobotMood.IDLE
                    }
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = mood == RobotMood.LISTENING || mood == RobotMood.SPEAKING
                ) {
                    com.salik.agent.ui.components.AuroraVoiceWaveform(
                        isActive = true,
                        audioLevel = if (mood == RobotMood.SPEAKING) 0.72f else 0.50f,
                        barCount = 15,
                        maxBarHeight = 36.dp,
                        barWidth = 4.5.dp
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${prefs.assistantName} Agent",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "11 live robot animation states · Double-tap or rub me",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // All 11 Live Animation State Chips (synced globally!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RobotMood.entries.forEach { state ->
                    val selected = mood == state
                    Surface(
                        onClick = {
                            mood = state
                            SalikMoodController.setState(state.toRobotState())
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) moodColor.accent else if (glass.isDark) glass.cardFill else PastelLavenderBg.copy(alpha = 0.7f),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("mood_${state.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = state.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) androidx.compose.ui.graphics.Color.White else moodColor.accent,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Encrypted Local Memory Card
            Surface(
                onClick = onOpenAgents,
                shape = RoundedCornerShape(24.dp),
                color = glass.cardFill,
                shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                modifier = Modifier.fillMaxWidth().testTag("room_memory_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "ENCRYPTED LOCAL MEMORY",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = moodColor.accent
                    )
                    Text(
                        text = "Personal Preferences & Habits",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${memories.size} saved facts · stored privately on-device with AES-256.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Assistant Settings Card matching 06_Salik_Bot_Room.png
            GlassCard(
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Floating Assistant",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = bubbleEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !Settings.canDrawOverlays(context)) {
                                context.safeStartActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            } else {
                                appGraph.assistantBubble.setVisible(enable)
                            }
                        },
                        modifier = Modifier.testTag("room_floating_switch")
                    )
                }
                val lang = prefs.language
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow(
                    title = when (lang) {
                        AppLanguage.URDU -> "میری شخصیت"
                        AppLanguage.HINDI -> "मेरा व्यक्तित्व"
                        AppLanguage.ENGLISH -> "My Personality"
                    },
                    value = personaLabel,
                    onClick = onOpenPersonality,
                    testTag = "room_row_personality"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow(
                    title = when (lang) {
                        AppLanguage.URDU -> "آواز اور بول چال"
                        AppLanguage.HINDI -> "आवाज़ और स्पीच"
                        AppLanguage.ENGLISH -> "Voice & Speech"
                    },
                    value = prefs.liveVoiceName,
                    onClick = onOpenLive,
                    testTag = "room_row_voice_live"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow(
                    title = when (lang) {
                        AppLanguage.URDU -> "آف لائن ماڈلز"
                        AppLanguage.HINDI -> "ऑफ़लाइन मॉडल"
                        AppLanguage.ENGLISH -> "Offline Models"
                    },
                    value = if (prefs.textModel.startsWith("local:")) {
                        prefs.textModel.removePrefix("local:")
                    } else {
                        when (lang) {
                            AppLanguage.URDU -> "ڈاؤن لوڈ / منظم"
                            AppLanguage.HINDI -> "डाउनलोड / प्रबंधन"
                            AppLanguage.ENGLISH -> "Download"
                        }
                    },
                    onClick = onOpenModelSelection,
                    testTag = "room_row_model_selection"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow(
                    title = when (lang) {
                        AppLanguage.URDU -> "AI سروسز اور ماڈلز"
                        AppLanguage.HINDI -> "AI सेवाएँ और मॉडल"
                        AppLanguage.ENGLISH -> "AI Services & Models"
                    },
                    value = "18 providers",
                    onClick = onOpenServices,
                    testTag = "room_row_ai_services"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow("Tool Management", "${appGraph.toolRegistry.listAll().size} tools", onOpenTools, "room_row_tools")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow("Telegram Bot", "Remote Control", onOpenTelegram, "room_row_telegram")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RoomRow("System Dashboard", "12 sections", onOpenDashboard, "room_row_dashboard")
            }

            Spacer(modifier = Modifier.height(114.dp))
        }
    }
}

@Composable
private fun RoomRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    testTag: String = ""
) {
    Surface(
        onClick = onClick,
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = AuroraLavender,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
