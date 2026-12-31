package com.salik.agent.data.remote

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.ui.graphics.vector.ImageVector

enum class ServiceProtocol {
    LOCAL_OFFLINE,
    GEMINI_NATIVE,
    ANTHROPIC_MESSAGES,
    OPENAI_COMPATIBLE
}

/**
 * Definition of one supported AI service provider in the Aurora Pro Services Manager.
 * All providers are 100% free-to-configure with user keys or offline local weights.
 */
data class ServiceProviderSpec(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val protocol: ServiceProtocol,
    val defaultBaseUrl: String,
    val defaultModelId: String,
    val keyPortalUrl: String,
    val keyPortalDisplay: String,
    val iconKey: String,
    val requiresApiKey: Boolean = true,
    val editableBaseUrl: Boolean = false
)

object ServicesCatalog {
    const val ID_LOCAL = "local_offline"
    const val ID_GEMINI = "gemini"
    const val ID_DEEPSEEK = "deepseek"
    const val ID_GROQ = "groq"
    const val ID_OPENROUTER = "openrouter"
    const val ID_OPENAI = "openai"
    const val ID_ANTHROPIC = "anthropic"
    const val ID_MISTRAL = "mistral"
    const val ID_PERPLEXITY = "perplexity"
    const val ID_HUGGINGFACE = "huggingface"
    const val ID_TOGETHER = "together"
    const val ID_FIREWORKS = "fireworks"
    const val ID_CEREBRAS = "cerebras"
    const val ID_NVIDIA = "nvidia"
    const val ID_XAI = "xai"
    const val ID_MOONSHOT = "moonshot"
    const val ID_OLLAMA_CLOUD = "ollama_cloud"
    const val ID_CUSTOM = "custom_openai"

