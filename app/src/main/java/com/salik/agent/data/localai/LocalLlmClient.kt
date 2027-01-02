package com.salik.agent.data.localai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmStreamEvent
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Pure parser for DeepSeek-R1 `<think>...</think>` blocks and ChatML stop markers.
 * Guarantees we never discard partial reasoning output when `</think>` is missing.
 */
object ThinkTagParser {
    private val STOP_MARKERS = listOf(
        "<|im_end|>",
        "<|endoftext|>",
        "<|end|>",
        "<end_of_turn>",
        "<start_of_turn>",
        "<eos>"
    )

    fun stripStopTokens(text: String): String {
        var out = text
        for (marker in STOP_MARKERS) {
            out = out.replace(marker, "")
        }
        return out
    }

    /**
     * Extracts user-facing text from raw DeepSeek/Qwen output:
     * - If complete `<think>...</think>answer` is present, returns `answer` (or a concise note if empty).
     * - If `<think>` opened but never closed (truncated by token budget), returns a clean summary
     *   of the reasoning so the user never sees a blank "no output" error.
     */
    fun extractReply(rawOutput: String): String {
        val cleaned = stripStopTokens(rawOutput).trim()
        if (cleaned.isEmpty()) return ""
        val openIdx = cleaned.indexOf("<think>")
        if (openIdx < 0) return cleaned
        val closeIdx = cleaned.indexOf("</think>", startIndex = openIdx + 7)
        if (closeIdx >= 0) {
            val before = cleaned.substring(0, openIdx).trim()
            val after = cleaned.substring(closeIdx + 8).trim()
            val reasoning = cleaned.substring(openIdx + 7, closeIdx).trim()
            return when {
                after.isNotEmpty() -> listOf(before, after).filter { it.isNotEmpty() }.joinToString("\n\n")
                before.isNotEmpty() -> before
                reasoning.isNotEmpty() -> "Summary: ${reasoning.take(500)}"
                else -> ""
            }
        }
        // Unclosed <think>: preserve visible reasoning instead of returning blank!
        val before = cleaned.substring(0, openIdx).trim()
        val partialReasoning = cleaned.substring(openIdx + 7).trim()
        val trimmedSummary = partialReasoning.take(600)
        return when {
            before.isNotEmpty() && trimmedSummary.isNotEmpty() -> "$before\n\n(Reasoning preview): $trimmedSummary"
            trimmedSummary.isNotEmpty() -> "Thinking (partial, try a shorter prompt or Qwen 2.5 0.5B):\n$trimmedSummary"
            else -> before
        }
    }

    /**
     * Separates visible assistant answer from `<think>...</think>` reasoning blocks.
     * Returns `Pair(visibleAnswer, reasoning)`.
     * - If `<think>` is closed, `visibleAnswer` contains only text outside `<think>...</think>`.
     * - If `<think>` opened but never closed, `visibleAnswer` contains only text before `<think>`
     *   (empty if all tokens went into thinking), allowing callers to auto-retry cleanly.
     */
    fun splitThinkingAndAnswer(rawOutput: String): Pair<String, String> {
        val cleaned = stripStopTokens(rawOutput).trim()
        if (cleaned.isEmpty()) return "" to ""
        var working = cleaned
        val reasoningParts = mutableListOf<String>()
        while (true) {
            val openIdx = working.indexOf("<think>")
            if (openIdx < 0) break
            val closeIdx = working.indexOf("</think>", startIndex = openIdx + 7)
            if (closeIdx < 0) {
                val partial = working.substring(openIdx + 7).trim()
                if (partial.isNotEmpty()) reasoningParts.add(partial)
                working = working.substring(0, openIdx).trim()
                break
            }
            val block = working.substring(openIdx + 7, closeIdx).trim()
            if (block.isNotEmpty()) reasoningParts.add(block)
            val before = working.substring(0, openIdx).trim()
            val after = working.substring(closeIdx + 8).trim()
            working = listOf(before, after).filter { it.isNotEmpty() }.joinToString("\n\n")
        }
        return working.trim() to reasoningParts.joinToString("\n\n").trim()
    }

