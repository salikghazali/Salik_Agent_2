package com.salik.agent.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val isArchived: Boolean = false,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String, // "user" or "model"
    val content: String,
    val modelUsed: String = "",
    val providerLabel: String = "",
    val status: String = STATUS_COMPLETE, // COMPLETE, STREAMING, FAILED, CANCELLED
    val errorMessage: String? = null,
    val createdAtMs: Long
) {
    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"

        const val STATUS_COMPLETE = "COMPLETE"
        const val STATUS_STREAMING = "STREAMING"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}
