package com.salik.agent.data.local.db

import java.util.UUID

/**
 * Isolated persistence layer for Telegram bot chats and background tasks.
 * Never touches `conversations` / `messages` belonging to the In-App Chat screen.
 */
class TelegramRepository(private val dao: TelegramDao) {

    suspend fun appendMessage(
        telegramChatId: String,
        role: String,
        content: String,
        attachmentPath: String? = null,
        attachmentMime: String? = null,
        status: String = MessageEntity.STATUS_COMPLETE
    ): TelegramMessageEntity {
        val entity = TelegramMessageEntity(
            id = UUID.randomUUID().toString(),
            telegramChatId = telegramChatId,
            role = role,
            content = content,
            attachmentPath = attachmentPath,
            attachmentMime = attachmentMime,
            status = status,
            createdAtMs = System.currentTimeMillis()
        )
        dao.upsertMessage(entity)
        return entity
    }

    suspend fun getRecentMessagesChronological(
        telegramChatId: String,
        limit: Int = 20
    ): List<TelegramMessageEntity> =
        dao.getRecentMessagesDesc(telegramChatId, limit).asReversed()

    suspend fun clearChat(telegramChatId: String) {
        dao.clearMessages(telegramChatId)
    }

    suspend fun startTask(
        telegramChatId: String,
        title: String,
        stepTotal: Int,
        initialDetail: String
    ): TelegramTaskEntity {
        val task = TelegramTaskEntity(
            id = "tg_task_${UUID.randomUUID().toString().take(8)}",
            telegramChatId = telegramChatId,
            title = title.take(120),
            status = TelegramTaskEntity.STATUS_RUNNING,
            stepCurrent = 1,
            stepTotal = stepTotal.coerceAtLeast(1),
            stepDetail = initialDetail.take(300),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertTask(task)
        return task
    }

    suspend fun updateTaskStep(
        task: TelegramTaskEntity,
        stepCurrent: Int,
        stepDetail: String
    ): TelegramTaskEntity {
        val updated = task.copy(
            status = TelegramTaskEntity.STATUS_RUNNING,
            stepCurrent = stepCurrent.coerceIn(1, task.stepTotal),
            stepDetail = stepDetail.take(300),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertTask(updated)
        return updated
    }

    suspend fun completeTask(
        task: TelegramTaskEntity,
        outputSummary: String,
        outputFilePath: String? = null
    ): TelegramTaskEntity {
        val done = task.copy(
            status = TelegramTaskEntity.STATUS_COMPLETED,
            stepCurrent = task.stepTotal,
            stepDetail = "Completed",
            outputFilePath = outputFilePath,
            outputSummary = outputSummary.take(600),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertTask(done)
        return done
    }

    suspend fun failTask(task: TelegramTaskEntity, errorMessage: String): TelegramTaskEntity {
        val failed = task.copy(
            status = TelegramTaskEntity.STATUS_FAILED,
            stepDetail = errorMessage.take(300),
            outputSummary = errorMessage.take(600),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertTask(failed)
        return failed
    }

    suspend fun cancelRunningTasks(telegramChatId: String, reason: String = "Stopped by owner via /stop") {
        dao.cancelRunningTasks(telegramChatId, reason, System.currentTimeMillis())
    }

    suspend fun getActiveTask(telegramChatId: String): TelegramTaskEntity? =
        dao.getActiveTask(telegramChatId)

    suspend fun getLatestTask(telegramChatId: String): TelegramTaskEntity? =
        dao.getLatestTask(telegramChatId)
}