    fun buildChatMlPrompt(
        history: List<ChatTurn>,
        systemPrompt: String = DEFAULT_SYSTEM_PROMPT
    ): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n").append(systemPrompt.trim()).append("<|im_end|>\n")
        history.takeLast(6).forEach { turn ->
            val role = if (turn.role == "model") "assistant" else "user"
            sb.append("<|im_start|>").append(role).append('\n')
                .append(turn.text.trim())
                .append("<|im_end|>\n")
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    fun buildGemmaPrompt(
        history: List<ChatTurn>,
        systemPrompt: String = DEFAULT_SYSTEM_PROMPT
    ): String {
        val recent = history.takeLast(6)
        val sb = StringBuilder()
        var injectedSystem = false
        recent.forEach { turn ->
            val role = if (turn.role == "model") "model" else "user"
            sb.append("<start_of_turn>").append(role).append('\n')
            if (role == "user" && !injectedSystem) {
                sb.append(systemPrompt.trim()).append("\n\n")
                injectedSystem = true
            }
            sb.append(turn.text.trim())
            sb.append("<end_of_turn>\n")
        }
        if (!injectedSystem) {
            sb.append("<start_of_turn>user\n").append(systemPrompt.trim()).append("<end_of_turn>\n")
        }
        sb.append("<start_of_turn>model\n")
        return sb.toString()
    }

    fun resolvePromptFormat(modelKey: String, fileName: String = ""): LocalPromptFormat {
        LocalModelCatalog.findByModelKey(modelKey)?.let { return it.promptFormat }
        val lower = "${modelKey.lowercase()} ${fileName.lowercase()}"
        return if (lower.contains("gemma")) LocalPromptFormat.GEMMA else LocalPromptFormat.CHATML
    }

    fun buildPromptForModel(
        history: List<ChatTurn>,
        modelKey: String,
        fileName: String = "",
        systemPrompt: String = DEFAULT_SYSTEM_PROMPT
    ): String = when (resolvePromptFormat(modelKey, fileName)) {
        LocalPromptFormat.GEMMA -> buildGemmaPrompt(history, systemPrompt)
        LocalPromptFormat.CHATML -> buildChatMlPrompt(history, systemPrompt)
    }

    fun buildFriendlyFallback(lastUserText: String, modelLabel: String): String {
        val isUrdu = lastUserText.any { it in '\u0600'..'\u06FF' }
        val isHindi = lastUserText.any { it in '\u0900'..'\u097F' }
        return when {
            isUrdu -> "آف لائن ماڈل **$modelLabel** نے اس سوال پر مکمل جواب نہیں دیا۔ چھوٹا سوال دوبارہ پوچھیں، یا تیز آف لائن جوابات کے لیے **Qwen 2.5 0.5B Instruct** یا **Google Gemma 3 1B IT** منتخب کریں۔"
            isHindi -> "ऑफ़लाइन मॉडल **$modelLabel** इस प्रश्न पर पूरा उत्तर नहीं दे पाया। छोटा प्रश्न दोबारा पूछें, या तेज़ ऑफ़लाइन उत्तरों के लिए **Qwen 2.5 0.5B Instruct** या **Google Gemma 3 1B IT** चुनें।"
            else -> "Offline model **$modelLabel** couldn't produce a final answer for this prompt. Try a shorter question, or switch to **Qwen 2.5 0.5B Instruct** or **Google Gemma 3 1B IT** for fast offline replies."
        }
    }

    fun buildFriendlyEngineError(
        lastUserText: String,
        modelLabel: String,
        isOom: Boolean,
        detail: String? = null
    ): String {
        val isUrdu = lastUserText.any { it in '\u0600'..'\u06FF' }
        val isHindi = lastUserText.any { it in '\u0900'..'\u097F' }
        val reasonSuffix = detail?.takeIf { it.isNotBlank() }?.let { " (${it.take(90)})" }.orEmpty()
        return if (isOom) {
            when {
                isUrdu -> "**$modelLabel** لوڈ کرنے کے لیے میموری کم ہے۔ دوسری ایپس بند کریں یا ہلکا **Qwen 2.5 0.5B Instruct** / **Google Gemma 3 1B IT** منتخب کریں۔"
                isHindi -> "**$modelLabel** लोड करने के लिए मेमोरी कम है। अन्य ऐप बंद करें या हल्का **Qwen 2.5 0.5B Instruct** / **Google Gemma 3 1B IT** चुनें।"
                else -> "Not enough free memory to run **$modelLabel**. Close background apps or switch to **Qwen 2.5 0.5B Instruct** or **Google Gemma 3 1B IT**."
            }
        } else {
            when {
                isUrdu -> "**$modelLabel** اس وقت جواب شروع نہیں کر سکا$reasonSuffix۔ دوبارہ کوشش کریں یا **Qwen 2.5 0.5B Instruct** / **Google Gemma 3 1B IT** (.task) منتخب کریں۔"
                isHindi -> "**$modelLabel** अभी उत्तर शुरू नहीं कर सका$reasonSuffix। कृपया दोबारा प्रयास करें या **Qwen 2.5 0.5B Instruct** / **Google Gemma 3 1B IT** (.task) चुनें।"
                else -> "**$modelLabel** couldn't start an offline reply right now$reasonSuffix. Please try again or switch to **Qwen 2.5 0.5B Instruct** or **Google Gemma 3 1B IT** (.task)."
            }
        }
    }

    fun recommendedThreadCount(availableCores: Int = Runtime.getRuntime().availableProcessors()): Int =
        (availableCores / 2).coerceIn(2, 4)

    fun recommendedMinRamMb(fileSizeBytes: Long): Long = when {
        fileSizeBytes > 1_200L * 1024L * 1024L -> 950L   // 1.5B Q8
        fileSizeBytes > 500L * 1024L * 1024L -> 750L     // 1B / 1.5B Q4
        else -> 450L                                      // 0.5B / 270M compact
    }

    fun recommendedMaxTokens(availableRamMb: Long): Int = when {
        availableRamMb >= 2_500L -> 2048
        availableRamMb >= 1_400L -> 1536
        else -> 1024
    }

    fun recommendedMaxNewTokens(availableRamMb: Long): Int = when {
        availableRamMb >= 2_500L -> 2048
        availableRamMb >= 1_400L -> 1536
        else -> 1024
    }

    private val EKV_CACHE_REGEX = Regex("""ekv(\d+)""", RegexOption.IGNORE_CASE)

    /**
     * Clamps requested `maxTokens` to the KV cache limit encoded in the model filename
     * (e.g., `ekv1280` -> max 1280) so MediaPipe GenAI never crashes on mismatched cache size.
     */
    fun clampToModelCache(requested: Int, fileName: String): Int {
        val cacheLimit = EKV_CACHE_REGEX.find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return if (cacheLimit != null && cacheLimit > 0) {
            requested.coerceAtMost(cacheLimit)
        } else {
            requested
        }
    }

    const val DEFAULT_TOP_K = 40
    const val DEFAULT_TEMPERATURE = 0.6f
    const val RETRY_TEMPERATURE = 0.3f

    const val DEFAULT_SYSTEM_PROMPT =
        "You are Salik, a helpful concise AI assistant. Mirror the user's exact language and script (Urdu script, Roman Urdu, Hindi Devanagari, or English). Never use em dashes or divider lines."

    const val DIRECT_NO_THINK_SYSTEM_PROMPT =
        "You are Salik, a helpful concise AI assistant. Reply directly in the user's exact language and script (Urdu script, Roman Urdu, Hindi Devanagari, or English). Do NOT write <think> tags or step-by-step internal reasoning. Give only the clear final answer."
}

/**
 * Real on-device offline LLM engine powered by Google MediaPipe GenAI (`LlmInference`).
 * All native loading, JNI calls, tokenization, and streaming run on a dedicated
 * single background thread at `Process.THREAD_PRIORITY_BACKGROUND` so the UI never freezes.
 */
class LocalLlmClient(
    private val context: Context?,
    private val modelDownloader: LocalModelDownloader? = null,
    private val settingsSyncValidator: com.salik.agent.feature.settings.SettingsSyncValidator? = null
) {
    private val inferenceExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            runnable.run()
        }, "salik-local-llm").apply { isDaemon = true }
    }
    private val inferenceDispatcher = inferenceExecutor.asCoroutineDispatcher()

    @Volatile
    private var loadedModelPath: String? = null
    @Volatile
    private var llmInference: LlmInference? = null
    @Volatile
    private var activeBackendLabel: String = "CPU"
    private val activeSessionRef = AtomicReference<LlmInferenceSession?>(null)

    fun cancelCurrentGeneration() {
        val active = activeSessionRef.get() ?: return
        inferenceExecutor.execute {
            runCatching { active.cancelGenerateResponseAsync() }
        }
    }

    fun streamOfflineReply(
        history: List<ChatTurn>,
        selectedModelKey: String
    ): Flow<LlmStreamEvent> {
        val lastUserText = history.lastOrNull { it.role == "user" }?.text.orEmpty().trim()
        val modelFile = resolveReadyModelFile(selectedModelKey)
        val modelLabel = modelDownloader?.getReadyModelName(selectedModelKey)
            ?: LocalModelCatalog.findByModelKey(selectedModelKey)?.displayName
            ?: "Local Offline"

        // 1. Instant zero-latency device utilities
        val quickLocal = tryQuickOfflineUtility(lastUserText)
        if (quickLocal != null) {
            return flow {
                emit(LlmStreamEvent.Delta(quickLocal, modelLabel, PROVIDER_LABEL))
                emit(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
            }
        }

        // 2. Real MediaPipe GenAI native on-device inference on background executor
        if (context != null && modelFile != null && modelFile.exists() && isMediaPipeCompatible(modelFile)) {
            return streamWithMediaPipe(context, modelFile, selectedModelKey, modelLabel, history, lastUserText)
        }

        // 3. Honest, actionable guidance when no runnable model file is downloaded yet
        return flow {
            val message = buildMissingEngineGuidance(lastUserText, selectedModelKey, modelFile)
            emit(LlmStreamEvent.Delta(message, modelLabel, PROVIDER_LABEL))
            emit(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
        }
    }

    private fun streamWithMediaPipe(
        appContext: Context,
        modelFile: File,
        selectedModelKey: String,
        modelLabel: String,
        history: List<ChatTurn>,
        lastUserText: String
    ): Flow<LlmStreamEvent> = callbackFlow {
        System.gc()
        val availRamMb = LocalModelCatalog.availableRamMb(appContext)
        val minRequiredMb = ThinkTagParser.recommendedMinRamMb(modelFile.length())
        val isLowRamWarning = availRamMb in 1 until minRequiredMb && loadedModelPath != modelFile.absolutePath
        if (isLowRamWarning) {
            trySend(
                LlmStreamEvent.Delta(
                    text = "Running in low-RAM mode (${availRamMb} MB free, context clamped to 1024). Tip: switch to Qwen 2.5 0.5B Instruct if slow.\n\n",
                    model = modelLabel,
                    providerLabel = PROVIDER_LABEL
                )
            )
        }

        val syncState = runCatching { settingsSyncValidator?.currentState() }.getOrNull()
            ?: com.salik.agent.feature.settings.SettingsSyncState()
        val requestedMax = minOf(
            ThinkTagParser.recommendedMaxTokens(availRamMb),
            syncState.localMaxTokens.coerceAtLeast(256)
        )
        val safeContext = minOf(
            requestedMax,
            syncState.localContextSize.coerceIn(512, 2048)
        )
        val maxTokens = ThinkTagParser.clampToModelCache(
            requested = safeContext,
            fileName = modelFile.name
        )
        val engine = try {
            withContext(inferenceDispatcher) {
                ensureEngineLoaded(appContext, modelFile.absolutePath, maxTokens)
            }
        } catch (err: OutOfMemoryError) {
            com.salik.agent.automation.AutomationDebugLog.error("LocalLLM", "OOM loading ${modelFile.name}: ${err.message}")
            trySend(
                LlmStreamEvent.Delta(
                    text = ThinkTagParser.buildFriendlyEngineError(lastUserText, modelLabel, isOom = true),
                    model = modelLabel,
                    providerLabel = PROVIDER_LABEL
                )
            )
            trySend(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
            close()
            return@callbackFlow
        } catch (err: Throwable) {
            com.salik.agent.automation.AutomationDebugLog.error("LocalLLM", "Load failed for ${modelFile.name}: ${err.javaClass.simpleName}: ${err.message}")
            val isOomMsg = err.message?.contains("memory", ignoreCase = true) == true ||
                err.message?.contains("oom", ignoreCase = true) == true
            trySend(
                LlmStreamEvent.Delta(
                    text = ThinkTagParser.buildFriendlyEngineError(
                        lastUserText = lastUserText,
                        modelLabel = modelLabel,
                        isOom = isOomMsg,
                        detail = err.message?.lineSequence()?.firstOrNull()
                    ),
                    model = modelLabel,
                    providerLabel = PROVIDER_LABEL
                )
            )
            trySend(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
            close()
            return@callbackFlow
        }

        val threadCap = ThinkTagParser.recommendedThreadCount()
        val providerTag = "Offline · On-Device ($activeBackendLabel · ${threadCap}T)"
        val primaryPrompt = ThinkTagParser.buildPromptForModel(
            history = history,
            modelKey = selectedModelKey,
            fileName = modelFile.name,
            systemPrompt = ThinkTagParser.DEFAULT_SYSTEM_PROMPT
        )
        val retryPrompt = ThinkTagParser.buildPromptForModel(
            history = history,
            modelKey = selectedModelKey,
            fileName = modelFile.name,
            systemPrompt = ThinkTagParser.DIRECT_NO_THINK_SYSTEM_PROMPT
        )

        fun createFreshSession(temperature: Float): LlmInferenceSession {
            val opts = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(ThinkTagParser.DEFAULT_TOP_K)
                .setTemperature(temperature)
                .build()
            return LlmInferenceSession.createFromOptions(engine, opts)
        }

        fun runPass(prompt: String, temperature: Float, isRetry: Boolean) {
            val session = try {
                createFreshSession(temperature)
            } catch (err: Throwable) {
                val isOom = err.message?.contains("memory", ignoreCase = true) == true
                trySend(
                    LlmStreamEvent.Delta(
                        text = ThinkTagParser.buildFriendlyEngineError(lastUserText, modelLabel, isOom = isOom),
                        model = modelLabel,
                        providerLabel = providerTag
                    )
                )
                trySend(LlmStreamEvent.Completed(modelLabel, providerTag))
                close()
                return
            }

            activeSessionRef.set(session)
            val rawBuffer = StringBuilder()
            var lastEmitted = ""
            try {
                session.addQueryChunk(prompt)
                session.generateResponseAsync { partialResult, done ->
                    if (!partialResult.isNullOrEmpty()) {
                        rawBuffer.append(partialResult)
                        val currentRaw = rawBuffer.toString()
                        val openIdx = currentRaw.indexOf("<think>")
                        val closeIdx = if (openIdx >= 0) currentRaw.indexOf("</think>", openIdx + 7) else -1
                        val filterThinking = syncState.localReasoningFilterEnabled && !syncState.localShowReasoning
                        val canStream = !filterThinking || openIdx < 0 || closeIdx >= 0
                        if (canStream) {
                            val visibleSoFar = if (filterThinking) {
                                ThinkTagParser.splitThinkingAndAnswer(currentRaw).first
                            } else {
                                ThinkTagParser.stripStopTokens(currentRaw)
                            }
                            if (visibleSoFar.length > lastEmitted.length && visibleSoFar.startsWith(lastEmitted)) {
                                val delta = visibleSoFar.substring(lastEmitted.length)
                                if (delta.isNotEmpty()) {
                                    lastEmitted = visibleSoFar
                                    trySend(LlmStreamEvent.Delta(delta, modelLabel, providerTag))
                                }
                            } else if (!filterThinking || openIdx < 0) {
                                val cleaned = ThinkTagParser.stripStopTokens(partialResult)
                                if (cleaned.isNotEmpty()) {
                                    lastEmitted += cleaned
                                    trySend(LlmStreamEvent.Delta(cleaned, modelLabel, providerTag))
                                }
                            }
                        }
                    }
                    if (done) {
                        val filterThinking = syncState.localReasoningFilterEnabled && !syncState.localShowReasoning
                        val finalVisible = if (filterThinking) {
                            ThinkTagParser.splitThinkingAndAnswer(rawBuffer.toString()).first
                        } else {
                            ThinkTagParser.stripStopTokens(rawBuffer.toString()).trim()
                        }
                        if (lastEmitted.isBlank() && finalVisible.isBlank() && !isRetry) {
                            // Auto-retry once with a fresh session (reset KV cache) and direct no-think prompt
                            inferenceExecutor.execute {
                                activeSessionRef.compareAndSet(session, null)
                                runCatching { session.close() }
                                runPass(
                                    prompt = retryPrompt,
                                    temperature = ThinkTagParser.RETRY_TEMPERATURE,
                                    isRetry = true
                                )
                            }
                            return@generateResponseAsync
                        }
                        if (lastEmitted.isBlank()) {
                            val output = finalVisible.ifBlank {
                                ThinkTagParser.buildFriendlyFallback(lastUserText, modelLabel)
                            }
                            trySend(LlmStreamEvent.Delta(output, modelLabel, providerTag))
                        } else if (finalVisible.length > lastEmitted.length && finalVisible.startsWith(lastEmitted)) {
                            val suffix = finalVisible.removePrefix(lastEmitted)
                            if (suffix.isNotEmpty()) {
                                trySend(LlmStreamEvent.Delta(suffix, modelLabel, providerTag))
                            }
                        }
                        trySend(LlmStreamEvent.Completed(modelLabel, providerTag))
                        close()
                    }
                }
            } catch (_: Throwable) {
                if (!isRetry) {
                    activeSessionRef.compareAndSet(session, null)
                    runCatching { session.close() }
                    runPass(
                        prompt = retryPrompt,
                        temperature = ThinkTagParser.RETRY_TEMPERATURE,
                        isRetry = true
                    )
                } else {
                    trySend(
                        LlmStreamEvent.Delta(
                            ThinkTagParser.buildFriendlyFallback(lastUserText, modelLabel),
                            modelLabel,
                            providerTag
                        )
                    )
                    trySend(LlmStreamEvent.Completed(modelLabel, providerTag))
                    close()
                }
            }
        }

        withContext(inferenceDispatcher) {
            runPass(
                prompt = primaryPrompt,
                temperature = syncState.localTemperature,
                isRetry = false
            )
        }

        awaitClose {
            val currentSession = activeSessionRef.getAndSet(null)
            if (currentSession != null) {
                inferenceExecutor.execute {
                    runCatching { currentSession.cancelGenerateResponseAsync() }
                    runCatching { currentSession.close() }
                }
            }
        }
    }.flowOn(inferenceDispatcher)

    @Synchronized
    private fun ensureEngineLoaded(
        appContext: Context,
        modelPath: String,
        maxTokens: Int
    ): LlmInference {
        val current = llmInference
        if (current != null && loadedModelPath == modelPath) return current

        runCatching { current?.close() }
        llmInference = null
        loadedModelPath = null

        val created = try {
            val gpuOpts = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(maxTokens)
                .setPreferredBackend(LlmInference.Backend.GPU)
                .build()
            activeBackendLabel = "GPU"
            LlmInference.createFromOptions(appContext.applicationContext, gpuOpts)
        } catch (gpuErr: Throwable) {
            com.salik.agent.automation.AutomationDebugLog.error("LocalLLM", "GPU init failed, trying CPU: ${gpuErr.message}")
            try {
                val cpuOpts = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelPath)
                    .setMaxTokens(maxTokens)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
                activeBackendLabel = "CPU"
                LlmInference.createFromOptions(appContext.applicationContext, cpuOpts)
            } catch (cpuErr: Throwable) {
                if (maxTokens > 1024) {
                    com.salik.agent.automation.AutomationDebugLog.error("LocalLLM", "CPU init failed at $maxTokens tokens, retrying 1024: ${cpuErr.message}")
                    val safeOpts = LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(modelPath)
                        .setMaxTokens(1024)
                        .setPreferredBackend(LlmInference.Backend.CPU)
                        .build()
                    activeBackendLabel = "CPU-Safe"
                    LlmInference.createFromOptions(appContext.applicationContext, safeOpts)
                } else {
                    throw cpuErr
                }
            }
        }

        llmInference = created
        loadedModelPath = modelPath
        return created
    }

    private fun isMediaPipeCompatible(file: File): Boolean {
        val lower = file.name.lowercase(Locale.ROOT)
        return lower.endsWith(".task") || lower.endsWith(".litertlm") || lower.endsWith(".bin")
    }

    private fun resolveReadyModelFile(selectedModelKey: String): File? {
        val ctx = context ?: return null
        val dir = LocalModelCatalog.modelsDir(ctx)
        val cleanId = selectedModelKey.removePrefix(LocalModelCatalog.LOCAL_MODEL_PREFIX)
        val spec = LocalModelCatalog.findById(cleanId)
        if (spec != null) {
            val exact = File(dir, spec.fileName)
            if (exact.exists() && exact.length() > 1024L) return exact
        }
        val custom = File(dir, cleanId)
        if (custom.exists() && custom.length() > 1024L) return custom

        return dir.listFiles().orEmpty()
            .firstOrNull { it.isFile && it.length() > 1024L && isMediaPipeCompatible(it) }
    }

    internal fun buildChatPrompt(history: List<ChatTurn>): String =
        ThinkTagParser.buildChatMlPrompt(history)

    internal fun buildOfflineReply(rawPrompt: String, selectedModelKey: String): String {
        return tryQuickOfflineUtility(rawPrompt)
            ?: buildMissingEngineGuidance(rawPrompt, selectedModelKey, null)
    }

    private fun tryQuickOfflineUtility(rawPrompt: String): String? {
        val prompt = rawPrompt.lowercase(Locale.ROOT)
        val isUrdu = rawPrompt.any { it in '\u0600'..'\u06FF' }
        val isHindi = rawPrompt.any { it in '\u0900'..'\u097F' }

        if (prompt.contains("battery") || prompt.contains("بیٹری") || prompt.contains("बैटरी") ||
            prompt.contains("phone status") || prompt.contains("device status") || prompt.contains("اسٹیٹس")
        ) {
            val battery = readBatteryPct()
            val storageMb = context?.let { LocalModelCatalog.availableStorageMb(it) } ?: 0L
            val ramGb = context?.let { LocalModelCatalog.totalRamGb(it) } ?: 4
            return when {
                isUrdu -> "آف لائن فون اسٹیٹس: بیٹری **$battery%** · RAM **${ramGb} GB** · خالی اسٹوریج **${storageMb} MB**۔"
                isHindi -> "ऑफ़लाइन फ़ोन स्टेटस: बैटरी **$battery%** · RAM **${ramGb} GB** · खाली स्टोरेज **${storageMb} MB**।"
                else -> "Offline Phone Status: Battery **$battery%** · RAM **${ramGb} GB** · Free Storage **${storageMb} MB**."
            }
        }

        if (prompt.contains("time") || prompt.contains("date") || prompt.contains("وقت") ||
            prompt.contains("تاریخ") || prompt.contains("समय") || prompt.contains("तारीख")
        ) {
            val now = SimpleDateFormat("EEEE, d MMM yyyy · h:mm a", Locale.getDefault()).format(Date())
            return when {
                isUrdu -> "اس وقت آپ کے فون کا وقت: **$now** (آف لائن)۔"
                isHindi -> "आपके फ़ोन का वर्तमान समय: **$now** (ऑफ़लाइन)।"
                else -> "Current device time: **$now** (offline)."
            }
        }

        evalSimpleMath(prompt)?.let { mathResult ->
            return when {
                isUrdu -> "جواب (آف لائن کیلکولیٹر): **$mathResult**"
                isHindi -> "उत्तर (ऑफ़लाइन कैलकुलेटर): **$mathResult**"
                else -> "Result (offline calculator): **$mathResult**"
            }
        }
        return null
    }

    private fun buildMissingEngineGuidance(
        rawPrompt: String,
        selectedModelKey: String,
        existingFile: File?
    ): String {
        val isUrdu = rawPrompt.any { it in '\u0600'..'\u06FF' }
        val isHindi = rawPrompt.any { it in '\u0900'..'\u097F' }
        val modelName = LocalModelCatalog.findByModelKey(selectedModelKey)?.displayName ?: selectedModelKey
        if (existingFile != null && existingFile.name.endsWith(".gguf", ignoreCase = true)) {
            return when {
                isUrdu -> "فائل **${existingFile.name}** GGUF فارمیٹ میں ہے۔ حقیقی آف لائن ٹوکن جنریشن کے لیے MediaPipe **Qwen 2.5 0.5B (.task)**، **Gemma 3 1B (.task)** یا **DeepSeek-R1-Distill (.task)** ڈاؤن لوڈ کریں۔"
                isHindi -> "फ़ाइल **${existingFile.name}** GGUF फ़ॉर्मेट में है। वास्तविक ऑफ़लाइन उत्तर के लिए MediaPipe **Qwen 2.5 0.5B (.task)**, **Gemma 3 1B (.task)** या **DeepSeek-R1-Distill (.task)** डाउनलोड करें।"
                else -> "Downloaded file **${existingFile.name}** is `.gguf`. For native MediaPipe on-device inference right now, download a `.task` or `.litertlm` model (**Qwen 2.5 0.5B Fast**, **Gemma 3 1B IT**, or **DeepSeek-R1 Distill Qwen 1.5B**)."
            }
        }
        return when {
            isUrdu -> "آف لائن ماڈل **$modelName** ابھی ڈاؤن لوڈ نہیں ہوا۔ سیٹنگز → **AI Models & API Keys** سے `.task` ماڈل ڈاؤن لوڈ کریں یا فری **Gemini 3.5 Flash Lite / Groq** API کی شامل کریں۔"
            isHindi -> "ऑफ़लाइन मॉडल **$modelName** अभी डाउनलोड नहीं है। Settings → **AI Models & API Keys** से `.task` मॉडल डाउनलोड करें या फ़्री **Gemini 3.5 Flash Lite / Groq** कुंजी जोड़ें।"
            else -> "Offline model **$modelName** is not downloaded yet. Open **Settings → AI Models & API Keys** to download **Qwen 2.5 0.5B Fast**, **Gemma 3 1B IT**, or **DeepSeek-R1 Distill Qwen 1.5B** for real on-device AI, or add a free **Gemini 3.5 Flash Lite / Groq** key."
        }
    }

    fun release() {
        cancelCurrentGeneration()
        inferenceExecutor.execute {
            runCatching { llmInference?.close() }
            llmInference = null
            loadedModelPath = null
        }
    }

    private fun readBatteryPct(): Int = runCatching {
        val ctx = context ?: return 100
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
    }.getOrDefault(100)

    internal fun evalSimpleMath(input: String): String? {
        val m = MATH_REGEX.find(input) ?: return null
        val a = m.groupValues[1].toDoubleOrNull() ?: return null
        val op = m.groupValues[2]
        val b = m.groupValues[3].toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*", "x" -> a * b
            "/" -> if (b != 0.0) a / b else return "Cannot divide by zero"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.4f", res).trimEnd('0').trimEnd('.')
    }

    companion object {
        const val PROVIDER_LABEL = "Local Offline · Free"
        private val MATH_REGEX = Regex("\\b(-?\\d+(?:\\.\\d+)?)\\s*([+\\-*/x])\\s*(-?\\d+(?:\\.\\d+)?)\\b")
    }
}
