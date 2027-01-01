package com.salik.agent.domain.ai

data class AiRequest(
    val provider: String,
    val model: String,
    val prompt: String
)

data class AiResponse(
    val text: String,
    val latencyMs: Long
)

interface AiProvider {
    suspend fun generate(request: AiRequest): AiResponse
}

class MultiProviderGateway(
    private val providers: Map<String, AiProvider>,
    private val retryHelper: suspend (suspend () -> AiResponse) -> AiResponse
) {
    suspend fun execute(request: AiRequest): AiResponse {
        val provider = providers[request.provider]
            ?: error("Provider ${request.provider} not configured")
        return retryHelper { provider.generate(request) }
    }
}
