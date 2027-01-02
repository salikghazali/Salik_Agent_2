package com.salik.agent.service.live

import org.json.JSONArray
import org.json.JSONObject

enum class LiveConnectionState {
    IDLE,
    CONNECTING,
    SETUP_SENT,
    CONNECTED,
    RECONNECTING,
    ERROR,
    STOPPED
}

enum class AudioRouteMode {
    SPEAKER,
    BLUETOOTH,
    EARPIECE
}

data class LiveCaptionLine(
    val id: Long,
    val speakerIsUser: Boolean,
    val text: String
)

data class LiveUiState(
    val connectionState: LiveConnectionState = LiveConnectionState.IDLE,
    val muted: Boolean = false,
    val audioRoute: AudioRouteMode = AudioRouteMode.SPEAKER,
    val bluetoothAvailable: Boolean = false,
    val micLevel: Float = 0f,
    val outputLevel: Float = 0f,
    val isAiSpeaking: Boolean = false,
    val screenSharing: Boolean = false,
    val captions: List<LiveCaptionLine> = emptyList(),
    val reconnectCount: Int = 0,
    val sessionResumed: Boolean = false,
    val idleTimedOut: Boolean = false,
    val activeVoiceName: String = "Puck",
    val activeModelId: String = "gemini-live-1",
    val lastCloseCode: Int? = null,
    val retryExhausted: Boolean = false,
    val screenVisionSource: String = "",
    val statusError: String? = null,
    val fallbackNotice: String? = null
)

data class LiveToolCall(
    val id: String,
    val name: String,
    val args: JSONObject
)

sealed interface LiveServerEvent {
    data object SetupComplete : LiveServerEvent
    data class AudioChunk(val base64Pcm24k: String) : LiveServerEvent
    data class InputTranscript(val text: String) : LiveServerEvent
    data class OutputTranscript(val text: String) : LiveServerEvent
    data object Interrupted : LiveServerEvent
    data object TurnComplete : LiveServerEvent
    data class GoAway(val timeLeftRaw: String) : LiveServerEvent
    data class ResumptionHandle(val handle: String, val resumable: Boolean) : LiveServerEvent
    data class ToolCalls(val calls: List<LiveToolCall>) : LiveServerEvent
    data class Error(val code: Int?, val message: String) : LiveServerEvent
}

/**
 * Builds Gemini Live BidiGenerateContent WebSocket JSON frames.
 * Strictly omits temperature, top_p, and top_k.
 */
object LiveSetupBuilder {
    const val WS_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    // >>>>>>>>>> CHANGE_START: x-goog-api-key HTTP header (no ?key= query parameter) >>>>>>>>>>
    fun buildWsUrl(@Suppress("UNUSED_PARAMETER") apiKey: String = ""): String = WS_URL

    fun buildHandshakeHeaders(apiKey: String): Map<String, String> = mapOf(
        "x-goog-api-key" to apiKey.trim(),
        "Content-Type" to "application/json"
    )
    // <<<<<<<<<< CHANGE_END <<<<<<<<<<

