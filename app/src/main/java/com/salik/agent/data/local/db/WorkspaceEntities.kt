package com.salik.agent.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "memory_facts")
data class MemoryFactEntity(
    @PrimaryKey val id: String,
    val content: String,
    val category: String,
    val approved: Boolean,
    val source: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val instructions: String,
    val allowedToolsJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "agent_profiles")
data class AgentProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val systemPrompt: String,
    val allowedToolsJson: String,
    val skillIdsJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(tableName = "scheduled_jobs")
data class ScheduledJobEntity(
    @PrimaryKey val id: String,
    val title: String,
    val goal: String,
    val intervalMinutes: Long,
    val enabled: Boolean,
    val lastRunAtMs: Long?,
    val nextRunAtMs: Long?,
    val lastStatus: String,
    val createdAtMs: Long
)

@Entity(
    tableName = "schedule_runs",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledJobEntity::class,
            parentColumns = ["id"],
            childColumns = ["jobId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("jobId")]
)
data class ScheduleRunEntity(
    @PrimaryKey val id: String,
    val jobId: String,
    val taskId: String?,
    val status: String,
    val summary: String,
    val ranAtMs: Long
)

@Entity(tableName = "custom_models")
data class CustomModelEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val baseUrl: String,
    val modelId: String,
    val hasCustomKey: Boolean,
    val createdAtMs: Long
)

@Entity(tableName = "workflow_macros")
data class WorkflowMacroEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val prompt: String,
    val voiceTrigger: String,
    val isBuiltIn: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long
)
