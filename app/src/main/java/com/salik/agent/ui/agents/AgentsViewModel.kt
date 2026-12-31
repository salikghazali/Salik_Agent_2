package com.salik.agent.ui.agents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.data.local.db.AgentProfileEntity
import com.salik.agent.data.local.db.MemoryFactEntity
import com.salik.agent.data.local.db.SkillEntity
import com.salik.agent.data.local.db.WorkspaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AgentsTab { AGENTS, MEMORY, SKILLS }

data class AgentsUiState(
    val tab: AgentsTab = AgentsTab.AGENTS,
    val agents: List<AgentProfileEntity> = emptyList(),
    val memories: List<MemoryFactEntity> = emptyList(),
    val skills: List<SkillEntity> = emptyList(),
    val availableToolNames: List<String> = emptyList()
)

class AgentsViewModel(
    private val workspaceRepository: WorkspaceRepository,
    private val toolRegistry: ToolRegistry,
    private val agentRuntime: AgentRuntime
) : ViewModel() {

    private val selectedTab = MutableStateFlow(AgentsTab.AGENTS)

    val uiState: StateFlow<AgentsUiState> = combine(
        selectedTab,
        workspaceRepository.agentsFlow,
        workspaceRepository.memoriesFlow,
        workspaceRepository.skillsFlow
    ) { tab, agents, memories, skills ->
        AgentsUiState(
            tab = tab,
            agents = agents,
            memories = memories,
            skills = skills,
            availableToolNames = toolRegistry.listAll().map { it.name }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AgentsUiState(availableToolNames = toolRegistry.listAll().map { it.name })
    )

    fun selectTab(tab: AgentsTab) {
        selectedTab.value = tab
    }

    // Sub-agents
    fun saveAgent(name: String, role: String, systemPrompt: String, tools: List<String>, skillIds: List<String>) {
        if (name.isBlank() || tools.isEmpty()) return
        viewModelScope.launch {
            workspaceRepository.saveAgent(
                name = name,
                role = role.ifBlank { "Assistant" },
                systemPrompt = systemPrompt,
                allowedTools = tools,
                skillIds = skillIds
            )
        }
    }

    fun deleteAgent(id: String) {
        viewModelScope.launch { workspaceRepository.deleteAgent(id) }
    }

    fun runAgent(agent: AgentProfileEntity, goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isEmpty()) return
        val tools = WorkspaceRepository.parseStringList(agent.allowedToolsJson).toSet()
        if (tools.isEmpty()) return
        val fullGoal = "[Role: ${agent.role}]\n${agent.systemPrompt}\n\nGoal: $cleanGoal".trim()
        agentRuntime.startTask(
            goal = fullGoal,
            source = "agent:${agent.name}",
            allowedTools = tools
        )
    }

    // Memory
    fun addMemory(content: String, category: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            workspaceRepository.addOrUpdateMemory(
                content = content,
                category = category.ifBlank { "general" },
                approved = true,
                source = "owner"
            )
        }
    }

    fun setMemoryApproved(id: String, approved: Boolean) {
        viewModelScope.launch { workspaceRepository.approveMemory(id, approved) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { workspaceRepository.deleteMemory(id) }
    }

    suspend fun exportApprovedMemoryJson(): String =
        workspaceRepository.exportApprovedMemoriesJson()

    // Skills
    fun saveSkill(name: String, description: String, instructions: String, tools: List<String>) {
        if (name.isBlank()) return
        viewModelScope.launch {
            workspaceRepository.saveSkill(
                name = name,
                description = description,
                instructions = instructions,
                allowedTools = tools.ifEmpty { listOf("read_screen", "get_device_status") }
            )
        }
    }

    fun importSkillMarkdown(raw: String, fallbackName: String) {
        viewModelScope.launch {
            workspaceRepository.importSkillFromMarkdown(raw, fallbackName)
        }
    }

    fun deleteSkill(id: String) {
        viewModelScope.launch { workspaceRepository.deleteSkill(id) }
    }

    class Factory(
        private val workspaceRepository: WorkspaceRepository,
        private val toolRegistry: ToolRegistry,
        private val agentRuntime: AgentRuntime
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AgentsViewModel(workspaceRepository, toolRegistry, agentRuntime) as T
        }
    }
}
