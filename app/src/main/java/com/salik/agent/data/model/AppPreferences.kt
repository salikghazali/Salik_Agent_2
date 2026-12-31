package com.salik.agent.data.model

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    URDU("ur"),
    HINDI("hi");

    val isRtl: Boolean get() = this == URDU

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: LIGHT
    }
}

enum class AppPalette(val storageKey: String) {
    AURORA("aurora"),
    CALM_TEAL("calm_teal"),
    MIDNIGHT_INDIGO("midnight_indigo"),
    SUNSET_AMBER("sunset_amber");

    companion object {
        fun fromKey(key: String?): AppPalette =
            entries.firstOrNull { it.storageKey == key } ?: AURORA
    }
}

enum class AgentIntelligenceMode(val storageKey: String, val labelEn: String, val labelUr: String, val labelHi: String) {
    AUTO("auto", "Auto", "خودکار", "ऑटो"),
    FAST("fast", "Fast", "تیز", "फ़ास्ट"),
    THINKING("thinking", "Thinking", "گہری سوچ", "थिंकिंग"),
    DEEP_RESEARCH("deep_research", "Research", "گہری تحقیق", "रिसर्च");

    fun label(lang: AppLanguage): String = when (lang) {
        AppLanguage.URDU -> labelUr
        AppLanguage.HINDI -> labelHi
        AppLanguage.ENGLISH -> labelEn
    }

    companion object {
        fun fromKey(key: String?): AgentIntelligenceMode =
            entries.firstOrNull { it.storageKey == key } ?: AUTO
    }
}

enum class LiveIdleTimeout(val minutes: Int?) {
    OFF(null),
    TWO_MIN(2),
    FIVE_MIN(5),
    FIFTEEN_MIN(15);

    companion object {
        fun fromMinutes(raw: Int?): LiveIdleTimeout = when (raw) {
            2 -> TWO_MIN
            5 -> FIVE_MIN
            15 -> FIFTEEN_MIN
            else -> OFF
        }
    }
}

enum class KeyHealthStatus {
    READY,
    DISABLED,
    CORRUPTED
}

enum class AssistantPersona(
    val storageKey: String,
    val labelEn: String,
    val labelUr: String,
    val styleInstruction: String
) {
    CALM_MENTOR(
        "calm_mentor",
        "Calm Mentor",
        "پُرسکون رہنما",
        "Adopt a calm, patient, structured mentoring tone."
    ),
    CONCISE_EXEC(
        "concise_exec",
        "Concise Executive",
        "مختصر و دوٹوک",
        "Be brief, direct, action-oriented, and avoid fluff."
    ),
    WARM_COMPANION(
        "warm_companion",
        "Warm Companion",
        "خوش مزاج دوست",
        "Be warm, empathetic, conversational, and encouraging."
    ),
    STRICT_ANALYST(
        "strict_analyst",
        "Strict Analyst",
        "باریک بین تجزیہ کار",
        "Think critically, check assumptions, highlight risks, and stay objective."
    ),
    URDU_POET(
        "urdu_poet",
        "Adabi / Poetic",
        "ادبی و شاعرانہ",
        "Use graceful, articulate phrasing with subtle literary warmth when appropriate."
    );

    companion object {
        fun fromKey(key: String?): AssistantPersona =
            entries.firstOrNull { it.storageKey == key } ?: CALM_MENTOR
    }
}

enum class GeminiLiveVoice(
    val voiceName: String,
    val isMale: Boolean,
    val description: String
) {
    // Male voices
    PUCK("Puck", true, "Upbeat, lively and friendly"),
    CHARON("Charon", true, "Informative, calm and deep"),
    FENRIR("Fenrir", true, "Confident, energetic and bold"),
    ORUS("Orus", true, "Steady, clear and composed"),

    // Female voices
    KORE("Kore", false, "Firm, clear and articulate"),
    AOEDE("Aoede", false, "Warm, expressive and natural"),
    LEDA("Leda", false, "Gentle, youthful and bright"),
    ZEPHYR("Zephyr", false, "Soft, airy and soothing");

    val genderLabel: String get() = if (isMale) "Male" else "Female"

    companion object {
        val maleVoices: List<GeminiLiveVoice> = entries.filter { it.isMale }
        val femaleVoices: List<GeminiLiveVoice> = entries.filter { !it.isMale }

        fun fromName(raw: String?): GeminiLiveVoice =
            entries.firstOrNull { it.voiceName.equals(raw?.trim(), ignoreCase = true) } ?: PUCK
    }
}

enum class SpeechLanguage(
    val storageKey: String,
    val labelShort: String,
    val labelFull: String,
    val bcp47Hint: String,
    val promptHint: String
) {
    AUTO(
        "auto",
        "Auto",
        "Auto-Detect (Urdu / Hindi / EN)",
        "",
        "Auto-detect Urdu, Roman Urdu, Hindi, and English code-switching."
    ),
    URDU(
        "ur",
        "اردو",
        "اردو (Urdu)",
        "ur-PK",
        "Understand and transcribe spoken Urdu (ur-PK/ur-IN) accurately in Urdu script."
    ),
    HINDI(
        "hi",
        "हिन्दी",
        "हिन्दी (Hindi)",
        "hi-IN",
        "Understand and transcribe spoken Hindi (hi-IN) accurately in Devanagari script."
    ),
    ENGLISH(
        "en",
        "EN",
        "English",
        "en-IN",
        "Understand and transcribe spoken English (en-IN/en-US) accurately."
    );

    companion object {
        fun fromKey(key: String?): SpeechLanguage =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: AUTO
    }
}

