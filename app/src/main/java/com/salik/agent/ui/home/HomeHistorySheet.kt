package com.salik.agent.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.automation.AutomationDebugLog
import com.salik.agent.automation.DebugLogEntry
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.core.logging.EncryptedLogExporter
import com.salik.agent.core.logging.TelemetryLogEntry
import com.salik.agent.data.local.db.AgentTaskEntity
import com.salik.agent.data.local.db.AuditLogEntity
import com.salik.agent.data.local.db.ConversationEntity
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.AppGraph
import java.text.DateFormat
import java.util.Date

internal enum class HistoryFilter {
    ALL,
    CHATS,
    TASKS,
    LOGS
}

private enum class HistoryItemKind {
    CHAT,
    TASK,
    AUDIT,
    TELEMETRY,
    DEBUG
}

private data class UnifiedHistoryItem(
    val key: String,
    val kind: HistoryItemKind,
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val timestampMs: Long,
    val isError: Boolean = false,
    val isActive: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeHistorySheet(
    appGraph: AppGraph,
    language: AppLanguage,
    onOpenChat: () -> Unit,
    onOpenTasks: () -> Unit,
    onDismiss: () -> Unit
) {
    val conversations by remember(appGraph) {
        appGraph.chatRepository.observeConversations(query = "", archived = false)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val tasks by appGraph.agentRepository.tasksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val auditLogs by appGraph.agentRepository.auditLogsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val telemetryLogs by EncryptedLogExporter.entriesFlow.collectAsStateWithLifecycle()
    val debugLogs by AutomationDebugLog.entries.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val allItems = remember(conversations, tasks, auditLogs, telemetryLogs, debugLogs, language) {
        buildUnifiedHistoryItems(
            conversations = conversations,
            tasks = tasks,
            auditLogs = auditLogs,
            telemetryLogs = telemetryLogs,
            debugLogs = debugLogs,
            language = language
        )
    }

    val filteredItems = remember(allItems, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> allItems
            HistoryFilter.CHATS -> allItems.filter { it.kind == HistoryItemKind.CHAT }
            HistoryFilter.TASKS -> allItems.filter { it.kind == HistoryItemKind.TASK }
            HistoryFilter.LOGS -> allItems.filter {
                it.kind == HistoryItemKind.AUDIT ||
                    it.kind == HistoryItemKind.TELEMETRY ||
                    it.kind == HistoryItemKind.DEBUG
            }
        }
    }

    val layoutDir = if (language == AppLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr
    val title = when (language) {
        AppLanguage.URDU -> "ہسٹری"
        AppLanguage.HINDI -> "इतिहास"
        AppLanguage.ENGLISH -> "History"
    }
    val subtitle = when (language) {
        AppLanguage.URDU -> "اب تک کی تمام چیٹس، ٹاسکس اور سرگرمیاں"
        AppLanguage.HINDI -> "अब तक की सभी चैट, टास्क और गतिविधियाँ"
        AppLanguage.ENGLISH -> "All chats, tasks, and activity so far"
    }
    val closeDesc = when (language) {
        AppLanguage.URDU -> "بند کریں"
        AppLanguage.HINDI -> "बंद करें"
        AppLanguage.ENGLISH -> "Close"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("home_history_sheet")
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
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
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_history_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = closeDesc,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryFilterChip(
                        label = when (language) {
                            AppLanguage.URDU -> "سب (${allItems.size})"
                            AppLanguage.HINDI -> "सभी (${allItems.size})"
                            AppLanguage.ENGLISH -> "All (${allItems.size})"
                        },
                        selected = selectedFilter == HistoryFilter.ALL,
                        onClick = { selectedFilter = HistoryFilter.ALL },
                        testTag = "home_history_filter_all"
                    )
                    HistoryFilterChip(
                        label = when (language) {
                            AppLanguage.URDU -> "چیٹس (${conversations.size})"
                            AppLanguage.HINDI -> "चैट (${conversations.size})"
                            AppLanguage.ENGLISH -> "Chats (${conversations.size})"
                        },
                        selected = selectedFilter == HistoryFilter.CHATS,
                        onClick = { selectedFilter = HistoryFilter.CHATS },
                        testTag = "home_history_filter_chats"
                    )
                    HistoryFilterChip(
                        label = when (language) {
                            AppLanguage.URDU -> "ٹاسکس (${tasks.size})"
                            AppLanguage.HINDI -> "टास्क (${tasks.size})"
                            AppLanguage.ENGLISH -> "Tasks (${tasks.size})"
                        },
                        selected = selectedFilter == HistoryFilter.TASKS,
                        onClick = { selectedFilter = HistoryFilter.TASKS },
                        testTag = "home_history_filter_tasks"
                    )
                    val logCount = auditLogs.size + telemetryLogs.size + debugLogs.size
                    HistoryFilterChip(
                        label = when (language) {
                            AppLanguage.URDU -> "لاگز ($logCount)"
                            AppLanguage.HINDI -> "लॉग्स ($logCount)"
                            AppLanguage.ENGLISH -> "Logs ($logCount)"
                        },
                        selected = selectedFilter == HistoryFilter.LOGS,
                        onClick = { selectedFilter = HistoryFilter.LOGS },
                        testTag = "home_history_filter_logs"
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (filteredItems.isEmpty()) {
                    HistoryEmptyState(
                        filter = selectedFilter,
                        language = language
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 420.dp)
                            .testTag("home_history_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(filteredItems, key = { it.key }) { item ->
                            val onItemClick: (() -> Unit)? = when (item.kind) {
                                HistoryItemKind.CHAT -> {
                                    {
                                        onDismiss()
                                        onOpenChat()
                                    }
                                }
                                HistoryItemKind.TASK, HistoryItemKind.AUDIT -> {
                                    {
                                        onDismiss()
                                        onOpenTasks()
                                    }
                                }
                                HistoryItemKind.TELEMETRY, HistoryItemKind.DEBUG -> null
                            }
                            HistoryTimelineRow(
                                item = item,
                                onClick = onItemClick
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun HistoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, maxLines = 1, softWrap = false) },
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    )
}

@Composable
private fun HistoryEmptyState(
    filter: HistoryFilter,
    language: AppLanguage
) {
    val message = when (filter) {
        HistoryFilter.CHATS -> when (language) {
            AppLanguage.URDU -> "ابھی کوئی چیٹ ہسٹری موجود نہیں ہے۔"
            AppLanguage.HINDI -> "अभी कोई चैट इतिहास उपलब्ध नहीं है।"
            AppLanguage.ENGLISH -> "No chat history yet."
        }
        HistoryFilter.TASKS -> when (language) {
            AppLanguage.URDU -> "ابھی کوئی ٹاسک ہسٹری موجود نہیں ہے۔"
            AppLanguage.HINDI -> "अभी कोई टास्क इतिहास उपलब्ध नहीं है।"
            AppLanguage.ENGLISH -> "No task history yet."
        }
        HistoryFilter.LOGS -> when (language) {
            AppLanguage.URDU -> "ابھی کوئی سرگرمی لاگ موجود نہیں ہے۔"
            AppLanguage.HINDI -> "अभी कोई गतिविधि लॉग उपलब्ध नहीं है।"
            AppLanguage.ENGLISH -> "No activity logs recorded yet."
        }
        HistoryFilter.ALL -> when (language) {
            AppLanguage.URDU -> "ابھی تک کوئی ہسٹری ریکارڈ نہیں ہوئی۔"
            AppLanguage.HINDI -> "अभी तक कोई इतिहास रिकॉर्ड नहीं हुआ है।"
            AppLanguage.ENGLISH -> "No history recorded yet."
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp)
            .testTag("home_history_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HistoryTimelineRow(
    item: UnifiedHistoryItem,
    onClick: (() -> Unit)?
) {
    val timeText = remember(item.timestampMs) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(item.timestampMs))
    }
    val icon: ImageVector = when (item.kind) {
        HistoryItemKind.CHAT -> Icons.Outlined.ChatBubbleOutline
        HistoryItemKind.TASK -> Icons.Outlined.AutoAwesome
        HistoryItemKind.AUDIT -> Icons.Outlined.Shield
        HistoryItemKind.TELEMETRY, HistoryItemKind.DEBUG -> Icons.Outlined.Terminal
    }
    val badgeBg = when {
        item.isError -> MaterialTheme.colorScheme.errorContainer
        item.isActive -> MaterialTheme.colorScheme.primaryContainer
        item.kind == HistoryItemKind.CHAT -> MaterialTheme.colorScheme.secondaryContainer
        item.kind == HistoryItemKind.AUDIT -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when {
        item.isError -> MaterialTheme.colorScheme.onErrorContainer
        item.isActive -> MaterialTheme.colorScheme.onPrimaryContainer
        item.kind == HistoryItemKind.CHAT -> MaterialTheme.colorScheme.onSecondaryContainer
        item.kind == HistoryItemKind.AUDIT -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val baseModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    val rowModifier = if (onClick != null) {
        baseModifier.clickable(onClick = onClick)
    } else {
        baseModifier
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = rowModifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(badgeBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier
                            .background(badgeBg, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = if (item.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun buildUnifiedHistoryItems(
    conversations: List<ConversationEntity>,
    tasks: List<AgentTaskEntity>,
    auditLogs: List<AuditLogEntity>,
    telemetryLogs: List<TelemetryLogEntry>,
    debugLogs: List<DebugLogEntry>,
    language: AppLanguage
): List<UnifiedHistoryItem> {
    val chatBadge = when (language) {
        AppLanguage.URDU -> "چیٹ"
        AppLanguage.HINDI -> "चैट"
        AppLanguage.ENGLISH -> "Chat"
    }
    val taskBadge = when (language) {
        AppLanguage.URDU -> "ٹاسک"
        AppLanguage.HINDI -> "टास्क"
        AppLanguage.ENGLISH -> "Task"
    }
    val items = ArrayList<UnifiedHistoryItem>(
        conversations.size + tasks.size + auditLogs.size + telemetryLogs.size + debugLogs.size
    )

    conversations.forEach { convo ->
        items.add(
            UnifiedHistoryItem(
                key = "chat_${convo.id}",
                kind = HistoryItemKind.CHAT,
                title = convo.title.ifBlank { chatBadge },
                subtitle = when (language) {
                    AppLanguage.URDU -> "چیٹ کھولنے کے لیے ٹیپ کریں"
                    AppLanguage.HINDI -> "चैट खोलने के लिए टैप करें"
                    AppLanguage.ENGLISH -> "Tap to open chat"
                },
                badgeLabel = chatBadge,
                timestampMs = convo.updatedAtMs
            )
        )
    }

    tasks.forEach { task ->
        val isActive = task.status == TaskStatus.RUNNING.name || task.status == TaskStatus.WAITING_APPROVAL.name
        val isError = task.status == TaskStatus.FAILED.name
        items.add(
            UnifiedHistoryItem(
                key = "task_${task.id}",
                kind = HistoryItemKind.TASK,
                title = task.goal,
                subtitle = "${task.source} · ${task.stepsUsed}/${task.maxSteps} · ${task.status}",
                badgeLabel = taskBadge,
                timestampMs = task.updatedAtMs,
                isError = isError,
                isActive = isActive
            )
        )
    }

    auditLogs.forEach { audit ->
        val isError = audit.decision == "FAILED" ||
            audit.decision == "REJECTED" ||
            audit.decision == "BLOCKED_SENSITIVE"
        items.add(
            UnifiedHistoryItem(
                key = "audit_${audit.id}",
                kind = HistoryItemKind.AUDIT,
                title = "${audit.toolName}: ${audit.targetSummary}",
                subtitle = audit.redactedResult.ifBlank { audit.riskTier },
                badgeLabel = audit.decision,
                timestampMs = audit.createdAtMs,
                isError = isError
            )
        )
    }

    telemetryLogs.forEachIndexed { idx, entry ->
        val isError = entry.level.equals("ERROR", ignoreCase = true) ||
            entry.level.equals("WARN", ignoreCase = true)
        items.add(
            UnifiedHistoryItem(
                key = "tel_${entry.timestampMs}_$idx",
                kind = HistoryItemKind.TELEMETRY,
                title = entry.message,
                subtitle = entry.component,
                badgeLabel = entry.level,
                timestampMs = entry.timestampMs,
                isError = isError
            )
        )
    }

    debugLogs.forEach { entry ->
        items.add(
            UnifiedHistoryItem(
                key = "dbg_${entry.id}",
                kind = HistoryItemKind.DEBUG,
                title = entry.message,
                subtitle = entry.tag,
                badgeLabel = entry.category.name,
                timestampMs = entry.timestampMs,
                isError = entry.isError
            )
        )
    }

    return items.sortedByDescending { it.timestampMs }
}
