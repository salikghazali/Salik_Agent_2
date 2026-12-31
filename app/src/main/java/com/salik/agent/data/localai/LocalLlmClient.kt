package com.salik.agent.data.localai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmStreamEvent
import kotlinx.coroutines.Dispatchers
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

/**
 * Real on-device offline LLM engine powered by Google MediaPipe GenAI (`LlmInference`)
 * with automatic GPU -> CPU fallback, plus instant zero-latency offline device utilities
 * (battery, time/date, RAM, free storage, safe math).
 */
class LocalLlmClient(
    private val context: Context?,
    private val modelDownloader: LocalModelDownloader? = null
) {
    @Volatile
    private var loadedModelPath: String? = null
    @Volatile
    private var llmInference: LlmInference? = null
    @Volatile
    private var activeBackendLabel: String = "CPU"

    fun streamOfflineReply(
        history: List<ChatTurn>,
        selectedModelKey: String
    ): Flow<LlmStreamEvent> {
        val lastUserText = history.lastOrNull { it.role == "user" }?.text.orEmpty().trim()
        val modelFile = resolveReadyModelFile(selectedModelKey)
        val modelLabel = modelDownloader?.getReadyModelName(selectedModelKey)
            ?: LocalModelCatalog.findByModelKey(selectedModelKey)?.displayName
            ?: "Local Offline"

        // 1. Instant local utility queries (zero latency even before loading a 1GB model)
        val quickLocal = tryQuickOfflineUtility(lastUserText)
        if (quickLocal != null) {
            return flow {
                emit(LlmStreamEvent.Delta(quickLocal, modelLabel, PROVIDER_LABEL))
                emit(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
            }
        }

        // 2. Real MediaPipe GenAI native on-device inference for downloaded .task / .litertlm weights
        if (context != null && modelFile != null && modelFile.exists() && isMediaPipeCompatible(modelFile)) {
            val prompt = buildChatPrompt(history)
            return streamWithMediaPipe(context, modelFile, modelLabel, prompt)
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
        modelLabel: String,
        prompt: String
    ): Flow<LlmStreamEvent> = callbackFlow {
        val engine = try {
            withContext(Dispatchers.IO) { ensureEngineLoaded(appContext, modelFile.absolutePath) }
        } catch (err: Throwable) {
            trySend(
                LlmStreamEvent.Delta(
                    text = "Local engine failed to load ${modelFile.name}: ${err.message ?: "incompatible file or low memory"}. Try Gemma 3 1B IT (.task) or switch to a cloud provider in Services.",
                    model = modelLabel,
                    providerLabel = PROVIDER_LABEL
                )
            )
            trySend(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
            close()
            return@callbackFlow
        }

        val session = try {
            val opts = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(40)
                .setTemperature(0.7f)
                .build()
            LlmInferenceSession.createFromOptions(engine, opts)
        } catch (err: Throwable) {
            trySend(
                LlmStreamEvent.Delta(
                    text = "Unable to start offline session (${err.message}). Restart the app or pick a smaller model.",
                    model = modelLabel,
                    providerLabel = PROVIDER_LABEL
                )
            )
            trySend(LlmStreamEvent.Completed(modelLabel, PROVIDER_LABEL))
            close()
            return@callbackFlow
        }

        val providerTag = "On-Device · $activeBackendLabel"
        var producedAny = false
        try {
            session.addQueryChunk(prompt)
            session.generateResponseAsync { partialResult, done ->
                if (!partialResult.isNullOrEmpty()) {
                    producedAny = true
                    trySend(LlmStreamEvent.Delta(partialResult, modelLabel, providerTag))
                }
                if (done) {
                    if (!producedAny) {
                        trySend(
                            LlmStreamEvent.Delta(
                                "Local model finished with no output. Try rephrasing your prompt.",
                                modelLabel,
                                providerTag
                            )
                        )
                    }
                    trySend(LlmStreamEvent.Completed(modelLabel, providerTag))
                    close()
                }
            }
        } catch (err: Throwable) {
            trySend(
                LlmStreamEvent.Delta(
                    "Local inference error: ${err.message ?: "unknown error"}.",
                    modelLabel,
                    providerTag
                )
            )
            trySend(LlmStreamEvent.Completed(modelLabel, providerTag))
            close()
        }

        awaitClose {
            runCatching { session.cancelGenerateResponseAsync() }
            runCatching { session.close() }
        }
    }.flowOn(Dispatchers.IO)

    @Synchronized
    private fun ensureEngineLoaded(appContext: Context, modelPath: String): LlmInference {
        val current = llmInference
        if (current != null && loadedModelPath == modelPath) return current

        runCatching { current?.close() }
        llmInference = null
        loadedModelPath = null

        // Prefer GPU first; automatically fall back to CPU cleanly if GPU/OpenCL fails
        val created = try {
            val gpuOpts = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(1024)
                .setPreferredBackend(LlmInference.Backend.GPU)
                .build()
            activeBackendLabel = "GPU"
            LlmInference.createFromOptions(appContext.applicationContext, gpuOpts)
        } catch (_: Throwable) {
            val cpuOpts = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelPath)
                .setMaxTokens(1024)
                .setPreferredBackend(LlmInference.Backend.CPU)
                .build()
            activeBackendLabel = "CPU"
            LlmInference.createFromOptions(appContext.applicationContext, cpuOpts)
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

        // Fall back to any downloaded MediaPipe-compatible model on disk
        return dir.listFiles().orEmpty()
            .firstOrNull { it.isFile && it.length() > 1024L && isMediaPipeCompatible(it) }
    }

    private fun buildChatPrompt(history: List<ChatTurn>): String {
        val sb = StringBuilder()
        history.takeLast(6).forEach { turn ->
            val role = if (turn.role == "model") "Assistant" else "User"
            sb.append(role).append(": ").append(turn.text.trim()).append('\n')
        }
        sb.append("Assistant:")
        return sb.toString()
    }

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
                isUrdu -> "فائل **${existingFile.name}** GGUF فارمیٹ میں ہے۔ حقیقی آف لائن ٹوکن جنریشن کے لیے MediaPipe **Gemma 3 1B (.task)** یا **DeepSeek-R1-Distill (.task)** ڈاؤن لوڈ کریں۔"
                isHindi -> "फ़ाइल **${existingFile.name}** GGUF फ़ॉर्मेट में है। वास्तविक ऑफ़लाइन उत्तर के लिए MediaPipe **Gemma 3 1B (.task)** या **DeepSeek-R1-Distill (.task)** डाउनलोड करें।"
                else -> "Downloaded file **${existingFile.name}** is `.gguf`. For native MediaPipe on-device inference right now, download a `.task` or `.litertlm` model (**DeepSeek-R1 Distill Qwen 1.5B**, **Qwen 2.5 1.5B**, or **Gemma 3 1B IT**)."
            }
        }
        return when {
            isUrdu -> "آف لائن ماڈل **$modelName** ابھی ڈاؤن لوڈ نہیں ہوا۔ سیٹنگز → **Services / Offline Models** سے `.task` یا `.litertlm` ماڈل ڈاؤن لوڈ کریں یا فری **Gemini 3.5 Flash Lite / DeepSeek / Groq** API کی شامل کریں۔"
            isHindi -> "ऑफ़लाइन मॉडल **$modelName** अभी डाउनलोड नहीं है। Settings → **Services / Offline Models** से `.task` या `.litertlm` मॉडल डाउनलोड करें या फ़्री **Gemini 3.5 Flash Lite / DeepSeek / Groq** कुंजी जोड़ें।"
            else -> "Offline model **$modelName** is not downloaded yet. Open **Settings → Services / Offline Models** to download **DeepSeek-R1 Distill Qwen 1.5B**, **Qwen 2.5 1.5B**, or **Gemma 3 1B IT** for real on-device AI, or add a free **Gemini 3.5 Flash Lite / DeepSeek / Groq** key."
        }
    }

    fun release() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedModelPath = null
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
