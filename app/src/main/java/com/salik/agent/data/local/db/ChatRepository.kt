package com.salik.agent.data.local.db

import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ChatRepository(
    private val chatDao: ChatDao
) {
    fun observeConversations(query: String = "", archived: Boolean = false): Flow<List<ConversationEntity>> {
        val cleaned = query.trim()
        return if (cleaned.isEmpty()) {
            chatDao.observeConversations(archived)
        } else {
            chatDao.searchConversations(cleaned, archived)
        }
    }

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        chatDao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity> =
        chatDao.getMessagesOnce(conversationId)

    suspend fun createConversation(firstPrompt: String? = null): ConversationEntity {
        val now = System.currentTimeMillis()
        val title = firstPrompt
            ?.trim()
            ?.replace('\n', ' ')
            ?.take(MAX_TITLE_CHARS)
            ?.ifEmpty { DEFAULT_TITLE }
            ?: DEFAULT_TITLE
        val entity = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            isArchived = false,
            createdAtMs = now,
            updatedAtMs = now
        )
        chatDao.upsertConversation(entity)
        return entity
    }

    suspend fun ensureConversation(id: String, title: String): ConversationEntity {
        val now = System.currentTimeMillis()
        val entity = ConversationEntity(
            id = id,
            title = title.take(MAX_TITLE_CHARS),
            isArchived = false,
            createdAtMs = now,
            updatedAtMs = now
        )
        chatDao.upsertConversation(entity)
        return entity
    }

    suspend fun renameConversation(id: String, newTitle: String) {
        val cleaned = newTitle.trim().take(MAX_TITLE_CHARS)
        if (cleaned.isEmpty()) return
        chatDao.renameConversation(id, cleaned, System.currentTimeMillis())
    }

    suspend fun setArchived(id: String, archived: Boolean) {
        chatDao.setConversationArchived(id, archived, System.currentTimeMillis())
    }

    suspend fun deleteConversation(id: String) {
        chatDao.deleteConversation(id)
    }

    suspend fun addUserMessage(conversationId: String, text: String): MessageEntity {
        val now = System.currentTimeMillis()
        val msg = MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            role = MessageEntity.ROLE_USER,
            content = text.trim(),
            status = MessageEntity.STATUS_COMPLETE,
            createdAtMs = now
        )
        chatDao.upsertMessage(msg)
        chatDao.touchConversation(conversationId, now)
        return msg
    }

    suspend fun createStreamingModelMessage(
        conversationId: String,
        modelUsed: String,
        providerLabel: String
    ): MessageEntity {
        val now = System.currentTimeMillis()
        val msg = MessageEntity(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            role = MessageEntity.ROLE_MODEL,
            content = "",
            modelUsed = modelUsed,
            providerLabel = providerLabel,
            status = MessageEntity.STATUS_STREAMING,
            createdAtMs = now
        )
        chatDao.upsertMessage(msg)
        chatDao.touchConversation(conversationId, now)
        return msg
    }

    suspend fun updateMessage(
        id: String,
        conversationId: String,
        content: String,
        status: String,
        modelUsed: String,
        providerLabel: String,
        errorMessage: String? = null
    ) {
        chatDao.updateMessageProgress(
            id = id,
            content = content,
            status = status,
            modelUsed = modelUsed,
            providerLabel = providerLabel,
            errorMessage = errorMessage
        )
        chatDao.touchConversation(conversationId, System.currentTimeMillis())
    }

    companion object {
        const val DEFAULT_TITLE = "New Chat"
        private const val MAX_TITLE_CHARS = 48
    }
}