    val allProviders: List<ServiceProviderSpec> = listOf(
        ServiceProviderSpec(
            id = ID_LOCAL,
            displayName = "Local Model (Offline)",
            subtitle = "On-device MediaPipe · DeepSeek-R1 & Qwen",
            protocol = ServiceProtocol.LOCAL_OFFLINE,
            defaultBaseUrl = "local://on-device",
            defaultModelId = "local:deepseek-r1-distill-qwen-1.5b",
            keyPortalUrl = "",
            keyPortalDisplay = "No API key required · runs privately on phone",
            iconKey = "memory",
            requiresApiKey = false
        ),
        ServiceProviderSpec(
            id = ID_GEMINI,
            displayName = "Gemini",
            subtitle = "Google AI Studio · Fast & Multimodal",
            protocol = ServiceProtocol.GEMINI_NATIVE,
            defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
            defaultModelId = "gemini-3.5-flash-lite",
            keyPortalUrl = "https://aistudio.google.com/apikey",
            keyPortalDisplay = "aistudio.google.com/apikey",
            iconKey = "sparkles"
        ),
        ServiceProviderSpec(
            id = ID_DEEPSEEK,
            displayName = "DeepSeek",
            subtitle = "Reasoning & Coding (R1 / Chat)",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.deepseek.com/v1",
            defaultModelId = "deepseek-chat",
            keyPortalUrl = "https://platform.deepseek.com/api_keys",
            keyPortalDisplay = "platform.deepseek.com/api_keys",
            iconKey = "psychology"
        ),
        ServiceProviderSpec(
            id = ID_GROQ,
            displayName = "GroqCloud",
            subtitle = "Ultra-fast LPU inference (Free tier)",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.groq.com/openai/v1",
            defaultModelId = "llama-3.3-70b-versatile",
            keyPortalUrl = "https://console.groq.com/keys",
            keyPortalDisplay = "console.groq.com/keys",
            iconKey = "bolt"
        ),
        ServiceProviderSpec(
            id = ID_OPENROUTER,
            displayName = "OpenRouter",
            subtitle = "Multi-model router with free endpoints",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://openrouter.ai/api/v1",
            defaultModelId = "deepseek/deepseek-r1:free",
            keyPortalUrl = "https://openrouter.ai/keys",
            keyPortalDisplay = "openrouter.ai/keys",
            iconKey = "route"
        ),
        ServiceProviderSpec(
            id = ID_OPENAI,
            displayName = "OpenAI",
            subtitle = "GPT-4o / o-series reasoning models",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.openai.com/v1",
            defaultModelId = "gpt-4o-mini",
            keyPortalUrl = "https://platform.openai.com/api-keys",
            keyPortalDisplay = "platform.openai.com/api-keys",
            iconKey = "bot"
        ),
        ServiceProviderSpec(
            id = ID_ANTHROPIC,
            displayName = "Anthropic",
            subtitle = "Claude Sonnet & Haiku models",
            protocol = ServiceProtocol.ANTHROPIC_MESSAGES,
            defaultBaseUrl = "https://api.anthropic.com/v1",
            defaultModelId = "claude-3-5-sonnet-latest",
            keyPortalUrl = "https://console.anthropic.com/settings/keys",
            keyPortalDisplay = "console.anthropic.com/settings/keys",
            iconKey = "hub"
        ),
        ServiceProviderSpec(
            id = ID_MISTRAL,
            displayName = "Mistral",
            subtitle = "Mistral Large & Codestral",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.mistral.ai/v1",
            defaultModelId = "mistral-small-latest",
            keyPortalUrl = "https://console.mistral.ai/api-keys",
            keyPortalDisplay = "console.mistral.ai/api-keys",
            iconKey = "speed"
        ),
        ServiceProviderSpec(
            id = ID_PERPLEXITY,
            displayName = "Perplexity",
            subtitle = "Web-grounded Sonar search models",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.perplexity.ai",
            defaultModelId = "sonar",
            keyPortalUrl = "https://www.perplexity.ai/settings/api",
            keyPortalDisplay = "perplexity.ai/settings/api",
            iconKey = "public"
        ),
        ServiceProviderSpec(
            id = ID_HUGGINGFACE,
            displayName = "Hugging Face",
            subtitle = "Serverless Inference Providers",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://router.huggingface.co/v1",
            defaultModelId = "Qwen/Qwen2.5-72B-Instruct",
            keyPortalUrl = "https://huggingface.co/settings/tokens",
            keyPortalDisplay = "huggingface.co/settings/tokens",
            iconKey = "code"
        ),
        ServiceProviderSpec(
            id = ID_TOGETHER,
            displayName = "Together AI",
            subtitle = "Fast open-weights hosting",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.together.xyz/v1",
            defaultModelId = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            keyPortalUrl = "https://api.together.ai/settings/api-keys",
            keyPortalDisplay = "api.together.ai/settings/api-keys",
            iconKey = "cloud"
        ),
        ServiceProviderSpec(
            id = ID_FIREWORKS,
            displayName = "Fireworks AI",
            subtitle = "Low-latency open model API",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.fireworks.ai/inference/v1",
            defaultModelId = "accounts/fireworks/models/llama-v3p3-70b-instruct",
            keyPortalUrl = "https://fireworks.ai/account/api-keys",
            keyPortalDisplay = "fireworks.ai/account/api-keys",
            iconKey = "rocket"
        ),
        ServiceProviderSpec(
            id = ID_CEREBRAS,
            displayName = "Cerebras",
            subtitle = "Wafer-scale high-speed inference",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.cerebras.ai/v1",
            defaultModelId = "llama-3.3-70b",
            keyPortalUrl = "https://cloud.cerebras.ai/platform",
            keyPortalDisplay = "cloud.cerebras.ai/platform",
            iconKey = "bolt"
        ),
        ServiceProviderSpec(
            id = ID_NVIDIA,
            displayName = "NVIDIA",
            subtitle = "NVIDIA NIM API catalog",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
            defaultModelId = "meta/llama-3.3-70b-instruct",
            keyPortalUrl = "https://build.nvidia.com/explore/discover",
            keyPortalDisplay = "build.nvidia.com",
            iconKey = "memory"
        ),
        ServiceProviderSpec(
            id = ID_XAI,
            displayName = "xAI",
            subtitle = "Grok reasoning & chat models",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.x.ai/v1",
            defaultModelId = "grok-2-latest",
            keyPortalUrl = "https://console.x.ai/",
            keyPortalDisplay = "console.x.ai",
            iconKey = "sparkles"
        ),
        ServiceProviderSpec(
            id = ID_MOONSHOT,
            displayName = "Moonshot AI",
            subtitle = "Kimi long-context models",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://api.moonshot.cn/v1",
            defaultModelId = "moonshot-v1-8k",
            keyPortalUrl = "https://platform.moonshot.cn/console/api-keys",
            keyPortalDisplay = "platform.moonshot.cn",
            iconKey = "cloud"
        ),
        ServiceProviderSpec(
            id = ID_OLLAMA_CLOUD,
            displayName = "Ollama Cloud",
            subtitle = "Remote Ollama HTTPS server",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://ollama.com/v1",
            defaultModelId = "llama3.2",
            keyPortalUrl = "https://ollama.com/settings/keys",
            keyPortalDisplay = "ollama.com/settings/keys",
            iconKey = "terminal",
            editableBaseUrl = true
        ),
        ServiceProviderSpec(
            id = ID_CUSTOM,
            displayName = "OpenAI-Compatible Custom API",
            subtitle = "Any HTTPS /v1 chat completions endpoint",
            protocol = ServiceProtocol.OPENAI_COMPATIBLE,
            defaultBaseUrl = "https://",
            defaultModelId = "",
            keyPortalUrl = "",
            keyPortalDisplay = "Enter your provider's HTTPS base URL and API key",
            iconKey = "ethernet",
            editableBaseUrl = true
        )
    )

    fun findById(id: String): ServiceProviderSpec? = allProviders.firstOrNull { it.id == id }

    fun iconFor(iconKey: String): ImageVector = when (iconKey) {
        "memory" -> Icons.Outlined.Memory
        "sparkles" -> Icons.Outlined.AutoAwesome
        "psychology" -> Icons.Outlined.Psychology
        "bolt" -> Icons.Outlined.Bolt
        "route" -> Icons.Outlined.Route
        "bot" -> Icons.Outlined.SmartToy
        "hub" -> Icons.Outlined.Hub
        "speed" -> Icons.Outlined.Speed
        "public" -> Icons.Outlined.Public
        "code" -> Icons.Outlined.Code
        "cloud" -> Icons.Outlined.Cloud
        "rocket" -> Icons.Outlined.RocketLaunch
        "terminal" -> Icons.Outlined.Terminal
        "ethernet" -> Icons.Outlined.SettingsEthernet
        else -> Icons.Outlined.Cloud
    }
}
