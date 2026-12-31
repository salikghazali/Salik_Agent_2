package com.salik.agent.data.remote

/**
 * Strict allowlist & filter for verified live AI models and clipboard API key detection.
 *
 * Ensures deprecated, preview-dead, embedding-only, image-only, audio-only, and TTS/whisper
 * models are never displayed in pickers or silently persisted as active defaults.
 */
object ModelFilter {

    const val DEFAULT_GEMINI_TEXT_MODEL = "gemini-3.5-flash-lite"
    const val DEFAULT_GEMINI_BALANCED_MODEL = "gemini-helium"
    const val DEFAULT_GEMINI_PRO_MODEL = "gemini-4-neon"
    const val DEFAULT_GEMINI_CARBON_MODEL = "gemini-4-carbon"

    const val DEFAULT_GEMINI_LIVE_MODEL = "gemini-live-1"
    const val FALLBACK_GEMINI_LIVE_MODEL = "gemini-4-live"

    val VERIFIED_GEMINI_TEXT_MODELS: List<String> = listOf(
        DEFAULT_GEMINI_TEXT_MODEL,
        DEFAULT_GEMINI_BALANCED_MODEL,
        DEFAULT_GEMINI_PRO_MODEL,
        DEFAULT_GEMINI_CARBON_MODEL
    )

    val VERIFIED_GEMINI_LIVE_MODELS: List<String> = listOf(
        DEFAULT_GEMINI_LIVE_MODEL,
        FALLBACK_GEMINI_LIVE_MODEL
    )

    val VERIFIED_GEMINI_TEXT_INFO: List<RemoteModelInfo> = listOf(
        RemoteModelInfo(
            id = DEFAULT_GEMINI_TEXT_MODEL,
            displayName = "Gemini 3.5 Flash Lite (Fast / Default)",
            description = "Ultra-fast default for chat, voice tools, and phone automation",
            supportedMethods = setOf("generateContent")
        ),
        RemoteModelInfo(
            id = DEFAULT_GEMINI_BALANCED_MODEL,
            displayName = "Gemini Helium (Balanced Agent)",
            description = "Strong general-purpose reasoning and multi-step tool execution",
            supportedMethods = setOf("generateContent")
        ),
        RemoteModelInfo(
            id = DEFAULT_GEMINI_PRO_MODEL,
            displayName = "Gemini 4 Neon (Deep Reasoning)",
            description = "High-accuracy thinking model for complex tasks and planning",
            supportedMethods = setOf("generateContent")
        ),
        RemoteModelInfo(
            id = DEFAULT_GEMINI_CARBON_MODEL,
            displayName = "Gemini 4 Carbon (Heavy Analysis)",
            description = "Maximum analytical depth for research, code, and audits",
            supportedMethods = setOf("generateContent")
        )
    )

    val VERIFIED_GEMINI_LIVE_INFO: List<RemoteModelInfo> = listOf(
        RemoteModelInfo(
            id = DEFAULT_GEMINI_LIVE_MODEL,
            displayName = "Gemini Live 1 (Primary Voice & Vision)",
            description = "Real-time bidirectional voice and screen vision session",
            supportedMethods = setOf("bidiGenerateContent")
        ),
        RemoteModelInfo(
            id = FALLBACK_GEMINI_LIVE_MODEL,
            displayName = "Gemini 4 Live (Backup Voice)",
            description = "Automatic failover model for real-time voice sessions",
            supportedMethods = setOf("bidiGenerateContent")
        )
    )

    private val NON_CHAT_TOKENS = listOf(
        "embedding",
        "embed-",
        "aqa",
        "imagen",
        "veo-",
        "lyria",
        "whisper",
        "tts",
        "speech",
        "transcribe",
        "moderation",
        "rerank",
        "dall-e",
        "bison",
        "gecko",
        "audio-preview",
        "translate-preview",
        "native-audio",
        "computer-use",
        "robotics",
        "learnlm"
    )

    private val LEGACY_GEMINI_PATTERN = Regex(
        """(^|[-_/.])(gemini-1\.|gemini-2\.0|gemini-2\.5|gemini-3-pro-preview|gemini-3\.1-flash-lite-preview|gemini-4-argon|gemini-3\.6|gemini-3\.8)"""
    )

    private val DEAD_PREVIEW_SUFFIXES = listOf(
        "-preview-12-2025",
        "live-translate-preview",
        "flash-exp",
        "pro-exp",
        "realtime-exp"
    )

    fun cleanModelId(raw: String?): String =
        raw?.trim().orEmpty().removePrefix("models/").trim()

