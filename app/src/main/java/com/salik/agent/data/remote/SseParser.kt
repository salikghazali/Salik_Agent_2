package com.salik.agent.data.remote

import org.json.JSONObject

/**
 * Pure parsers for Gemini SSE chunks, OpenAI-compatible SSE chunks,
 * and model list JSON payloads.
 */
object SseParser {

    fun extractSseDataPayload(line: String): String? {
        if (!line.startsWith("data:")) return null
        val payload = line.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        return payload
    }

    fun parseGeminiDeltaText(jsonPayload: String): String {
        val root = runCatching { JSONObject(jsonPayload) }.getOrNull() ?: return ""
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val builder = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            // Skip internal thinking-only tokens from rendering prematurely
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text", "")
            if (text.isNotEmpty()) {
                builder.append(text)
            }
        }
        return builder.toString()
    }

    fun parseGeminiEmptyReason(jsonPayload: String): String? {
        val root = runCatching { JSONObject(jsonPayload) }.getOrNull() ?: return null
        val blockReason = root.optJSONObject("promptFeedback")?.optString("blockReason", "")
        if (!blockReason.isNullOrBlank()) return "Blocked by safety filter ($blockReason)."
        val cand = root.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        val finishReason = cand.optString("finishReason", "")
        return when {
            finishReason.isBlank() || finishReason == "STOP" -> null
            else -> "Response stopped early ($finishReason)."
        }
    }

    fun parseGeminiErrorMessage(rawBody: String, statusCode: Int): String {
        if (rawBody.isBlank()) return "HTTP $statusCode"
        return runCatching {
            val errObj = JSONObject(rawBody).optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() } ?: "HTTP $statusCode"
        }.getOrDefault("HTTP $statusCode")
    }

    fun parseGeminiModelsPage(rawBody: String): Pair<List<RemoteModelInfo>, String?> {
        val root = JSONObject(rawBody)
        val modelsArray = root.optJSONArray("models")
        val list = mutableListOf<RemoteModelInfo>()
        if (modelsArray != null) {
            for (i in 0 until modelsArray.length()) {
                val item = modelsArray.optJSONObject(i) ?: continue
                val fullName = item.optString("name", "")
                val modelId = item.optString("baseModelId").takeIf { it.isNotBlank() }
                    ?: fullName.removePrefix("models/")
                if (modelId.isBlank()) continue
                val displayName = item.optString("displayName").takeIf { it.isNotBlank() } ?: modelId
                val description = item.optString("description", "")
                val methods = mutableSetOf<String>()
                val methodsArray = item.optJSONArray("supportedGenerationMethods")
                if (methodsArray != null) {
                    for (j in 0 until methodsArray.length()) {
                        val method = methodsArray.optString(j)
                        if (method.isNotBlank()) methods.add(method)
                    }
                }
                list.add(
                    RemoteModelInfo(
                        id = modelId,
                        displayName = displayName,
                        description = description,
                        supportedMethods = methods
                    )
                )
            }
        }
        val nextPageToken = root.optString("nextPageToken", "").takeIf { it.isNotBlank() }
        return list to nextPageToken
    }

    fun parseOpenAiDeltaText(jsonPayload: String): String {
        val root = JSONObject(jsonPayload)
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return ""
        return delta.optString("content", "")
    }

    fun parseOpenAiModels(rawBody: String): List<RemoteModelInfo> {
        val root = JSONObject(rawBody)
        val data = root.optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<RemoteModelInfo>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val id = item.optString("id", "")
            if (id.isNotBlank()) {
                list.add(RemoteModelInfo(id = id, displayName = id))
            }
        }
        return list.sortedBy { it.id }
    }
}
