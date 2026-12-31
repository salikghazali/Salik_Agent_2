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
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.salik.agent.data.local.db.WorkflowMacroEntity
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch

@Composable
fun WorkflowMacrosSection(
    onRunMacro: (String) -> Unit
) {
    val context = LocalContext.current
    val appGraph = (context.applicationContext as SalikApp).appGraph
    val scope = rememberCoroutineScope()
    val macros by appGraph.workflowMacroRepository.macrosFlow.collectAsStateWithLifecycle(emptyList())

    LaunchedEffect(Unit) {
        appGraph.workflowMacroRepository.ensureStarterMacrosSeeded()
    }

    var showEditor by remember { mutableStateOf(false) }
    var editingMacro by remember { mutableStateOf<WorkflowMacroEntity?>(null) }

    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "1-Tap Workflow Macros",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Run multi-step workflows with one tap or say the voice trigger phrase.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    editingMacro = null
                    showEditor = true
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workflow_add_button")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("New Workflow Macro", modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    macros.forEach { macro ->
        GlassCard(
            modifier = Modifier.fillMaxWidth().testTag("workflow_card_${macro.id}"),
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(macro.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        if (macro.voiceTrigger.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "Voice: \"${macro.voiceTrigger}\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Row {
                        IconButton(
                            onClick = {
                                editingMacro = macro
                                showEditor = true
                            },
                            modifier = Modifier.testTag("workflow_edit_${macro.id}")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit workflow", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                scope.launch { appGraph.workflowMacroRepository.deleteMacro(macro.id) }
                            },
                            modifier = Modifier.testTag("workflow_delete_${macro.id}")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete workflow",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (macro.description.isNotBlank()) {
                    Text(
                        text = macro.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { onRunMacro(macro.prompt) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workflow_run_${macro.id}")
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Run 1-Tap", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }

    if (showEditor) {
        val current = editingMacro
        var titleDraft by remember(current) { mutableStateOf(current?.title.orEmpty()) }
        var descDraft by remember(current) { mutableStateOf(current?.description.orEmpty()) }
        var promptDraft by remember(current) { mutableStateOf(current?.prompt.orEmpty()) }
        var triggerDraft by remember(current) { mutableStateOf(current?.voiceTrigger.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(if (current == null) "New Workflow Macro" else "Edit Workflow Macro") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it.take(60) },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("workflow_title_input")
                    )
                    OutlinedTextField(
                        value = descDraft,
                        onValueChange = { descDraft = it.take(160) },
                        label = { Text("Short description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("workflow_desc_input")
                    )
                    OutlinedTextField(
                        value = triggerDraft,
                        onValueChange = { triggerDraft = it.take(60) },
                        label = { Text("Voice trigger phrase") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("workflow_trigger_input")
                    )
                    OutlinedTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it.take(600) },
                        label = { Text("Workflow instructions") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("workflow_prompt_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanTitle = titleDraft.trim()
                        val cleanPrompt = promptDraft.trim()
                        if (cleanTitle.isNotEmpty() && cleanPrompt.isNotEmpty()) {
                            scope.launch {
                                appGraph.workflowMacroRepository.saveMacro(
                                    id = current?.id,
                                    title = cleanTitle,
                                    description = descDraft.trim(),
                                    prompt = cleanPrompt,
                                    voiceTrigger = triggerDraft.trim(),
                                    isBuiltIn = current?.isBuiltIn ?: false
                                )
                            }
                            showEditor = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("workflow_save_button")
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
