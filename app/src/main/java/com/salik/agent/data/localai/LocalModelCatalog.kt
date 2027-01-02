package com.salik.agent.data.localai

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import java.io.File

enum class ProviderMode {
    LOCAL_ON_DEVICE,
    GEMINI,
    OPENAI_COMPAT
}

enum class LocalPromptFormat {
    CHATML,
    GEMMA
}

data class LocalModelSpec(
    val id: String,
    val modelKey: String,
    val displayName: String,
    val family: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeMb: Long,
    val minRamGb: Int,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = true,
    val isMediaPipeNative: Boolean = true,
    val languages: String = "Urdu · Hindi · English",
    val summary: String,
    val isDefaultRecommended: Boolean = false,
    val promptFormat: LocalPromptFormat = LocalPromptFormat.CHATML,
    val requiresHfToken: Boolean = false
)

/**
 * Curated zero-API-key open-weight Android model catalog stored on-demand in filesDir/models/.
 * Prioritizes .task bundles runnable directly by MediaPipe GenAI LlmInference
 * (GPU with automatic CPU fallback), including Google Gemma 3 and Qwen 2.5 models.
 */
object LocalModelCatalog {
    const val LOCAL_MODEL_PREFIX = "local:"

    val models: List<LocalModelSpec> = listOf(
        LocalModelSpec(
            id = "qwen2.5-0.5b-instruct",
            modelKey = "${LOCAL_MODEL_PREFIX}qwen2.5-0.5b-instruct",
            displayName = "Qwen 2.5 0.5B Instruct (Fast)",
            family = "LiteRT / MediaPipe · Direct .task",
            fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            approxSizeMb = 547L,
            minRamGb = 3,
            isMediaPipeNative = true,
            summary = "Fastest compact offline model for Urdu, Hindi, and English (~547 MB, direct download, low RAM).",
            isDefaultRecommended = true,
            promptFormat = LocalPromptFormat.CHATML,
            requiresHfToken = false
        ),
        LocalModelSpec(
            id = "gemma-3-1b-it",
            modelKey = "${LOCAL_MODEL_PREFIX}gemma-3-1b-it",
            displayName = "Google Gemma 3 1B IT (Mobile Q4)",
            family = "Google AI Edge · Int4 .task",
            fileName = "gemma3-1b-it-int4.task",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task",
            approxSizeMb = 555L,
            minRamGb = 4,
            isMediaPipeNative = true,
            summary = "Official Google Gemma 3 mobile .task model (~555 MB, 4GB+ RAM). Uses Hugging Face key from AI Services or local .task import.",
            isDefaultRecommended = true,
            promptFormat = LocalPromptFormat.GEMMA,
            requiresHfToken = true
        ),
        LocalModelSpec(
            id = "functiongemma-270m",
            modelKey = "${LOCAL_MODEL_PREFIX}functiongemma-270m",
            displayName = "Google FunctionGemma 270M",
            family = "Google AI Edge · Tool Calling",
            fileName = "functiongemma-270m-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/functiongemma-270m-it/resolve/main/functiongemma-270m-it.litertlm",
            approxSizeMb = 250L,
            minRamGb = 3,
            isMediaPipeNative = true,
            summary = "Ultra-lightweight Google on-device tool calling model (~250 MB). Requires HF key or local import.",
            promptFormat = LocalPromptFormat.GEMMA,
            requiresHfToken = true
        ),
        LocalModelSpec(
            id = "gemma-3n-e2b-it",
            modelKey = "${LOCAL_MODEL_PREFIX}gemma-3n-e2b-it",
            displayName = "Google Gemma 3n E2B IT (Vision)",
            family = "Google AI Edge · Multimodal .task",
            fileName = "gemma-3n-E2B-it-int4.task",
            downloadUrl = "https://huggingface.co/google/gemma-3n-E2B-it-litert-preview/resolve/main/gemma-3n-E2B-it-int4.task",
            approxSizeMb = 2150L,
            minRamGb = 8,
            supportsVision = true,
            isMediaPipeNative = true,
            summary = "Google on-device vision + text multimodal model for flagship 8GB+ RAM phones.",
            promptFormat = LocalPromptFormat.GEMMA,
            requiresHfToken = true
        ),
        LocalModelSpec(
            id = "deepseek-r1-distill-qwen-1.5b",
            modelKey = "${LOCAL_MODEL_PREFIX}deepseek-r1-distill-qwen-1.5b",
            displayName = "DeepSeek-R1 Distill Qwen 1.5B",
            family = "LiteRT / MediaPipe · Int8 .task",
            fileName = "deepseek_q8_ekv1280.task",
            downloadUrl = "https://huggingface.co/litert-community/DeepSeek-R1-Distill-Qwen-1.5B/resolve/main/deepseek_q8_ekv1280.task",
            approxSizeMb = 1790L,
            minRamGb = 6,
            isMediaPipeNative = true,
            summary = "Offline reasoning & math .task model powered by MediaPipe GenAI (6GB+ RAM, direct download).",
            promptFormat = LocalPromptFormat.CHATML,
            requiresHfToken = false
        ),
        LocalModelSpec(
            id = "qwen2.5-1.5b-instruct",
            modelKey = "${LOCAL_MODEL_PREFIX}qwen2.5-1.5b-instruct",
            displayName = "Qwen 2.5 1.5B Instruct (High RAM)",
            family = "LiteRT-LM · Q8 Multilingual",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            approxSizeMb = 1650L,
            minRamGb = 6,
            isMediaPipeNative = true,
            summary = "High-RAM Q8 multilingual .litertlm model (use Qwen 2.5 0.5B or Gemma 3 1B .task on <6GB RAM devices).",
            promptFormat = LocalPromptFormat.CHATML,
            requiresHfToken = false
        )
    )

