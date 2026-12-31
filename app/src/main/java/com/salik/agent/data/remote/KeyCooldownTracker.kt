package com.salik.agent.data.remote

import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Tracks temporary per-key cooldowns after 429, 401, 403, or 5xx responses.
 */
class KeyCooldownTracker(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _cooldowns = MutableStateFlow<Map<String, KeyCooldownInfo>>(emptyMap())
    val cooldowns: StateFlow<Map<String, KeyCooldownInfo>> = _cooldowns.asStateFlow()

    fun isInCooldown(keyId: String): Boolean {
        val info = _cooldowns.value[keyId] ?: return false
        val now = clockMs()
        if (!info.isActive(now)) {
            clearKey(keyId)
            return false
        }
        return true
    }

    fun getCooldown(keyId: String): KeyCooldownInfo? {
        val info = _cooldowns.value[keyId] ?: return null
        if (!info.isActive(clockMs())) {
            clearKey(keyId)
            return null
        }
        return info
    }

    fun markFailure(
        keyId: String,
        statusCode: Int,
        retryAfterSeconds: Long? = null,
        rawReason: String = ""
    ) {
        val durationMs = when {
            retryAfterSeconds != null && retryAfterSeconds > 0 ->
                retryAfterSeconds.coerceAtMost(MAX_COOLDOWN_SECONDS) * 1000L
            statusCode == 429 -> RATE_LIMIT_COOLDOWN_MS
            statusCode == 401 || statusCode == 403 -> AUTH_COOLDOWN_MS
            statusCode in 500..599 -> SERVER_COOLDOWN_MS
            else -> SERVER_COOLDOWN_MS
        }
        val cleanReason = KeyMasker.redactSecrets(rawReason).take(120)
        val info = KeyCooldownInfo(
            statusCode = statusCode,
            cooldownUntilMs = clockMs() + durationMs,
            reason = cleanReason
        )
        _cooldowns.update { current -> current + (keyId to info) }
    }

    fun clearKey(keyId: String) {
        _cooldowns.update { current -> current - keyId }
    }

    fun clearAll() {
        _cooldowns.value = emptyMap()
    }

    companion object {
        private const val MAX_COOLDOWN_SECONDS = 600L
        private const val RATE_LIMIT_COOLDOWN_MS = 60_000L
        private const val AUTH_COOLDOWN_MS = 300_000L
        private const val SERVER_COOLDOWN_MS = 30_000L
    }
}
