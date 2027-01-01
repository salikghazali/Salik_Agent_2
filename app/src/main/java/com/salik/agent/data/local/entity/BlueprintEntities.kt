package com.salik.agent.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val createdAt: Long
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long
)

/**
 * Prefixed `bp_conversations` to stay strictly additive alongside legacy `conversations` (v1-v6).
 */
@Entity(
    tableName = "bp_conversations",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class BlueprintConversationEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val updatedAt: Long
)

/**
 * Prefixed `bp_messages` to stay strictly additive alongside legacy `messages` (v1-v6).
 */
@Entity(
    tableName = "bp_messages",
    foreignKeys = [
        ForeignKey(
            entity = BlueprintConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class BlueprintMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val contentHash: String,
    val timestamp: Long
)

@Entity(
    tableName = "attachments",
    indices = [Index("messageId")]
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val uri: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String
)

@Entity(
    tableName = "tasks",
    indices = [Index("projectId"), Index("status")]
)
data class TaskEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val recoveryToken: String? = null
)

@Entity(
    tableName = "task_steps",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class TaskStepEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val stepOrder: Int,
    val title: String,
    val status: String,
    val verifiedAt: Long? = null
)

@Entity(
    tableName = "approvals",
    indices = [Index("taskId"), Index("stepId")]
)
data class ApprovalEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val stepId: String,
    val payloadHash: String,
    val status: String,
    val createdAt: Long
)

@Entity(
    tableName = "tool_executions",
    indices = [Index("taskId")]
)
data class ToolExecutionEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val toolName: String,
    val idempotencyKey: String,
    val status: String,
    val startedAt: Long,
    val finishedAt: Long?
)

@Entity(tableName = "agents")
data class AgentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String,
    val isActive: Boolean
)

@Entity(
    tableName = "agent_runs",
    indices = [Index("agentId"), Index("taskId")]
)
data class AgentRunEntity(
    @PrimaryKey val id: String,
    val agentId: String,
    val taskId: String,
    val status: String,
    val startedAt: Long,
    val finishedAt: Long?
)

/**
 * Prefixed `bp_skills` to stay strictly additive alongside legacy `skills` (v3-v6).
 */
@Entity(tableName = "bp_skills")
data class BlueprintSkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val packageName: String,
    val enabled: Boolean
)

@Entity(
    tableName = "skill_permissions",
    indices = [Index("skillId")]
)
data class SkillPermissionEntity(
    @PrimaryKey val id: String,
    val skillId: String,
    val permission: String,
    val granted: Boolean,
    val updatedAt: Long
)

@Entity(
    tableName = "memories",
    indices = [Index("projectId")]
)
data class MemoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val key: String,
    val value: String,
    val updatedAt: Long
)

@Entity(
    tableName = "workspace_files",
    indices = [Index("projectId")]
)
data class WorkspaceFileEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val relativePath: String,
    val mimeType: String,
    val version: Int
)

@Entity(
    tableName = "artifact_versions",
    indices = [Index("fileId")]
)
data class ArtifactVersionEntity(
    @PrimaryKey val id: String,
    val fileId: String,
    val versionNumber: Int,
    val checksum: String,
    val createdAt: Long
)

@Entity(tableName = "automations")
data class AutomationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val cronOrInterval: String,
    val enabled: Boolean
)

@Entity(
    tableName = "automation_runs",
    indices = [Index("automationId")]
)
data class AutomationRunEntity(
    @PrimaryKey val id: String,
    val automationId: String,
    val status: String,
    val ranAt: Long
)

@Entity(
    tableName = "evidence",
    indices = [Index("taskId")]
)
data class EvidenceEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val stepId: String,
    val type: String,
    val reference: String,
    val createdAt: Long
)

@Entity(tableName = "audit_events")
data class AuditEventEntity(
    @PrimaryKey val id: String,
    val actor: String,
    val action: String,
    val metadataJson: String,
    val timestamp: Long
)

@Entity(tableName = "usage_metrics")
data class UsageMetricEntity(
    @PrimaryKey val id: String,
    val provider: String,
    val model: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val latencyMs: Long,
    val timestamp: Long
)
