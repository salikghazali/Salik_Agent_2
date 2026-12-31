package com.salik.agent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
    // Memory facts
    @Query("SELECT * FROM memory_facts ORDER BY approved ASC, updatedAtMs DESC")
    fun observeAllMemories(): Flow<List<MemoryFactEntity>>

    @Query("SELECT * FROM memory_facts WHERE approved = 1 ORDER BY updatedAtMs DESC")
    suspend fun getApprovedMemoriesOnce(): List<MemoryFactEntity>

    @Query("SELECT * FROM memory_facts ORDER BY updatedAtMs DESC")
    suspend fun getAllMemoriesOnce(): List<MemoryFactEntity>

    @Upsert
    suspend fun upsertMemory(fact: MemoryFactEntity)

    @Query("UPDATE memory_facts SET approved = :approved, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun setMemoryApproved(id: String, approved: Boolean, updatedAtMs: Long)

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteMemory(id: String)

    // Skills
    @Query("SELECT * FROM skills ORDER BY updatedAtMs DESC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY updatedAtMs DESC")
    suspend fun getSkillsOnce(): List<SkillEntity>

    @Upsert
    suspend fun upsertSkill(skill: SkillEntity)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkill(id: String)

    // Agent profiles
    @Query("SELECT * FROM agent_profiles ORDER BY updatedAtMs DESC")
    fun observeAgents(): Flow<List<AgentProfileEntity>>

    @Query("SELECT * FROM agent_profiles ORDER BY updatedAtMs DESC")
    suspend fun getAgentsOnce(): List<AgentProfileEntity>

    @Query("SELECT * FROM agent_profiles WHERE id = :id LIMIT 1")
    suspend fun getAgentById(id: String): AgentProfileEntity?

    @Query("SELECT * FROM agent_profiles WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getAgentByName(name: String): AgentProfileEntity?

    @Upsert
    suspend fun upsertAgent(agent: AgentProfileEntity)

    @Query("DELETE FROM agent_profiles WHERE id = :id")
    suspend fun deleteAgent(id: String)

    // Scheduled jobs & run history
    @Query("SELECT * FROM scheduled_jobs ORDER BY createdAtMs DESC")
    fun observeSchedules(): Flow<List<ScheduledJobEntity>>

    @Query("SELECT * FROM scheduled_jobs WHERE enabled = 1")
    suspend fun getEnabledSchedulesOnce(): List<ScheduledJobEntity>

    @Query("SELECT * FROM scheduled_jobs WHERE id = :id LIMIT 1")
    suspend fun getSchedule(id: String): ScheduledJobEntity?

    @Upsert
    suspend fun upsertSchedule(job: ScheduledJobEntity)

    @Query("DELETE FROM scheduled_jobs WHERE id = :id")
    suspend fun deleteSchedule(id: String)

    @Query("SELECT * FROM schedule_runs ORDER BY ranAtMs DESC LIMIT 100")
    fun observeScheduleRuns(): Flow<List<ScheduleRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduleRun(run: ScheduleRunEntity)

    @Query("SELECT * FROM memory_facts WHERE id = :id LIMIT 1")
    suspend fun getMemoryById(id: String): MemoryFactEntity?

    // Unlimited Custom Model Library
    @Query("SELECT * FROM custom_models ORDER BY createdAtMs DESC")
    fun observeCustomModels(): Flow<List<CustomModelEntity>>

    @Upsert
    suspend fun upsertCustomModel(model: CustomModelEntity)

    @Query("DELETE FROM custom_models WHERE id = :id")
    suspend fun deleteCustomModel(id: String)

    // 1-Tap Custom Workflow Macros
    @Query("SELECT * FROM workflow_macros ORDER BY isBuiltIn DESC, updatedAtMs DESC")
    fun observeWorkflowMacros(): Flow<List<WorkflowMacroEntity>>

    @Query("SELECT * FROM workflow_macros ORDER BY isBuiltIn DESC, updatedAtMs DESC")
    suspend fun getWorkflowMacrosOnce(): List<WorkflowMacroEntity>

    @Query("SELECT * FROM workflow_macros WHERE id = :id LIMIT 1")
    suspend fun getWorkflowMacroById(id: String): WorkflowMacroEntity?

    @Upsert
    suspend fun upsertWorkflowMacro(macro: WorkflowMacroEntity)

    @Query("DELETE FROM workflow_macros WHERE id = :id")
    suspend fun deleteWorkflowMacro(id: String)
}
