package com.salik.agent.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

import com.salik.agent.data.local.dao.ApprovalDao
import com.salik.agent.data.local.dao.AuditDao
import com.salik.agent.data.local.dao.BlueprintAuxDao
import com.salik.agent.data.local.dao.EvidenceDao
import com.salik.agent.data.local.dao.MemoryDao
import com.salik.agent.data.local.dao.SmsDao
import com.salik.agent.data.local.dao.TaskDao
import com.salik.agent.data.local.entity.AgentEntity
import com.salik.agent.data.local.entity.AgentRunEntity
import com.salik.agent.data.local.entity.ApprovalEntity
import com.salik.agent.data.local.entity.ArtifactVersionEntity
import com.salik.agent.data.local.entity.AttachmentEntity
import com.salik.agent.data.local.entity.AuditEventEntity
import com.salik.agent.data.local.entity.AutomationEntity
import com.salik.agent.data.local.entity.AutomationRunEntity
import com.salik.agent.data.local.entity.BlueprintConversationEntity
import com.salik.agent.data.local.entity.BlueprintMessageEntity
import com.salik.agent.data.local.entity.BlueprintSkillEntity
import com.salik.agent.data.local.entity.EvidenceEntity
import com.salik.agent.data.local.entity.MemoryEntity
import com.salik.agent.data.local.entity.ProjectEntity
import com.salik.agent.data.local.entity.SkillPermissionEntity
import com.salik.agent.data.local.entity.SmsMessageEntity
import com.salik.agent.data.local.entity.TaskEntity
import com.salik.agent.data.local.entity.TaskStepEntity
import com.salik.agent.data.local.entity.ToolExecutionEntity
import com.salik.agent.data.local.entity.UsageMetricEntity
import com.salik.agent.data.local.entity.UserEntity
import com.salik.agent.data.local.entity.WorkspaceFileEntity

/**
 * Local SQLite database for Salik Agent.
 * Non-destructive migrations only: future schema changes must register explicit Migration objects.
 */
