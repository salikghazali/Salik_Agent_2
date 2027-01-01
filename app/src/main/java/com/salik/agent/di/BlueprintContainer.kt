package com.salik.agent.di

import com.salik.agent.data.local.dao.ApprovalDao
import com.salik.agent.data.local.dao.AuditDao
import com.salik.agent.data.local.dao.BlueprintAuxDao
import com.salik.agent.data.local.dao.EvidenceDao
import com.salik.agent.data.local.dao.MemoryDao
import com.salik.agent.data.local.dao.TaskDao
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.domain.ai.AiProvider
import com.salik.agent.domain.ai.MultiProviderGateway
import com.salik.agent.domain.engine.PermissionMonitor
import com.salik.agent.domain.engine.SafeTaskOrchestrator
import com.salik.agent.domain.engine.TaskStateMachine
import com.salik.agent.feature.settings.SettingsValidatorRegistry

/**
 * Manual singleton DI container matching the project's existing AppGraph pattern
 * (avoids altering Gradle plugins/Application class to preserve all working code).
 */
class BlueprintContainer(
    database: SalikDatabase,
    providers: Map<String, AiProvider> = emptyMap()
) {
    val taskDao: TaskDao = database.bpTaskDao()
    val memoryDao: MemoryDao = database.bpMemoryDao()
    val evidenceDao: EvidenceDao = database.bpEvidenceDao()
    val approvalDao: ApprovalDao = database.bpApprovalDao()
    val auditDao: AuditDao = database.bpAuditDao()
    val auxDao: BlueprintAuxDao = database.bpAuxDao()

    val taskStateMachine: TaskStateMachine = TaskStateMachine()
    val validatorRegistry: SettingsValidatorRegistry = SettingsValidatorRegistry()
    val permissionMonitor: PermissionMonitor = PermissionMonitor()

    val safeTaskOrchestrator: SafeTaskOrchestrator = SafeTaskOrchestrator(
        saveApproval = { approvalDao.insert(it) },
        saveEvidence = { evidenceDao.insert(it) },
        updateTaskStatus = { taskId, status ->
            taskDao.updateStatus(taskId, status.name, System.currentTimeMillis())
        },
        invalidateApproval = { taskId, stepId, currentHash ->
            approvalDao.invalidateIfHashChanged(taskId, stepId, currentHash)
        }
    )

    val multiProviderGateway: MultiProviderGateway = MultiProviderGateway(
        providers = providers,
        retryHelper = { block -> safeTaskOrchestrator.retryWithBackoff(block = block) }
    )
}
