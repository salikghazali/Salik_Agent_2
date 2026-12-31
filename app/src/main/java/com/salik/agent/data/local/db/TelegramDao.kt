package com.salik.agent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TelegramDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: TelegramMessageEntity)

    @Query(
        "SELECT * FROM telegram_messages WHERE telegramChatId = :chatId ORDER BY createdAtMs DESC LIMIT :limit"
    )
    suspend fun getRecentMessagesDesc(chatId: String, limit: Int = 20): List<TelegramMessageEntity>

    @Query("DELETE FROM telegram_messages WHERE telegramChatId = :chatId")
    suspend fun clearMessages(chatId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TelegramTaskEntity)

    @Query(
        "SELECT * FROM telegram_tasks WHERE telegramChatId = :chatId AND status = 'RUNNING' ORDER BY updatedAtMs DESC LIMIT 1"
    )
    suspend fun getActiveTask(chatId: String): TelegramTaskEntity?

    @Query(
        "SELECT * FROM telegram_tasks WHERE telegramChatId = :chatId ORDER BY updatedAtMs DESC LIMIT 1"
    )
    suspend fun getLatestTask(chatId: String): TelegramTaskEntity?

    @Query(
        "UPDATE telegram_tasks SET status = 'CANCELLED', stepDetail = :reason, updatedAtMs = :nowMs WHERE telegramChatId = :chatId AND status = 'RUNNING'"
    )
    suspend fun cancelRunningTasks(chatId: String, reason: String, nowMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM telegram_tasks WHERE telegramChatId = :chatId")
    suspend fun clearTasks(chatId: String)
}
