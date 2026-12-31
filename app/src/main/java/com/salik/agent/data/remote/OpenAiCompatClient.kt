package com.salik.agent.data.remote

import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Streaming client for any owner-configured HTTPS OpenAI-compatible endpoint.
 * Intentionally omits `temperature`, `top_p`, and `top_k`.
 */
class OpenAiCompatClient(
    private val httpClient: OkHttpClient = GeminiApiClient.defaultOkHttpClient()
) {

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemInstruction: String,
        history: List<ChatTurn>
    ): Flow<LlmStreamEvent> = flow {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val url = "$cleanBase/chat/completions"
        val payload = buildRequestJson(model, systemInstruction, history)
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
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
                    ?: throw IOException("Empty streaming response from OpenAI-compatible endpoint")
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    val data = SseParser.extractSseDataPayload(line) ?: continue
                    val deltaText = SseParser.parseOpenAiDeltaText(data)
                    if (deltaText.isNotEmpty()) {
                        emit(
                            LlmStreamEvent.Delta(
                                text = deltaText,
                                model = model,
                                providerLabel = PROVIDER_LABEL
                            )
                        )
                    }
                }
                emit(LlmStreamEvent.Completed(model = model, providerLabel = PROVIDER_LABEL))
            }
        } finally {
            cancelHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    internal fun buildRequestJson(
        model: String,
        systemInstruction: String,
        history: List<ChatTurn>
    ): String {
        val messages = JSONArray()
        if (systemInstruction.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemInstruction))
        }
        history.forEach { turn ->
            val role = if (turn.role == "model") "assistant" else "user"
            messages.put(JSONObject().put("role", role).put("content", turn.text))
        }
        return JSONObject()
            .put("model", model.trim())
            .put("stream", true)
            .put("messages", messages)
            .toString()
    }

    companion object {
        const val PROVIDER_LABEL = "OpenAI-Compatible"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
