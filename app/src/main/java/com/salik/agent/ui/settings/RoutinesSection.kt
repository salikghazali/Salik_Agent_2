package com.salik.agent.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.SalikApp
import com.salik.agent.service.alwayson.ScheduleWorker
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutinesSection() {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()
    val schedules by appGraph.workspaceRepository.schedulesFlow.collectAsStateWithLifecycle(emptyList())
    val runs by appGraph.workspaceRepository.scheduleRunsFlow.collectAsStateWithLifecycle(emptyList())

    var title by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf("") }
    var intervalMinutes by remember { mutableStateOf("60") }
    var isOneTime by remember { mutableStateOf(false) }
    var forwardTelegram by remember { mutableStateOf(true) }

    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Create Routine",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Run recurring or one-time tasks in the background with Android notifications and optional Telegram forwarding.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60) },
                label = { Text("Routine title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("routine_title_input")
            )
            OutlinedTextField(
                value = goal,
                onValueChange = { goal = it.take(300) },
                label = { Text("Task prompt or goal") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("routine_goal_input")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !isOneTime,
                    onClick = { isOneTime = false },
                    label = { Text("Recurring") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("routine_mode_recurring")
                )
                FilterChip(
                    selected = isOneTime,
                    onClick = { isOneTime = true },
                    label = { Text("One-Time") },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("routine_mode_onetime")
                )
            }
            OutlinedTextField(
                value = intervalMinutes,
                onValueChange = { intervalMinutes = it.filter(Char::isDigit).take(5) },
                label = { Text(if (isOneTime) "Delay (minutes from now)" else "Repeat every (min 15 minutes)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("routine_interval_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Forward result to Telegram bot (if connected)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = forwardTelegram,
                    onCheckedChange = { forwardTelegram = it },
                    modifier = Modifier.testTag("routine_forward_telegram_switch")
                )
            }
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanGoal = goal.trim()
                    if (cleanTitle.isNotEmpty() && cleanGoal.isNotEmpty()) {
                        val mins = intervalMinutes.toLongOrNull() ?: if (isOneTime) 1L else 60L
                        scope.launch {
                            val saved = appGraph.workspaceRepository.saveSchedule(
                                title = cleanTitle,
                                goal = cleanGoal,
                                intervalMinutes = if (isOneTime) 15L else mins.coerceAtLeast(15L),
                                enabled = true
                            )
                            if (isOneTime) {
                                ScheduleWorker.enqueueOneTime(context, saved, mins.coerceAtLeast(0L), forwardTelegram)
                            } else {
                                ScheduleWorker.enqueue(context, saved, forwardTelegram)
                            }
                            title = ""
                            goal = ""
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("routine_save_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Schedule Routine", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    if (schedules.isEmpty()) {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Text(
                text = "No scheduled routines yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        schedules.forEach { job ->
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("routine_card_${job.id}"),
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = "Every ${job.intervalMinutes} min · ${job.lastStatus}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = job.enabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    appGraph.workspaceRepository.toggleSchedule(job.id, enabled)
                                    val updated = appGraph.workspaceRepository.getSchedule(job.id)
                                    if (updated != null) ScheduleWorker.enqueue(context, updated, forwardTelegram)
                                }
                            },
                            modifier = Modifier.testTag("routine_toggle_${job.id}")
                        )
                    }
                    Text(job.goal, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { ScheduleWorker.enqueueOneTime(context, job, delayMinutes = 0L, forwardTelegram = forwardTelegram) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("routine_run_${job.id}")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Run Now", modifier = Modifier.padding(start = 4.dp))
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    ScheduleWorker.cancel(context, job.id)
                                    appGraph.workspaceRepository.deleteSchedule(job.id)
                                }
                            },
                            modifier = Modifier.testTag("routine_delete_${job.id}")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete routine",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (runs.isNotEmpty()) {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Recent Runs", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                runs.take(5).forEach { run ->
                    val ts = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(run.ranAtMs))
                    Text(
                        text = "[$ts · ${run.status}] ${run.summary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