enum class GeminiTtsModel(val modelId: String, val label: String) {
    FAST("gemini-3.8-flash-lite-tts", "3.8 Flash Lite (Fast)"),
    STUDIO("gemini-3.8-flash-tts", "3.8 Flash (Studio)");

    companion object {
        fun normalize(raw: String?): String =
            entries.firstOrNull { it.modelId.equals(raw?.trim(), ignoreCase = true) }?.modelId
                ?: FAST.modelId
    }
}

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val themePalette: AppPalette = AppPalette.AURORA,
    val dynamicColor: Boolean = false,
    val textModel: String = DEFAULT_TEXT_MODEL,
    val liveModel: String = DEFAULT_LIVE_MODEL,
    val liveVoiceName: String = DEFAULT_LIVE_VOICE,
    val ttsModel: String = GeminiTtsModel.FAST.modelId,
    val speechLanguage: SpeechLanguage = SpeechLanguage.AUTO,
    val dictationAutoSend: Boolean = false,
    val autoSpeakReplies: Boolean = false,
    val defaultAudioRoute: String = "SPEAKER",
    val liveIdleTimeout: LiveIdleTimeout = LiveIdleTimeout.FIVE_MIN,
    val openAiEnabled: Boolean = false,
    val openAiBaseUrl: String = "",
    val openAiModel: String = "",
    val assistantName: String = DEFAULT_ASSISTANT_NAME,
    val persona: AssistantPersona = AssistantPersona.CALM_MENTOR,
    val intelligenceMode: AgentIntelligenceMode = AgentIntelligenceMode.AUTO
) {
    fun buildPersonaInstruction(): String {
        val safeName = assistantName.trim().ifEmpty { DEFAULT_ASSISTANT_NAME }
        return "Your name is $safeName. ${persona.styleInstruction}"
    }

    companion object {
        const val DEFAULT_TEXT_MODEL = com.salik.agent.data.remote.ModelFilter.DEFAULT_GEMINI_TEXT_MODEL
        const val DEFAULT_BALANCED_MODEL = com.salik.agent.data.remote.ModelFilter.DEFAULT_GEMINI_BALANCED_MODEL
        const val DEFAULT_PRO_MODEL = com.salik.agent.data.remote.ModelFilter.DEFAULT_GEMINI_PRO_MODEL
        const val DEFAULT_CARBON_MODEL = com.salik.agent.data.remote.ModelFilter.DEFAULT_GEMINI_CARBON_MODEL
        const val DEFAULT_LIVE_MODEL = com.salik.agent.data.remote.ModelFilter.DEFAULT_GEMINI_LIVE_MODEL
        const val FALLBACK_LIVE_MODEL = com.salik.agent.data.remote.ModelFilter.FALLBACK_GEMINI_LIVE_MODEL
        const val DEFAULT_LIVE_VOICE = "Puck"
        const val DEFAULT_ASSISTANT_NAME = "Salik"

        val VERIFIED_TEXT_MODELS: List<String>
            get() = com.salik.agent.data.remote.ModelFilter.VERIFIED_GEMINI_TEXT_MODELS

        val VERIFIED_LIVE_MODELS: List<String>
            get() = com.salik.agent.data.remote.ModelFilter.VERIFIED_GEMINI_LIVE_MODELS

        fun normalizeTextModel(raw: String?): String =
            com.salik.agent.data.remote.ModelFilter.normalizeGeminiTextModel(raw)

        fun normalizeLiveModel(raw: String?): String =
            com.salik.agent.data.remote.ModelFilter.normalizeGeminiLiveModel(raw)

        fun normalizeVoiceName(raw: String?): String = GeminiLiveVoice.fromName(raw).voiceName

        fun normalizeAudioRoute(raw: String?): String = when (raw?.trim()?.uppercase()) {
            "BLUETOOTH" -> "BLUETOOTH"
            "EARPIECE" -> "EARPIECE"
            else -> "SPEAKER"
        }
    }
}

/**
 * UI-safe key metadata. Never carries the decrypted secret value.
 */
data class KeyEntrySummary(
    val id: String,
    val label: String,
    val maskedPreview: String,
    val enabled: Boolean,
    val priorityOrder: Int,
    val createdAtMs: Long,
    val status: KeyHealthStatus
)

data class VaultSnapshot(
    val geminiKeys: List<KeyEntrySummary> = emptyList(),
    val hasOpenAiKey: Boolean = false,
    val openAiMaskedPreview: String = "",
    val openAiKeyCorrupted: Boolean = false,
    val cipherLabel: String = "Android Keystore · AES-256-GCM",
    val loadError: String? = null
) {
    val activeGeminiKeyCount: Int
        get() = geminiKeys.count { it.enabled && it.status == KeyHealthStatus.READY }
}
