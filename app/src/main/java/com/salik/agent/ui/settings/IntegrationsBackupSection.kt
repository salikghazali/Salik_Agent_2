package com.salik.agent.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.salik.agent.core.util.safeStartActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.core.crypto.EncryptedBackupManager
import com.salik.agent.core.export.DocumentExporter
import com.salik.agent.core.export.ExportFormat
import com.salik.agent.data.local.db.WorkspaceRepository
import com.salik.agent.service.notifications.SalikNotificationListenerService
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntegrationsBackupSection() {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()

    val tgState by appGraph.telegramBridge.state.collectAsStateWithLifecycle()
    val notifConnected by SalikNotificationListenerService.isConnected.collectAsStateWithLifecycle()
    val recentNotifs by SalikNotificationListenerService.recent.collectAsStateWithLifecycle()

    var tgTokenDraft by remember { mutableStateOf("") }
    var tgSavedMask by remember { mutableStateOf<String?>(null) }
    var tgOwnerId by remember(tgState.ownerChatId) { mutableStateOf(tgState.ownerChatId) }
    var notifPackagesDraft by remember { mutableStateOf(SalikNotificationListenerService.getAllowedPackages().joinToString(",")) }
    var backupPassphrase by remember { mutableStateOf("") }
    var backupMsg by remember { mutableStateOf("") }
    var pendingExportFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        tgSavedMask = appGraph.keyVaultRepository.getTelegramMaskedPreview()
    }

    LaunchedEffect(tgState.pairingActiveUntilMs) {
        while (tgState.pairingActiveUntilMs > System.currentTimeMillis()) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
        nowMs = System.currentTimeMillis()
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val memories = appGraph.workspaceRepository.getApprovedMemoriesOnce()
                val body = if (memories.isEmpty()) {
                    "Salik Agent export generated from local workspace."
                } else {
                    memories.joinToString("\n") { "[${it.category}] ${it.content}" }
                }
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        DocumentExporter.export(pendingExportFormat, "Salik Workspace Notes", body, out)
                    }
                    backupMsg = "Exported ${pendingExportFormat.label}"
                }.onFailure { backupMsg = "Export failed: ${it.message}" }
            }
        }
    }

    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && backupPassphrase.length >= 8) {
            scope.launch {
                val payload = buildBackupJson(appGraph.workspaceRepository)
                EncryptedBackupManager.encryptBackup(payload, backupPassphrase)
                    .onSuccess { envelope ->
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(envelope.toByteArray()) }
                            backupMsg = "Encrypted backup saved (API keys excluded)."
                        }.onFailure { backupMsg = "Write failed: ${it.message}" }
                    }
                    .onFailure { backupMsg = it.message ?: "Backup encryption failed" }
            }
        }
    }

    val backupRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && backupPassphrase.isNotEmpty()) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull().orEmpty()
                EncryptedBackupManager.decryptBackup(raw, backupPassphrase)
                    .onSuccess { plain ->
                        runCatching {
                            restoreBackupJson(plain, appGraph.workspaceRepository)
                            backupMsg = "Backup restored successfully."
                        }.onFailure { backupMsg = "Restore parse failed: ${it.message}" }
                    }
                    .onFailure { backupMsg = "Wrong passphrase or corrupt backup." }
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.integrationsTitle, style = MaterialTheme.typography.titleMedium)
            Text("Telegram status: ${tgState.lastStatus}" + (tgSavedMask?.let { " · token $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val pairingRemainingSec = ((tgState.pairingActiveUntilMs - nowMs) / 1_000L).coerceAtLeast(0L)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("3-Step BotFather Setup", style = MaterialTheme.typography.labelLarge)
                    Text("1. Open @BotFather, send /newbot, copy the bot token.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("2. Paste & Save Token below (encrypted with Android Keystore).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("3. Tap Start 10-Min Pairing, then send /start or hello to your bot.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/BotFather"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("open_botfather_button")
                    ) { Text("Open @BotFather") }
                }
            }

            if (pairingRemainingSec > 0L) {
                val mm = pairingRemainingSec / 60L
                val ss = pairingRemainingSec % 60L
                Text(
                    text = "Pairing window active: ${mm}m ${ss.toString().padStart(2, '0')}s left — send hello or /start to your bot now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (!tgState.pairedChatId.isNullOrBlank()) {
                Text(
                    text = "Paired owner Chat ID: ${tgState.pairedChatId}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            OutlinedTextField(
                value = tgTokenDraft,
                onValueChange = { tgTokenDraft = it },
                label = { Text("Bot token (encrypted at rest)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tgOwnerId,
                onValueChange = { tgOwnerId = it },
                label = { Text("Owner numeric Chat ID allowlist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            appGraph.keyVaultRepository.saveTelegramToken(tgTokenDraft)
                                .onSuccess { masked ->
                                    tgSavedMask = masked
                                    tgTokenDraft = ""
                                }
                        }
                    },
                    enabled = tgTokenDraft.contains(':'),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save Token") }
                OutlinedButton(
                    onClick = { appGraph.telegramBridge.startPairingMode() },
                    enabled = !tgSavedMask.isNullOrBlank(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("telegram_pair_button")
                ) { Text("Start 10-Min Pairing") }
                Button(
                    onClick = {
                        if (tgState.running) appGraph.telegramBridge.stop()
                        else appGraph.telegramBridge.start(tgOwnerId)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("telegram_toggle_button")
                ) { Text(if (tgState.running) "Stop Bridge" else "Start Bridge") }
            }

            Text(
                text = "Notification Listener: ${if (notifConnected) "Connected" else "Disabled"} · ${recentNotifs.size} recent",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = notifPackagesDraft,
                onValueChange = { notifPackagesDraft = it },
                label = { Text("Opt-in package names (comma-separated)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        SalikNotificationListenerService.setAllowedPackages(notifPackagesDraft.split(',').toSet())
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Apply") }
                OutlinedButton(
                    onClick = {
                        context.safeStartActivity(
                            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Listener Settings") }
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.exportTitle, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ExportFormat.entries.forEach { fmt ->
                    OutlinedButton(
                        onClick = {
                            pendingExportFormat = fmt
                            exportDocLauncher.launch("salik_notes.${fmt.extension}")
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("export_${fmt.extension}")
                    ) { Text(fmt.label) }
                }
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.backupTitle, style = MaterialTheme.typography.titleMedium)
            Text("AES-256-GCM passphrase backup of memory, skills, agents, and schedules. API keys are never exported.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = backupPassphrase,
                onValueChange = { backupPassphrase = it },
                label = { Text("Passphrase (≥ 8 chars)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { backupExportLauncher.launch("salik_backup.enc.json") },
                    enabled = backupPassphrase.length >= 8,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("backup_export_button")
                ) { Text("Export") }
                OutlinedButton(
                    onClick = { backupRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                    enabled = backupPassphrase.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("backup_restore_button")
                ) { Text("Restore") }
            }
            if (backupMsg.isNotBlank()) {
                Text(backupMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private suspend fun buildBackupJson(repo: WorkspaceRepository): String {
    val root = JSONObject()
    val mems = JSONArray()
    repo.getAllMemoriesOnce().forEach {
        mems.put(JSONObject().put("content", it.content).put("category", it.category).put("approved", it.approved))
    }
    val skills = JSONArray()
    repo.getSkillsOnce().forEach {
        skills.put(JSONObject().put("name", it.name).put("description", it.description).put("instructions", it.instructions).put("tools", it.allowedToolsJson))
    }
    val agents = JSONArray()
    repo.getAgentsOnce().forEach {
        agents.put(JSONObject().put("name", it.name).put("role", it.role).put("prompt", it.systemPrompt).put("tools", it.allowedToolsJson).put("skills", it.skillIdsJson))
    }
    return root.put("memories", mems).put("skills", skills).put("agents", agents).toString()
}

private suspend fun restoreBackupJson(plain: String, repo: WorkspaceRepository) {
    val root = JSONObject(plain)
    root.optJSONArray("memories")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            repo.addOrUpdateMemory(content = o.getString("content"), category = o.optString("category", "general"), approved = o.optBoolean("approved", true), source = "backup")
        }
    }
    root.optJSONArray("skills")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            repo.saveSkill(name = o.getString("name"), description = o.optString("description"), instructions = o.optString("instructions"), allowedTools = WorkspaceRepository.parseStringList(o.optString("tools", "[]")))
        }
    }
    root.optJSONArray("agents")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            repo.saveAgent(name = o.getString("name"), role = o.optString("role"), systemPrompt = o.optString("prompt"), allowedTools = WorkspaceRepository.parseStringList(o.optString("tools", "[]")), skillIds = WorkspaceRepository.parseStringList(o.optString("skills", "[]")))
        }
    }
}
