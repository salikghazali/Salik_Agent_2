package com.salik.agent.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.salik.agent.data.local.entity.ApprovalEntity
import com.salik.agent.data.local.entity.AuditEventEntity
import com.salik.agent.data.local.entity.EvidenceEntity
import com.salik.agent.data.local.entity.MemoryEntity
import com.salik.agent.data.local.entity.ProjectEntity
import com.salik.agent.data.local.entity.TaskEntity
import com.salik.agent.data.local.entity.TaskStepEntity
import com.salik.agent.data.local.entity.ToolExecutionEntity
import com.salik.agent.data.local.entity.UsageMetricEntity
import com.salik.agent.data.local.entity.WorkspaceFileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSteps(steps: List<TaskStepEntity>)

    @Query("SELECT * FROM tasks ORDER BY updatedAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY stepOrder ASC")
    fun observeStepsForTask(taskId: String): Flow<List<TaskStepEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTask(taskId: String): TaskEntity?

    @Query("SELECT COUNT(*) FROM task_steps WHERE taskId = :taskId AND status = 'VERIFIED'")
    suspend fun verifiedStepCount(taskId: String): Int

    @Query("SELECT COUNT(*) FROM task_steps WHERE taskId = :taskId")
    suspend fun totalStepCount(taskId: String): Int

    @Query("UPDATE tasks SET status = :status, updatedAt = :now WHERE id = :taskId")
    suspend fun updateStatus(taskId: String, status: String, now: Long)

    @Query("SELECT * FROM tasks WHERE status = 'RUNNING'")
    suspend fun findTasksForRecovery(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordToolExecution(execution: ToolExecutionEntity)
}

@Dao
interface MemoryDao {
    /**
     * Always scoped by projectId to prevent cross-project memory leaks.
     */
    @Query("SELECT * FROM memories WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun observeByProject(projectId: String): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE projectId = :projectId ORDER BY updatedAt DESC")
    suspend fun getByProject(projectId: String): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memory: MemoryEntity)
}

@Dao
interface EvidenceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(evidence: EvidenceEntity)

    @Query("SELECT COUNT(*) FROM evidence WHERE taskId = :taskId AND stepId = :stepId")
    suspend fun countForStep(taskId: String, stepId: String): Int

    @Query("SELECT * FROM evidence WHERE taskId = :taskId ORDER BY createdAt DESC")
    fun observeByTask(taskId: String): Flow<List<EvidenceEntity>>
}

@Dao
interface ApprovalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(approval: ApprovalEntity)

    @Query("SELECT * FROM approvals WHERE taskId = :taskId ORDER BY createdAt DESC")
    fun observeByTask(taskId: String): Flow<List<ApprovalEntity>>

    @Query("SELECT * FROM approvals WHERE id = :approvalId LIMIT 1")
    suspend fun getById(approvalId: String): ApprovalEntity?

    @Query("UPDATE approvals SET status = :status WHERE id = :approvalId AND status = 'PENDING'")
    suspend fun decideIfPending(approvalId: String, status: String): Int

    @Query("UPDATE approvals SET status = 'INVALIDATED' WHERE taskId = :taskId AND stepId = :stepId AND status = 'PENDING' AND payloadHash != :currentHash")
    suspend fun invalidateIfHashChanged(taskId: String, stepId: String, currentHash: String): Int
}

@Dao
interface AuditDao {
    @Insert
    suspend fun insert(event: AuditEventEntity)

    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC LIMIT 200")
    fun observeRecent(): Flow<List<AuditEventEntity>>
}

@Dao
interface BlueprintAuxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("SELECT * FROM projects ORDER BY createdAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkspaceFile(file: WorkspaceFileEntity)

    @Query("SELECT * FROM workspace_files WHERE projectId = :projectId")
    fun observeWorkspaceFiles(projectId: String): Flow<List<WorkspaceFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsageMetric(metric: UsageMetricEntity)

    @Query("SELECT * FROM usage_metrics ORDER BY timestamp DESC LIMIT 200")
    fun observeUsageMetrics(): Flow<List<UsageMetricEntity>>
}
