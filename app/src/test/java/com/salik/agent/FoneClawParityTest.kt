package com.salik.agent

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.SkillCatalog
import com.salik.agent.core.agent.tools.WebSearchTool
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.local.db.WorkspaceRepository
import com.salik.agent.data.model.AssistantPersona
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.service.telegram.TelegramBridge
import com.salik.agent.service.telegram.TelegramBridgeState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FoneClawParityTest {

    @Test
    fun `assistant persona instruction includes custom name and persona style`() {
        val custom = UserPreferences(
            assistantName = "Zara",
            persona = AssistantPersona.CONCISE_EXEC
        )
        val prompt = custom.buildPersonaInstruction()
        assertTrue(prompt.contains("Zara"))
        assertTrue(prompt.contains(AssistantPersona.CONCISE_EXEC.styleInstruction))

        val blankName = UserPreferences(
            assistantName = "   ",
            persona = AssistantPersona.URDU_POET
        )
        assertTrue(blankName.buildPersonaInstruction().contains(UserPreferences.DEFAULT_ASSISTANT_NAME))
    }

    @Test
    fun `telegram pairing window checks expiry and extracts numeric chat id`() {
        val activeState = TelegramBridgeState(pairingActiveUntilMs = 200_000L)
        assertTrue(activeState.isPairingActive(nowMs = 100_000L))
        assertFalse(activeState.isPairingActive(nowMs = 200_000L))

        val validUpdate = JSONObject(
            """{"update_id":1,"message":{"chat":{"id":987654321},"text":"/start"}}"""
        )
        assertEquals("987654321", TelegramBridge.extractPairingChatId(validUpdate))

        val emptyTextUpdate = JSONObject(
            """{"update_id":2,"message":{"chat":{"id":987654321},"text":"   "}}"""
        )
        assertNull(TelegramBridge.extractPairingChatId(emptyTextUpdate))
    }

    @Test
    fun `web search parser decodes duckduckgo redirect urls and cleans html`() {
        val sampleHtml = """
            <div class="result">
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fguide&amp;rut=abc">
                <b>Kotlin</b> Guide &amp; Tips
              </a>
              <a class="result__snippet">Learn <em>modern</em> Android development.</a>
            </div>
            <div class="result">
              <a class="result__a" href="https://developer.android.com/compose">Jetpack Compose</a>
              <div class="result__snippet">Declarative UI toolkit.</div>
            </div>
        """.trimIndent()

        val hits = WebSearchTool.parseDuckDuckGoResults(sampleHtml, maxResults = 5)
        assertEquals(2, hits.size)
        assertEquals("https://example.org/guide", hits[0].url)
        assertEquals("Kotlin Guide & Tips", hits[0].title)
        assertEquals("Learn modern Android development.", hits[0].snippet)
        assertEquals("https://developer.android.com/compose", hits[1].url)
    }

    @Test
    fun `skill catalog provides unique templates with explicit tool lists`() {
        val templates = SkillCatalog.templates
        assertTrue(templates.size >= 5)
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        templates.forEach { tpl ->
            assertTrue(tpl.name.isNotBlank())
            assertTrue(tpl.instructions.isNotBlank())
            assertTrue("Skill ${tpl.id} must declare tools", tpl.allowedTools.isNotEmpty())
        }
    }

    @Test
    fun `custom model library supports unlimited entries and delete in room v4`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = WorkspaceRepository(db.workspaceDao())
            val first = repo.saveCustomModel(
                displayName = "DeepSeek R1",
                baseUrl = "https://openrouter.ai/api/v1/",
                modelId = "deepseek/deepseek-r1",
                hasCustomKey = true
            )
            val second = repo.saveCustomModel(
                displayName = "Groq Llama",
                baseUrl = "https://api.groq.com/openai/v1",
                modelId = "llama-3.3-70b-versatile",
                hasCustomKey = false
            )
            assertEquals("https://openrouter.ai/api/v1", first.baseUrl)
            val list = repo.customModelsFlow.first()
            assertEquals(2, list.size)

            repo.deleteCustomModel(second.id)
            val afterDelete = repo.customModelsFlow.first()
            assertEquals(1, afterDelete.size)
            assertEquals(first.id, afterDelete.first().id)
        } finally {
            db.close()
        }
    }
}
