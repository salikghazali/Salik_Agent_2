package com.salik.agent.automation

import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class DebugLogCategory(val labelEn: String, val labelUr: String, val labelHi: String) {
    LIVE("Live", "لائیو", "लाइव"),
    VAD("VAD", "VAD", "VAD"),
    ACCESSIBILITY("Automation", "آٹومیشن", "ऑटोमेशन"),
    APPROVAL("Approval", "منظوری", "स्वीकृति"),
    ERROR("Errors", "غلطیاں", "त्रुटियाँ")
}

data class DebugLogEntry(
    val id: Long,
    val timestampMs: Long,
    val category: DebugLogCategory,
    val tag: String,
    val message: String,
    val isError: Boolean = false
) {
    fun formattedTime(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return fmt.format(Date(timestampMs))
    }

    fun toClipboardLine(): String {
        val level = if (isError) "ERR" else "INF"
        return "${formattedTime()} [$level/${category.name}] $tag: $message"
    }
}

/**
 * Bounded thread-safe in-memory ring buffer for live diagnostics across Gemini Live
 * WebSocket frames, Auto-VAD transitions, Universal Accessibility execution, and
 * sensitive-action approvals. All logged strings are scrubbed via [KeyMasker].
 */
object AutomationDebugLog {

    const val MAX_ENTRIES = 250

    private val idSeq = AtomicLong(1L)
    private val _entries = MutableStateFlow<List<DebugLogEntry>>(emptyList())
    val entries: StateFlow<List<DebugLogEntry>> = _entries.asStateFlow()

    fun record(
        category: DebugLogCategory,
        tag: String,
        message: String,
        isError: Boolean = category == DebugLogCategory.ERROR
    ) {
        val safeMessage = KeyMasker.redactSecrets(message).take(600)
        val entry = DebugLogEntry(
            id = idSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            category = category,
            tag = tag.take(36),
            message = safeMessage,
            isError = isError
        )
        _entries.update { current ->
            val next = current + entry
            if (next.size > MAX_ENTRIES) next.takeLast(MAX_ENTRIES) else next
        }
    }

    fun live(tag: String, message: String) = record(DebugLogCategory.LIVE, tag, message, false)
    fun vad(tag: String, message: String) = record(DebugLogCategory.VAD, tag, message, false)
    fun automation(tag: String, message: String) = record(DebugLogCategory.ACCESSIBILITY, tag, message, false)
    fun approval(tag: String, message: String) = record(DebugLogCategory.APPROVAL, tag, message, false)
    fun error(tag: String, message: String) = record(DebugLogCategory.ERROR, tag, message, true)

    fun filtered(filter: DebugLogCategory?): List<DebugLogEntry> {
        val snapshot = _entries.value
        return if (filter == null) snapshot else snapshot.filter { it.category == filter }
    }

    fun formatForClipboard(filter: DebugLogCategory? = null): String {
        val list = filtered(filter)
        if (list.isEmpty()) return "No debug log entries."
        return list.joinToString("\n") { it.toClipboardLine() }
    }

    fun clear() {
        _entries.value = emptyList()
    }
}
