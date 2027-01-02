package com.salik.agent.ui.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.data.local.db.VoiceCommandHistoryEntity
import com.salik.agent.data.local.db.VoiceCommandHistoryRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * Searchable Room-backed history card displaying past voice commands and agent execution results.
 */
@Composable
fun VoiceCommandHistoryCard(
    repository: VoiceCommandHistoryRepository,
    appLanguage: AppLanguage,
    onReplayCommand: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }

    val historyFlow = remember(repository, query) {
        repository.observeHistory(query = query, limit = 50)
    }
    val entries by historyFlow.collectAsStateWithLifecycle(emptyList())

    GlassCard(
        cornerRadius = 22.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_command_history_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = when (appLanguage) {
                            AppLanguage.URDU -> "وائس کمانڈ ہسٹری (Room)"
                            AppLanguage.HINDI -> "वॉइस कमांड इतिहास (Room)"
                            AppLanguage.ENGLISH -> "Voice Command History"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (entries.isNotEmpty() || query.isNotBlank()) {
                    TextButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("voice_history_clear_button")
                    ) {
                        Text(
                            text = when (appLanguage) {
                                AppLanguage.URDU -> "صاف کریں"
                                AppLanguage.HINDI -> "साफ़ करें"
                                AppLanguage.ENGLISH -> "Clear"
                            },
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                placeholder = {
                    Text(
                        text = when (appLanguage) {
                            AppLanguage.URDU -> "کمانڈ یا نتیجہ تلاش کریں..."
                            AppLanguage.HINDI -> "कमांड या परिणाम खोजें..."
                            AppLanguage.ENGLISH -> "Search commands or results..."
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_history_search_input")
            )

            if (entries.isEmpty()) {
                Text(
                    text = if (query.isBlank()) {
                        when (appLanguage) {
                            AppLanguage.URDU -> "ابھی کوئی وائس کمانڈ محفوظ نہیں ہوئی۔ بول کر کمانڈ دیں۔"
                            AppLanguage.HINDI -> "अभी कोई वॉइस कमांड सहेजा नहीं गया है।"
                            AppLanguage.ENGLISH -> "No voice commands recorded yet. Speak a command to save it here."
                        }
                    } else {
                        when (appLanguage) {
                            AppLanguage.URDU -> "کوئی ملتا جلتا نتیجہ نہیں ملا۔"
                            AppLanguage.HINDI -> "कोई मिलता परिणाम नहीं मिला।"
                            AppLanguage.ENGLISH -> "No matching voice commands found."
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .testTag("voice_history_empty_state")
                )
            } else {
                entries.take(12).forEach { entry ->
                    VoiceHistoryRow(
                        entry = entry,
                        onReplay = { onReplayCommand(entry.transcript) },
                        onDelete = { scope.launch { repository.deleteById(entry.id) } }
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = {
                Text(
                    when (appLanguage) {
                        AppLanguage.URDU -> "وائس ہسٹری حذف کریں؟"
                        AppLanguage.HINDI -> "वॉइस इतिहास हटाएँ?"
                        AppLanguage.ENGLISH -> "Clear voice history?"
                    }
                )
            },
            text = {
                Text(
                    when (appLanguage) {
                        AppLanguage.URDU -> "محفوظ کردہ تمام وائس کمانڈز اور نتائج لوکل ڈیٹا بیس سے حذف ہو جائیں گے۔"
                        AppLanguage.HINDI -> "सहेजे गए सभी वॉइस कमांड स्थानीय डेटाबेस से हट जाएँगे।"
                        AppLanguage.ENGLISH -> "All saved voice commands and execution results will be removed from the local database."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        scope.launch { repository.clearAll() }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(
                        when (appLanguage) {
                            AppLanguage.URDU -> "حذف کریں"
                            AppLanguage.HINDI -> "हटाएँ"
                            AppLanguage.ENGLISH -> "Clear All"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(
                        when (appLanguage) {
                            AppLanguage.URDU -> "منسوخ"
                            AppLanguage.HINDI -> "रद्द करें"
                            AppLanguage.ENGLISH -> "Cancel"
                        }
                    )
                }
            }
        )
    }
}

@Composable
private fun VoiceHistoryRow(
    entry: VoiceCommandHistoryEntity,
    onReplay: () -> Unit,
    onDelete: () -> Unit
) {
    val isRtl = entry.transcript.any { it in '\u0600'..'\u06FF' }
    val timestamp = remember(entry.createdAtMs) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(entry.createdAtMs))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voice_history_item_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (entry.succeeded) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                contentDescription = if (entry.succeeded) "Succeeded" else "Failed",
                tint = if (entry.succeeded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Text(
                        text = entry.transcript,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (entry.executionResult.isNotBlank()) {
                    Text(
                        text = entry.executionResult,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${entry.localeTag} · ${entry.intentType} · $timestamp",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onReplay) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Replay voice command"
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete voice command"
                )
            }
        }
    }
}
