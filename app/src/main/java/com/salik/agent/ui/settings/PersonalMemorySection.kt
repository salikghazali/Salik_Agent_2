package com.salik.agent.ui.settings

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.salik.agent.data.local.db.MemoryFactEntity
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.StatusPill
import kotlinx.coroutines.launch

@Composable
fun PersonalMemorySection() {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()
    val memories by appGraph.memoryRepository.observeAll().collectAsStateWithLifecycle(emptyList())

    var showEditor by remember { mutableStateOf(false) }
    var editingFact by remember { mutableStateOf<MemoryFactEntity?>(null) }

    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Personal Memory",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Only relevant approved memories are injected into prompts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(
                text = "100% private on-device · ${memories.size} saved",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = Icons.Outlined.Lock
            )
            Button(
                onClick = {
                    editingFact = null
                    showEditor = true
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("memory_add_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Add Memory", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    if (memories.isEmpty()) {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Text(
                text = "No personal memories yet. Save preferences, routines, or facts here or ask Salik to remember something.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        memories.forEach { fact ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_card_${fact.id}"),
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = fact.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = fact.approved,
                                onCheckedChange = { approved ->
                                    scope.launch { appGraph.memoryRepository.setApproved(fact.id, approved) }
                                },
                                modifier = Modifier.testTag("memory_approve_${fact.id}")
                            )
                            IconButton(
                                onClick = {
                                    editingFact = fact
                                    showEditor = true
                                },
                                modifier = Modifier.testTag("memory_edit_${fact.id}")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit memory", modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = {
                                    scope.launch { appGraph.memoryRepository.deleteMemory(fact.id) }
                                },
                                modifier = Modifier.testTag("memory_delete_${fact.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete memory",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = fact.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (fact.approved) "Active · source: ${fact.source}" else "Paused (pending approval) · source: ${fact.source}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showEditor) {
        val current = editingFact
        var contentDraft by remember(current) { mutableStateOf(current?.content.orEmpty()) }
        var categoryDraft by remember(current) { mutableStateOf(current?.category ?: "personal") }
        AlertDialog(
            onDismissRequest = { showEditor = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (current == null) "Add Personal Memory" else "Edit Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = categoryDraft,
                        onValueChange = { categoryDraft = it.take(30) },
                        label = { Text("Category (personal, work, preference)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("memory_category_input")
                    )
                    OutlinedTextField(
                        value = contentDraft,
                        onValueChange = { contentDraft = it.take(400) },
                        label = { Text("Memory fact") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("memory_content_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = contentDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                if (current == null) {
                                    appGraph.memoryRepository.saveMemory(
                                        content = trimmed,
                                        category = categoryDraft.trim().ifEmpty { "personal" },
                                        approved = true,
                                        source = "owner"
                                    )
                                } else {
                                    appGraph.memoryRepository.updateMemory(
                                        id = current.id,
                                        content = trimmed,
                                        category = categoryDraft.trim().ifEmpty { "personal" },
                                        approved = current.approved
                                    )
                                }
                            }
                            showEditor = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("memory_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditor = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
