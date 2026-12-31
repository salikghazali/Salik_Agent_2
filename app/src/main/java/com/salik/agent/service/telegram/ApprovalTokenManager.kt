package com.salik.agent.service.telegram

import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

data class PendingApprovalToken(
    val token: String,
    val approvalId: String,
    val summary: String,
    val createdAtMs: Long,
    val expiresAtMs: Long
)

/**
 * Issues single-use, cryptographically random inline approval tokens
 * that expire after 120 seconds and cannot be replayed or double-tapped.
 */
class ApprovalTokenManager(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val random = SecureRandom()
    private val tokens = ConcurrentHashMap<String, PendingApprovalToken>()

    fun issue(approvalId: String, summary: String): PendingApprovalToken {
        purgeExpired()
        val raw = ByteArray(9)
        random.nextBytes(raw)
        val token = raw.joinToString("") { "%02x".format(it) }
        val now = clockMs()
        val entry = PendingApprovalToken(
            token = token,
            approvalId = approvalId,
            summary = summary,
            createdAtMs = now,
            expiresAtMs = now + ttlMs
        )
        tokens[token] = entry
        return entry
    }

    /**
     * Atomically consumes and removes a token if valid and unexpired.
     * Returns null if unknown, expired, or already used.
     */
    fun consume(token: String): PendingApprovalToken? {
        val entry = tokens.remove(token.trim()) ?: return null
        return if (clockMs() <= entry.expiresAtMs) entry else null
    }

    fun clearAll() {
        tokens.clear()
    }

    fun pendingCount(): Int {
        purgeExpired()
        return tokens.size
    }

    private fun purgeExpired() {
        val now = clockMs()
        tokens.entries.removeIf { it.value.expiresAtMs < now }
    }

    companion object {
        const val DEFAULT_TTL_MS = 120_000L
    }
}