    val cloudFreePresets: List<CloudPreset> = listOf(
        CloudPreset(
            id = "gemini_flash_lite",
            name = "Google Gemini 3.5 Flash Lite",
            providerLabel = "Gemini · Free Key",
            baseUrl = "https://generativelanguage.googleapis.com",
            modelId = "gemini-3.5-flash-lite",
            keyUrl = "https://aistudio.google.com/apikey",
            isGemini = true
        ),
        CloudPreset(
            id = "groq_llama",
            name = "Groq Llama 3.3 70B",
            providerLabel = "Groq · Free Tier",
            baseUrl = "https://api.groq.com/openai/v1",
            modelId = "llama-3.3-70b-versatile",
            keyUrl = "https://console.groq.com/keys",
            isGemini = false
        ),
        CloudPreset(
            id = "openrouter_free",
            name = "OpenRouter Free Models",
            providerLabel = "OpenRouter · :free",
            baseUrl = "https://openrouter.ai/api/v1",
            modelId = "deepseek/deepseek-r1:free",
            keyUrl = "https://openrouter.ai/keys",
            isGemini = false
        )
    )

    fun findById(id: String): LocalModelSpec? = models.firstOrNull { it.id == id }

    fun findByModelKey(key: String): LocalModelSpec? {
        val clean = key.removePrefix(LOCAL_MODEL_PREFIX)
        return findById(clean)
    }

    fun modelsDir(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }

    fun isLocalModelKey(modelKey: String): Boolean = modelKey.startsWith(LOCAL_MODEL_PREFIX)

    fun totalRamGb(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 4
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val gb = (memInfo.totalMem / (1024L * 1024L * 1024L)).toInt()
        return gb.coerceAtLeast(2)
    }

    fun availableRamMb(context: Context): Long {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 2048L
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
    }

    fun availableStorageMb(context: Context): Long {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes / (1024L * 1024L)
        }.getOrDefault(0L)
    }

    fun recommendedBadge(spec: LocalModelSpec, ramGb: Int): String = when {
        ramGb >= spec.minRamGb && spec.isDefaultRecommended -> "Recommended for your phone"
        ramGb >= spec.minRamGb -> "Compatible (${ramGb}GB RAM)"
        else -> "Needs ${spec.minRamGb}GB+ RAM"
    }
}

data class CloudPreset(
    val id: String,
    val name: String,
    val providerLabel: String,
    val baseUrl: String,
    val modelId: String,
    val keyUrl: String,
    val isGemini: Boolean
)
