package com.salik.agent

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.salik.agent.core.crypto.AesGcmCrypto
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.GeminiApiClient
import com.salik.agent.data.remote.KeyCooldownTracker
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.data.remote.SseParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LlmFailoverRouterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeCipherEngine(private val key: SecretKey) : CipherEngine {
        override val providerLabel: String = "Test AES-256-GCM"
        override fun encrypt(plainText: String): String = AesGcmCrypto.encrypt(plainText, key)
        override fun decrypt(encodedPayload: String): String = AesGcmCrypto.decrypt(encodedPayload, key)
    }

    private fun setupRouter(
        firstKeyStatus: Int,
        retryAfter: String? = null
    ): Triple<LlmFailoverRouter, KeyCooldownTracker, MutableList<Pair<String, String>>> {
        val secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = FakeCipherEngine(secretKey)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val vaultDs = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("vault_${System.nanoTime()}.preferences_pb")
        }
        val settingsDs = PreferenceDataStoreFactory.create(scope = scope) {
            tempFolder.newFile("settings_${System.nanoTime()}.preferences_pb")
        }
        val vault = KeyVaultRepository(vaultDs, cipher)
        val settings = SettingsRepository(settingsDs)
        val cooldowns = KeyCooldownTracker()

        val observedCalls = mutableListOf<Pair<String, String>>()

        val okHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val sentKey = req.header("x-goog-api-key").orEmpty()
                val bodyBuf = Buffer()
                req.body?.writeTo(bodyBuf)
                val bodyText = bodyBuf.readUtf8()
                // Ensure key is never placed in URL query params
                assertFalse(req.url.toString().contains(sentKey.ifEmpty { "NEVER_MATCH" }))
                observedCalls.add(sentKey to bodyText)

                if (sentKey == "BAD_FIRST_GEMINI_KEY_0001") {
                    val builder = Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(firstKeyStatus)
                        .message("Error")
                        .body("""{"error":{"message":"Key rejected"}}""".toResponseBody("application/json".toMediaType()))
                    if (retryAfter != null) builder.header("Retry-After", retryAfter)
                    builder.build()
                } else {
                    val sse = buildString {
                        append("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Assalam \"}]}}]}\n\n")
                        append("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"o Alaikum!\"}]}}]}\n\n")
                    }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(sse.toResponseBody("text/event-stream".toMediaType()))
                        .build()
                }
            }
            .build()

        val router = LlmFailoverRouter(
            keyVaultRepository = vault,
            settingsRepository = settings,
            cooldownTracker = cooldowns,
            geminiApiClient = GeminiApiClient(httpClient = okHttp, baseUrl = "https://mock.gemini.test")
        )

        kotlinx.coroutines.runBlocking {
            vault.addGeminiKey("Bad First Key", "BAD_FIRST_GEMINI_KEY_0001").getOrThrow()
            vault.addGeminiKey("Good Second Key", "GOOD_SECOND_GEMINI_KEY_0002").getOrThrow()
        }
        return Triple(router, cooldowns, observedCalls)
    }

    @Test
    fun `bad first key returning 401 falls over to second key and omits sampling params`() = runTest {
        val (router, cooldowns, calls) = setupRouter(firstKeyStatus = 401)
        val events = router.streamChat(
            systemInstruction = "Be concise",
            history = listOf(ChatTurn("user", "Salam"))
        ).toList()

        assertEquals(2, calls.size)
        assertEquals("BAD_FIRST_GEMINI_KEY_0001", calls[0].first)
        assertEquals("GOOD_SECOND_GEMINI_KEY_0002", calls[1].first)

        val requestJson = calls[1].second
        assertFalse(requestJson.contains("temperature"))
        assertFalse(requestJson.contains("top_p"))
        assertFalse(requestJson.contains("topP"))
        assertFalse(requestJson.contains("top_k"))
        assertFalse(requestJson.contains("topK"))

        val notice = events.filterIsInstance<LlmStreamEvent.FailoverNotice>().single()
        assertEquals("Bad First Key", notice.fromKeyLabel)
        assertEquals(401, notice.statusCode)
        assertEquals("Good Second Key", notice.toTargetLabel)

        val combined = events.filterIsInstance<LlmStreamEvent.Delta>().joinToString("") { it.text }
        assertEquals("Assalam o Alaikum!", combined)
        assertTrue(events.last() is LlmStreamEvent.Completed)
        assertEquals(1, cooldowns.cooldowns.value.size)
    }

    @Test
    fun `rate limited first key returning 429 falls over to second key with Retry-After`() = runTest {
        val (router, cooldowns, calls) = setupRouter(firstKeyStatus = 429, retryAfter = "90")
        val events = router.streamChat("sys", listOf(ChatTurn("user", "hi"))).toList()

        assertEquals(2, calls.size)
        val combined = events.filterIsInstance<LlmStreamEvent.Delta>().joinToString("") { it.text }
        assertEquals("Assalam o Alaikum!", combined)
        val cooldown = cooldowns.cooldowns.value.values.single()
        assertEquals(429, cooldown.statusCode)
        assertTrue(cooldown.remainingSeconds() in 85..92)
    }

    @Test
    fun `server error 503 on first key falls over to second key`() = runTest {
        val (router, _, calls) = setupRouter(firstKeyStatus = 503)
        val events = router.streamChat("sys", listOf(ChatTurn("user", "hi"))).toList()

        assertEquals(2, calls.size)
        assertTrue(events.any { it is LlmStreamEvent.FailoverNotice && it.statusCode == 503 })
        assertTrue(events.any { it is LlmStreamEvent.Completed })
    }

    @Test
    fun `model list parser extracts ids methods and pagination token`() {
        val json = """
            {
              "models": [
                {
                  "name": "models/gemini-3.8-flash",
                  "displayName": "Gemini 3.8 Flash",
                  "supportedGenerationMethods": ["generateContent"]
                },
                {
                  "name": "models/gemini-live-1",
                  "displayName": "Gemini Live 1",
                  "supportedGenerationMethods": ["bidiGenerateContent"]
                }
              ],
              "nextPageToken": "page_2"
            }
        """.trimIndent()
        val (models, nextToken) = SseParser.parseGeminiModelsPage(json)
        assertEquals(2, models.size)
        assertEquals("page_2", nextToken)
        assertTrue(models[0].supportsGenerateContent)
        assertTrue(models[1].supportsLive)
    }
}
