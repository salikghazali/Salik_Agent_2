package com.salik.agent.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Isolated Telegram chat message table so Telegram threads never mix with In-App Chat.
 */
@Entity(
    tableName = "telegram_messages",
    indices = [Index(value = ["telegramChatId", "createdAtMs"])]
)
data class TelegramMessageEntity(
    @PrimaryKey val id: String,
    val telegramChatId: String,
    val role: String, // "user" | "model" | "system"
    val content: String,
    val attachmentPath: String? = null,
    val attachmentMime: String? = null,
    val status: String = MessageEntity.STATUS_COMPLETE,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * Isolated persistent state for active & completed Telegram background tasks
 * so "Kya hua" / "Status" always reports the genuine real-time step or finished result.
 */
@Entity(
    tableName = "telegram_tasks",
    indices = [Index(value = ["telegramChatId", "updatedAtMs"])]
)
data class TelegramTaskEntity(
    @PrimaryKey val id: String,
    val telegramChatId: String,
    val title: String,
    val status: String, // "RUNNING" | "COMPLETED" | "FAILED" | "CANCELLED"
    val stepCurrent: Int = 0,
    val stepTotal: Int = 1,
    val stepDetail: String = "",
    val outputFilePath: String? = null,
    val outputSummary: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}
