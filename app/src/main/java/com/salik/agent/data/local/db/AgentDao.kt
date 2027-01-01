package com.salik.agent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AgentDao {
    @Query("SELECT * FROM agent_tasks ORDER BY updatedAtMs DESC")
    fun observeTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTask(taskId: String): AgentTaskEntity?

    @Query("SELECT * FROM agent_tasks WHERE status = 'RUNNING' ORDER BY updatedAtMs DESC")
    suspend fun getRunningTasks(): List<AgentTaskEntity>

    @Upsert
    suspend fun upsertTask(task: AgentTaskEntity)

    @Query("DELETE FROM agent_tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: String)

    @Query("SELECT * FROM agent_steps WHERE taskId = :taskId ORDER BY stepIndex ASC, createdAtMs ASC")
    fun observeStepsForTask(taskId: String): Flow<List<AgentStepEntity>>

    @Query("SELECT * FROM agent_steps ORDER BY createdAtMs ASC")
    fun observeAllSteps(): Flow<List<AgentStepEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: AgentStepEntity)

    @Query("SELECT * FROM approval_requests WHERE status = 'PENDING' ORDER BY createdAtMs DESC")
    fun observePendingApprovals(): Flow<List<ApprovalRequestEntity>>

    @Query("SELECT * FROM approval_requests WHERE id = :approvalId LIMIT 1")
    suspend fun getApproval(approvalId: String): ApprovalRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApproval(approval: ApprovalRequestEntity)

    @Query("UPDATE approval_requests SET status = :status, decidedAtMs = :decidedAtMs WHERE id = :approvalId AND status = 'PENDING'")
    suspend fun decideApproval(approvalId: String, status: String, decidedAtMs: Long): Int

    @Query("UPDATE approval_requests SET status = 'EXPIRED', decidedAtMs = :decidedAtMs WHERE id = :approvalId AND status = 'PENDING'")
    suspend fun expireApproval(approvalId: String, decidedAtMs: Long): Int

    @Query("UPDATE approval_requests SET status = 'CANCELLED', decidedAtMs = :decidedAtMs WHERE taskId = :taskId AND status = 'PENDING'")
    suspend fun cancelPendingApprovalsForTask(taskId: String, decidedAtMs: Long): Int

    @Query("UPDATE approval_requests SET status = 'CANCELLED', decidedAtMs = :decidedAtMs WHERE status = 'PENDING'")
    suspend fun cancelAllPendingApprovals(decidedAtMs: Long): Int

    @Query("SELECT * FROM agent_tasks WHERE status IN ('RUNNING', 'WAITING_APPROVAL') ORDER BY updatedAtMs DESC")
    suspend fun getActiveOrWaitingTasks(): List<AgentTaskEntity>

    @Query("SELECT * FROM audit_logs ORDER BY createdAtMs DESC LIMIT 250")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()
}
