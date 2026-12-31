package com.salik.agent.core.crypto

/**
 * Masks API keys for display and strips secrets from diagnostic messages/logs.
 */
object KeyMasker {
    private val geminiKeyRegex = Regex("AIza[0-9A-Za-z\\-_]{16,}")
    private val bearerRegex = Regex("(?i)(bearer\\s+)[A-Za-z0-9._\\-]{12,}")
    private val skKeyRegex = Regex("sk-[A-Za-z0-9_\\-]{16,}")

    fun mask(rawKey: String): String {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed.length <= 8 -> "••••"
            trimmed.length <= 12 -> "${trimmed.take(2)}••••${trimmed.takeLast(2)}"
            else -> "${trimmed.take(4)}••••${trimmed.takeLast(4)}"
        }
    }

    private val otpContextRegex = Regex(
        "(?i)\\b((?:otp|one[- ]time password|verification code|verify code|security code|passcode|pin code|2fa|code)\\s*(?:is|:|-|=)?\\s*)(\\d{4,8})\\b"
    )
    private val urduOtpContextRegex = Regex(
        "(او ٹی پی|تصدیقی کوڈ|خفیہ کوڈ|कोड|ओटीपी)\\s*[:\\-]?\\s*(\\d{4,8})"
    )

    fun redactSecrets(input: String): String {
        return input
            .replace(geminiKeyRegex, "AIza[REDACTED]")
            .replace(bearerRegex) { "${it.groupValues[1]}[REDACTED]" }
            .replace(skKeyRegex, "sk-[REDACTED]")
    }

    fun redactOtpCodes(input: String): String {
        return redactSecrets(input)
            .replace(otpContextRegex) { "${it.groupValues[1]}[OTP_REDACTED]" }
            .replace(urduOtpContextRegex) { "${it.groupValues[1]} [OTP_REDACTED]" }
    }
}
