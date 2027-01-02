package com.salik.agent.core.agent

import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.remote.GeminiApiClient
import com.salik.agent.data.remote.KeyCooldownTracker
import com.salik.agent.data.remote.LlmHttpException
import com.salik.agent.data.remote.SseParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

// >>>>>>>>>> CHANGE_START: Preserve thoughtSignature and raw model parts >>>>>>>>>>
data class AgentFunctionCall(
    val name: String,
    val args: JSONObject,
    val thoughtSignature: String? = null
)

data class AgentModelTurnResponse(
    val text: String,
    val functionCalls: List<AgentFunctionCall>,
    val totalTokensUsed: Int,
    val rawModelParts: JSONArray? = null
)
// <<<<<<<<<< CHANGE_END <<<<<<<<<<

interface AgentModelGateway {
    suspend fun generateWithTools(
        systemInstruction: String,
        transcript: JSONArray,
        toolsJson: JSONArray
    ): Result<AgentModelTurnResponse>
}

/**
 * Gemini REST function-calling gateway using x-goog-api-key header,
 * multi-key failover, and ZERO temperature/top_p/top_k parameters.
 */
class GeminiAgentModelGateway(
    private val keyVaultRepository: KeyVaultRepository,
    private val settingsRepository: SettingsRepository,
    private val cooldownTracker: KeyCooldownTracker,
    private val httpClient: OkHttpClient = GeminiApiClient.defaultOkHttpClient(),
    private val baseUrl: String = "https://generativelanguage.googleapis.com"
) : AgentModelGateway {

    override suspend fun generateWithTools(
        systemInstruction: String,
        transcript: JSONArray,
        toolsJson: JSONArray
    ): Result<AgentModelTurnResponse> = withContext(Dispatchers.IO) {
        val prefs = settingsRepository.preferencesFlow.first()
        val vault = keyVaultRepository.vaultFlow.first()
        val eligible = vault.geminiKeys.filter { it.enabled && it.status == KeyHealthStatus.READY }
        if (eligible.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("NO_KEYS_CONFIGURED"))
        }

        val ready = eligible.filterNot { cooldownTracker.isInCooldown(it.id) }
        val cooling = eligible.filter { cooldownTracker.isInCooldown(it.id) }
        val ordered = ready + cooling

        val effectiveSystemInstruction = DeviceContextProvider.buildSystemInstruction(
            context = null,
            language = prefs.language,
            extraInstruction = listOf(prefs.buildPersonaInstruction(), systemInstruction)
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
        )
        val model = com.salik.agent.data.model.UserPreferences.normalizeTextModel(prefs.textModel)
            .removePrefix("models/")
        val bodyJson = buildGeminiToolRequestJson(
            systemInstruction = effectiveSystemInstruction,
            transcript = transcript,
            toolsJson = toolsJson
        )

        var lastError: Throwable? = null
        for (entry in ordered) {
            val apiKey = keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrElse {
                lastError = it
                continue
            }
            val request = Request.Builder()
                .url("$baseUrl/v1beta/models/$model:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val errMsg = KeyMasker.redactSecrets(
                            SseParser.parseGeminiErrorMessage(raw, response.code)
                        )
                        val ex = LlmHttpException(
                            statusCode = response.code,
                            retryAfterSeconds = response.header("Retry-After")?.toLongOrNull(),
                            message = errMsg
                        )
                        lastError = ex
                        if (ex.isFailoverEligible) {
                            cooldownTracker.markFailure(entry.id, ex.statusCode, ex.retryAfterSeconds, errMsg)
                            continue
                        }
                        return@withContext Result.failure(ex)
                    }
                    cooldownTracker.clearKey(entry.id)
                    return@withContext Result.success(parseTurnResponse(raw))
                }
            } catch (err: Throwable) {
                lastError = err
                continue
            }
        }
        Result.failure(lastError ?: IllegalStateException("All configured Gemini keys failed"))
    }

    internal fun parseTurnResponse(rawJson: String): AgentModelTurnResponse {
        val root = JSONObject(rawJson)
        val candidates = root.optJSONArray("candidates")
        val textBuilder = StringBuilder()
        val calls = mutableListOf<AgentFunctionCall>()

        var rawModelParts: JSONArray? = null

        if (candidates != null && candidates.length() > 0) {
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
            if (parts != null) {
                // >>>>>>>>>> CHANGE_START: Capture exact raw parts and thoughtSignature >>>>>>>>>>
                rawModelParts = JSONArray(parts.toString())
                com.salik.agent.domain.ai.ThoughtSignatureHistoryManager.recordModelParts(rawModelParts)
                // <<<<<<<<<< CHANGE_END <<<<<<<<<<
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = part.optString("text", "")
                    if (text.isNotEmpty()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                        textBuilder.append(text)
                    }
                    val fnObj = part.optJSONObject("functionCall")
                    if (fnObj != null) {
                        val name = fnObj.optString("name", "")
                        val args = fnObj.optJSONObject("args") ?: JSONObject()
                        if (name.isNotBlank()) {
                            // >>>>>>>>>> CHANGE_START: Extract thoughtSignature / thought_signature >>>>>>>>>>
                            val sig = com.salik.agent.domain.ai.ThoughtSignatureHistoryManager.extractSignature(part)
                            calls.add(AgentFunctionCall(name = name, args = args, thoughtSignature = sig))
                            // <<<<<<<<<< CHANGE_END <<<<<<<<<<
                        }
                    }
                }
            }
        }
        val usage = root.optJSONObject("usageMetadata")
        val tokens = usage?.optInt("totalTokenCount", 0) ?: 0
        return AgentModelTurnResponse(
            text = textBuilder.toString(),
            functionCalls = calls,
            totalTokensUsed = tokens,
            rawModelParts = rawModelParts
        )
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Ensures every turn sent to Gemini REST API uses strictly `"user"` or `"model"`.
         * Any legacy `"function"` (or `"tool"`) turn persisted from older builds is
         * safely rewritten to `"user"` so Gemini never fails with HTTP 400.
         */
        fun sanitizeTranscriptForGemini(transcript: JSONArray): JSONArray {
            // >>>>>>>>>> CHANGE_START: Enforce thoughtSignature preservation on history >>>>>>>>>>
            return com.salik.agent.domain.ai.ThoughtSignatureHistoryManager.ensureSignatures(transcript)
            // <<<<<<<<<< CHANGE_END <<<<<<<<<<
        }

        fun buildGeminiToolRequestJson(
            systemInstruction: String,
            transcript: JSONArray,
            toolsJson: JSONArray
        ): String = JSONObject().apply {
            if (systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
            }
            put("contents", sanitizeTranscriptForGemini(transcript))
            if (toolsJson.length() > 0) {
                put("tools", toolsJson)
            }
        }.toString()
    }
}
