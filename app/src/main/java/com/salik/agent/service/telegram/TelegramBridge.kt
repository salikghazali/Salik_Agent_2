package com.salik.agent.service.telegram

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.PromptDataBoundary
import com.salik.agent.core.agent.ResearchPdfPipeline
import com.salik.agent.core.agent.SensitiveScreenDetector
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.core.text.MessageFormatter
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.local.db.ChatRepository
import com.salik.agent.data.local.db.TelegramRepository
import com.salik.agent.data.local.db.TelegramTaskEntity
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.service.ScreenSnapshotHolder
import com.salik.agent.service.live.GeminiTranscribeClient
import com.salik.agent.service.live.GeminiTtsEngine
import com.salik.agent.service.notifications.SalikNotificationListenerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class TelegramConnectionState {
    IDLE,
    WAITING,
    CONNECTED,
    PAUSED,
    ERROR
}

enum class TelegramReasoningMode(val label: String) {
    HIDDEN("Hidden"),
    WHEN_DONE("When ends"),
    LIVE("Live")
}

data class TelegramDeliveryLogEntry(
    val id: Long,
    val timestampMs: Long,
    val direction: String, // IN, OUT, SYS
    val summary: String
)

data class PendingTelegramApproval(
    val approvalId: String,
    val title: String,
    val content: String,
    val token: String = "",
    val isAutonomous: Boolean = false,
    val telegramChatId: String = "",
    val telegramMessageId: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class TelegramBridgeState(
    val running: Boolean = false,
    val connectionState: TelegramConnectionState = TelegramConnectionState.IDLE,
    val ownerChatId: String = "",
    val botUsername: String = "",
    val botId: Long = 0L,
    val lastStatus: String = "Not configured",
    val lastUpdateId: Long = 0L,
    val pairingActiveUntilMs: Long = 0L,
    val pairedChatId: String? = null,
    val reasoningMode: TelegramReasoningMode = TelegramReasoningMode.WHEN_DONE,
    val showToolProgress: Boolean = true,
    val pendingApproval: PendingTelegramApproval? = null,
    val lastApprovalDecision: String? = null,
    val activeTaskCount: Int = 0,
    val queuedTaskCount: Int = 0,
    val deliveryLog: List<TelegramDeliveryLogEntry> = emptyList()
) {
    fun isPairingActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        pairingActiveUntilMs > nowMs
}

/**
 * Dual-Mode Telegram Personal Assistant Bridge:
 * - Mode A: Natural Multi-Turn AI Chat (text, voice notes, photos, docs ≤ 10MB)
 *   persisted in the "telegram_main" conversation thread inside ChatRepository.
 * - Mode B: Remote Android Phone Control with instant 👍 reaction, throttled progress edits,
 *   120s single-use inline Approve/Deny buttons, and hard OTP/banking guardrails.
 *
 * Strictly enforces private chat AND from.id == ownerId on every single update & callback.
 */
class TelegramBridge(
    private val keyVaultRepository: KeyVaultRepository,
    private val agentRuntime: AgentRuntime,
    private val context: Context? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val chatRepository: ChatRepository? = null,
    private val failoverRouter: LlmFailoverRouter? = null,
    private val api: TelegramApi = TelegramApi(),
    private val approvalTokens: ApprovalTokenManager = ApprovalTokenManager(),
    private val autonomousRunner: com.salik.agent.core.agent.AutonomousPhoneTaskRunner? = null,
    private val telegramRepository: TelegramRepository? = null,
    private val geminiTranscribeClient: GeminiTranscribeClient? = null,
    private val geminiTtsEngine: GeminiTtsEngine? = null,
    private val researchPdfPipeline: ResearchPdfPipeline? = null,
    private val universalExecutorProvider: (() -> com.salik.agent.automation.UniversalAgentExecutor?)? = null,
    private val universalEnabledProvider: () -> Boolean = { true }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private data class QueuedTelegramTask(
        val taskId: String,
        val label: String,
        val block: suspend () -> Unit
    )
    private val taskJobs = ConcurrentHashMap<String, Job>()
    private val taskQueueLock = Any()
    private val taskQueue = ArrayDeque<QueuedTelegramTask>()
    private val taskIdSeq = AtomicLong(1L)
    private val logIdSeq = AtomicLong(1L)
    private val lastProgressEditMs = AtomicLong(0L)
    @Volatile
    private var lastPendingAutonomousGoal: String? = null

    private val _state = MutableStateFlow(TelegramBridgeState())
    val state: StateFlow<TelegramBridgeState> = _state.asStateFlow()

    /**
     * Runs a long-running Telegram task sequentially without cancelling an active task.
     * If another task is currently running, the new task is queued and [onQueued] receives its 1-based queue position.
     */
    fun enqueueSerializedTask(
        label: String,
        onQueued: (Int) -> Unit = {},
        block: suspend () -> Unit
    ): String {
        val taskId = "tg_job_${taskIdSeq.getAndIncrement()}"
        val queuedPosition: Int
        var launchNow = false
        synchronized(taskQueueLock) {
            val hasActive = taskJobs.values.any { it.isActive }
            if (hasActive || taskQueue.isNotEmpty()) {
                taskQueue.addLast(QueuedTelegramTask(taskId, label, block))
                queuedPosition = taskQueue.size
            } else {
                queuedPosition = 0
                launchNow = true
            }
        }
        updateQueueMetrics()
        if (launchNow) {
            launchTaskJob(QueuedTelegramTask(taskId, label, block))
        } else {
            appendLog("SYS", "Queued $label (#$queuedPosition behind active task)")
            onQueued(queuedPosition)
        }
        return taskId
    }

    private fun launchTaskJob(task: QueuedTelegramTask) {
        val job = scope.launch {
            try {
                task.block()
            } finally {
                taskJobs.remove(task.taskId)
                val next = synchronized(taskQueueLock) {
                    if (taskJobs.values.none { it.isActive } && taskQueue.isNotEmpty()) {
                        taskQueue.removeFirst()
                    } else null
                }
                updateQueueMetrics()
                if (next != null) {
                    launchTaskJob(next)
                }
            }
        }
        taskJobs[task.taskId] = job
        updateQueueMetrics()
    }

    fun cancelAllTasksAndQueue() {
        val jobsToCancel = synchronized(taskQueueLock) {
            taskQueue.clear()
            taskJobs.values.toList().also { taskJobs.clear() }
        }
        jobsToCancel.forEach { it.cancel() }
        updateQueueMetrics()
    }

    private fun updateQueueMetrics() {
        val active = taskJobs.values.count { it.isActive }
        val queued = synchronized(taskQueueLock) { taskQueue.size }
        _state.update { it.copy(activeTaskCount = active, queuedTaskCount = queued) }
    }

    fun setReasoningMode(mode: TelegramReasoningMode) {
        _state.update { it.copy(reasoningMode = mode) }
    }

    fun setShowToolProgress(enabled: Boolean) {
        _state.update { it.copy(showToolProgress = enabled) }
    }

    suspend fun verifyBotToken(): Result<TelegramBotInfo> {
        val token = keyVaultRepository.getDecryptedTelegramToken().getOrNull()
            ?: return Result.failure(IllegalStateException("Save your BotFather token first."))
        return api.getMe(token).onSuccess { info ->
            _state.update {
                it.copy(
                    botUsername = info.username,
                    botId = info.id,
                    lastStatus = "Verified @${info.username}"
                )
            }
            appendLog("SYS", "Verified @${info.username} (ID: ${info.id})")
        }.onFailure { err ->
            _state.update {
                it.copy(
                    connectionState = TelegramConnectionState.ERROR,
                    lastStatus = err.message ?: "Token check failed"
                )
            }
        }
    }

    fun start(ownerChatId: String) {
        val cleanOwnerId = ownerChatId.trim()
        if (!isValidOwnerId(cleanOwnerId)) {
            _state.update {
                it.copy(
                    running = false,
                    connectionState = TelegramConnectionState.ERROR,
                    lastStatus = "Enter a valid numeric Telegram Owner Chat ID."
                )
            }
            return
        }
        stop()
        _state.update {
            it.copy(
                running = true,
                ownerChatId = cleanOwnerId,
                pairedChatId = cleanOwnerId,
                connectionState = TelegramConnectionState.CONNECTED,
                lastStatus = "Connected · Long polling"
            )
        }
        appendLog("SYS", "Started polling for owner $cleanOwnerId")
        startWithOffset(cleanOwnerId, _state.value.lastUpdateId)
    }

    fun startPairingMode(durationMs: Long = DEFAULT_PAIRING_DURATION_MS) {
        stop()
        val expiresAt = System.currentTimeMillis() + durationMs.coerceAtLeast(30_000L)
        _state.update {
            it.copy(
                running = true,
                connectionState = TelegramConnectionState.WAITING,
                pairingActiveUntilMs = expiresAt,
                pairedChatId = null,
                lastStatus = "Waiting for owner message (10-min window)…"
            )
        }
        appendLog("SYS", "Pairing window opened (10 minutes)")
        pollJob = scope.launch {
            val token = keyVaultRepository.getDecryptedTelegramToken().getOrNull()
            if (token.isNullOrBlank()) {
                _state.update {
                    it.copy(
                        running = false,
                        connectionState = TelegramConnectionState.ERROR,
                        pairingActiveUntilMs = 0L,
                        lastStatus = "Save your BotFather token first."
                    )
                }
                return@launch
            }
            api.getMe(token).onSuccess { info ->
                _state.update { it.copy(botUsername = info.username, botId = info.id) }
            }
            var offset = _state.value.lastUpdateId
            var backoffIdx = 0
            while (isActive) {
                if (System.currentTimeMillis() >= expiresAt) {
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = TelegramConnectionState.IDLE,
                            pairingActiveUntilMs = 0L,
                            lastStatus = "Pairing window expired. Try again."
                        )
                    }
                    break
                }
                val res = api.getUpdates(token, offset, timeoutSec = 20)
                if (res.httpCode == 409) {
                    _state.update { it.copy(lastStatus = "Conflict (409); waiting 10s…") }
                    delay(10_000L)
                    continue
                }
                val updates = res.updates
                if (updates != null) {
                    backoffIdx = 0
                    for (i in 0 until updates.length()) {
                        val upd = updates.optJSONObject(i) ?: continue
                        val updId = upd.optLong("update_id", 0L)
                        if (updId >= offset) offset = updId + 1L
                        val capturedId = extractPairingChatId(upd)
                        if (capturedId != null && isValidOwnerId(capturedId)) {
                            api.sendMessage(
                                token = token,
                                chatId = capturedId,
                                text = "Connected. You are the verified owner of Salik Agent. You can chat naturally or control your Android phone remotely. Send /help for commands or /stop anytime."
                            )
                            _state.update {
                                it.copy(
                                    lastUpdateId = offset,
                                    ownerChatId = capturedId,
                                    pairedChatId = capturedId,
                                    pairingActiveUntilMs = 0L,
                                    connectionState = TelegramConnectionState.CONNECTED,
                                    lastStatus = "Connected · Owner $capturedId"
                                )
                            }
                            appendLog("SYS", "Owner paired: $capturedId")
                            startWithOffset(capturedId, offset)
                            return@launch
                        }
                    }
                    _state.update { it.copy(lastUpdateId = offset) }
                } else {
                    delay(BACKOFF_MS[backoffIdx.coerceAtMost(BACKOFF_MS.lastIndex)])
                    backoffIdx++
                }
            }
        }
    }

    private fun startWithOffset(cleanOwnerId: String, initialOffset: Long) {
        pollJob?.cancel()
        pollJob = scope.launch {
            var offset = initialOffset
            var backoffIdx = 0
            while (isActive) {
                val token = keyVaultRepository.getDecryptedTelegramToken().getOrNull()
                if (token.isNullOrBlank()) {
                    _state.update {
                        it.copy(
                            running = false,
                            connectionState = TelegramConnectionState.ERROR,
                            lastStatus = "No Telegram bot token saved."
                        )
                    }
                    break
                }
                val res = api.getUpdates(token, offset, timeoutSec = 25)
                if (res.httpCode == 409) {
                    _state.update { it.copy(lastStatus = "HTTP 409 conflict; retrying in 10s") }
                    delay(10_000L)
                    continue
                }
                val updates = res.updates
                if (updates != null) {
                    backoffIdx = 0
                    for (i in 0 until updates.length()) {
                        val upd = updates.optJSONObject(i) ?: continue
                        val updId = upd.optLong("update_id", 0L)
                        if (updId >= offset) offset = updId + 1L
                        processUpdate(token, cleanOwnerId, upd)
                    }
                    _state.update {
                        it.copy(
                            lastUpdateId = offset,
                            connectionState = TelegramConnectionState.CONNECTED,
                            lastStatus = "Connected · Long polling"
                        )
                    }
                } else {
                    val waitMs = BACKOFF_MS[backoffIdx.coerceAtMost(BACKOFF_MS.lastIndex)]
                    _state.update { it.copy(lastStatus = "Network drop; retrying in ${waitMs / 1000}s") }
                    delay(waitMs)
                    backoffIdx++
                }
            }
        }
    }

    fun pause() {
        pollJob?.cancel()
        pollJob = null
        _state.update {
            it.copy(
                running = false,
                pairingActiveUntilMs = 0L,
                connectionState = TelegramConnectionState.PAUSED,
                lastStatus = "Paused"
            )
        }
        appendLog("SYS", "Polling paused")
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        cancelAllTasksAndQueue()
        approvalTokens.clearAll()
        _state.update {
            it.copy(
                running = false,
                pairingActiveUntilMs = 0L,
                connectionState = TelegramConnectionState.IDLE,
                pendingApproval = null,
                lastStatus = "Stopped"
            )
        }
    }

    fun sendApprovalPrompt(approvalId: String, title: String, content: String) {
        val ownerId = _state.value.ownerChatId
        val safeContent = KeyMasker.redactOtpCodes(content)
        val pending = approvalTokens.issue(approvalId, title)
        _state.update {
            it.copy(
                pendingApproval = PendingTelegramApproval(
                    approvalId = approvalId,
                    title = title,
                    content = safeContent,
                    token = pending.token,
                    isAutonomous = false,
                    telegramChatId = ownerId
                ),
                lastApprovalDecision = null
            )
        }
        if (ownerId.isBlank()) return
        scope.launch {
            val token = keyVaultRepository.getDecryptedTelegramToken().getOrNull() ?: return@launch
            val keyboard = JSONObject().put(
                "inline_keyboard",
                JSONArray().put(
                    JSONArray()
                        .put(JSONObject().put("text", "Approve").put("callback_data", "approve:${pending.token}"))
                        .put(JSONObject().put("text", "Deny").put("callback_data", "deny:${pending.token}"))
                )
            )
            val sent = api.sendMessage(
                token = token,
                chatId = ownerId,
                text = "Approval required (expires in 120s):\n$title\n\n$safeContent",
                replyMarkup = keyboard
            )
            if (sent.messageId > 0L) {
                _state.update { current ->
                    val active = current.pendingApproval
                    if (active != null && active.approvalId == approvalId) {
                        current.copy(pendingApproval = active.copy(telegramMessageId = sent.messageId))
                    } else current
                }
            }
            appendLog("OUT", "Approval requested: $title")
        }
    }

    /**
     * Resolves the active pending Telegram approval from the in-app [TelegramScreen] buttons.
     * Mirrors the exact behavior of tapping Telegram inline Approve / Deny buttons.
     */
    fun resolvePendingApprovalFromApp(approved: Boolean): Boolean {
        val pending = _state.value.pendingApproval ?: run {
            val label = if (approved) "Approved (no pending remote request)" else "Denied (no pending remote request)"
            _state.update { it.copy(lastApprovalDecision = label) }
            appendLog("IN", "In-app button tapped: $label")
            return false
        }
        val label = if (approved) "Approved" else "Denied"
        _state.update {
            it.copy(
                pendingApproval = null,
                lastApprovalDecision = "$label: ${pending.title}"
            )
        }
        if (pending.token.isNotBlank()) {
            approvalTokens.consume(pending.token)
        }
        if (pending.isAutonomous) {
            val runner = autonomousRunner
            val goal = lastPendingAutonomousGoal
            lastPendingAutonomousGoal = null
            if (!approved || runner == null || goal.isNullOrBlank()) {
                runner?.cancel()
            } else {
                scope.launch {
                    val botToken = keyVaultRepository.getDecryptedTelegramToken().getOrNull()
                    val finalState = runner.runGoal(goal, approvedForSend = true) { step ->
                        if (!botToken.isNullOrBlank() && pending.telegramChatId.isNotBlank()) {
                            api.sendMessage(botToken, pending.telegramChatId, "[Step ${step.stepNumber} · ${step.status}] ${step.title}: ${step.detail}")
                        }
                    }
                    if (!botToken.isNullOrBlank() && pending.telegramChatId.isNotBlank()) {
                        api.sendLongMessage(botToken, pending.telegramChatId, "Final status: ${finalState.finalStatus}\n${finalState.summary}")
                    }
                }
            }
        } else {
            agentRuntime.resolveApproval(pending.approvalId, approved = approved)
        }
        if (pending.telegramMessageId > 0L && pending.telegramChatId.isNotBlank()) {
            scope.launch {
                val botToken = keyVaultRepository.getDecryptedTelegramToken().getOrNull() ?: return@launch
                api.editMessageText(
                    botToken,
                    pending.telegramChatId,
                    pending.telegramMessageId,
                    "$label from app: ${pending.title}"
                )
            }
        }
        appendLog("IN", "$label approval in-app: ${pending.title}")
        return true
    }

    fun sendPhotoToOwner(bytes: ByteArray, caption: String) {
        val ownerId = _state.value.ownerChatId
        if (ownerId.isBlank()) return
        scope.launch {
            val token = keyVaultRepository.getDecryptedTelegramToken().getOrNull() ?: return@launch
            api.sendPhoto(token, ownerId, bytes, caption)
            appendLog("OUT", "Sent photo: $caption")
        }
    }

    private fun processUpdate(token: String, ownerChatId: String, update: JSONObject) {
        // 1. Inline Approve / Deny / Model-switch callback
        update.optJSONObject("callback_query")?.let { cb ->
            val fromId = cb.optJSONObject("from")?.optLong("id")?.toString().orEmpty()
            if (!isAllowedSender(fromId, ownerChatId)) return
            val data = cb.optString("data")
            val cbId = cb.optString("id")
            val msgObj = cb.optJSONObject("message")
            val msgId = msgObj?.optLong("message_id", 0L) ?: 0L
            val chatId = msgObj?.optJSONObject("chat")?.optLong("id")?.toString().orEmpty()

            when {
                data.startsWith("approve:") || data.startsWith("deny:") || data.startsWith("reject:") -> {
                    val approved = data.startsWith("approve:")
                    val tok = data.substringAfter(':')
                    val resolved = approvalTokens.consume(tok)
                    if (resolved == null) {
                        api.answerCallbackQuery(token, cbId, "Expired or already used")
                        if (msgId > 0L && chatId.isNotBlank()) {
                            api.editMessageText(token, chatId, msgId, "Approval expired or already processed.")
                        }
                        return
                    }
                    agentRuntime.resolveApproval(resolved.approvalId, approved = approved)
                    val label = if (approved) "Approved" else "Denied"
                    _state.update { cur ->
                        val cleared = if (cur.pendingApproval?.approvalId == resolved.approvalId) null else cur.pendingApproval
                        cur.copy(pendingApproval = cleared, lastApprovalDecision = "$label: ${resolved.summary}")
                    }
                    api.answerCallbackQuery(token, cbId, label)
                    if (msgId > 0L && chatId.isNotBlank()) {
                        api.editMessageText(token, chatId, msgId, "$label: ${resolved.summary}")
                    }
                    appendLog("IN", "$label approval: ${resolved.summary}")
                }
                data.startsWith("auto_approve:") || data.startsWith("auto_deny:") -> {
                    val approved = data.startsWith("auto_approve:")
                    val runner = autonomousRunner
                    val pendingGoal = lastPendingAutonomousGoal
                    lastPendingAutonomousGoal = null
                    _state.update { cur ->
                        val cleared = if (cur.pendingApproval?.isAutonomous == true) null else cur.pendingApproval
                        cur.copy(
                            pendingApproval = cleared,
                            lastApprovalDecision = if (approved) "Approved autonomous send" else "Denied autonomous send"
                        )
                    }
                    api.answerCallbackQuery(token, cbId, if (approved) "Sending…" else "Denied")
                    if (!approved || runner == null || pendingGoal.isNullOrBlank()) {
                        runner?.cancel()
                        if (msgId > 0L && chatId.isNotBlank()) {
                            api.editMessageText(token, chatId, msgId, "Cancelled: Message was not sent.")
                        }
                        appendLog("IN", "Autonomous action denied via Telegram")
                        return
                    }
                    if (msgId > 0L && chatId.isNotBlank()) {
                        api.editMessageText(token, chatId, msgId, "Approved — executing verified Send step…")
                    }
                    scope.launch {
                        val finalState = runner.runGoal(pendingGoal, approvedForSend = true) { step ->
                            api.sendMessage(token, chatId, "[Step ${step.stepNumber} · ${step.status}] ${step.title}: ${step.detail}")
                        }
                        api.sendLongMessage(token, chatId, "Final status: ${finalState.finalStatus}\n${finalState.summary}")
                    }
                    appendLog("IN", "Autonomous send approved via Telegram")
                }
                data.startsWith("model:") -> {
                    val chosen = data.removePrefix("model:")
                    scope.launch { settingsRepository?.setTextModel(chosen) }
                    api.answerCallbackQuery(token, cbId, "Model switched to $chosen")
                    if (msgId > 0L && chatId.isNotBlank()) {
                        api.editMessageText(token, chatId, msgId, "Active model updated: $chosen")
                    }
                    appendLog("SYS", "Model switched via Telegram: $chosen")
                }
            }
            return
        }

        // 2. Private message strictly from allowlisted owner (ignore groups & non-owners)
        val message = update.optJSONObject("message") ?: return
        val chatObj = message.optJSONObject("chat") ?: return
        if (chatObj.optString("type", "private") != "private") return
        val chatId = chatObj.optLong("id").toString()
        val fromId = message.optJSONObject("from")?.optLong("id")?.toString().orEmpty()
        if (!isAllowedSender(fromId, ownerChatId) || !isAllowedSender(chatId, ownerChatId)) return
        val messageId = message.optLong("message_id", 0L)

        // Check for Voice Note / Photo / Document media attachments
        val voice = message.optJSONObject("voice") ?: message.optJSONObject("audio")
        if (voice != null) {
            val fileId = voice.optString("file_id")
            val mime = voice.optString("mime_type", "audio/ogg").ifBlank { "audio/ogg" }
            handleIncomingVoiceNote(token, chatId, messageId, fileId, mime, message.optString("caption"))
            return
        }
        val photos = message.optJSONArray("photo")
        if (photos != null && photos.length() > 0) {
            val best = photos.getJSONObject(photos.length() - 1)
            handleIncomingMedia(token, chatId, messageId, best.optString("file_id"), "photo", message.optString("caption"))
            return
        }
        val doc = message.optJSONObject("document")
        if (doc != null) {
            val fileSize = doc.optLong("file_size", 0L)
            if (fileSize > TelegramApi.MAX_DOWNLOAD_BYTES) {
                api.sendMessage(token, chatId, "Document exceeds 10 MB limit.")
                return
            }
            handleIncomingMedia(
                token,
                chatId,
                messageId,
                doc.optString("file_id"),
                "document (${doc.optString("file_name", "file")})",
                message.optString("caption")
            )
            return
        }

        val rawText = message.optString("text").trim()
        if (rawText.isEmpty()) return
        val safeText = KeyMasker.redactOtpCodes(rawText)
        appendLog("IN", safeText.take(80))

        routeTextCommand(
            token = token,
            chatId = chatId,
            messageId = messageId,
            safeText = safeText,
            replyWithVoice = wantsVoiceReply(safeText.lowercase())
        )
    }

    private fun routeTextCommand(
        token: String,
        chatId: String,
        messageId: Long,
        safeText: String,
        replyWithVoice: Boolean
    ) {
        val lower = safeText.lowercase()
        when {
            lower == "/start" || lower == "/help" -> {
                api.sendLongMessage(token, chatId, HELP_TEXT)
                return
            }
            lower == "/stop" || lower == "stop" || lower == "ruk jao" || lower == "روکو" -> {
                cancelAllTasksAndQueue()
                agentRuntime.cancelAllJobs()
                autonomousRunner?.cancel()
                lastPendingAutonomousGoal = null
                approvalTokens.clearAll()
                _state.update { it.copy(pendingApproval = null, lastApprovalDecision = "Cleared via /stop") }
                scope.launch { telegramRepository?.cancelRunningTasks(chatId) }
                api.sendMessage(token, chatId, "Stopped. Active tasks, queued PDF jobs, and pending approvals cleared.")
                appendLog("SYS", "Owner triggered /stop")
                return
            }
            lower == "/new" -> {
                scope.launch {
                    telegramRepository?.clearChat(chatId)
                }
                api.sendMessage(token, chatId, "Started a fresh Telegram conversation (In-App Chat untouched).")
                return
            }
            isStatusQuery(lower) -> {
                scope.launch {
                    val report = buildStatusReport(chatId)
                    api.sendLongMessage(token, chatId, report)
                    if (replyWithVoice) maybeSendVoiceReply(token, chatId, report)
                }
                return
            }
            lower == "/notifications" -> {
                val notifs = SalikNotificationListenerService.recent.value
                    .take(8)
                    .filterNot { n ->
                        SensitiveScreenDetector.isSensitiveScreen(n.packageName, "${n.title} ${n.text}", false)
                    }
                val reply = if (notifs.isEmpty()) {
                    "No unread non-sensitive notifications."
                } else {
                    notifs.joinToString("\n\n") { n ->
                        "${n.packageName}: ${KeyMasker.redactOtpCodes(n.title)}\n${KeyMasker.redactOtpCodes(n.text).take(160)}"
                    }
                }
                api.sendLongMessage(token, chatId, reply)
                return
            }
            lower == "/model" -> {
                scope.launch {
                    val active = settingsRepository?.preferencesFlow?.first()?.textModel ?: UserPreferences.DEFAULT_TEXT_MODEL
                    val keyboard = JSONObject().put(
                        "inline_keyboard",
                        JSONArray()
                            .put(JSONArray().put(JSONObject().put("text", "Gemini 3.5 Flash Lite (Fast)").put("callback_data", "model:${UserPreferences.DEFAULT_TEXT_MODEL}")))
                            .put(JSONArray().put(JSONObject().put("text", "Gemini Helium (Balanced)").put("callback_data", "model:${UserPreferences.DEFAULT_BALANCED_MODEL}")))
                            .put(JSONArray().put(JSONObject().put("text", "Gemini 4 Neon (Reasoning)").put("callback_data", "model:${UserPreferences.DEFAULT_PRO_MODEL}")))
                            .put(JSONArray().put(JSONObject().put("text", "Gemini 4 Carbon (Deep)").put("callback_data", "model:${UserPreferences.DEFAULT_CARBON_MODEL}")))
                            .put(JSONArray().put(JSONObject().put("text", "Qwen 2.5 0.5B (Fast Offline)").put("callback_data", "model:${LocalModelCatalog.LOCAL_MODEL_PREFIX}qwen2.5-0.5b-instruct")))
                    )
                    api.sendMessage(token, chatId, "Active model: $active\nChoose a model below:", keyboard)
                }
                return
            }
        }

        // Real 3-step PDF generation pipeline (Research -> Draft -> RTL-safe PDF -> sendDocument)
        if (ResearchPdfPipeline.isPdfRequest(safeText)) {
            handlePdfPipeline(token, chatId, messageId, safeText, replyWithVoice)
            return
        }

        // Dual-mode routing: Remote Android phone control vs Natural AI chat
        if (isRemoteControlRequest(lower)) {
            handleRemoteControl(token, chatId, messageId, safeText)
        } else {
            handleNaturalChat(token, chatId, safeText, replyWithVoice)
        }
    }

    private fun handlePdfPipeline(
        token: String,
        chatId: String,
        messageId: Long,
        safeText: String,
        replyWithVoice: Boolean
    ) {
        if (messageId > 0L) api.react(token, chatId, messageId, "👍")
        api.sendChatAction(token, chatId, "upload_document")
        val pipeline = researchPdfPipeline ?: context?.let {
            ResearchPdfPipeline(context = it, failoverRouter = failoverRouter)
        }
        if (pipeline == null) {
            api.sendMessage(token, chatId, "PDF engine unavailable right now.")
            return
        }
        val progressMsgId = api.sendMessage(
            token,
            chatId,
            "Step 1/3: Preparing your PDF task...\nSend /stop anytime to cancel."
        ).messageId

        enqueueSerializedTask(
            label = "PDF: ${ResearchPdfPipeline.extractTopic(safeText)}",
            onQueued = { position ->
                if (progressMsgId > 0L) {
                    api.editMessageText(
                        token,
                        chatId,
                        progressMsgId,
                        "Queued behind active task (position #$position). It will start automatically once the current PDF finishes.\nSend /stop to cancel all."
                    )
                }
            }
        ) {
            val tgRepo = telegramRepository
            tgRepo?.appendMessage(chatId, "user", safeText)
            var taskRecord = tgRepo?.startTask(
                telegramChatId = chatId,
                title = "PDF: ${ResearchPdfPipeline.extractTopic(safeText)}",
                stepTotal = 3,
                initialDetail = "Researching topic on the web..."
            )
            try {
                val result = pipeline.run(safeText) { step, total, detail ->
                    taskRecord = taskRecord?.let { tgRepo?.updateTaskStep(it, step, detail) }
                    if (progressMsgId > 0L) {
                        api.editMessageText(
                            token,
                            chatId,
                            progressMsgId,
                            "Step $step/$total: $detail\nSend /stop to cancel."
                        )
                    }
                    api.sendChatAction(token, chatId, "upload_document")
                }

                val uploaded = if (result.pdfBytes.isNotEmpty()) {
                    api.sendDocument(
                        token = token,
                        chatId = chatId,
                        filename = result.fileName,
                        bytes = result.pdfBytes,
                        caption = "${result.title}\n${result.summary.take(200)}"
                    )
                } else {
                    false
                }

                val doneMsg = if (uploaded) {
                    "PDF ready and uploaded: ${result.fileName} (${result.sizeBytes / 1024} KB).\nSaved on phone: ${result.location}"
                } else {
                    "PDF generated on phone: ${result.fileName} (${result.sizeBytes / 1024} KB) at ${result.location}."
                }
                if (progressMsgId > 0L) {
                    api.editMessageText(token, chatId, progressMsgId, doneMsg)
                } else {
                    api.sendMessage(token, chatId, doneMsg)
                }
                taskRecord?.let { tgRepo?.completeTask(it, doneMsg, result.location) }
                tgRepo?.appendMessage(chatId, "model", doneMsg, attachmentPath = result.location, attachmentMime = "application/pdf")
                if (replyWithVoice) maybeSendVoiceReply(token, chatId, "PDF ready: ${result.title}")
                appendLog("OUT", "Uploaded PDF: ${result.fileName}")
            } catch (_: CancellationException) {
                taskRecord?.let { tgRepo?.cancelRunningTasks(chatId, "PDF job cancelled via /stop") }
                if (progressMsgId > 0L) {
                    api.editMessageText(token, chatId, progressMsgId, "PDF task cancelled.")
                }
            } catch (err: Throwable) {
                val errMsg = "PDF generation failed: ${KeyMasker.redactSecrets(err.message ?: "error")}"
                taskRecord?.let { tgRepo?.failTask(it, errMsg) }
                if (progressMsgId > 0L) {
                    api.editMessageText(token, chatId, progressMsgId, errMsg)
                } else {
                    api.sendMessage(token, chatId, errMsg)
                }
            }
        }
    }

    private fun handleRemoteControl(token: String, chatId: String, messageId: Long, safeText: String) {
        if (messageId > 0L) api.react(token, chatId, messageId, "👍")
        api.sendChatAction(token, chatId, "typing")

        // Hard safety guardrail: refuse immediately if foreground screen is Banking/UPI/Password/OTP
        val snap = ScreenSnapshotHolder.latestSnapshot
        if (SensitiveScreenDetector.isSensitiveScreen(snap.packageName, snap.combinedText, snap.hasPasswordField)) {
            api.sendMessage(
                token,
                chatId,
                "Blocked by safety guardrail: Banking, wallet, password, or OTP screen detected. Phone action refused."
            )
            appendLog("SYS", "Blocked remote action on sensitive screen")
            return
        }

        // Route through UniversalAgentExecutor first when enabled & Accessibility is connected
        val universalExecutor = if (universalEnabledProvider()) universalExecutorProvider?.invoke() else null
        if (universalExecutor != null) {
            val routed = com.salik.agent.automation.CommandRouter.route(safeText)
            val isRecognizedUniversal = routed.isNotEmpty() && routed.none { it is com.salik.agent.automation.AgentTool.Unknown }
            if (isRecognizedUniversal) {
                val progressMsgId = api.sendMessage(
                    token,
                    chatId,
                    "Running Universal Agent (${routed.size} step(s))…\nApprove sensitive actions from notification or Live Voice."
                ).messageId
                scope.launch {
                    val resultText = runCatching { universalExecutor.runCommand(safeText) }
                        .getOrElse { err -> "Universal Agent error: ${KeyMasker.redactSecrets(err.message ?: "error")}" }
                    if (progressMsgId > 0L) {
                        api.editMessageText(token, chatId, progressMsgId, resultText.take(3_500))
                    } else {
                        api.sendLongMessage(token, chatId, resultText)
                    }
                }
                appendLog("OUT", "Universal Agent task started")
                return
            }
        }

        val parsed = com.salik.agent.core.agent.PhoneIntentParser.parse(safeText)
        val runner = autonomousRunner
        if (runner != null && parsed !is com.salik.agent.core.agent.ParsedPhoneIntent.GenericMultiStep) {
            val progressMsgId = api.sendMessage(
                token,
                chatId,
                "Starting multi-step task…\nSend /stop anytime to cancel."
            ).messageId
            scope.launch {
                val lines = mutableListOf<String>()
                val finalState = runner.runGoal(safeText, approvedForSend = false) { step ->
                    lines.add("• [${step.status}] ${step.title}: ${step.detail}")
                    val body = lines.takeLast(6).joinToString("\n") + "\nSend /stop to cancel."
                    if (progressMsgId > 0L) {
                        api.editMessageText(token, chatId, progressMsgId, body)
                    }
                }
                val pending = finalState.pendingConfirmation
                if (pending != null) {
                    lastPendingAutonomousGoal = safeText
                    val keyboard = JSONObject().put(
                        "inline_keyboard",
                        JSONArray().put(
                            JSONArray()
                                .put(JSONObject().put("text", "Approve & Send").put("callback_data", "auto_approve:${pending.id}"))
                                .put(JSONObject().put("text", "Deny").put("callback_data", "auto_deny:${pending.id}"))
                        )
                    )
                    val sent = api.sendMessage(
                        token,
                        chatId,
                        "${pending.title}\nTo: ${pending.recipient}\nMessage: \"${pending.message}\"",
                        replyMarkup = keyboard
                    )
                    _state.update {
                        it.copy(
                            pendingApproval = PendingTelegramApproval(
                                approvalId = pending.id,
                                title = pending.title,
                                content = "To: ${pending.recipient}\nMessage: \"${pending.message}\"",
                                isAutonomous = true,
                                telegramChatId = chatId,
                                telegramMessageId = sent.messageId
                            ),
                            lastApprovalDecision = null
                        )
                    }
                } else {
                    api.sendLongMessage(
                        token,
                        chatId,
                        "Status: ${finalState.finalStatus}\n${finalState.summary}"
                    )
                }
            }
            appendLog("OUT", "Multi-step phone task started")
            return
        }

        val progressMsgId = if (_state.value.showToolProgress) {
            api.sendMessage(token, chatId, "Working on your request...\nSend /stop to cancel").messageId
        } else {
            0L
        }

        val safeWrapped = PromptDataBoundary.wrapUntrusted("telegram", safeText)
        val taskId = agentRuntime.startTask(
            goal = "Owner sent via Telegram:\n$safeWrapped",
            source = "telegram"
        )
        val now = System.currentTimeMillis()
        if (progressMsgId > 0L && now - lastProgressEditMs.get() >= 1_200L) {
            lastProgressEditMs.set(now)
            val reasoningNote = when (_state.value.reasoningMode) {
                TelegramReasoningMode.HIDDEN -> ""
                TelegramReasoningMode.WHEN_DONE -> "\nSummary will follow when finished."
                TelegramReasoningMode.LIVE -> "\nExecuting via AgentRuntime (task $taskId)."
            }
            api.editMessageText(
                token,
                chatId,
                progressMsgId,
                "Started remote task $taskId.$reasoningNote\nSend /stop to cancel."
            )
        }
        appendLog("OUT", "Remote task $taskId queued")
    }

    private fun handleNaturalChat(
        token: String,
        chatId: String,
        safeText: String,
        replyWithVoice: Boolean = false
    ) {
        api.sendChatAction(token, chatId, "typing")
        val router = failoverRouter
        if (router == null) {
            api.sendMessage(token, chatId, "Chat router unavailable right now.")
            return
        }
        scope.launch {
            val prefs = settingsRepository?.preferencesFlow?.first() ?: UserPreferences()
            val tgRepo = telegramRepository
            val recentHistory = tgRepo?.getRecentMessagesChronological(chatId, limit = 20)
                .orEmpty()
                .map { msg -> ChatTurn(role = if (msg.role == "model") "model" else "user", text = msg.content) }
            tgRepo?.appendMessage(chatId, "user", safeText)

            val activeTask = tgRepo?.getActiveTask(chatId)
            val taskContext = activeTask?.let {
                " Active Telegram task: ${it.title} (Step ${it.stepCurrent}/${it.stepTotal}: ${it.stepDetail})."
            }.orEmpty()

            val system = "You are ${prefs.assistantName}, replying privately to the verified phone owner on Telegram.$taskContext " +
                "STRICT LANGUAGE RULE: Mirror the exact language and script of the user's message " +
                "(Urdu Nastaleeq script -> Urdu script, Roman Urdu -> Roman Urdu, Hindi Devanagari -> Hindi, English -> English). " +
                "Never use em dashes, en dashes, markdown hashtags (#), or divider lines (---). Be concise, helpful, and natural."

            val historyTurns = (recentHistory + ChatTurn(role = "user", text = safeText)).takeLast(20)
            val sb = StringBuilder()
            runCatching {
                router.streamChat(
                    systemInstruction = system,
                    history = historyTurns
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.Delta -> sb.append(event.text)
                        is LlmStreamEvent.Completed -> Unit
                        is LlmStreamEvent.FailoverNotice -> Unit
                    }
                }
            }.onSuccess {
                val reply = MessageFormatter.cleanPlainText(sb.toString()).ifBlank { "Done." }
                api.sendLongMessage(token, chatId, reply)
                tgRepo?.appendMessage(chatId, "model", reply)
                if (replyWithVoice) {
                    maybeSendVoiceReply(token, chatId, reply)
                }
                appendLog("OUT", "AI reply (${reply.length} chars)")
            }.onFailure { err ->
                api.sendMessage(token, chatId, "Could not reply: ${KeyMasker.redactSecrets(err.message ?: "error")}")
            }
        }
    }

    private fun handleIncomingVoiceNote(
        token: String,
        chatId: String,
        messageId: Long,
        fileId: String,
        mimeType: String,
        caption: String
    ) {
        if (messageId > 0L) api.react(token, chatId, messageId, "👍")
        api.sendChatAction(token, chatId, "typing")
        scope.launch {
            val bytesRes = api.getFile(token, fileId).mapCatching { path ->
                api.downloadFile(token, path).getOrThrow()
            }
            bytesRes.onSuccess { audioBytes ->
                val activeKey = resolveActiveGeminiKey()
                val transcriber = geminiTranscribeClient
                if (activeKey.isNullOrBlank() || transcriber == null) {
                    api.sendMessage(
                        token,
                        chatId,
                        "Voice note received (${audioBytes.size / 1024} KB), but no Gemini API key is active for auto-transcription."
                    )
                    return@onSuccess
                }
                val detectedMime = if (mimeType.contains("opus", true) || mimeType.contains("ogg", true)) "audio/ogg" else mimeType
                val transcriptRes = transcriber.transcribeAudioBytes(
                    audioBytes = audioBytes,
                    mimeType = detectedMime,
                    apiKey = activeKey,
                    speechLanguage = SpeechLanguage.AUTO
                )
                transcriptRes.fold(
                    onSuccess = { rawTranscript ->
                        val transcript = MessageFormatter.cleanPlainText(KeyMasker.redactOtpCodes(rawTranscript))
                        if (transcript.isBlank()) {
                            api.sendMessage(token, chatId, "Could not hear clear speech in that voice note.")
                            return@fold
                        }
                        api.sendMessage(token, chatId, "Suna: $transcript")
                        appendLog("IN", "Voice: ${transcript.take(60)}")
                        val combined = if (caption.isNotBlank()) "$transcript ($caption)" else transcript
                        routeTextCommand(
                            token = token,
                            chatId = chatId,
                            messageId = messageId,
                            safeText = combined,
                            replyWithVoice = true
                        )
                    },
                    onFailure = { err ->
                        api.sendMessage(
                            token,
                            chatId,
                            "Voice note transcription failed: ${KeyMasker.redactSecrets(err.message ?: "error")}"
                        )
                    }
                )
            }.onFailure { err ->
                api.sendMessage(token, chatId, "Voice download failed: ${err.message}")
            }
        }
    }

    private suspend fun maybeSendVoiceReply(token: String, chatId: String, replyText: String) {
        val tts = geminiTtsEngine ?: return
        val apiKey = resolveActiveGeminiKey() ?: return
        val prefs = settingsRepository?.preferencesFlow?.first() ?: UserPreferences()
        val spokenText = MessageFormatter.toPlainReadable(replyText).take(450)
        if (spokenText.isBlank()) return
        api.sendChatAction(token, chatId, "record_voice")
        tts.synthesizeAudio(
            text = spokenText,
            voiceName = prefs.liveVoiceName,
            modelId = prefs.ttsModel,
            apiKey = apiKey
        ).onSuccess { decoded ->
            val wavBytes = buildWavBytes(decoded.pcmBytes, decoded.sampleRateHz)
            api.sendVoiceOrAudio(
                token = token,
                chatId = chatId,
                filename = "salik_reply.wav",
                bytes = wavBytes,
                mimeType = "audio/wav"
            )
            appendLog("OUT", "Sent voice reply (${prefs.liveVoiceName})")
        }
    }

    private suspend fun resolveActiveGeminiKey(): String? {
        val vault = keyVaultRepository.vaultFlow.first()
        val eligible = vault.geminiKeys.filter { it.enabled && it.status == KeyHealthStatus.READY }
        return eligible.firstNotNullOfOrNull { entry ->
            keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrNull()?.takeIf { it.isNotBlank() }
        }
    }

    private fun handleIncomingMedia(
        token: String,
        chatId: String,
        messageId: Long,
        fileId: String,
        kind: String,
        caption: String
    ) {
        if (messageId > 0L) api.react(token, chatId, messageId, "👍")
        api.sendChatAction(token, chatId, "typing")
        scope.launch {
            val pathRes = api.getFile(token, fileId)
            val bytesRes = pathRes.mapCatching { path ->
                api.downloadFile(token, path).getOrThrow()
            }
            bytesRes.onSuccess { bytes ->
                val safeCaption = KeyMasker.redactOtpCodes(caption.trim())
                val kb = bytes.size / 1024
                val reply = if (safeCaption.isNotBlank()) {
                    "Received $kind ($kb KB) with caption: \"$safeCaption\". Forwarding caption to AI assistant."
                } else {
                    "Received $kind ($kb KB) securely on-device. Add a caption or text question to summarize/process it."
                }
                api.sendMessage(token, chatId, reply)
                if (safeCaption.isNotBlank()) {
                    handleNaturalChat(token, chatId, safeCaption)
                }
                appendLog("IN", "Downloaded $kind ($kb KB)")
            }.onFailure { err ->
                api.sendMessage(token, chatId, "Media download failed: ${err.message}")
            }
        }
    }

    private suspend fun buildStatusReport(chatId: String): String {
        val ctx = context
        val battery = if (ctx != null) {
            val intent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val lvl = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (lvl >= 0 && scale > 0) "${(lvl * 100f / scale).toInt()}%" else "unknown"
        } else "unknown"
        val storageMb = ctx?.let { LocalModelCatalog.availableStorageMb(it) } ?: 0L
        val ramInfo = ctx?.let {
            val am = it.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            "${mi.availMem / (1024 * 1024)} MB free / ${mi.totalMem / (1024 * 1024 * 1024)} GB"
        } ?: "unknown"

        val activeTask = telegramRepository?.getActiveTask(chatId)
        val latestTask = activeTask ?: telegramRepository?.getLatestTask(chatId)
        val taskSection = when {
            activeTask != null ->
                "Active Task: ${activeTask.title}\nStep ${activeTask.stepCurrent}/${activeTask.stepTotal}: ${activeTask.stepDetail}"
            latestTask != null -> {
                val base = "Last Task (${latestTask.status}): ${latestTask.title}"
                val summary = latestTask.outputSummary?.take(220).orEmpty()
                if (summary.isNotBlank()) "$base\n$summary" else base
            }
            else -> "Tasks: No active background task right now."
        }

        return """
            Salik Agent Status
            $taskSection

            Device:
            • Battery: $battery
            • Free Storage: $storageMb MB
            • RAM: $ramInfo
            • Reasoning: ${_state.value.reasoningMode.label}
        """.trimIndent()
    }

    private fun appendLog(direction: String, summary: String) {
        val entry = TelegramDeliveryLogEntry(
            id = logIdSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            summary = KeyMasker.redactOtpCodes(summary)
        )
        _state.update { it.copy(deliveryLog = (listOf(entry) + it.deliveryLog).take(30)) }
    }

    companion object {
        const val DEFAULT_PAIRING_DURATION_MS = 600_000L
        const val TELEGRAM_CONVERSATION_ID = "telegram_main"
        private val BACKOFF_MS = longArrayOf(2_000L, 5_000L, 10_000L, 30_000L)

        private val REMOTE_KEYWORDS = listOf(
            "battery", "flashlight", "torch", "alarm", "call ", "dial ", "sms",
            "whatsapp", "wa ", "what ", "msg ", "open ", "open app", "kholo", "bhejo",
            "screenshot", "read screen", "volume", "dnd",
            "بیٹری", "ٹارچ", "الارم", "کال", "اسکرین شاٹ", "واٹس ایپ", "بھیج",
            "بैटरी", "अलार्म", "व्हाट्सएप"
        )

        private const val HELP_TEXT = """
            Salik Agent — Dual-Mode Telegram Assistant
            Chat naturally in English, Urdu, Roman Urdu, or Hindi, or control your phone remotely.

            Commands:
            /status — Instant battery, RAM & storage report
            /notifications — Unread non-OTP notifications
            /model — Switch active AI model
            /new — Reset Telegram chat thread
            /stop — Immediately cancel tasks & approvals
            /help — Show this guide

            Examples:
            • "Translate this to Urdu"
            • "Battery status" / "بیٹری چیک کریں"
            • "Take a screenshot" (blocked on banking/OTP screens)
        """

        fun isValidOwnerId(raw: String): Boolean =
            raw.isNotBlank() && raw.all { it.isDigit() || it == '-' } && raw.any { it.isDigit() }

        fun isAllowedSender(senderId: String, ownerAllowlistId: String): Boolean =
            ownerAllowlistId.isNotBlank() && senderId == ownerAllowlistId.trim()

        fun isRemoteControlRequest(lowerText: String): Boolean =
            REMOTE_KEYWORDS.any { lowerText.contains(it) }

        fun isStatusQuery(lowerText: String): Boolean =
            lowerText == "/status" ||
                lowerText == "status" ||
                lowerText.contains("kya hua") ||
                lowerText.contains("kia hua") ||
                lowerText.contains("what happened") ||
                lowerText.contains("task status") ||
                lowerText.contains("کیا ہوا") ||
                lowerText.contains("क्या हुआ")

        fun wantsVoiceReply(lowerText: String): Boolean =
            lowerText.contains("voice mein") ||
                lowerText.contains("voice me") ||
                lowerText.contains("bol kar") ||
                lowerText.contains("bolkar") ||
                lowerText.contains("awaz mein") ||
                lowerText.contains("audio reply") ||
                lowerText.contains("reply in voice") ||
                lowerText.contains("آواز میں") ||
                lowerText.contains("بول کر") ||
                lowerText.contains("आवाज़ में") ||
                lowerText.contains("बोलकर")

        fun buildWavBytes(pcmBytes: ByteArray, sampleRate: Int): ByteArray {
            val channels = 1
            val bitsPerSample = 16
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8
            val dataSize = pcmBytes.size
            val chunkSize = 36 + dataSize
            val out = ByteArray(44 + dataSize)
            out[0] = 'R'.code.toByte(); out[1] = 'I'.code.toByte()
            out[2] = 'F'.code.toByte(); out[3] = 'F'.code.toByte()
            out[4] = (chunkSize and 0xFF).toByte(); out[5] = ((chunkSize shr 8) and 0xFF).toByte()
            out[6] = ((chunkSize shr 16) and 0xFF).toByte(); out[7] = ((chunkSize shr 24) and 0xFF).toByte()
            out[8] = 'W'.code.toByte(); out[9] = 'A'.code.toByte()
            out[10] = 'V'.code.toByte(); out[11] = 'E'.code.toByte()
            out[12] = 'f'.code.toByte(); out[13] = 'm'.code.toByte()
            out[14] = 't'.code.toByte(); out[15] = ' '.code.toByte()
            out[16] = 16; out[20] = 1; out[22] = channels.toByte()
            out[24] = (sampleRate and 0xFF).toByte(); out[25] = ((sampleRate shr 8) and 0xFF).toByte()
            out[26] = ((sampleRate shr 16) and 0xFF).toByte(); out[27] = ((sampleRate shr 24) and 0xFF).toByte()
            out[28] = (byteRate and 0xFF).toByte(); out[29] = ((byteRate shr 8) and 0xFF).toByte()
            out[30] = ((byteRate shr 16) and 0xFF).toByte(); out[31] = ((byteRate shr 24) and 0xFF).toByte()
            out[32] = blockAlign.toByte(); out[34] = bitsPerSample.toByte()
            out[36] = 'd'.code.toByte(); out[37] = 'a'.code.toByte()
            out[38] = 't'.code.toByte(); out[39] = 'a'.code.toByte()
            out[40] = (dataSize and 0xFF).toByte(); out[41] = ((dataSize shr 8) and 0xFF).toByte()
            out[42] = ((dataSize shr 16) and 0xFF).toByte(); out[43] = ((dataSize shr 24) and 0xFF).toByte()
            System.arraycopy(pcmBytes, 0, out, 44, dataSize)
            return out
        }

        fun extractPairingChatId(update: JSONObject): String? {
            val message = update.optJSONObject("message") ?: return null
            val chatObj = message.optJSONObject("chat") ?: return null
            if (chatObj.optString("type", "private") != "private") return null
            val text = message.optString("text").trim()
            if (text.isEmpty()) return null
            val chatId = chatObj.optLong("id", 0L)
            if (chatId == 0L) return null
            return chatId.toString()
        }
    }
}
