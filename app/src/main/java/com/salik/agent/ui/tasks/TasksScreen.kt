package com.salik.agent.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.SalikEmptyState
import com.salik.agent.ui.i18n.LocalSalikStrings

@Composable
fun TasksScreen(
    viewModel: TasksViewModel,
    onOpenSettings: () -> Unit,
    onOpenApprovals: () -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.hasActiveGeminiKey) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.tasksNoKeysBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tasks_open_settings_banner")
                        ) {
                            Text(strings.actionOpenSettings)
                        }
                    }
                }
            }

            // Goal runner bar
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = state.goalDraft,
                        onValueChange = viewModel::onGoalChange,
                        placeholder = { Text(strings.tasksGoalPlaceholder) },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tasks_goal_input"),
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = viewModel::submitGoal,
                            enabled = state.hasActiveGeminiKey && state.goalDraft.isNotBlank(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tasks_run_button")
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.tasksRunButton)
                        }
                        if (state.isAnyTaskRunning) {
                            Button(
                                onClick = viewModel::stopAll,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tasks_stop_all_button")
                            ) {
                                Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.tasksStopAllButton)
                            }
                        }
                    }
                }
            }

            // Pending approvals section
            if (state.pendingApprovals.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.tasksApprovalsHeader,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenApprovals,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tasks_open_approvals_button")
                        ) {
                            Text(strings.v110.approvalsOpenButton)
                        }
                    }
                    state.pendingApprovals.forEach { approval ->
                        ApprovalRequestCard(
                            approval = approval,
                            strings = strings,
                            onApprove = { viewModel.resolveApproval(approval.id, approved = true) },
                            onReject = { viewModel.resolveApproval(approval.id, approved = false) }
                        )
                    }
                }
            }

            // Timeline / Audit Log toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.selectedTab == TasksTab.TIMELINE,
                        onClick = { viewModel.selectTab(TasksTab.TIMELINE) },
                        label = { Text(strings.tasksTabTimeline) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tasks_tab_timeline")
                    )
                    FilterChip(
                        selected = state.selectedTab == TasksTab.AUDIT_LOG,
                        onClick = { viewModel.selectTab(TasksTab.AUDIT_LOG) },
                        label = { Text(strings.tasksTabAudit) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tasks_tab_audit")
                    )
                }
                if (state.selectedTab == TasksTab.AUDIT_LOG && state.auditLogs.isNotEmpty()) {
                    OutlinedButton(
                        onClick = viewModel::clearAuditLogs,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tasks_clear_audit_button")
                    ) {
                        Text(strings.tasksClearAuditButton)
                    }
                }
            }

            // Content list
            when (state.selectedTab) {
                TasksTab.TIMELINE -> {
                    if (state.tasks.isEmpty()) {
                        SalikEmptyState(
                            icon = Icons.Outlined.Timeline,
                            title = strings.tasksEmptyTitle,
                            body = "${strings.tasksEmptyBody}\n\n${strings.tasksTimelineNote}",
                            actionLabel = if (!state.hasActiveGeminiKey) strings.actionOpenSettings else null,
                            onAction = if (!state.hasActiveGeminiKey) onOpenSettings else null,
                            actionTestTag = "tasks_open_settings_button"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(state.tasks, key = { it.id }) { task ->
                                TaskTimelineCard(
                                    task = task,
                                    steps = state.stepsByTask[task.id].orEmpty(),
                                    expanded = task.id in state.expandedTaskIds,
                                    strings = strings,
                                    onToggleExpand = { viewModel.toggleTaskExpanded(task.id) },
                                    onResume = { viewModel.resumeTask(task.id) },
                                    onDelete = { viewModel.deleteTask(task.id) }
                                )
                            }
                        }
                    }
                }
                TasksTab.AUDIT_LOG -> {
                    if (state.auditLogs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.tasksAuditEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(state.auditLogs, key = { it.id }) { entry ->
                                AuditLogCard(entry = entry)
                            }
                        }
                    }
                }
            }
        }
    }
}