    fun isDeprecatedOrNonChatModel(rawId: String): Boolean {
        val cleaned = cleanModelId(rawId).lowercase()
        if (cleaned.isEmpty()) return true
        if (cleaned == "gemini-3.5-flash") return true
        if (cleaned.contains("3.6") || cleaned.contains("3.8")) return true
        if (LEGACY_GEMINI_PATTERN.containsMatchIn(cleaned)) return true
        if (DEAD_PREVIEW_SUFFIXES.any { cleaned.contains(it) }) return true
        if (NON_CHAT_TOKENS.any { cleaned.contains(it) }) return true
        return false
    }

    fun isLiveModelId(rawId: String): Boolean {
        val cleaned = cleanModelId(rawId).lowercase()
        if (cleaned.isEmpty() || cleaned.contains("duplex") || isDeprecatedOrNonChatModel(cleaned)) return false
        return cleaned in VERIFIED_GEMINI_LIVE_MODELS ||
            cleaned.startsWith("gemini-live") ||
            cleaned.endsWith("-live")
    }

    fun normalizeGeminiTextModel(raw: String?): String {
        val cleaned = cleanModelId(raw)
        val lower = cleaned.lowercase()
        if (cleaned.isEmpty()) return DEFAULT_GEMINI_TEXT_MODEL
        if (lower.startsWith("local:")) return cleaned
        if (isDeprecatedOrNonChatModel(lower) || isLiveModelId(lower)) {
            return DEFAULT_GEMINI_TEXT_MODEL
        }
        return cleaned
    }

    fun normalizeGeminiLiveModel(raw: String?): String {
        val cleaned = cleanModelId(raw)
        val lower = cleaned.lowercase()
        if (lower.contains("duplex")) return DEFAULT_GEMINI_LIVE_MODEL
        if (lower in VERIFIED_GEMINI_LIVE_MODELS) return lower
        if (isLiveModelId(lower)) return cleaned
        return DEFAULT_GEMINI_LIVE_MODEL
    }

    fun filterGeminiRemoteModels(rawModels: List<RemoteModelInfo>): List<RemoteModelInfo> {
        val byId = linkedMapOf<String, RemoteModelInfo>()
        // Always pin verified live models first so users see reliable choices immediately
        VERIFIED_GEMINI_TEXT_INFO.forEach { byId[it.id] = it }
        VERIFIED_GEMINI_LIVE_INFO.forEach { byId[it.id] = it }

        rawModels.forEach { info ->
            val id = cleanModelId(info.id)
            if (!isDeprecatedOrNonChatModel(id)) {
                byId.putIfAbsent(id, info.copy(id = id))
            }
        }
        return byId.values.toList()
    }

    fun filterChatModelIds(rawIds: List<String>, providerId: String = ""): List<String> {
        val filtered = rawIds
            .map { cleanModelId(it) }
            .filter { id ->
                id.isNotBlank() &&
                    !isDeprecatedOrNonChatModel(id) &&
                    !(providerId.equals(ServicesCatalog.ID_GEMINI, ignoreCase = true) && isLiveModelId(id))
            }
            .distinct()
        return if (providerId.equals(ServicesCatalog.ID_GEMINI, ignoreCase = true)) {
            (VERIFIED_GEMINI_TEXT_MODELS + filtered).distinct()
        } else {
            filtered.take(60)
        }
    }

    data class DetectedClipboardKey(
        val providerId: String,
        val displayName: String,
        val apiKey: String
    )

    private val GEMINI_KEY_REGEX = Regex("""^AIza[0-9A-Za-z\-_]{30,50}$""")
    private val GROQ_KEY_REGEX = Regex("""^gsk_[0-9A-Za-z]{20,100}$""")
    private val OPENROUTER_KEY_REGEX = Regex("""^sk-or-[0-9A-Za-z\-_]{20,140}$""")
    private val GENERIC_SK_KEY_REGEX = Regex("""^sk-[0-9A-Za-z\-_]{20,140}$""")

    fun detectApiKeyInText(rawText: String?): DetectedClipboardKey? {
        val candidate = rawText?.trim().orEmpty()
        if (candidate.length < 24 || candidate.length > 200 || candidate.contains('\n') || candidate.contains(' ')) {
            return null
        }
        return when {
            GEMINI_KEY_REGEX.matches(candidate) ->
                DetectedClipboardKey(ServicesCatalog.ID_GEMINI, "Gemini", candidate)
            GROQ_KEY_REGEX.matches(candidate) ->
                DetectedClipboardKey(ServicesCatalog.ID_GROQ, "GroqCloud", candidate)
            OPENROUTER_KEY_REGEX.matches(candidate) ->
                DetectedClipboardKey(ServicesCatalog.ID_OPENROUTER, "OpenRouter", candidate)
            GENERIC_SK_KEY_REGEX.matches(candidate) ->
                DetectedClipboardKey(ServicesCatalog.ID_DEEPSEEK, "DeepSeek / OpenAI", candidate)
            else -> null
        }
    }
}
