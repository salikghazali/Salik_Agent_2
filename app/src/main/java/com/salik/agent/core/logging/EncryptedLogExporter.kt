package com.salik.agent.core.logging

import android.content.Context
import android.content.Intent
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.core.util.safeStartActivity
import com.salik.agent.service.alwayson.AgentHealthSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class TelemetryLogEntry(
    val timestampMs: Long,
    val level: String,
    val component: String,
    val message: String
)

/**
 * Exports sanitized agent execution logs and telemetry metrics as an
 * AES-256-GCM encrypted JSON payload using [CipherEngine].
 * Secrets, API keys, and OTPs are always redacted before encryption.
 */
object EncryptedLogExporter {

    private val ringBuffer = ArrayDeque<TelemetryLogEntry>()
    private const val MAX_ENTRIES = 120
    private val _entriesFlow = MutableStateFlow<List<TelemetryLogEntry>>(emptyList())
    val entriesFlow: StateFlow<List<TelemetryLogEntry>> = _entriesFlow.asStateFlow()

    @Synchronized
    fun record(component: String, message: String, level: String = "INFO") {
        val safeMsg = KeyMasker.redactOtpCodes(KeyMasker.redactSecrets(message)).take(240)
        if (ringBuffer.size >= MAX_ENTRIES) ringBuffer.removeFirst()
        ringBuffer.addLast(
            TelemetryLogEntry(
                timestampMs = System.currentTimeMillis(),
                level = level,
                component = component.take(40),
                message = safeMsg
            )
        )
        _entriesFlow.value = ringBuffer.toList()
    }

    @Synchronized
    fun snapshotEntries(): List<TelemetryLogEntry> = ringBuffer.toList()

    fun buildSanitizedPlainJson(
        activeModel: String,
        toolCount: Int,
        health: AgentHealthSnapshot,
        entries: List<TelemetryLogEntry> = snapshotEntries()
    ): String {
        val logsArr = JSONArray()
        entries.forEach { entry ->
            logsArr.put(
                JSONObject()
                    .put("ts", entry.timestampMs)
                    .put("level", entry.level)
                    .put("component", entry.component)
                    .put("message", KeyMasker.redactOtpCodes(KeyMasker.redactSecrets(entry.message)))
            )
        }
        return JSONObject()
            .put("schema", "salik.telemetry.v1")
            .put("exportedAtMs", System.currentTimeMillis())
            .put("activeModel", activeModel)
            .put("toolCount", toolCount)
            .put(
                "health",
                JSONObject()
                    .put("serviceAlive", health.serviceAlive)
                    .put("lastHeartbeatMs", health.lastHeartbeatMs)
                    .put("lastJobSummary", KeyMasker.redactSecrets(health.lastJobSummary))
                    .put("lastError", KeyMasker.redactSecrets(health.lastError))
            )
            .put("entries", logsArr)
            .toString(2)
    }

    fun buildEncryptedExportJson(
        cipherEngine: CipherEngine,
        activeModel: String,
        toolCount: Int,
        health: AgentHealthSnapshot,
        entries: List<TelemetryLogEntry> = snapshotEntries()
    ): String {
        val plain = buildSanitizedPlainJson(activeModel, toolCount, health, entries)
        val ciphertext = cipherEngine.encrypt(plain)
        return JSONObject()
            .put("schema", "salik.encrypted_log.v1")
            .put("cipher", cipherEngine.providerLabel)
            .put("exportedAtMs", System.currentTimeMillis())
            .put("entryCount", entries.size)
            .put("payload", ciphertext)
            .toString(2)
    }

    fun shareEncryptedExport(context: Context, encryptedJson: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Salik Agent Encrypted Execution Log")
            putExtra(Intent.EXTRA_TEXT, encryptedJson)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Export Encrypted Telemetry JSON").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.safeStartActivity(
            intent = chooser,
            fallbackMessage = "No share app available to export logs."
        )
    }
}
