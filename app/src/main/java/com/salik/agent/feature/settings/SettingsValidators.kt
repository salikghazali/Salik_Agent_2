package com.salik.agent.feature.settings

import java.net.URI

sealed class ValidationResult {
    data class Valid(val message: String = "OK") : ValidationResult()
    data class Invalid(val errors: List<String>) : ValidationResult()
}

interface CategorySettingsValidator {
    val category: SettingsCategory
    fun validate(key: String, value: Any?): ValidationResult
}

interface SettingsValidationRepository {
    fun category(): SettingsCategory
    fun validate(key: String, value: Any?): ValidationResult
}

class GeneralSettingsValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.GENERAL
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "language" -> if (value in listOf("ur", "en", "hi")) {
            ValidationResult.Valid()
        } else {
            ValidationResult.Invalid(listOf("Unsupported language"))
        }
        "fontScale" -> {
            val f = (value as? Float) ?: 1f
            if (f in 0.85f..1.5f) {
                ValidationResult.Valid()
            } else {
                ValidationResult.Invalid(listOf("Font scale must be 0.85–1.5"))
            }
        }
        else -> ValidationResult.Valid()
    }
}

class AiModelsProvidersValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.AI_MODELS_PROVIDERS
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "modelId" -> if (!value?.toString().isNullOrBlank()) {
            ValidationResult.Valid()
        } else {
            ValidationResult.Invalid(listOf("Model ID cannot be blank"))
        }
        "baseUrl" -> {
            val raw = value?.toString().orEmpty()
            val valid = runCatching {
                val uri = URI(raw)
                uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
            }.getOrDefault(false)
            if (valid) ValidationResult.Valid() else ValidationResult.Invalid(listOf("Endpoint must be a valid HTTPS URL"))
        }
        else -> ValidationResult.Valid()
    }
}

class ApiVaultValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.API_KEYS_VAULT
    override fun category(): SettingsCategory = category
    private val keyRegex = Regex("^[A-Za-z0-9_\\-]{16,128}$")
    override fun validate(key: String, value: Any?): ValidationResult {
        val str = value?.toString().orEmpty()
        return if (keyRegex.matches(str)) {
            ValidationResult.Valid()
        } else {
            ValidationResult.Invalid(listOf("Invalid API Key format. Must not be logged or stored in plaintext."))
        }
    }
}

class VoiceAudioValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.VOICE_AUDIO
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "speechRate" -> {
            val rate = (value as? Float) ?: 1f
            if (rate in 0.5f..2.0f) ValidationResult.Valid() else ValidationResult.Invalid(listOf("Speech rate must be 0.5–2.0"))
        }
        else -> ValidationResult.Valid()
    }
}

class MobileControlValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.MOBILE_CONTROL
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "maxSteps" -> {
            val steps = (value as? Int) ?: 1
            if (steps in 1..30) ValidationResult.Valid() else ValidationResult.Invalid(listOf("Max steps must be between 1 and 30"))
        }
        else -> ValidationResult.Valid()
    }
}

class AgentsTeamsValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.AGENTS_TEAMS
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "agentName" -> if (!value?.toString().isNullOrBlank()) ValidationResult.Valid() else ValidationResult.Invalid(listOf("Agent name is required"))
        else -> ValidationResult.Valid()
    }
}

class SkillsPermissionsValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.SKILLS_PERMISSIONS
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "packageName" -> {
            val pkg = value?.toString().orEmpty()
            if (pkg.isBlank() || pkg.contains('.')) ValidationResult.Valid()
            else ValidationResult.Invalid(listOf("Package name must use reverse-DNS format"))
        }
        else -> ValidationResult.Valid()
    }
}

class MemoryPersonalizationValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.MEMORY_PERSONALIZATION
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "projectId" -> if (!value?.toString().isNullOrBlank()) {
            ValidationResult.Valid()
        } else {
            ValidationResult.Invalid(listOf("projectId is required to prevent cross-project memory leaks"))
        }
        else -> ValidationResult.Valid()
    }
}

class AutomationsSchedulesValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.AUTOMATIONS_SCHEDULES
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "intervalMinutes" -> {
            val mins = (value as? Int) ?: 15
            if (mins >= 15) ValidationResult.Valid() else ValidationResult.Invalid(listOf("Minimum WorkManager interval is 15 minutes"))
        }
        else -> ValidationResult.Valid()
    }
}

class IntegrationsValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.INTEGRATIONS
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "webhookUrl" -> {
            val raw = value?.toString().orEmpty()
            if (raw.startsWith("https://")) ValidationResult.Valid()
            else ValidationResult.Invalid(listOf("Webhook URL must use HTTPS"))
        }
        else -> ValidationResult.Valid()
    }
}

class WorkspaceFilesValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.WORKSPACE_FILES
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "relativePath" -> {
            val p = value?.toString().orEmpty().replace("\\", "/")
            if (!p.contains("..") && !p.startsWith("/")) ValidationResult.Valid()
            else ValidationResult.Invalid(listOf("Path traversal segments are prohibited"))
        }
        else -> ValidationResult.Valid()
    }
}

class SecurityPrivacyValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.SECURITY_PRIVACY
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "requireApprovalForSend" -> if (value == false) {
            ValidationResult.Invalid(listOf("Approval gate cannot be disabled for external send actions"))
        } else {
            ValidationResult.Valid()
        }
        else -> ValidationResult.Valid()
    }
}

class NotificationsSettingsValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.NOTIFICATIONS
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = ValidationResult.Valid()
}

class BackupRestoreValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.BACKUP_RESTORE
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = when (key) {
        "passphrase" -> if ((value?.toString()?.length ?: 0) >= 8) {
            ValidationResult.Valid()
        } else {
            ValidationResult.Invalid(listOf("Backup passphrase must be at least 8 characters"))
        }
        else -> ValidationResult.Valid()
    }
}

class DiagnosticsAboutValidator : CategorySettingsValidator, SettingsValidationRepository {
    override val category = SettingsCategory.DIAGNOSTICS_ABOUT
    override fun category(): SettingsCategory = category
    override fun validate(key: String, value: Any?): ValidationResult = ValidationResult.Valid()
}

class SettingsValidatorRegistry(
    private val validators: Map<SettingsCategory, CategorySettingsValidator> = defaultValidators()
) {
    fun validate(category: SettingsCategory, key: String, value: Any?): ValidationResult =
        validators[category]?.validate(key, value) ?: ValidationResult.Valid()

    fun registeredCategories(): Set<SettingsCategory> = validators.keys

    companion object {
        fun defaultValidators(): Map<SettingsCategory, CategorySettingsValidator> = mapOf(
            SettingsCategory.GENERAL to GeneralSettingsValidator(),
            SettingsCategory.AI_MODELS_PROVIDERS to AiModelsProvidersValidator(),
            SettingsCategory.API_KEYS_VAULT to ApiVaultValidator(),
            SettingsCategory.VOICE_AUDIO to VoiceAudioValidator(),
            SettingsCategory.MOBILE_CONTROL to MobileControlValidator(),
            SettingsCategory.AGENTS_TEAMS to AgentsTeamsValidator(),
            SettingsCategory.SKILLS_PERMISSIONS to SkillsPermissionsValidator(),
            SettingsCategory.MEMORY_PERSONALIZATION to MemoryPersonalizationValidator(),
            SettingsCategory.AUTOMATIONS_SCHEDULES to AutomationsSchedulesValidator(),
            SettingsCategory.INTEGRATIONS to IntegrationsValidator(),
            SettingsCategory.WORKSPACE_FILES to WorkspaceFilesValidator(),
            SettingsCategory.SECURITY_PRIVACY to SecurityPrivacyValidator(),
            SettingsCategory.NOTIFICATIONS to NotificationsSettingsValidator(),
            SettingsCategory.BACKUP_RESTORE to BackupRestoreValidator(),
            SettingsCategory.DIAGNOSTICS_ABOUT to DiagnosticsAboutValidator()
        )
    }
}
