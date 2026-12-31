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
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Direct REST & SSE client for the Gemini API (v1beta).
 * Sends keys exclusively via the `x-goog-api-key` header and never logs keys or bodies.
 * Intentionally omits `temperature`, `top_p`, and `top_k`.
 */
class GeminiApiClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient(),
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    suspend fun fetchModels(apiKey: String): List<RemoteModelInfo> = withContext(Dispatchers.IO) {
        val collected = linkedMapOf<String, RemoteModelInfo>()
        var pageToken: String? = null
        var pagesRead = 0

        do {
            val urlBuilder = StringBuilder("$baseUrl/v1beta/models")
            if (!pageToken.isNullOrBlank()) {
                val encodedToken = URLEncoder.encode(pageToken, StandardCharsets.UTF_8.name())
                urlBuilder.append("?pageToken=").append(encodedToken)
            }
            val request = Request.Builder()
                .url(urlBuilder.toString())
                .addHeader("x-goog-api-key", apiKey)
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val safeMsg = KeyMasker.redactSecrets(
                        SseParser.parseGeminiErrorMessage(rawBody, response.code)
                    )
                    throw LlmHttpException(
                        statusCode = response.code,
                        retryAfterSeconds = response.header("Retry-After")?.toLongOrNull(),
                        message = safeMsg
                    )
                }
                val (pageModels, nextToken) = SseParser.parseGeminiModelsPage(rawBody)
                pageModels
                    .filterNot { ModelFilter.isDeprecatedOrNonChatModel(it.id) }
                    .forEach { collected[it.id] = it }
                pageToken = nextToken
                pagesRead++
            }
        } while (!pageToken.isNullOrBlank() && pagesRead < MAX_MODEL_PAGES)

        ModelFilter.filterGeminiRemoteModels(collected.values.toList())
    }

    fun streamChat(
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatTurn>
    ): Flow<LlmStreamEvent> = flow {
        val safeModel = model.trim().removePrefix("models/")
        val url = "$baseUrl/v1beta/models/$safeModel:streamGenerateContent?alt=sse"
        val payload = buildRequestJson(systemInstruction, history)
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Accept", "text/event-stream")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = httpClient.newCall(request)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    val safeMsg = KeyMasker.redactSecrets(
                        SseParser.parseGeminiErrorMessage(errBody, response.code)
                    )
                    throw LlmHttpException(
                        statusCode = response.code,
                        retryAfterSeconds = response.header("Retry-After")?.toLongOrNull(),
                        message = safeMsg
                    )
                }
                val source = response.body?.source()
                    ?: throw IOException("Empty streaming response from Gemini")
                var emittedAny = false
                var emptyReason: String? = null
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val data = SseParser.extractSseDataPayload(line) ?: continue
                    val deltaText = SseParser.parseGeminiDeltaText(data)
                    if (deltaText.isNotEmpty()) {
                        emittedAny = true
                        emit(
                            LlmStreamEvent.Delta(
                                text = deltaText,
                                model = safeModel,
                                providerLabel = PROVIDER_LABEL
                            )
                        )
                    } else if (emptyReason == null) {
                        emptyReason = SseParser.parseGeminiEmptyReason(data)
                    }
                }
                if (!emittedAny) {
                    throw IOException(
                        emptyReason ?: "Model $safeModel returned an empty response. Switch to gemini-3.5-flash-lite or another provider."
                    )
                }
                emit(LlmStreamEvent.Completed(model = safeModel, providerLabel = PROVIDER_LABEL))
            }
        } finally {
            cancelHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    internal fun buildRequestJson(systemInstruction: String, history: List<ChatTurn>): String {
        val root = JSONObject()
        if (systemInstruction.isNotBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
        }
        val contents = JSONArray()
        history.forEach { turn ->
            val role = if (turn.role == "model") "model" else "user"
            val parts = JSONArray()
            if (!turn.inlineImageBase64.isNullOrBlank()) {
                parts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", turn.inlineImageMimeType ?: "image/jpeg")
                            .put("data", turn.inlineImageBase64)
                    )
                )
            }
            if (turn.text.isNotEmpty() || parts.length() == 0) {
                parts.put(JSONObject().put("text", turn.text))
            }
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", parts)
            )
        }
        root.put("contents", contents)
        // Intentionally no generationConfig temperature/topP/topK fields.
        return root.toString()
    }

    companion object {
        const val PROVIDER_LABEL = "Gemini API"
        private const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        private const val MAX_MODEL_PAGES = 5
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
