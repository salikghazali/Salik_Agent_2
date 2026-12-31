package com.salik.agent.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val goal: String,
    val source: String, // "chat", "live", "task_ui", "schedule", "telegram"
    val status: String, // RUNNING, WAITING_APPROVAL, FAILED, DONE_UNVERIFIED, VERIFIED
    val stepsUsed: Int = 0,
    val maxSteps: Int = 12,
    val maxTimeMs: Long = 180_000L,
    val maxTokens: Int = 32_000,
    val tokensUsed: Int = 0,
    val startedAtMs: Long,
    val updatedAtMs: Long,
    val finalSummary: String = "",
    val lastError: String? = null,
    val transcriptJson: String = "[]"
)

@Entity(
    tableName = "agent_steps",
    foreignKeys = [
        ForeignKey(
            entity = AgentTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class AgentStepEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val stepIndex: Int,
    val phase: String, // PLAN, TOOL_CALL, TOOL_RESULT, APPROVAL, VERIFY, FINAL
    val toolName: String = "",
    val inputSummary: String = "",
    val outputSummary: String = "",
    val status: String, // RUNNING, WAITING_APPROVAL, FAILED, DONE_UNVERIFIED, VERIFIED
    val createdAtMs: Long
)

@Entity(
    tableName = "approval_requests",
    foreignKeys = [
        ForeignKey(
            entity = AgentTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["taskId"])]
)
data class ApprovalRequestEntity(
    @PrimaryKey val id: String,
    val taskId: String,
    val toolName: String,
    val riskTier: String,
    val targetSummary: String,
    val exactContent: String,
    val argsJson: String,
    val status: String, // PENDING, APPROVED, REJECTED
    val createdAtMs: Long,
    val decidedAtMs: Long? = null
)

@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["createdAtMs"])]
)
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val taskId: String?,
    val toolName: String,
    val riskTier: String,
    val decision: String, // AUTO_ALLOWED, APPROVED, REJECTED, BLOCKED_SENSITIVE, FAILED
    val targetSummary: String,
    val redactedArgs: String,
    val redactedResult: String,
    val createdAtMs: Long
)
