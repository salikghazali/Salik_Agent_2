package com.salik.agent.data.remote

data class ChatTurn(
    val role: String, // "user" or "model"
    val text: String,
    val inlineImageBase64: String? = null,
    val inlineImageMimeType: String? = null
)

data class RemoteModelInfo(
    val id: String,
    val displayName: String,
    val description: String = "",
    val supportedMethods: Set<String> = emptySet()
) {
    val supportsGenerateContent: Boolean
        get() = supportedMethods.isEmpty() || "generateContent" in supportedMethods

    val supportsLive: Boolean
        get() = "bidiGenerateContent" in supportedMethods || id.contains("live", ignoreCase = true)
}

sealed interface LlmStreamEvent {
    data class Delta(
        val text: String,
        val model: String,
        val providerLabel: String
    ) : LlmStreamEvent

    data class Completed(
        val model: String,
        val providerLabel: String
    ) : LlmStreamEvent

    data class FailoverNotice(
        val fromKeyLabel: String,
        val statusCode: Int,
        val toTargetLabel: String
    ) : LlmStreamEvent
}

class LlmHttpException(
    val statusCode: Int,
    val retryAfterSeconds: Long? = null,
    override val message: String
) : RuntimeException(message) {
    val isFailoverEligible: Boolean
        get() = statusCode == 429 || statusCode == 401 || statusCode == 403 || statusCode in 500..599
}

data class KeyCooldownInfo(
    val statusCode: Int,
    val cooldownUntilMs: Long,
    val reason: String
) {
    fun remainingSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        ((cooldownUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L

    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean = cooldownUntilMs > nowMs
}
