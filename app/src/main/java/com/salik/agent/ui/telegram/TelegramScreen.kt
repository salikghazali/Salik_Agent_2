package com.salik.agent.ui.telegram

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.service.telegram.TelegramConnectionState
import com.salik.agent.service.telegram.TelegramReasoningMode
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelSkyInk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TelegramScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val glass = LocalGlassTokens.current
    val scope = rememberCoroutineScope()

    val tgState by appGraph.telegramBridge.state.collectAsStateWithLifecycle()
    var tokenDraft by remember { mutableStateOf("") }
    var savedMask by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var feedback by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        savedMask = appGraph.keyVaultRepository.getTelegramMaskedPreview()
    }
    LaunchedEffect(tgState.pairingActiveUntilMs) {
        while (tgState.pairingActiveUntilMs > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
        nowMs = System.currentTimeMillis()
    }

    val remainingSec = ((tgState.pairingActiveUntilMs - nowMs) / 1_000L).coerceAtLeast(0L)
    val isConnected = tgState.connectionState == TelegramConnectionState.CONNECTED

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar matching Aurora Pro mockup
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = glass.cardFill,
                    shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                    modifier = Modifier.size(48.dp).testTag("telegram_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = "Telegram Bot",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            // Connected Bot Identity Card
            GlassCard(contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color(0xFF229ED9), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tgState.botUsername.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "Salik_Agent_Bot",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    if (tgState.botId > 0L) append("ID: ${tgState.botId} · ")
                                    append(savedMask?.let { "Encrypted $it" } ?: "Not paired yet")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                isConnected -> if (glass.isDark) FreeGreen.copy(alpha = 0.2f) else PastelMintBg
                                remainingSec > 0L -> Color(0xFFFFF4E0)
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            Text(
                                text = when {
                                    isConnected -> "Connected"
                                    remainingSec > 0L -> "Waiting"
                                    tgState.connectionState == TelegramConnectionState.PAUSED -> "Paused"
                                    else -> "Offline"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    isConnected -> FreeGreen
                                    remainingSec > 0L -> Color(0xFFD97706)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (remainingSec > 0L) {
                        val mm = remainingSec / 60L
                        val ss = remainingSec % 60L
                        Text(
                            text = "Pairing window active: ${mm}m ${ss.toString().padStart(2, '0')}s left. Send /start or hello to your bot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PastelSkyInk
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (tgState.running) appGraph.telegramBridge.pause()
                                else if (!tgState.ownerChatId.isBlank()) appGraph.telegramBridge.start(tgState.ownerChatId)
                                else appGraph.telegramBridge.startPairingMode()
                            },
                            enabled = !savedMask.isNullOrBlank(),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (tgState.running) "Pause" else "Resume")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    appGraph.telegramBridge.stop()
                                    appGraph.keyVaultRepository.removeTelegramToken()
                                    savedMask = null
                                    feedback = "Bot token removed."
                                }
                            },
                            enabled = !savedMask.isNullOrBlank(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFFDC2626)
                            ),
                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }

            // Token Setup & 10-Min Pairing Card
            GlassCard(contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "BotFather Setup (Keystore AES-256)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = tokenDraft,
                        onValueChange = { tokenDraft = it },
                        label = { Text("Paste @BotFather token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("telegram_token_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/BotFather"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("@BotFather") }
                        Button(
                            onClick = {
                                scope.launch {
                                    appGraph.keyVaultRepository.saveTelegramToken(tokenDraft)
                                        .onSuccess { masked ->
                                            savedMask = masked
                                            tokenDraft = ""
                                            val verify = appGraph.telegramBridge.verifyBotToken()
                                            if (verify.isSuccess) {
                                                appGraph.telegramBridge.startPairingMode()
                                                feedback = "Verified! Send /start to your bot now."
                                            } else {
                                                feedback = verify.exceptionOrNull()?.message ?: "Saved; verify network."
                                            }
                                        }
                                        .onFailure { feedback = "Invalid bot token format." }
                                }
                            },
                            enabled = tokenDraft.contains(':'),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.ctaFill,
                                contentColor = glass.ctaContent
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("telegram_save_pair_button")
                        ) {
                            Text("Verify & Pair")
                        }
                    }
                    if (feedback.isNotBlank()) {
                        Text(feedback, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Reasoning Display Segmented Pill & Tool Progress Toggle
            GlassCard(contentPadding = PaddingValues(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Text(
                            text = "Reasoning Display",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Control reasoning updates in Telegram",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TelegramReasoningMode.entries.forEach { mode ->
                                val selected = tgState.reasoningMode == mode
                                Surface(
                                    onClick = { appGraph.telegramBridge.setReasoningMode(mode) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) glass.ctaFill else Color.Transparent,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) glass.ctaContent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Show tool progress",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Live status per remote action (max 1 edit / 1.2s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = tgState.showToolProgress,
                            onCheckedChange = appGraph.telegramBridge::setShowToolProgress
                        )
                    }
                }
            }

            // Inline Approval Card (live when pending, preview otherwise)
            val activeApproval = tgState.pendingApproval
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = glass.cardFill,
                border = BorderStroke(1.5.dp, FreeGreen.copy(alpha = 0.35f)),
                shadowElevation = if (glass.isDark) 0.dp else 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (activeApproval != null) "PENDING REMOTE APPROVAL" else "INLINE APPROVAL CONTROL",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = FreeGreen
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = activeApproval?.title ?: "No pending remote approval",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = activeApproval?.content
                                    ?: "Single-use 120s token · OTP & UPI always blocked",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    tgState.lastApprovalDecision?.takeIf { it.isNotBlank() }?.let { decision ->
                        Text(
                            text = decision,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("telegram_approval_status")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val resolved = appGraph.telegramBridge.resolvePendingApprovalFromApp(approved = true)
                                feedback = if (resolved) "Approval granted and synced." else "No pending remote approval to approve."
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = FreeGreen, contentColor = Color.White),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("telegram_approve_button")
                        ) { Text("Approve") }
                        Button(
                            onClick = {
                                val resolved = appGraph.telegramBridge.resolvePendingApprovalFromApp(approved = false)
                                feedback = if (resolved) "Approval denied and cancelled." else "No pending remote approval to deny."
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("telegram_deny_button")
                        ) { Text("Deny") }
                    }
                }
            }

            // Delivery Log
            if (tgState.deliveryLog.isNotEmpty()) {
                GlassCard(contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Recent Delivery Log",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                        tgState.deliveryLog.take(8).forEach { entry ->
                            Text(
                                text = "${fmt.format(Date(entry.timestampMs))} [${entry.direction}] ${entry.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
