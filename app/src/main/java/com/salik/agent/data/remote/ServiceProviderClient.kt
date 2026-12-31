package com.salik.agent.data.remote

import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.coroutineContext

data class ServiceTestResult(
    val ok: Boolean,
    val models: List<String>,
    val message: String
)

/**
 * Unified ping / model-discovery / Anthropic streaming helper used by ServicesManagerScreen
 * and LlmFailoverRouter across all 18 supported providers.
 */
class ServiceProviderClient(
    private val httpClient: OkHttpClient = GeminiApiClient.defaultOkHttpClient(),
    private val geminiApiClient: GeminiApiClient = GeminiApiClient(httpClient)
) {

    suspend fun testAndFetchModels(
        spec: ServiceProviderSpec,
        baseUrl: String,
        apiKey: String
    ): ServiceTestResult = withContext(Dispatchers.IO) {
        if (spec.protocol == ServiceProtocol.LOCAL_OFFLINE) {
            return@withContext ServiceTestResult(
                ok = true,
                models = listOf(spec.defaultModelId),
                message = "Offline local runtime ready."
            )
        }
        val trimmedKey = apiKey.trim()
        if (spec.requiresApiKey && trimmedKey.length < 8) {
            return@withContext ServiceTestResult(
                ok = false,
                models = emptyList(),
                message = "Please enter a valid API key."
            )
        }
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://", ignoreCase = true)) {
            return@withContext ServiceTestResult(
                ok = false,
                models = emptyList(),
                message = "Base URL must start with https://"
            )
        }

        return@withContext when (spec.protocol) {
            ServiceProtocol.GEMINI_NATIVE -> {
                runCatching {
                    val models = ModelFilter.filterChatModelIds(
                        geminiApiClient.fetchModels(trimmedKey).map { it.id },
                        providerId = ServicesCatalog.ID_GEMINI
                    )
                    ServiceTestResult(
                        ok = true,
                        models = models,
                        message = "Connected · ${models.size} live Gemini models loaded"
                    )
                }.getOrElse { err ->
                    ServiceTestResult(
                        ok = false,
                        models = emptyList(),
                        message = KeyMasker.redactSecrets(err.message ?: "Gemini verification failed")
                    )
                }
            }
            ServiceProtocol.ANTHROPIC_MESSAGES -> {
                testAnthropic(cleanBase, trimmedKey, spec.defaultModelId)
            }
            ServiceProtocol.OPENAI_COMPATIBLE -> {
                testOpenAiCompat(cleanBase, trimmedKey, spec.defaultModelId, spec.id)
            }
            ServiceProtocol.LOCAL_OFFLINE -> ServiceTestResult(true, listOf(spec.defaultModelId), "Ready")
        }
    }

    private fun testOpenAiCompat(
        cleanBase: String,
        apiKey: String,
        defaultModel: String,
        providerId: String = ""
    ): ServiceTestResult {
        val url = "$cleanBase/models"
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = KeyMasker.redactSecrets(
                        SseParser.parseGeminiErrorMessage(body, resp.code)
                    )
                    return@use ServiceTestResult(
                        ok = false,
                        models = emptyList(),
                        message = "HTTP ${resp.code}: $msg"
                    )
                }
                val parsed = ModelFilter.filterChatModelIds(parseOpenAiModels(body), providerId)
                val finalList = if (parsed.isNotEmpty()) parsed else listOfNotNull(defaultModel.takeIf { it.isNotBlank() })
                ServiceTestResult(
                    ok = true,
                    models = finalList,
                    message = "Verified · ${finalList.size} live chat model(s) loaded"
                )
            }
        }.getOrElse { err ->
            ServiceTestResult(
                ok = false,
                models = emptyList(),
                message = KeyMasker.redactSecrets(err.message ?: "Connection failed")
            )
        }
    }

    private fun testAnthropic(cleanBase: String, apiKey: String, defaultModel: String): ServiceTestResult {
        val url = "$cleanBase/models"
        val req = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@use ServiceTestResult(
                        ok = false,
                        models = emptyList(),
                        message = "HTTP ${resp.code}: ${KeyMasker.redactSecrets(SseParser.parseGeminiErrorMessage(body, resp.code))}"
                    )
                }
                val parsed = ModelFilter.filterChatModelIds(parseOpenAiModels(body), ServicesCatalog.ID_ANTHROPIC)
                val finalList = if (parsed.isNotEmpty()) parsed else listOf(defaultModel)
                ServiceTestResult(
                    ok = true,
                    models = finalList,
                    message = "Verified · ${finalList.size} Claude model(s) loaded"
                )
            }
        }.getOrElse { err ->
            ServiceTestResult(
                ok = false,
                models = emptyList(),
                message = KeyMasker.redactSecrets(err.message ?: "Anthropic connection failed")
            )
        }
    }

    fun streamAnthropicChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatTurn>
    ): Flow<LlmStreamEvent> = flow {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val messages = JSONArray()
        history.forEach { turn ->
            val role = if (turn.role == "model") "assistant" else "user"
            messages.put(JSONObject().put("role", role).put("content", turn.text))
        }
        val payload = JSONObject()
            .put("model", model.trim())
            .put("max_tokens", 2048)
            .put("stream", true)
            .apply {
                if (systemInstruction.isNotBlank()) put("system", systemInstruction)
            }
            .put("messages", messages)
            .toString()

        val req = Request.Builder()
            .url("$cleanBase/messages")
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(req)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    throw LlmHttpException(
                        statusCode = resp.code,
                        retryAfterSeconds = resp.header("Retry-After")?.toLongOrNull(),
                        message = KeyMasker.redactSecrets(SseParser.parseGeminiErrorMessage(errBody, resp.code))
                    )
                }
                val source = resp.body?.source() ?: throw IOException("Empty Anthropic response stream")
                var emittedAny = false
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val data = SseParser.extractSseDataPayload(line) ?: continue
                    val delta = parseAnthropicDelta(data)
                    if (delta.isNotEmpty()) {
                        emittedAny = true
                        emit(LlmStreamEvent.Delta(delta, model, "Anthropic"))
                    }
                }
                if (!emittedAny) {
                    throw IOException("Anthropic returned an empty response. Try again or pick another model.")
                }
                emit(LlmStreamEvent.Completed(model, "Anthropic"))
            }
        } finally {
            cancelHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun parseOpenAiModels(jsonBody: String): List<String> = runCatching {
            val data = JSONObject(jsonBody).optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val id = data.optJSONObject(i)?.optString("id").orEmpty().trim()
                    if (id.isNotBlank()) add(id)
                }
            }.distinct().take(60)
        }.getOrDefault(emptyList())

        internal fun parseAnthropicDelta(jsonData: String): String = runCatching {
            val obj = JSONObject(jsonData)
            if (obj.optString("type") == "content_block_delta") {
                obj.optJSONObject("delta")?.optString("text").orEmpty()
            } else {
                ""
            }
        }.getOrDefault("")
    }
}
