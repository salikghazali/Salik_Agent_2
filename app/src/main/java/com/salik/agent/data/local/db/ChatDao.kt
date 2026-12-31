package com.salik.agent.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query(
        """
        SELECT * FROM conversations
        WHERE isArchived = :archived
        ORDER BY updatedAtMs DESC
        """
    )
    fun observeConversations(archived: Boolean): Flow<List<ConversationEntity>>

    @Query(
        """
        SELECT DISTINCT c.* FROM conversations c
        LEFT JOIN messages m ON c.id = m.conversationId
        WHERE c.isArchived = :archived
          AND (c.title LIKE '%' || :query || '%' OR m.content LIKE '%' || :query || '%')
        ORDER BY c.updatedAtMs DESC
        """
    )
    fun searchConversations(query: String, archived: Boolean): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("UPDATE conversations SET title = :title, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun renameConversation(id: String, title: String, updatedAtMs: Long)

    @Query("UPDATE conversations SET isArchived = :archived, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun setConversationArchived(id: String, archived: Boolean, updatedAtMs: Long)

    @Query("UPDATE conversations SET updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun touchConversation(id: String, updatedAtMs: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMs ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMs ASC")
    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query(
        """
        UPDATE messages
        SET content = :content,
            status = :status,
            modelUsed = :modelUsed,
            providerLabel = :providerLabel,
            errorMessage = :errorMessage
        WHERE id = :id
        """
    )
    suspend fun updateMessageProgress(
        id: String,
        content: String,
        status: String,
        modelUsed: String,
        providerLabel: String,
        errorMessage: String?
    )
}
