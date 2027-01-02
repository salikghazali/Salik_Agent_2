package com.salik.agent.domain.ai

import org.json.JSONArray
import org.json.JSONObject

// >>>>>>>>>> CHANGE_START: Preserve Gemini thoughtSignature across multi-turn function calling >>>>>>>>>>
/**
 * Preserves exact model response `parts` (including `thoughtSignature` / `thought_signature`)
 * across multi-turn Gemini function-calling requests so Gemini never rejects history turns
 * with HTTP 400 / WebSocket 1007 missing-signature errors.
 */
object ThoughtSignatureHistoryManager {
    private const val KEY_CAMEL = "thoughtSignature"
    private const val KEY_SNAKE = "thought_signature"
    private const val MAX_RECORDED_TURNS = 24

    private val lock = Any()
    private val recordedModelTurns = ArrayDeque<JSONArray>()

    /**
     * Deep-copies and records a raw model `parts` array whenever it includes a
     * `functionCall` part or a `thoughtSignature` / `thought_signature`.
     */
    fun recordModelParts(rawParts: JSONArray?) {
        if (rawParts == null || rawParts.length() == 0) return
        if (!hasFunctionCall(rawParts) && !hasAnySignature(rawParts)) return
        val snapshot = deepCopyArray(rawParts)
        synchronized(lock) {
            if (recordedModelTurns.size >= MAX_RECORDED_TURNS) {
                recordedModelTurns.removeFirst()
            }
            recordedModelTurns.addLast(snapshot)
        }
    }

    /**
     * Returns the most recently recorded signed model `parts` array matching [callName]
     * (or any signed function-call turn when [callName] is null).
     */
    fun findRecordedParts(callName: String? = null): JSONArray? = synchronized(lock) {
        val iterator = recordedModelTurns.asReversed()
        for (parts in iterator) {
            if (!hasAnySignature(parts)) continue
            if (callName.isNullOrBlank()) return@synchronized deepCopyArray(parts)
            for (i in 0 until parts.length()) {
                val obj = parts.optJSONObject(i) ?: continue
                val fn = obj.optJSONObject("functionCall") ?: continue
                if (fn.optString("name") == callName) {
                    return@synchronized deepCopyArray(parts)
                }
            }
        }
        null
    }

    /**
     * Prefers forwarding the exact [rawParts] returned by the model. Only falls back to
     * assembling parts when [rawParts] is absent/empty, attaching any known signature.
     */
    fun buildModelParts(
        rawParts: JSONArray?,
        fallbackText: String,
        fallbackCalls: List<Triple<String, JSONObject, String?>>
    ): JSONArray {
        if (rawParts != null && rawParts.length() > 0) {
            val copy = deepCopyArray(rawParts)
            recordModelParts(copy)
            return copy
        }
        val out = JSONArray()
        if (fallbackText.isNotBlank()) {
            out.put(JSONObject().put("text", fallbackText))
        }
        fallbackCalls.forEach { (name, args, sig) ->
            val part = JSONObject().put(
                "functionCall",
                JSONObject().put("name", name).put("args", deepCopyObject(args))
            )
            if (!sig.isNullOrBlank()) {
                part.put(KEY_CAMEL, sig)
            }
            out.put(part)
        }
        recordModelParts(out)
        return out
    }

    /**
     * Sanitizes a Gemini `contents` transcript while strictly preserving `thoughtSignature`
     * / `thought_signature` on every model turn. If a historical model `functionCall` lacks
     * a signature, substitutes the matching recorded signed model parts instead of sending
     * an unsigned `functionCall` as-is. When no signed parts exist (e.g., legacy history),
     * downgrades the unsigned call to plain text so Gemini never fails with 400 / 1007.
     */
    fun ensureSignatures(transcript: JSONArray): JSONArray {
        val result = JSONArray()
        for (i in 0 until transcript.length()) {
            val item = transcript.optJSONObject(i) ?: continue
            val copy = deepCopyObject(item)
            val rawRole = copy.optString("role", "user").trim().lowercase()
            val validRole = when (rawRole) {
                "model", "assistant" -> "model"
                "function", "tool", "user" -> "user"
                else -> "user"
            }
            copy.put("role", validRole)

            if (validRole == "model") {
                val parts = copy.optJSONArray("parts")
                if (parts != null && hasFunctionCall(parts)) {
                    val fixedParts = ensureModelPartsSigned(parts)
                    if (fixedParts.length() == 0) continue
                    copy.put("parts", fixedParts)
                }
            }
            result.put(copy)
        }
        return result
    }

    fun buildHistoryForRequest(transcript: JSONArray): JSONArray = ensureSignatures(transcript)

    fun extractSignature(part: JSONObject?): String? {
        if (part == null) return null
        val camel = part.optString(KEY_CAMEL, "").trim()
        if (camel.isNotEmpty()) return camel
        val snake = part.optString(KEY_SNAKE, "").trim()
        if (snake.isNotEmpty()) return snake
        val fnObj = part.optJSONObject("functionCall")
        if (fnObj != null) {
            val fnCamel = fnObj.optString(KEY_CAMEL, "").trim()
            if (fnCamel.isNotEmpty()) return fnCamel
            val fnSnake = fnObj.optString(KEY_SNAKE, "").trim()
            if (fnSnake.isNotEmpty()) return fnSnake
        }
        return null
    }

    fun hasAnySignature(parts: JSONArray): Boolean {
        for (i in 0 until parts.length()) {
            if (!extractSignature(parts.optJSONObject(i)).isNullOrBlank()) return true
        }
        return false
    }

    fun hasFunctionCall(parts: JSONArray): Boolean {
        for (i in 0 until parts.length()) {
            if (parts.optJSONObject(i)?.optJSONObject("functionCall") != null) return true
        }
        return false
    }

    fun clear() {
        synchronized(lock) {
            recordedModelTurns.clear()
        }
    }

    private fun ensureModelPartsSigned(parts: JSONArray): JSONArray {
        val turnHasSignature = hasAnySignature(parts)
        var allCallsSigned = true
        var firstCallName: String? = null
        var firstSig: String? = null
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val sig = extractSignature(part)
            if (firstSig == null && !sig.isNullOrBlank()) firstSig = sig
            val fn = part.optJSONObject("functionCall")
            if (fn != null) {
                if (firstCallName == null) firstCallName = fn.optString("name").ifBlank { null }
                if (sig.isNullOrBlank()) {
                    allCallsSigned = false
                }
            }
        }

        // Exact signed turn already present — forward untouched.
        if (allCallsSigned) {
            return deepCopyArray(parts)
        }

        // Turn itself has a sibling signature (e.g., on thought/text part) — preserve exact array.
        if (turnHasSignature && !firstSig.isNullOrBlank()) {
            return deepCopyArray(parts)
        }

        // Try restoring the original recorded signed model response parts.
        val recorded = findRecordedParts(firstCallName)
        if (recorded != null) {
            return recorded
        }

        // No signature exists anywhere (legacy persisted transcript): never send unsigned functionCall as-is.
        val safeParts = JSONArray()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val fn = part.optJSONObject("functionCall")
            if (fn != null) {
                val name = fn.optString("name", "tool")
                safeParts.put(JSONObject().put("text", "[Previously requested tool: $name]"))
            } else {
                safeParts.put(deepCopyObject(part))
            }
        }
        return safeParts
    }

    private fun deepCopyArray(src: JSONArray): JSONArray = JSONArray(src.toString())

    private fun deepCopyObject(src: JSONObject): JSONObject = JSONObject(src.toString())
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
