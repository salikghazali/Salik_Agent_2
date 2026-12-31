package com.salik.agent.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.salik.agent.core.util.safeStartActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.service.alwayson.AgentHealthSnapshot
import com.salik.agent.service.alwayson.AlwaysOnAgentService
import com.salik.agent.service.alwayson.ScheduleWorker
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.i18n.LocalSalikStrings
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun AlwaysOnSchedulesSection() {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()

    val health by appGraph.healthStore.healthFlow.collectAsStateWithLifecycle(AgentHealthSnapshot())
    val bubbleVisible by appGraph.assistantBubble.isVisible.collectAsStateWithLifecycle()
    val schedules by appGraph.workspaceRepository.schedulesFlow.collectAsStateWithLifecycle(emptyList())
    val runs by appGraph.workspaceRepository.scheduleRunsFlow.collectAsStateWithLifecycle(emptyList())

    var companionDraft by remember(health.companionHttpsUrl) { mutableStateOf(health.companionHttpsUrl) }
    var jobTitle by remember { mutableStateOf("") }
    var jobGoal by remember { mutableStateOf("") }
    var jobInterval by remember { mutableStateOf("60") }

    val heartbeatText = if (health.lastHeartbeatMs > 0L) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(health.lastHeartbeatMs))
    } else {
        "Never"
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.healthCardTitle, style = MaterialTheme.typography.titleMedium)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (health.serviceAlive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (health.serviceAlive) "ALIVE" else "STOPPED",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "Uses foregroundServiceType=\"specialUse\" (never dataSync). Phones cannot guarantee 24/7 uptime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("Last heartbeat: $heartbeatText", style = MaterialTheme.typography.bodySmall)
            if (health.lastJobSummary.isNotBlank()) {
                Text("Last job: ${health.lastJobSummary}", style = MaterialTheme.typography.bodySmall)
            }
            if (health.lastError.isNotBlank()) {
                Text("Last error: ${health.lastError}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { AlwaysOnAgentService.start(context) },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("always_on_start_button")
                ) { Text("Start", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                OutlinedButton(
                    onClick = { AlwaysOnAgentService.stop(context) },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("always_on_stop_button")
                ) { Text("Stop", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                OutlinedButton(
                    onClick = {
                        context.safeStartActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        )
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Battery", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        com.salik.agent.service.alwayson.SalikRecurringScheduler.schedule(context, 30L)
                        com.salik.agent.core.logging.EncryptedLogExporter.record("Settings", "Scheduled 30m recurring health check-in")
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("recurring_checkin_start")
                ) { Text("Auto Check-in (30m)", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val prefs = com.salik.agent.data.model.UserPreferences()
                            val json = com.salik.agent.core.logging.EncryptedLogExporter.buildEncryptedExportJson(
                                cipherEngine = appGraph.cipherEngine,
                                activeModel = prefs.textModel,
                                toolCount = appGraph.toolRegistry.listAll().size,
                                health = health
                            )
                            com.salik.agent.core.logging.EncryptedLogExporter.shareEncryptedExport(context, json)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_encrypted_logs_button")
                ) { Text("Export Logs (AES)", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Floating Assistant Bubble", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Quick pearl-orb shortcut straight to Live Voice (separate from red STOP button).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = bubbleVisible,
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
                    modifier = Modifier.testTag("assistant_bubble_switch")
                )
            }

            // Optional Termux / VPS companion (honest status until tested)
            OutlinedTextField(
                value = companionDraft,
                onValueChange = { companionDraft = it },
                label = { Text("Companion HTTPS URL (Termux/VPS · ${health.companionStatus})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val trimmed = companionDraft.trim()
                        val status = if (trimmed.startsWith("https://")) "Untested" else "Not configured"
                        appGraph.healthStore.saveCompanionUrl(trimmed, status)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("Save Companion") }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(strings.schedulesTitle, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = jobTitle, onValueChange = { jobTitle = it }, label = { Text("Routine title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = jobGoal, onValueChange = { jobGoal = it }, label = { Text("Goal to run") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = jobInterval,
                    onValueChange = { v -> jobInterval = v.filter { it.isDigit() } },
                    label = { Text("Minutes (≥15)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val mins = jobInterval.toLongOrNull()?.coerceAtLeast(15L) ?: 60L
                        scope.launch {
                            val saved = appGraph.workspaceRepository.saveSchedule(
                                title = jobTitle,
                                goal = jobGoal,
                                intervalMinutes = mins,
                                enabled = true
                            )
                            ScheduleWorker.enqueue(context, saved)
                            jobTitle = ""
                            jobGoal = ""
                        }
                    },
                    enabled = jobTitle.isNotBlank() && jobGoal.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_schedule_button")
                ) { Text("Add") }
            }

            schedules.forEach { job ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${job.title} · every ${job.intervalMinutes}m", style = MaterialTheme.typography.labelLarge)
                        Text(job.lastStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = job.enabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                appGraph.workspaceRepository.toggleSchedule(job.id, enabled)
                                appGraph.workspaceRepository.getSchedule(job.id)?.let {
                                    ScheduleWorker.enqueue(context, it)
                                }
                            }
                        }
                    )
                    IconButton(onClick = {
                        scope.launch {
                            ScheduleWorker.cancel(context, job.id)
                            appGraph.workspaceRepository.deleteSchedule(job.id)
                        }
                    }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.actionDelete) }
                }
            }
            if (runs.isNotEmpty()) {
                Text("Recent runs: ${runs.size} (latest: ${runs.first().status})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
