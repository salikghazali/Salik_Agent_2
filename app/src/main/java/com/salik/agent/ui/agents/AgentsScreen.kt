package com.salik.agent.ui.agents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.core.agent.SkillCatalog
import com.salik.agent.data.local.db.AgentProfileEntity
import com.salik.agent.data.local.db.WorkspaceRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.agent.AgentOnboardingCard
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.components.LtrMonoText
import com.salik.agent.ui.i18n.LocalSalikStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentsScreen(
    viewModel: AgentsViewModel,
    onOpenSettings: () -> Unit,
    language: AppLanguage = AppLanguage.ENGLISH,
    onRunExample: (String) -> Unit = {}
) {
    val strings = LocalSalikStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAddAgent by remember { mutableStateOf(false) }
    var showAddMemory by remember { mutableStateOf(false) }
    var showAddSkill by remember { mutableStateOf(false) }
    var showSkillCatalog by remember { mutableStateOf(false) }
    var selectedMemoryCategory by remember { mutableStateOf("All") }
    var runAgentTarget by remember { mutableStateOf<AgentProfileEntity?>(null) }

    val importSkillLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                viewModel.importSkillMarkdown(text, uri.lastPathSegment ?: "skill.md")
            }
        }
    }

    val exportMemoryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportApprovedMemoryJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.tab == AgentsTab.AGENTS,
                    onClick = { viewModel.selectTab(AgentsTab.AGENTS) },
                    label = { Text(strings.agentsTabAgents) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("agents_tab_agents")
                )
                FilterChip(
                    selected = state.tab == AgentsTab.MEMORY,
                    onClick = { viewModel.selectTab(AgentsTab.MEMORY) },
                    label = { Text(strings.agentsTabMemory) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("agents_tab_memory")
                )
                FilterChip(
                    selected = state.tab == AgentsTab.SKILLS,
                    onClick = { viewModel.selectTab(AgentsTab.SKILLS) },
                    label = { Text(strings.agentsTabSkills) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("agents_tab_skills")
                )
            }

            when (state.tab) {
                AgentsTab.AGENTS -> {
                    Button(
                        onClick = { showAddAgent = true },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("add_agent_button")
                    ) { Text(strings.agentsAddAgent) }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        // >>>>>>>>>> CHANGE_START: Show Agent onboarding examples >>>>>>>>>>
                        item(key = "agent_onboarding_card") {
                            AgentOnboardingCard(
                                language = language,
                                onRunExample = onRunExample
                            )
                        }
                        // <<<<<<<<<< CHANGE_END <<<<<<<<<<
                        items(state.agents, key = { it.id }) { agent ->
                            val tools = WorkspaceRepository.parseStringList(agent.allowedToolsJson)
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(agent.name, style = MaterialTheme.typography.titleSmall)
                                    Text(agent.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    LtrMonoText(text = tools.joinToString(", "), color = MaterialTheme.colorScheme.primary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { runAgentTarget = agent },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Outlined.PlayArrow, contentDescription = null)
                                            Text("Run")
                                        }
                                        IconButton(onClick = { viewModel.deleteAgent(agent.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.actionDelete)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                AgentsTab.MEMORY -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showAddMemory = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("add_memory_button")
                        ) { Text(strings.agentsAddMemory) }
                        OutlinedButton(
                            onClick = { exportMemoryLauncher.launch("salik_memory.json") },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("export_memory_button")
                        ) { Text(strings.agentsExportMemory) }
                    }

                    val defaultCategories = listOf("preference", "fact", "task", "person", "general")
                    val dynamicCategories = state.memories.map { it.category.trim() }.filter { it.isNotEmpty() }
                    val categories = remember(dynamicCategories) {
                        listOf("All") + (defaultCategories + dynamicCategories).distinct()
                    }
                    val filteredMemories = remember(state.memories, selectedMemoryCategory) {
                        if (selectedMemoryCategory == "All") state.memories
                        else state.memories.filter { it.category.equals(selectedMemoryCategory, ignoreCase = true) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedMemoryCategory == cat,
                                onClick = { selectedMemoryCategory = cat },
                                label = { Text(cat) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("memory_filter_$cat")
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(filteredMemories, key = { it.id }) { fact ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (fact.approved) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = "${fact.category} · ${if (fact.approved) strings.agentsApprovedLabel else strings.agentsPendingApproval}",
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                        Text(fact.content, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (!fact.approved) {
                                        IconButton(onClick = { viewModel.setMemoryApproved(fact.id, true) }) {
                                            Icon(Icons.Outlined.Check, contentDescription = strings.tasksApproveButton)
                                        }
                                    }
                                    IconButton(onClick = { viewModel.deleteMemory(fact.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.actionDelete)
                                    }
                                }
                            }
                        }
                    }
                }

                AgentsTab.SKILLS -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { showAddSkill = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("add_skill_button")
                        ) { Text(strings.agentsAddSkill) }
                        OutlinedButton(
                            onClick = { showSkillCatalog = true },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("browse_skill_catalog_button")
                        ) { Text("Browse Catalog") }
                        OutlinedButton(
                            onClick = { importSkillLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*")) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("import_skill_md_button")
                        ) { Text(strings.agentsImportMarkdown) }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(state.skills, key = { it.id }) { skill ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(skill.name, style = MaterialTheme.typography.titleSmall)
                                        if (skill.description.isNotBlank()) {
                                            Text(skill.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        LtrMonoText(
                                            text = WorkspaceRepository.parseStringList(skill.allowedToolsJson).joinToString(", "),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteSkill(skill.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = strings.actionDelete)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddAgent) {
        var name by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("") }
        var prompt by remember { mutableStateOf("") }
        val picked = remember { mutableStateListOf("read_screen", "get_device_status") }
        AlertDialog(
            onDismissRequest = { showAddAgent = false },
            title = { Text(strings.agentsAddAgent) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, singleLine = true)
                    OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Instructions") }, maxLines = 3)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.availableToolNames.take(10).forEach { toolName ->
                            val selected = toolName in picked
                            FilterChip(
                                selected = selected,
                                onClick = { if (selected) picked.remove(toolName) else picked.add(toolName) },
                                label = { Text(toolName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveAgent(name, role, prompt, picked.toList(), emptyList())
                        showAddAgent = false
                    },
                    enabled = name.isNotBlank() && picked.isNotEmpty()
                ) { Text(strings.actionSave) }
            },
            dismissButton = { TextButton(onClick = { showAddAgent = false }) { Text(strings.actionCancel) } }
        )
    }

    if (showAddMemory) {
        var content by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("preference") }
        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text(strings.agentsAddMemory) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Fact") }, maxLines = 4)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addMemory(content, category)
                        showAddMemory = false
                    },
                    enabled = content.isNotBlank()
                ) { Text(strings.actionSave) }
            },
            dismissButton = { TextButton(onClick = { showAddMemory = false }) { Text(strings.actionCancel) } }
        )
    }

    if (showAddSkill) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var instructions by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSkill = false },
            title = { Text(strings.agentsAddSkill) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                    OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Instructions") }, maxLines = 4)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSkill(name, desc, instructions, emptyList())
                        showAddSkill = false
                    },
                    enabled = name.isNotBlank()
                ) { Text(strings.actionSave) }
            },
            dismissButton = { TextButton(onClick = { showAddSkill = false }) { Text(strings.actionCancel) } }
        )
    }

    if (showSkillCatalog) {
        val installedNames = state.skills.map { it.name.lowercase() }.toSet()
        AlertDialog(
            onDismissRequest = { showSkillCatalog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Curated Skill Catalog") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Review each skill's exact requested tools before granting consent and installing locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SkillCatalog.templates.forEach { tpl ->
                        val alreadyInstalled = tpl.name.lowercase() in installedNames
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(tpl.name, style = MaterialTheme.typography.titleSmall)
                                Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LtrMonoText(
                                    text = "Tools: ${tpl.allowedTools.joinToString(", ")}",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = {
                                        viewModel.saveSkill(
                                            name = tpl.name,
                                            description = tpl.description,
                                            instructions = tpl.instructions,
                                            tools = tpl.allowedTools
                                        )
                                    },
                                    enabled = !alreadyInstalled,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("install_skill_${tpl.id}")
                                ) {
                                    Text(if (alreadyInstalled) "Installed" else "Install & Consent")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showSkillCatalog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text(strings.actionCancel) }
            }
        )
    }

    runAgentTarget?.let { target ->
        var goal by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { runAgentTarget = null },
            title = { Text("Run ${target.name}") },
            text = {
                OutlinedTextField(value = goal, onValueChange = { goal = it }, label = { Text("Goal") }, maxLines = 3)
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.runAgent(target, goal)
                        runAgentTarget = null
                    },
                    enabled = goal.isNotBlank()
                ) { Text(strings.tasksRunButton) }
            },
            dismissButton = { TextButton(onClick = { runAgentTarget = null }) { Text(strings.actionCancel) } }
        )
    }
}
