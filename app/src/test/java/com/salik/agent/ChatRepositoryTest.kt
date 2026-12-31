package com.salik.agent

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.data.local.db.ChatRepository
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.local.db.SalikDatabase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatRepositoryTest {

    private lateinit var db: SalikDatabase
    private lateinit var repo: ChatRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ChatRepository(db.chatDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `conversation create search rename archive and cascade delete work`() = runTest {
        val convo = repo.createConversation("Urdu poem request")
        repo.addUserMessage(convo.id, "Write a short Urdu couplet")
        val reply = repo.createStreamingModelMessage(convo.id, "gemini-3.8-flash", "Gemini API")
        repo.updateMessage(
            id = reply.id,
            conversationId = convo.id,
            content = "سفر جاری رکھو",
            status = MessageEntity.STATUS_COMPLETE,
            modelUsed = "gemini-3.8-flash",
            providerLabel = "Gemini API"
        )

        val foundByContent = repo.observeConversations(query = "جاری", archived = false).first()
        assertEquals(1, foundByContent.size)
        assertEquals(convo.id, foundByContent[0].id)

        repo.renameConversation(convo.id, "Poetry Notes")
        assertEquals("Poetry Notes", repo.observeConversations().first()[0].title)

        repo.setArchived(convo.id, true)
        assertTrue(repo.observeConversations(archived = false).first().isEmpty())
        assertEquals(1, repo.observeConversations(archived = true).first().size)

        repo.deleteConversation(convo.id)
        assertTrue(repo.observeConversations(archived = true).first().isEmpty())
        assertTrue(repo.getMessagesOnce(convo.id).isEmpty())
    }
}
