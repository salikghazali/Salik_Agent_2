package com.salik.agent.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Strictly additive Room migration from v6 to v7 creating the 21 Blueprint tables
 * without altering or dropping any existing v1-v6 table.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `users` (
                `id` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `projects` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bp_conversations` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bp_conversations_projectId` ON `bp_conversations` (`projectId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bp_messages` (
                `id` TEXT NOT NULL,
                `conversationId` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `contentHash` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`conversationId`) REFERENCES `bp_conversations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_bp_messages_conversationId` ON `bp_messages` (`conversationId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `attachments` (
                `id` TEXT NOT NULL,
                `messageId` TEXT NOT NULL,
                `uri` TEXT NOT NULL,
                `mimeType` TEXT NOT NULL,
                `sizeBytes` INTEGER NOT NULL,
                `sha256` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_messageId` ON `attachments` (`messageId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tasks` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `recoveryToken` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_projectId` ON `tasks` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_status` ON `tasks` (`status`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_steps` (
                `id` TEXT NOT NULL,
                `taskId` TEXT NOT NULL,
                `stepOrder` INTEGER NOT NULL,
                `title` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `verifiedAt` INTEGER,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_steps_taskId` ON `task_steps` (`taskId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `approvals` (
                `id` TEXT NOT NULL,
                `taskId` TEXT NOT NULL,
                `stepId` TEXT NOT NULL,
                `payloadHash` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_approvals_taskId` ON `approvals` (`taskId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_approvals_stepId` ON `approvals` (`stepId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tool_executions` (
                `id` TEXT NOT NULL,
                `taskId` TEXT NOT NULL,
                `toolName` TEXT NOT NULL,
                `idempotencyKey` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `startedAt` INTEGER NOT NULL,
                `finishedAt` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tool_executions_taskId` ON `tool_executions` (`taskId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `agents` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `role` TEXT NOT NULL,
                `isActive` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `agent_runs` (
                `id` TEXT NOT NULL,
                `agentId` TEXT NOT NULL,
                `taskId` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `startedAt` INTEGER NOT NULL,
                `finishedAt` INTEGER,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_runs_agentId` ON `agent_runs` (`agentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_runs_taskId` ON `agent_runs` (`taskId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bp_skills` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `packageName` TEXT NOT NULL,
                `enabled` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `skill_permissions` (
                `id` TEXT NOT NULL,
                `skillId` TEXT NOT NULL,
                `permission` TEXT NOT NULL,
                `granted` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_skill_permissions_skillId` ON `skill_permissions` (`skillId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `memories` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `key` TEXT NOT NULL,
                `value` TEXT NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_memories_projectId` ON `memories` (`projectId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `workspace_files` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `relativePath` TEXT NOT NULL,
                `mimeType` TEXT NOT NULL,
                `version` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_workspace_files_projectId` ON `workspace_files` (`projectId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `artifact_versions` (
                `id` TEXT NOT NULL,
                `fileId` TEXT NOT NULL,
                `versionNumber` INTEGER NOT NULL,
                `checksum` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_artifact_versions_fileId` ON `artifact_versions` (`fileId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `automations` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `cronOrInterval` TEXT NOT NULL,
                `enabled` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `automation_runs` (
                `id` TEXT NOT NULL,
                `automationId` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `ranAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_automation_runs_automationId` ON `automation_runs` (`automationId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `evidence` (
                `id` TEXT NOT NULL,
                `taskId` TEXT NOT NULL,
                `stepId` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `reference` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_evidence_taskId` ON `evidence` (`taskId`)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `audit_events` (
                `id` TEXT NOT NULL,
                `actor` TEXT NOT NULL,
                `action` TEXT NOT NULL,
                `metadataJson` TEXT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `usage_metrics` (
                `id` TEXT NOT NULL,
                `provider` TEXT NOT NULL,
                `model` TEXT NOT NULL,
                `promptTokens` INTEGER NOT NULL,
                `completionTokens` INTEGER NOT NULL,
                `latencyMs` INTEGER NOT NULL,
                `timestamp` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
    }
}
