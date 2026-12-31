package com.salik.agent.data.localai

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmStreamEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Zero-API-key on-device assistant fallback & utility router.
 * Handles real offline device checks (battery, time/date, RAM, free storage, quick math,
 * bilingual Urdu/Hindi/English guidance) without requiring any cloud API key or network.
 */
class LocalLlmClient(
    private val context: Context?,
    private val modelDownloader: LocalModelDownloader? = null
) {
    fun streamOfflineReply(
        history: List<ChatTurn>,
        selectedModelKey: String
    ): Flow<LlmStreamEvent> = flow {
        val lastUserText = history.lastOrNull { it.role == "user" }?.text.orEmpty().trim()
        val reply = buildOfflineReply(lastUserText, selectedModelKey)
        val chunks = reply.split(" ")
        val out = StringBuilder()
        val modelLabel = modelDownloader?.getReadyModelName(selectedModelKey) ?: "Offline Assistant"
        chunks.forEachIndexed { idx, word ->
            val piece = if (idx == 0) word else " $word"
            out.append(piece)
            emit(
                LlmStreamEvent.Delta(
                    text = piece,
                    model = modelLabel,
                    providerLabel = PROVIDER_LABEL
                )
            )
            delay(16L)
        }
        emit(
            LlmStreamEvent.Completed(
                model = modelLabel,
                providerLabel = PROVIDER_LABEL
            )
        )
    }

    internal fun buildOfflineReply(rawPrompt: String, selectedModelKey: String): String {
        val prompt = rawPrompt.lowercase(Locale.ROOT)
        val isUrdu = rawPrompt.any { it in '\u0600'..'\u06FF' }
        val isHindi = rawPrompt.any { it in '\u0900'..'\u097F' }
        val readyModel = modelDownloader?.getReadyModelName(selectedModelKey)

        // 1. Real Battery / Device status
        if (prompt.contains("battery") || prompt.contains("بیٹری") || prompt.contains("बैटरी") ||
            prompt.contains("phone status") || prompt.contains("device status") || prompt.contains("اسٹیٹس")
        ) {
            val battery = readBatteryPct()
            val storageMb = context?.let { LocalModelCatalog.availableStorageMb(it) } ?: 0L
            val ramGb = context?.let { LocalModelCatalog.totalRamGb(it) } ?: 4
            return when {
                isUrdu -> "آف لائن فون اسٹیٹس: بیٹری **$battery%** · RAM **${ramGb} GB** · خالی اسٹوریج **${storageMb} MB**۔\nمکمل AI گفتگو کے لیے سیٹنگز سے فری آف لائن ماڈل ڈاؤن لوڈ کریں یا فری Gemini API Key شامل کریں۔"
                isHindi -> "ऑफ़लाइन फ़ोन स्टेटस: बैटरी **$battery%** · RAM **${ramGb} GB** · खाली स्टोरेज **${storageMb} MB**।\nपूर्ण AI चैट के लिए Settings से फ़्री ऑफ़लाइन मॉडल डाउनलोड करें या फ़्री Gemini API Key जोड़ें।"
                else -> "Offline Phone Status: Battery **$battery%** · RAM **${ramGb} GB** · Free Storage **${storageMb} MB**.\nFor full open-ended AI chat, download a free offline model or add a free Gemini / Groq / OpenRouter key in Settings."
            }
        }

        // 2. Real Time / Date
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

        // 3. Simple safe arithmetic (e.g. "24 * 5", "100 + 250")
        evalSimpleMath(prompt)?.let { mathResult ->
            return when {
                isUrdu -> "جواب (آف لائن کیلکولیٹر): **$mathResult**"
                isHindi -> "उत्तर (ऑफ़लाइन कैलकुलेटर): **$mathResult**"
                else -> "Result (offline calculator): **$mathResult**"
            }
        }

        // 4. General zero-API-key transparent reply
        val modelStatusEn = if (readyModel != null) {
            "Local weights **$readyModel** are downloaded on device. Note: native GGUF/LiteRT-LM tensor inference runs once the native runtime engine is enabled — for instant full AI replies right now, add a free **Gemini 2.5 Flash**, **Groq**, or **OpenRouter :free** key in Settings."
        } else {
            "You're in **Free Offline Mode (No API Key)** right now. I can run instant device checks (battery, time, storage, math) offline! To unlock full conversational AI, open **Bot Room → Model Selection** to download **Qwen 2.5 1.5B** / **Gemma 3 1B** or add a free **Gemini 2.5** key."
        }
        return when {
            isUrdu -> if (readyModel != null) {
                "مقامی ماڈل **$readyModel** آپ کے فون میں محفوظ ہے۔ فوری مکمل AI جوابات کے لیے Settings میں فری **Gemini 2.5**، **Groq** یا **OpenRouter** کی شامل کریں۔ ابھی آپ بیٹری، وقت، تاریخ اور حساب کتاب آف لائن پوچھ سکتے ہیں۔"
            } else {
                "آپ اس وقت **مفت آف لائن موڈ (بغیر API Key)** میں ہیں۔ میں بیٹری، وقت، اسٹوریج اور حساب کتاب فوراً بتا سکتا ہوں۔ مکمل AI چیٹ کے لیے **Model Selection** سے مفت آف لائن ماڈل ڈاؤن لوڈ کریں یا فری Gemini کی شامل کریں۔"
            }
            isHindi -> if (readyModel != null) {
                "लोकल मॉडल **$readyModel** फ़ोन में सेव है। तुरंत पूर्ण AI उत्तर के लिए Settings में फ़्री **Gemini 2.5**, **Groq**, या **OpenRouter** कुंजी जोड़ें। अभी आप बैटरी, समय और गणना ऑफ़लाइन पूछ सकते हैं।"
            } else {
                "आप अभी **फ़्री ऑफ़लाइन मोड (बिना API Key)** में हैं। मैं बैटरी, समय, स्टोरेज और गणित तुरंत बता सकता हूँ। पूर्ण AI चैट के लिए **Model Selection** से फ़्री ऑफ़लाइन मॉडल डाउनलोड करें या फ़्री Gemini कुंजी जोड़ें।"
            }
            else -> modelStatusEn
        }
    }

    private fun readBatteryPct(): Int {
        val ctx = context ?: return 100
        val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 100
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
    }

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
