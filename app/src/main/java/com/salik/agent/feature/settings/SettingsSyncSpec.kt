package com.salik.agent.feature.settings

import com.salik.agent.data.model.UserPreferences

/**
 * Single source of truth describing active vs. deprecated Settings keys
 * so ghost/legacy UI toggles never appear after upgrading to Continuous Live Voice
 * and Universal Accessibility Automation.
 */
object SettingsSyncSpec {

    val deprecatedKeys = setOf(
        "handsfree_enabled",
        "push_to_talk_enabled",
        "show_attachment_icons",
        "show_all_settings_row",
        "whatsapp_only_mode",
        "home_show_phone_overview",
        "home_show_setup_signals",
        "home_show_quick_actions_grid",
        "home_show_system_status_card"
    )

    val activeFeatureFlags = setOf(
        "continuous_live_voice",
        "gemini_live_auto_vad",
        "universal_ui_engine",
        "whatsapp_smart_search",
        "local_reasoning_filter",
        "local_fallback_model",
        "approval_hash_invalidation",
        "idempotent_send_evidence",
        "dns_rebinding_guard",
        "path_traversal_guard",
        "project_scoped_memory",
        "stale_snapshot_guard"
    )

    val allowedVoiceModes = listOf("CONTINUOUS_LIVE")

    // Verified Live models aligned with ModelFilter (gemini-2.0-flash-exp is blacklisted)
    val allowedLiveModels = listOf(
        UserPreferences.DEFAULT_LIVE_MODEL,
        UserPreferences.FALLBACK_LIVE_MODEL
    )

    val vadStartOptions = listOf(
        "START_SENSITIVITY_HIGH" to "HIGH",
        "START_SENSITIVITY_LOW" to "LOW"
    )

    val vadEndOptions = listOf(
        "END_SENSITIVITY_LOW" to "LOW",
        "END_SENSITIVITY_HIGH" to "HIGH"
    )

    const val DEFAULT_VOICE_MODE = "CONTINUOUS_LIVE"
    const val DEFAULT_VAD_START_SENSITIVITY = "START_SENSITIVITY_HIGH"
    const val DEFAULT_VAD_END_SENSITIVITY = "END_SENSITIVITY_LOW"
    const val DEFAULT_VAD_PREFIX_PADDING_MS = 300
    const val DEFAULT_VAD_SILENCE_DURATION_MS = 800
    const val MIN_VAD_SILENCE_MS = 400
    const val MAX_VAD_SILENCE_MS = 1500

    const val DEFAULT_MAX_LOCAL_TOKENS = 1024
    const val DEFAULT_LOCAL_CONTEXT = 2048
    const val DEFAULT_LOCAL_TEMPERATURE = 0.6f
    const val DEFAULT_LOCAL_TOP_P = 0.95f
    const val DEFAULT_FALLBACK_LOCAL_MODEL = "qwen2.5-0.5b-instruct"

    val defaultAllowedPackages = listOf(
        "com.whatsapp" to "WhatsApp",
        "com.google.android.youtube" to "YouTube",
        "com.google.android.googlequicksearchbox" to "Google",
        "com.android.chrome" to "Chrome",
        "com.google.android.documentsui" to "Files",
        "com.android.settings" to "Settings"
    )

    val approvalRequiredActions = listOf(
        "Send Message (WhatsApp / SMS)",
        "Delete File or Archive",
        "Place Phone Call",
        "Payment / Checkout Action"
    )

    fun normalizeVadStart(raw: String?): String = when (raw?.uppercase()?.trim()) {
        "LOW", "START_SENSITIVITY_LOW" -> "START_SENSITIVITY_LOW"
        else -> DEFAULT_VAD_START_SENSITIVITY
    }

    fun normalizeVadEnd(raw: String?): String = when (raw?.uppercase()?.trim()) {
        "HIGH", "END_SENSITIVITY_HIGH" -> "END_SENSITIVITY_HIGH"
        else -> DEFAULT_VAD_END_SENSITIVITY
    }
}

data class SyncedAutomationApp(
    val packageName: String,
    val label: String,
    val enabled: Boolean
)

data class SettingsSyncState(
    val voiceMode: String = SettingsSyncSpec.DEFAULT_VOICE_MODE,
    val vadStartSensitivity: String = SettingsSyncSpec.DEFAULT_VAD_START_SENSITIVITY,
    val vadEndSensitivity: String = SettingsSyncSpec.DEFAULT_VAD_END_SENSITIVITY,
    val vadPrefixPaddingMs: Int = SettingsSyncSpec.DEFAULT_VAD_PREFIX_PADDING_MS,
    val vadSilenceDurationMs: Int = SettingsSyncSpec.DEFAULT_VAD_SILENCE_DURATION_MS,
    val inputTranscriptionEnabled: Boolean = true,
    val outputTranscriptionEnabled: Boolean = true,
    val continuousLiveVadEnabled: Boolean = true,
    val universalUiEngineEnabled: Boolean = true,
    val whatsAppSmartSearchFallback: Boolean = true,
    val disabledAutomationPackages: Set<String> = emptySet(),
    val localReasoningFilterEnabled: Boolean = true,
    val localMaxTokens: Int = SettingsSyncSpec.DEFAULT_MAX_LOCAL_TOKENS,
    val localContextSize: Int = SettingsSyncSpec.DEFAULT_LOCAL_CONTEXT,
    val localTemperature: Float = SettingsSyncSpec.DEFAULT_LOCAL_TEMPERATURE,
    val localTopP: Float = SettingsSyncSpec.DEFAULT_LOCAL_TOP_P,
    val localShowReasoning: Boolean = false,
    val localFallbackModelId: String = SettingsSyncSpec.DEFAULT_FALLBACK_LOCAL_MODEL,
    val homePinnedPluginIds: Set<String> = emptySet()
)