@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        AgentTaskEntity::class,
        AgentStepEntity::class,
        ApprovalRequestEntity::class,
        AuditLogEntity::class,
        MemoryFactEntity::class,
        SkillEntity::class,
        AgentProfileEntity::class,
        ScheduledJobEntity::class,
        ScheduleRunEntity::class,
        CustomModelEntity::class,
        WorkflowMacroEntity::class,
        TelegramMessageEntity::class,
        TelegramTaskEntity::class,
        // Additive Full Blueprint entities (v7)
        UserEntity::class,
        ProjectEntity::class,
        BlueprintConversationEntity::class,
        BlueprintMessageEntity::class,
        AttachmentEntity::class,
        TaskEntity::class,
        TaskStepEntity::class,
        ApprovalEntity::class,
        ToolExecutionEntity::class,
        AgentEntity::class,
        AgentRunEntity::class,
        BlueprintSkillEntity::class,
        SkillPermissionEntity::class,
        MemoryEntity::class,
        WorkspaceFileEntity::class,
        ArtifactVersionEntity::class,
        AutomationEntity::class,
        AutomationRunEntity::class,
        EvidenceEntity::class,
        AuditEventEntity::class,
        UsageMetricEntity::class,
        // Additive Voice Command History entity (v8)
        VoiceCommandHistoryEntity::class,
        // Additive Super SMS Intelligence entity (v9)
        SmsMessageEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class SalikDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun agentDao(): AgentDao
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun telegramDao(): TelegramDao
    abstract fun voiceCommandHistoryDao(): VoiceCommandHistoryDao
    abstract fun smsDao(): SmsDao

    // Additive Full Blueprint DAOs (v7)
    abstract fun bpTaskDao(): TaskDao
    abstract fun bpMemoryDao(): MemoryDao
    abstract fun bpEvidenceDao(): EvidenceDao
    abstract fun bpApprovalDao(): ApprovalDao
    abstract fun bpAuditDao(): AuditDao
    abstract fun bpAuxDao(): BlueprintAuxDao

    companion object {
        private const val DB_NAME = "salik_agent.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_tasks` (
                        `id` TEXT NOT NULL,
                        `goal` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `stepsUsed` INTEGER NOT NULL,
                        `maxSteps` INTEGER NOT NULL,
                        `maxTimeMs` INTEGER NOT NULL,
                        `maxTokens` INTEGER NOT NULL,
                        `tokensUsed` INTEGER NOT NULL,
                        `startedAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `finalSummary` TEXT NOT NULL,
                        `lastError` TEXT,
                        `transcriptJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_steps` (
                        `id` TEXT NOT NULL,
                        `taskId` TEXT NOT NULL,
                        `stepIndex` INTEGER NOT NULL,
                        `phase` TEXT NOT NULL,
                        `toolName` TEXT NOT NULL,
                        `inputSummary` TEXT NOT NULL,
                        `outputSummary` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`taskId`) REFERENCES `agent_tasks`(`id`) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_steps_taskId` ON `agent_steps` (`taskId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `approval_requests` (
                        `id` TEXT NOT NULL,
                        `taskId` TEXT NOT NULL,
                        `toolName` TEXT NOT NULL,
                        `riskTier` TEXT NOT NULL,
                        `targetSummary` TEXT NOT NULL,
                        `exactContent` TEXT NOT NULL,
                        `argsJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `decidedAtMs` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`taskId`) REFERENCES `agent_tasks`(`id`) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_approval_requests_taskId` ON `approval_requests` (`taskId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audit_logs` (
                        `id` TEXT NOT NULL,
                        `taskId` TEXT,
                        `toolName` TEXT NOT NULL,
                        `riskTier` TEXT NOT NULL,
                        `decision` TEXT NOT NULL,
                        `targetSummary` TEXT NOT NULL,
                        `redactedArgs` TEXT NOT NULL,
                        `redactedResult` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_createdAtMs` ON `audit_logs` (`createdAtMs`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_facts` (
                        `id` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `approved` INTEGER NOT NULL,
                        `source` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `skills` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `instructions` TEXT NOT NULL,
                        `allowedToolsJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `agent_profiles` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `systemPrompt` TEXT NOT NULL,
                        `allowedToolsJson` TEXT NOT NULL,
                        `skillIdsJson` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_jobs` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `goal` TEXT NOT NULL,
                        `intervalMinutes` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `lastRunAtMs` INTEGER,
                        `nextRunAtMs` INTEGER,
                        `lastStatus` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `schedule_runs` (
                        `id` TEXT NOT NULL,
                        `jobId` TEXT NOT NULL,
                        `taskId` TEXT,
                        `status` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `ranAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`jobId`) REFERENCES `scheduled_jobs`(`id`) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_schedule_runs_jobId` ON `schedule_runs` (`jobId`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_models` (
                        `id` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `baseUrl` TEXT NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `hasCustomKey` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workflow_macros` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `prompt` TEXT NOT NULL,
                        `voiceTrigger` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `telegram_messages` (
                        `id` TEXT NOT NULL,
                        `telegramChatId` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `attachmentPath` TEXT,
                        `attachmentMime` TEXT,
                        `status` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_telegram_messages_telegramChatId_createdAtMs` ON `telegram_messages` (`telegramChatId`, `createdAtMs`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `telegram_tasks` (
                        `id` TEXT NOT NULL,
                        `telegramChatId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `stepCurrent` INTEGER NOT NULL,
                        `stepTotal` INTEGER NOT NULL,
                        `stepDetail` TEXT NOT NULL,
                        `outputFilePath` TEXT,
                        `outputSummary` TEXT,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_telegram_tasks_telegramChatId_updatedAtMs` ON `telegram_tasks` (`telegramChatId`, `updatedAtMs`)"
                )
            }
        }

        @Volatile
        private var instance: SalikDatabase? = null

        fun getInstance(context: Context): SalikDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SalikDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9
                    )
                    .build()
                    .also { instance = it }
            }
        }
    }
}
