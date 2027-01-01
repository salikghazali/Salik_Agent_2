package com.salik.agent.data.local.db

import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.TaskStatus
import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class AgentRepository(
    private val agentDao: AgentDao
) {
    val tasksFlow: Flow<List<AgentTaskEntity>> = agentDao.observeTasks()
    val allStepsFlow: Flow<List<AgentStepEntity>> = agentDao.observeAllSteps()
    val pendingApprovalsFlow: Flow<List<ApprovalRequestEntity>> = agentDao.observePendingApprovals()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = agentDao.observeAuditLogs()

    suspend fun getTask(taskId: String): AgentTaskEntity? = agentDao.getTask(taskId)

    suspend fun getRunningTasks(): List<AgentTaskEntity> = agentDao.getRunningTasks()

    suspend fun upsertTask(task: AgentTaskEntity) {
        agentDao.upsertTask(task.copy(updatedAtMs = System.currentTimeMillis()))
    }

    suspend fun deleteTask(taskId: String) = agentDao.deleteTask(taskId)

    suspend fun recordStep(
        taskId: String,
        stepIndex: Int,
        phase: String,
        toolName: String,
        inputSummary: String,
        outputSummary: String,
        status: TaskStatus
    ) {
        agentDao.insertStep(
            AgentStepEntity(
                id = UUID.randomUUID().toString(),
                taskId = taskId,
                stepIndex = stepIndex,
                phase = phase,
                toolName = toolName,
                inputSummary = KeyMasker.redactSecrets(inputSummary).take(400),
                outputSummary = KeyMasker.redactSecrets(outputSummary).take(800),
                status = status.name,
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun createApprovalRequest(
        taskId: String,
        toolName: String,
        riskTier: RiskTier,
        targetSummary: String,
        exactContent: String,
        argsJson: String
    ): ApprovalRequestEntity {
        val entity = ApprovalRequestEntity(
            id = UUID.randomUUID().toString(),
            taskId = taskId,
            toolName = toolName,
            riskTier = riskTier.name,
            targetSummary = KeyMasker.redactSecrets(targetSummary).take(200),
            exactContent = KeyMasker.redactSecrets(exactContent).take(600),
            argsJson = argsJson,
            status = "PENDING",
            createdAtMs = System.currentTimeMillis()
        )
        agentDao.upsertApproval(entity)
        return entity
    }

    suspend fun getApproval(approvalId: String): ApprovalRequestEntity? =
        agentDao.getApproval(approvalId)

    suspend fun getActiveOrWaitingTasks(): List<AgentTaskEntity> = agentDao.getActiveOrWaitingTasks()

    suspend fun decideApproval(approvalId: String, approved: Boolean): Boolean {
        val updated = agentDao.decideApproval(
            approvalId = approvalId,
            status = if (approved) "APPROVED" else "REJECTED",
            decidedAtMs = System.currentTimeMillis()
        )
        return updated == 1
    }

    suspend fun expireApproval(approvalId: String): Boolean {
        return agentDao.expireApproval(
            approvalId = approvalId,
            decidedAtMs = System.currentTimeMillis()
        ) == 1
    }

    suspend fun cancelPendingApprovalsForTask(taskId: String): Int {
        return agentDao.cancelPendingApprovalsForTask(
            taskId = taskId,
            decidedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun cancelAllPendingApprovals(): Int {
        return agentDao.cancelAllPendingApprovals(decidedAtMs = System.currentTimeMillis())
    }

    suspend fun recordAudit(
        taskId: String?,
        toolName: String,
        riskTier: RiskTier,
        decision: String,
        targetSummary: String,
        rawArgs: String,
        rawResult: String
    ) {
        agentDao.insertAuditLog(
            AuditLogEntity(
                id = UUID.randomUUID().toString(),
                taskId = taskId,
                toolName = toolName,
                riskTier = riskTier.name,
                decision = decision,
                targetSummary = KeyMasker.redactSecrets(targetSummary).take(160),
                redactedArgs = KeyMasker.redactSecrets(rawArgs).take(400),
                redactedResult = KeyMasker.redactSecrets(rawResult).take(600),
                createdAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearAuditLogs() = agentDao.clearAuditLogs()
}
