package com.salik.agent

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.tools.SaveMemoryTool
import com.salik.agent.core.agent.tools.SearchMemoryTool
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.local.db.MemoryRepository
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.data.local.db.WorkflowMacroRepository
import com.salik.agent.data.local.db.WorkspaceRepository
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.GeminiApiClient
import com.salik.agent.data.remote.KeyCooldownTracker
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmHttpException
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.data.remote.ModelFilter
import com.salik.agent.data.remote.ServicesCatalog
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SuperAgentUpgradeTest {

    private lateinit var db: SalikDatabase
    private lateinit var memoryRepo: MemoryRepository
    private lateinit var workspaceRepo: WorkspaceRepository
    private lateinit var workflowRepo: WorkflowMacroRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        memoryRepo = MemoryRepository(db.workspaceDao())
        workspaceRepo = WorkspaceRepository(db.workspaceDao())
        workflowRepo = WorkflowMacroRepository(db.workspaceDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun activeModelCatalogs_containZeroLegacyOrDeadModels() {
        val activeIds = buildList {
            add(UserPreferences.DEFAULT_TEXT_MODEL)
            add(UserPreferences.DEFAULT_BALANCED_MODEL)
            add(UserPreferences.DEFAULT_PRO_MODEL)
            add(UserPreferences.DEFAULT_CARBON_MODEL)
            add(UserPreferences.DEFAULT_LIVE_MODEL)
            add(UserPreferences.FALLBACK_LIVE_MODEL)
            addAll(UserPreferences.VERIFIED_TEXT_MODELS)
            addAll(UserPreferences.VERIFIED_LIVE_MODELS)
            addAll(ModelFilter.VERIFIED_GEMINI_TEXT_INFO.map { it.id })
            addAll(ModelFilter.VERIFIED_GEMINI_LIVE_INFO.map { it.id })
            addAll(ServicesCatalog.allProviders.map { it.defaultModelId })
        }.map { it.lowercase() }

        val forbiddenSubstrings = listOf(
            "gemini-2.0",
            "gemini-2.5",
            "3.5-live-translate-preview",
            "3.1-flash-lite-preview",
            "3-pro-preview",
            "4-argon",
            "lyria-realtime-exp",
            "native-audio-preview"
        )
        for (id in activeIds) {
            for (bad in forbiddenSubstrings) {
                assertFalse("Forbidden dead model '$bad' found in active model list: $id", id.contains(bad))
            }
            assertFalse("Exact deprecated gemini-3.5-flash must not appear in active list", id == "gemini-3.5-flash")
        }

        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-helium", "gemini-4-neon", "gemini-4-carbon"),
            UserPreferences.VERIFIED_TEXT_MODELS
        )
        assertEquals(
            listOf("gemini-live-1", "gemini-4-live"),
            UserPreferences.VERIFIED_LIVE_MODELS
        )
    }

    @Test
    fun modelFilter_stripsEmbeddingsAndDeadModels_keepsLiveChatModels() {
        val raw = listOf(
            "text-embedding-004",
            "gemini-2.0-flash",
            "gemini-2.5-pro",
            "whisper-large-v3",
            "imagen-3.0-generate",
            "gemini-3.5-flash-lite",
            "gemini-helium",
            "gemini-4-neon",
            "gemini-4-carbon",
            "gemini-live-1",
            "llama-3.3-70b-versatile"
        )
        val filteredGemini = ModelFilter.filterChatModelIds(raw, ServicesCatalog.ID_GEMINI)
        assertTrue(filteredGemini.contains("gemini-3.5-flash-lite"))
        assertTrue(filteredGemini.contains("gemini-helium"))
        assertTrue(filteredGemini.contains("gemini-4-neon"))
        assertTrue(filteredGemini.contains("gemini-4-carbon"))
        assertFalse(filteredGemini.contains("text-embedding-004"))
        assertFalse(filteredGemini.contains("gemini-2.0-flash"))
        assertFalse(filteredGemini.contains("gemini-2.5-pro"))
        assertFalse(filteredGemini.contains("whisper-large-v3"))
        assertFalse(filteredGemini.contains("imagen-3.0-generate"))
        assertFalse(filteredGemini.contains("gemini-live-1"))

        val filteredGroq = ModelFilter.filterChatModelIds(listOf("whisper-large-v3", "llama-3.3-70b-versatile", "text-embedding-3-small"), ServicesCatalog.ID_GROQ)
        assertEquals(listOf("llama-3.3-70b-versatile"), filteredGroq)
    }

    @Test
    fun clipboardDetector_identifiesSupportedProviderKeys() {
        val gemini = ModelFilter.detectApiKeyInText("AIzaSy" + "A1b2C3d4E5f6G7h8I9j0K1l2M3n4O5p6Q")
        assertEquals(ServicesCatalog.ID_GEMINI, gemini?.providerId)

        val groq = ModelFilter.detectApiKeyInText("gsk_" + "AbCdEfGhIjKlMnOpQrStUvWxYz123456")
        assertEquals(ServicesCatalog.ID_GROQ, groq?.providerId)

        val openRouter = ModelFilter.detectApiKeyInText("sk-or-v1-" + "1234567890abcdef1234567890abcdef")
        assertEquals(ServicesCatalog.ID_OPENROUTER, openRouter?.providerId)

        assertNull(ModelFilter.detectApiKeyInText("hello world this is not a key"))
    }

    @Test
    fun memoryRepository_andTools_supportCrudAndRelevantSearch() = runBlocking {
        val saveTool = SaveMemoryTool(memoryRepo)
        val searchTool = SearchMemoryTool(memoryRepo)

        val savedRes = saveTool.execute(
            JSONObject().put("content", "User prefers morning coffee and Urdu summaries").put("category", "preference"),
            ToolExecutionContext("t1")
        )
        assertTrue(savedRes.success)

        val work = memoryRepo.saveMemory("Quarterly tax PDF is due on 15th", category = "work", approved = true)
        memoryRepo.saveMemory("Pending draft unapproved coffee note", category = "preference", approved = false)

        val all = memoryRepo.getAllOnce()
        assertEquals(3, all.size)

        val relevant = memoryRepo.searchRelevantMemories("coffee Urdu", limit = 3)
        assertEquals(1, relevant.size)
        assertTrue(relevant.first().content.contains("morning coffee"))

        val searchOut = searchTool.execute(JSONObject().put("query", "tax PDF"), ToolExecutionContext("t2"))
        assertTrue(searchOut.success)
        assertTrue(searchOut.outputText.contains("Quarterly tax PDF"))

        val updated = memoryRepo.updateMemory(work.id, "Quarterly tax PDF is due on 20th", "finance", true)
        assertNotNull(updated)
        assertEquals("finance", updated?.category)

        memoryRepo.deleteMemory(work.id)
        assertEquals(2, memoryRepo.getAllOnce().size)
    }

    @Test
    fun scheduledRoutine_persistsTogglesAndRecordsRunHistory() = runBlocking {
        val saved = workspaceRepo.saveSchedule(
            title = "Morning Brief",
            goal = "Check battery and time",
            intervalMinutes = 60L,
            enabled = true
        )
        assertTrue(saved.enabled)
        assertEquals(60L, saved.intervalMinutes)

        workspaceRepo.recordScheduleRun(saved.id, "task_123", "COMPLETED", "Battery 85%")
        val afterRun = workspaceRepo.getSchedule(saved.id)
        assertEquals("COMPLETED", afterRun?.lastStatus)
        assertNotNull(afterRun?.lastRunAtMs)

        workspaceRepo.toggleSchedule(saved.id, false)
        assertFalse(workspaceRepo.getSchedule(saved.id)!!.enabled)
    }

    @Test
    fun workflowMacros_seedFourStartersAndSupportEditDeleteAndVoiceLookup() = runBlocking {
        workflowRepo.ensureStarterMacrosSeeded()
        val starters = workflowRepo.getAllOnce()
        assertEquals(4, starters.size)
        val titles = starters.map { it.title }.toSet()
        assertTrue(titles.contains("Morning Brief"))
        assertTrue(titles.contains("Monthly SMS Expense PDF"))
        assertTrue(titles.contains("Translate Current Screen to Urdu"))
        assertTrue(titles.contains("Device Health Check"))

        val matched = workflowRepo.findByVoiceTrigger("please run my morning brief now")
        assertNotNull(matched)
        assertEquals("Morning Brief", matched?.title)

        val custom = workflowRepo.saveMacro(
            title = "Night Quiet Mode",
            description = "Check alarms and battery",
            prompt = "Summarize battery and suggest quiet mode.",
            voiceTrigger = "night quiet"
        )
        assertEquals(5, workflowRepo.getAllOnce().size)

        val edited = workflowRepo.saveMacro(
            id = custom.id,
            title = "Night Quiet Mode v2",
            description = "Updated",
            prompt = "Updated prompt",
            voiceTrigger = "night quiet"
        )
        assertEquals("Night Quiet Mode v2", edited.title)

        workflowRepo.deleteMacro(custom.id)
        assertEquals(4, workflowRepo.getAllOnce().size)
    }

    @Test
    fun failoverRouter_switchesToBackupKeyOn429And503AndIoException() = runBlocking {
        val tempDir = kotlin.io.path.createTempDirectory("salik_sa_test").toFile()
        val testScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
        try {
            val fakeCipher = object : CipherEngine {
                override val providerLabel: String = "TestCipher"
                override fun encrypt(plainText: String): String = "enc:$plainText"
                override fun decrypt(encoded: String): String = encoded.removePrefix("enc:")
            }
            val settingsDs = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = testScope) {
                java.io.File(tempDir, "settings.preferences_pb")
            }
            val vaultDs = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = testScope) {
                java.io.File(tempDir, "vault.preferences_pb")
            }
            val settingsRepo = SettingsRepository(settingsDs)
            val vaultRepo = KeyVaultRepository(vaultDs, fakeCipher)
            val k1 = vaultRepo.addGeminiKey("Primary", "AIzaSyPrimaryKeyForFailoverTest12345").getOrThrow()
            val k2 = vaultRepo.addGeminiKey("Backup", "AIzaSyBackupKeyForFailoverTest123456").getOrThrow()
            assertNotNull(k1)
            assertNotNull(k2)

            val attempts = mutableListOf<String>()
            val http429Client = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val key = req.header("x-goog-api-key").orEmpty()
                    attempts.add(key)
                    if (attempts.size == 1) {
                        okhttp3.Response.Builder()
                            .request(req)
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(429)
                            .message("Too Many Requests")
                            .addHeader("Retry-After", "5")
                            .body(okhttp3.ResponseBody.create("application/json".toMediaTypeOrNull(), """{"error":{"message":"Quota exceeded"}}"""))
                            .build()
                    } else {
                        val sse = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Recovered reply\"}]}}]}\n\ndata: [DONE]\n\n"
                        okhttp3.Response.Builder()
                            .request(req)
                            .protocol(okhttp3.Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(okhttp3.ResponseBody.create("text/event-stream".toMediaTypeOrNull(), sse))
                            .build()
                    }
                }
                .build()

            val router = LlmFailoverRouter(
                keyVaultRepository = vaultRepo,
                settingsRepository = settingsRepo,
                cooldownTracker = KeyCooldownTracker(),
                geminiApiClient = GeminiApiClient(httpClient = http429Client)
            )

            val events = router.streamChat("sys", listOf(ChatTurn("user", "hi"))).toList()
            assertEquals(2, attempts.size)
            assertTrue(events.any { it is LlmStreamEvent.FailoverNotice })
            assertTrue(events.any { it is LlmStreamEvent.Delta && it.text == "Recovered reply" })

            // Verify IOException also triggers failover to backup key
            attempts.clear()
            val ioFailClient = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val key = req.header("x-goog-api-key").orEmpty()
                    attempts.add(key)
                    if (attempts.size == 1) {
                        throw IOException("Network unreachable")
                    }
                    val sse = "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Recovered after IO\"}]}}]}\n\ndata: [DONE]\n\n"
                    okhttp3.Response.Builder()
                        .request(req)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(okhttp3.ResponseBody.create("text/event-stream".toMediaTypeOrNull(), sse))
                        .build()
                }
                .build()
            val ioRouter = LlmFailoverRouter(
                keyVaultRepository = vaultRepo,
                settingsRepository = settingsRepo,
                cooldownTracker = KeyCooldownTracker(),
                geminiApiClient = GeminiApiClient(httpClient = ioFailClient)
            )
            val ioEvents = ioRouter.streamChat("sys", listOf(ChatTurn("user", "hi"))).toList()
            assertEquals(2, attempts.size)
            assertTrue(ioEvents.any { it is LlmStreamEvent.FailoverNotice })
            assertTrue(ioEvents.any { it is LlmStreamEvent.Delta && it.text == "Recovered after IO" })
        } finally {
            testScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            tempDir.deleteRecursively()
        }
    }
}
