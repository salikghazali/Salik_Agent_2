package com.salik.agent.data.remote

import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.KeyHealthStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * Coordinates ordered multi-key failover across Gemini API keys (on 429, 401, 403, 5xx)
 * with per-key cooldowns, and falls back to the optional OpenAI-compatible endpoint.
 */
class LlmFailoverRouter(
    private val keyVaultRepository: KeyVaultRepository,
    private val settingsRepository: SettingsRepository,
    private val cooldownTracker: KeyCooldownTracker,
    private val geminiApiClient: GeminiApiClient = GeminiApiClient(),
    private val openAiCompatClient: OpenAiCompatClient = OpenAiCompatClient(),
    private val localLlmClient: com.salik.agent.data.localai.LocalLlmClient? = null,
    private val servicesStore: com.salik.agent.data.local.ServicesStore? = null,
    private val serviceProviderClient: ServiceProviderClient = ServiceProviderClient(
        geminiApiClient = geminiApiClient
    )
) {
    fun cancelLocalGeneration() {
        localLlmClient?.cancelCurrentGeneration()
    }

    suspend fun fetchAvailableModels(): Result<List<RemoteModelInfo>> {
        val vault = keyVaultRepository.vaultFlow.first()
        val eligibleKeys = vault.geminiKeys.filter {
            it.enabled && it.status == KeyHealthStatus.READY
        }
        if (eligibleKeys.isEmpty()) {
            return Result.failure(IllegalStateException("NO_KEYS_CONFIGURED"))
        }

        val ordered = orderByCooldown(eligibleKeys)
        var lastError: Throwable? = null

        for (entry in ordered) {
            val apiKey = keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrElse {
                lastError = it
                continue
            }
            try {
                val models = geminiApiClient.fetchModels(apiKey)
                cooldownTracker.clearKey(entry.id)
                return Result.success(models)
            } catch (err: LlmHttpException) {
                lastError = err
                if (err.isFailoverEligible) {
                    cooldownTracker.markFailure(
                        keyId = entry.id,
                        statusCode = err.statusCode,
                        retryAfterSeconds = err.retryAfterSeconds,
                        rawReason = err.message
                    )
                    continue
                } else {
                    return Result.failure(err)
                }
            } catch (err: Throwable) {
                lastError = err
                continue
            }
        }
        return Result.failure(
            lastError ?: IllegalStateException("Unable to load models from Gemini API")
        )
    }

    fun streamChat(
        systemInstruction: String,
        history: List<ChatTurn>
    ): Flow<LlmStreamEvent> = flow {
        val prefs = settingsRepository.preferencesFlow.first()
        val vault = keyVaultRepository.vaultFlow.first()
        val eligibleGeminiKeys = vault.geminiKeys.filter {
            it.enabled && it.status == KeyHealthStatus.READY
        }
        val orderedGemini = orderByCooldown(eligibleGeminiKeys)
        val hasOpenAi = prefs.openAiEnabled &&
            prefs.openAiBaseUrl.startsWith("https://", ignoreCase = true) &&
            prefs.openAiModel.isNotBlank() &&
            vault.hasOpenAiKey &&
            !vault.openAiKeyCorrupted

        if (localLlmClient != null &&
            com.salik.agent.data.localai.LocalModelCatalog.isLocalModelKey(prefs.textModel)
        ) {
            localLlmClient.streamOfflineReply(history, prefs.textModel).collect { emit(it) }
            return@flow
        }

        val effectiveSystemInstruction = com.salik.agent.core.agent.DeviceContextProvider.buildSystemInstruction(
            context = null,
            language = prefs.language,
            extraInstruction = listOf(prefs.buildPersonaInstruction(), systemInstruction)
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
        )

        if (orderedGemini.isEmpty() && !hasOpenAi) {
            if (tryConfiguredServicesFallback(effectiveSystemInstruction, history, emit = { emit(it) })) {
                return@flow
            }
            if (localLlmClient != null) {
                localLlmClient.streamOfflineReply(history, prefs.textModel).collect { emit(it) }
                return@flow
            }
            throw IllegalStateException("NO_KEYS_CONFIGURED")
        }

        var lastError: Throwable? = null

        for ((index, entry) in orderedGemini.withIndex()) {
            val apiKey = keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrElse {
                lastError = it
                continue
            }
            var emittedDelta = false
            try {
                geminiApiClient.streamChat(
                    apiKey = apiKey,
                    model = prefs.textModel,
                    systemInstruction = effectiveSystemInstruction,
                    history = history
                ).collect { event ->
                    if (event is LlmStreamEvent.Delta) emittedDelta = true
                    emit(event)
                }
                cooldownTracker.clearKey(entry.id)
                return@flow
            } catch (err: LlmHttpException) {
                lastError = err
                if (!emittedDelta && err.isFailoverEligible) {
                    cooldownTracker.markFailure(
                        keyId = entry.id,
                        statusCode = err.statusCode,
                        retryAfterSeconds = err.retryAfterSeconds,
                        rawReason = err.message
                    )
                    val nextLabel = orderedGemini.getOrNull(index + 1)?.label
                        ?: if (hasOpenAi) OpenAiCompatClient.PROVIDER_LABEL else "backup model"
                    emit(
                        LlmStreamEvent.FailoverNotice(
                            fromKeyLabel = entry.label,
                            statusCode = err.statusCode,
                            toTargetLabel = nextLabel
                        )
                    )
                    continue
                }
                throw LlmHttpException(
                    statusCode = err.statusCode,
                    retryAfterSeconds = err.retryAfterSeconds,
                    message = KeyMasker.redactSecrets(err.message)
                )
            } catch (err: java.io.IOException) {
                lastError = err
                if (!emittedDelta) {
                    cooldownTracker.markFailure(
                        keyId = entry.id,
                        statusCode = 503,
                        retryAfterSeconds = 10L,
                        rawReason = err.message ?: "Network error"
                    )
                    val nextLabel = orderedGemini.getOrNull(index + 1)?.label
                        ?: if (hasOpenAi) OpenAiCompatClient.PROVIDER_LABEL else "backup model"
                    emit(
                        LlmStreamEvent.FailoverNotice(
                            fromKeyLabel = entry.label,
                            statusCode = 503,
                            toTargetLabel = nextLabel
                        )
                    )
                    continue
                }
                throw err
            }
        }

        if (hasOpenAi) {
            val openAiKey = keyVaultRepository.getDecryptedOpenAiKey().getOrNull()
            if (!openAiKey.isNullOrBlank()) {
                var emittedAny = false
                val openAiSucceeded = runCatching {
                    openAiCompatClient.streamChat(
                        baseUrl = prefs.openAiBaseUrl,
                        apiKey = openAiKey,
                        model = prefs.openAiModel,
                        systemInstruction = effectiveSystemInstruction,
                        history = history
                    ).collect { event ->
                        if (event is LlmStreamEvent.Delta) emittedAny = true
                        emit(event)
                    }
                    true
                }.getOrElse { err ->
                    lastError = err
                    false
                }
                if (openAiSucceeded && emittedAny) {
                    return@flow
                }
            }
        }

        if (tryConfiguredServicesFallback(effectiveSystemInstruction, history, emit = { emit(it) }, fromLabel = prefs.textModel)) {
            return@flow
        }

        if (localLlmClient != null && prefs.textModel.isNotBlank()) {
            val emittedLocal = runCatching {
                emit(
                    LlmStreamEvent.FailoverNotice(
                        fromKeyLabel = prefs.textModel,
                        statusCode = 503,
                        toTargetLabel = "Offline Backup Model"
                    )
                )
                var gotDelta = false
                localLlmClient.streamOfflineReply(history, prefs.textModel).collect { evt ->
                    if (evt is LlmStreamEvent.Delta) gotDelta = true
                    emit(evt)
                }
                gotDelta
            }.getOrDefault(false)
            if (emittedLocal) return@flow
        }

        throw lastError ?: IllegalStateException("All configured API keys failed")
    }

    private suspend fun tryConfiguredServicesFallback(
        systemInstruction: String,
        history: List<ChatTurn>,
        emit: suspend (LlmStreamEvent) -> Unit,
        fromLabel: String = "primary model"
    ): Boolean {
        val store = servicesStore ?: return false
        val state = store.stateFlow.first()
        if (!state.useAsFallback) return false
        val candidates = state.services.filter { it.enabled && it.isVerified }
        for (entry in candidates) {
            val spec = ServicesCatalog.findById(entry.providerId) ?: continue
            val apiKey = if (spec.requiresApiKey) {
                store.getDecryptedApiKey(entry.providerId).orEmpty()
            } else ""
            if (spec.requiresApiKey && apiKey.isBlank()) continue
            val model = entry.effectiveModelId()
            val baseUrl = entry.effectiveBaseUrl()
            emit(
                LlmStreamEvent.FailoverNotice(
                    fromKeyLabel = fromLabel,
                    statusCode = 429,
                    toTargetLabel = "${spec.displayName} (${model.ifBlank { "backup" }})"
                )
            )
            var emittedAny = false
            val succeeded = runCatching {
                when (spec.protocol) {
                    ServiceProtocol.LOCAL_OFFLINE -> {
                        localLlmClient?.streamOfflineReply(history, model)?.collect { evt ->
                            if (evt is LlmStreamEvent.Delta) emittedAny = true
                            emit(evt)
                        }
                    }
                    ServiceProtocol.GEMINI_NATIVE -> {
                        geminiApiClient.streamChat(apiKey, model, systemInstruction, history).collect { evt ->
                            if (evt is LlmStreamEvent.Delta) emittedAny = true
                            emit(evt)
                        }
                    }
                    ServiceProtocol.ANTHROPIC_MESSAGES -> {
                        serviceProviderClient.streamAnthropicChat(baseUrl, apiKey, model, systemInstruction, history).collect { evt ->
                            if (evt is LlmStreamEvent.Delta) emittedAny = true
                            emit(evt)
                        }
                    }
                    ServiceProtocol.OPENAI_COMPATIBLE -> {
                        openAiCompatClient.streamChat(baseUrl, apiKey, model, systemInstruction, history).collect { evt ->
                            if (evt is LlmStreamEvent.Delta) emittedAny = true
                            emit(evt)
                        }
                    }
                }
                emittedAny
            }.getOrDefault(false)
            if (succeeded) return true
        }
        return false
    }

    private fun orderByCooldown(
        keys: List<com.salik.agent.data.model.KeyEntrySummary>
    ): List<com.salik.agent.data.model.KeyEntrySummary> {
        val readyNow = keys.filterNot { cooldownTracker.isInCooldown(it.id) }
        val cooling = keys.filter { cooldownTracker.isInCooldown(it.id) }
            .sortedBy { cooldownTracker.getCooldown(it.id)?.cooldownUntilMs ?: Long.MAX_VALUE }
        // Try non-cooldown keys first in priority order; keep cooling keys at the end as last resort.
        return readyNow + cooling
    }
}
