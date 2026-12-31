package com.salik.agent.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.AgentStepEntity
import com.salik.agent.data.local.db.AgentTaskEntity
import com.salik.agent.data.local.db.ApprovalRequestEntity
import com.salik.agent.data.local.db.AuditLogEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TasksTab {
    TIMELINE,
    AUDIT_LOG
}

data class TasksUiState(
    val tasks: List<AgentTaskEntity> = emptyList(),
    val stepsByTask: Map<String, List<AgentStepEntity>> = emptyMap(),
    val pendingApprovals: List<ApprovalRequestEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val isAnyTaskRunning: Boolean = false,
    val hasActiveGeminiKey: Boolean = false,
    val selectedTab: TasksTab = TasksTab.TIMELINE,
    val expandedTaskIds: Set<String> = emptySet(),
    val goalDraft: String = ""
)

class TasksViewModel(
    private val agentRuntime: AgentRuntime,
    private val agentRepository: AgentRepository,
    keyVaultRepository: KeyVaultRepository
) : ViewModel() {

    private val selectedTab = MutableStateFlow(TasksTab.TIMELINE)
    private val expandedTaskIds = MutableStateFlow<Set<String>>(emptySet())
    private val goalDraft = MutableStateFlow("")

    val uiState: StateFlow<TasksUiState> = combine(
        combine(
            agentRepository.tasksFlow,
            agentRepository.allStepsFlow,
            agentRepository.pendingApprovalsFlow,
            agentRepository.auditLogsFlow
        ) { tasks, steps, approvals, audits ->
            Quad(tasks, steps.groupBy { it.taskId }, approvals, audits)
        },
        combine(
            agentRuntime.isAnyTaskRunning,
            keyVaultRepository.vaultFlow,
            selectedTab,
            expandedTaskIds,
            goalDraft
        ) { running, vault, tab, expanded, draft ->
            UiControls(
                isRunning = running,
                hasActiveKey = vault.activeGeminiKeyCount > 0,
                tab = tab,
                expandedIds = expanded,
                draft = draft
            )
        }
    ) { db, ui ->
        TasksUiState(
            tasks = db.tasks,
            stepsByTask = db.stepsByTask,
            pendingApprovals = db.approvals,
            auditLogs = db.audits,
            isAnyTaskRunning = ui.isRunning,
            hasActiveGeminiKey = ui.hasActiveKey,
            selectedTab = ui.tab,
            expandedTaskIds = ui.expandedIds,
            goalDraft = ui.draft
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasksUiState()
    )

    fun onGoalChange(text: String) {
        goalDraft.value = text
    }

    fun selectTab(tab: TasksTab) {
        selectedTab.value = tab
    }

    fun toggleTaskExpanded(taskId: String) {
        val current = expandedTaskIds.value
        expandedTaskIds.value = if (taskId in current) current - taskId else current + taskId
    }

    fun submitGoal() {
        val goal = goalDraft.value.trim()
        if (goal.isEmpty()) return
        val taskId = agentRuntime.startTask(goal = goal, source = "task_ui")
        goalDraft.value = ""
        expandedTaskIds.value = expandedTaskIds.value + taskId
        selectedTab.value = TasksTab.TIMELINE
    }

    fun stopAll() {
        agentRuntime.cancelAllJobs()
    }

    fun resumeTask(taskId: String) {
        agentRuntime.resumeTask(taskId)
        expandedTaskIds.value = expandedTaskIds.value + taskId
    }

    fun resolveApproval(approvalId: String, approved: Boolean) {
        agentRuntime.resolveApproval(approvalId, approved)
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            agentRepository.deleteTask(taskId)
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch {
            agentRepository.clearAuditLogs()
        }
    }

    private data class Quad(
        val tasks: List<AgentTaskEntity>,
        val stepsByTask: Map<String, List<AgentStepEntity>>,
        val approvals: List<ApprovalRequestEntity>,
        val audits: List<AuditLogEntity>
    )

    private data class UiControls(
        val isRunning: Boolean,
        val hasActiveKey: Boolean,
        val tab: TasksTab,
        val expandedIds: Set<String>,
        val draft: String
    )

    class Factory(
        private val agentRuntime: AgentRuntime,
        private val agentRepository: AgentRepository,
        private val keyVaultRepository: KeyVaultRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TasksViewModel(agentRuntime, agentRepository, keyVaultRepository) as T
        }
    }
}
