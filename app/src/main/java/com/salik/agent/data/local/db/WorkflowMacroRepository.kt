package com.salik.agent.data.local.db

import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Repository for 1-Tap Custom Workflow Macros backed by Room `workflow_macros`.
 * Automatically preloads 4 editable starter workflows on first run.
 */
class WorkflowMacroRepository(
    private val dao: WorkspaceDao
) {
    val macrosFlow: Flow<List<WorkflowMacroEntity>> = dao.observeWorkflowMacros()

    suspend fun getAllOnce(): List<WorkflowMacroEntity> = dao.getWorkflowMacrosOnce()

    suspend fun ensureStarterMacrosSeeded() {
        val existing = dao.getWorkflowMacrosOnce()
        if (existing.isNotEmpty()) return
        val now = System.currentTimeMillis()
        defaultStarterMacros(now).forEach { dao.upsertWorkflowMacro(it) }
    }

    suspend fun saveMacro(
        id: String? = null,
        title: String,
        description: String,
        prompt: String,
        voiceTrigger: String = "",
        isBuiltIn: Boolean = false
    ): WorkflowMacroEntity {
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.getWorkflowMacroById(it) }
        val entity = WorkflowMacroEntity(
            id = existing?.id ?: id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            description = description.trim(),
            prompt = prompt.trim(),
            voiceTrigger = voiceTrigger.trim(),
            isBuiltIn = existing?.isBuiltIn ?: isBuiltIn,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        dao.upsertWorkflowMacro(entity)
        return entity
    }

    suspend fun deleteMacro(id: String) {
        dao.deleteWorkflowMacro(id)
    }

    suspend fun findByVoiceTrigger(utterance: String): WorkflowMacroEntity? {
        val lower = utterance.trim().lowercase()
        if (lower.isEmpty()) return null
        return dao.getWorkflowMacrosOnce().firstOrNull { macro ->
            val trigger = macro.voiceTrigger.trim().lowercase()
            val title = macro.title.trim().lowercase()
            (trigger.isNotEmpty() && lower.contains(trigger)) ||
                (title.isNotEmpty() && lower == title)
        }
    }

    companion object {
        const val ID_MORNING_BRIEF = "starter_morning_brief"
        const val ID_SMS_EXPENSE_PDF = "starter_sms_expense_pdf"
        const val ID_TRANSLATE_SCREEN_URDU = "starter_translate_screen_urdu"
        const val ID_DEVICE_HEALTH_CHECK = "starter_device_health_check"

        fun defaultStarterMacros(nowMs: Long = System.currentTimeMillis()): List<WorkflowMacroEntity> = listOf(
            WorkflowMacroEntity(
                id = ID_MORNING_BRIEF,
                title = "Morning Brief",
                description = "Time, battery, network status, and top priorities for today",
                prompt = "Give me my Morning Brief: check current time, battery level, network status, and share a crisp 3-bullet plan for today.",
                voiceTrigger = "morning brief",
                isBuiltIn = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            ),
            WorkflowMacroEntity(
                id = ID_SMS_EXPENSE_PDF,
                title = "Monthly SMS Expense PDF",
                description = "Summarize spending and export a clean PDF report to Downloads",
                prompt = "Review my monthly expense summary and generate a downloadable PDF report named monthly-expenses.pdf inside Downloads/SalikAgent.",
                voiceTrigger = "monthly expense pdf",
                isBuiltIn = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            ),
            WorkflowMacroEntity(
                id = ID_TRANSLATE_SCREEN_URDU,
                title = "Translate Current Screen to Urdu",
                description = "Read the active screen text and translate it clearly into Urdu",
                prompt = "Read the current screen UI tree and translate all visible key text into natural, easy-to-read Urdu.",
                voiceTrigger = "translate screen to urdu",
                isBuiltIn = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            ),
            WorkflowMacroEntity(
                id = ID_DEVICE_HEALTH_CHECK,
                title = "Device Health Check",
                description = "Inspect battery, free storage, connectivity, and device status",
                prompt = "Run a complete Device Health Check using battery, storage, network, and device status tools, then summarize any issues.",
                voiceTrigger = "device health check",
                isBuiltIn = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs
            )
        )
    }
}
