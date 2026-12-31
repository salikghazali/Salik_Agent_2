package com.salik.agent.core.logging

import android.app.Application
import android.content.Context
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashRecord(
    val timestampMs: Long,
    val threadName: String,
    val message: String,
    val stackTrace: String
) {
    fun formatForCopy(): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestampMs))
        return buildString {
            appendLine("Salik Agent Crash Log")
            appendLine("Time: $dateStr")
            appendLine("Thread: $threadName")
            appendLine("Message: $message")
            appendLine()
            appendLine(stackTrace)
        }
    }
}

/**
 * Lightweight on-device crash guard storing the most recent uncaught exception
 * into local SharedPreferences so users can inspect/copy diagnostics from Settings.
 * Always chains cleanly to the platform default exception handler.
 */
object CrashLogStore {
    private const val PREFS_NAME = "salik_crash_guard"
    private const val KEY_TIMESTAMP = "last_ts"
    private const val KEY_THREAD = "last_thread"
    private const val KEY_MESSAGE = "last_message"
    private const val KEY_TRACE = "last_trace"
    private const val MAX_TRACE_CHARS = 8_000

    @Volatile
    private var installed = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(app, thread.name, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun save(context: Context, threadName: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val trace = sw.toString().take(MAX_TRACE_CHARS)
        val msg = "${throwable::class.java.simpleName}: ${throwable.message.orEmpty().ifBlank { "No message" }}"
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_TIMESTAMP, System.currentTimeMillis())
            .putString(KEY_THREAD, threadName)
            .putString(KEY_MESSAGE, msg.take(500))
            .putString(KEY_TRACE, trace)
            .commit()
    }

    fun readLastCrash(context: Context): CrashRecord? = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ts = prefs.getLong(KEY_TIMESTAMP, 0L)
        if (ts <= 0L) return@runCatching null
        CrashRecord(
            timestampMs = ts,
            threadName = prefs.getString(KEY_THREAD, "unknown").orEmpty(),
            message = prefs.getString(KEY_MESSAGE, "Unknown error").orEmpty(),
            stackTrace = prefs.getString(KEY_TRACE, "").orEmpty()
        )
    }.getOrNull()

    fun clear(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }
}