    fun buildSetupFrame(
        modelId: String,
        systemInstruction: String,
        resumptionHandle: String?,
        toolsJson: JSONArray? = null,
        voiceName: String = "Puck",
        compressionTriggerTokens: Int = 25_000,
        compressionTargetTokens: Int = 12_800,
        speechLanguageHint: String = "",
        vadEnabled: Boolean = true,
        vadStartSensitivity: String = "START_SENSITIVITY_HIGH",
        vadEndSensitivity: String = "END_SENSITIVITY_LOW",
        vadPrefixPaddingMs: Int = 300,
        vadSilenceDurationMs: Int = 800,
        inputTranscriptionEnabled: Boolean = true,
        outputTranscriptionEnabled: Boolean = true
    ): JSONObject {
        val fullModel = if (modelId.startsWith("models/")) modelId else "models/$modelId"
        val cleanVoice = voiceName.trim().ifEmpty { "Puck" }
        val effectiveInstruction = if (speechLanguageHint.isNotBlank()) {
            "$systemInstruction\n\nSpeech language guidance: ${speechLanguageHint.trim()}"
        } else {
            systemInstruction
        }
        val generationConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put(
                "speechConfig",
                JSONObject().put(
                    "voiceConfig",
                    JSONObject().put(
                        "prebuiltVoiceConfig",
                        JSONObject().put("voiceName", cleanVoice)
                    )
                )
            )
        val setup = JSONObject()
            .put("model", fullModel)
            .put("generationConfig", generationConfig)
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", effectiveInstruction))
                )
            )
            .put(
                "realtimeInputConfig",
                JSONObject().put(
                    "automaticActivityDetection",
                    JSONObject()
                        .put("disabled", !vadEnabled)
                        .put("startOfSpeechSensitivity", vadStartSensitivity)
                        .put("endOfSpeechSensitivity", vadEndSensitivity)
                        .put("prefixPaddingMs", vadPrefixPaddingMs)
                        .put("silenceDurationMs", vadSilenceDurationMs)
                )
            )
            .put(
                "sessionResumption",
                if (!resumptionHandle.isNullOrBlank()) {
                    JSONObject().put("handle", resumptionHandle)
                } else {
                    JSONObject()
                }
            )
            .put(
                "contextWindowCompression",
                JSONObject()
                    .put("triggerTokens", compressionTriggerTokens)
                    .put(
                        "slidingWindow",
                        JSONObject().put("targetTokens", compressionTargetTokens)
                    )
            )

        if (inputTranscriptionEnabled) {
            setup.put("inputAudioTranscription", JSONObject())
        }
        if (outputTranscriptionEnabled) {
            setup.put("outputAudioTranscription", JSONObject())
        }
        if (toolsJson != null && toolsJson.length() > 0) {
            setup.put("tools", toolsJson)
        }

        return JSONObject().put("setup", setup)
    }

    fun buildRealtimeAudioFrame(base64Pcm16k: String): JSONObject {
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject()
                    .put("mimeType", "audio/pcm;rate=16000")
                    .put("data", base64Pcm16k)
            )
        )
    }

    fun buildRealtimeVideoFrame(base64Jpeg: String): JSONObject {
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "video",
                JSONObject()
                    .put("mimeType", "image/jpeg")
                    .put("data", base64Jpeg)
            )
        )
    }

    fun buildToolResponseFrame(id: String, name: String, responseObj: JSONObject): JSONObject {
        return JSONObject().put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                JSONArray().put(
                    JSONObject()
                        .put("id", id)
                        .put("name", name)
                        .put("response", responseObj)
                )
            )
        )
    }
}

object LiveMessageParser {
    fun parse(rawJson: String): List<LiveServerEvent> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val events = mutableListOf<LiveServerEvent>()

        if (root.has("setupComplete")) {
            events.add(LiveServerEvent.SetupComplete)
        }

        root.optJSONObject("error")?.let { errObj ->
            val code = if (errObj.has("code")) errObj.optInt("code") else null
            val message = errObj.optString("message").ifBlank { errObj.optString("status", "Live server error") }
            events.add(LiveServerEvent.Error(code = code, message = message))
        }

        root.optJSONObject("sessionResumptionUpdate")?.let { update ->
            val resumable = update.optBoolean("resumable", true)
            val newHandle = update.optString("newHandle")
            if (newHandle.isNotBlank()) {
                events.add(LiveServerEvent.ResumptionHandle(newHandle, resumable))
            }
        }

        root.optJSONObject("goAway")?.let { goAway ->
            events.add(LiveServerEvent.GoAway(goAway.optString("timeLeft", "soon")))
        }

        root.optJSONObject("toolCall")?.let { toolCallObj ->
            val arr = toolCallObj.optJSONArray("functionCalls")
            if (arr != null && arr.length() > 0) {
                val calls = mutableListOf<LiveToolCall>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val name = item.optString("name")
                    if (name.isBlank()) continue
                    calls.add(
                        LiveToolCall(
                            id = item.optString("id"),
                            name = name,
                            args = item.optJSONObject("args") ?: JSONObject()
                        )
                    )
                }
                if (calls.isNotEmpty()) events.add(LiveServerEvent.ToolCalls(calls))
            }
        }

        root.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                events.add(LiveServerEvent.Interrupted)
            }
            if (sc.optBoolean("turnComplete", false)) {
                events.add(LiveServerEvent.TurnComplete)
            }
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events.add(LiveServerEvent.InputTranscript(it))
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events.add(LiveServerEvent.OutputTranscript(it))
            }
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                    val mime = inline.optString("mimeType")
                    val data = inline.optString("data")
                    if (data.isNotBlank() && mime.startsWith("audio/pcm")) {
                        events.add(LiveServerEvent.AudioChunk(data))
                    }
                }
            }
        }

        return events
    }
}
