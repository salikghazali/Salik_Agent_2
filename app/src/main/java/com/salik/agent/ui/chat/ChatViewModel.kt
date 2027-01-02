package com.salik.agent.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.core.agent.AgentModelGateway
import com.salik.agent.core.agent.AutonomousPhoneTaskRunner
import com.salik.agent.core.agent.DeviceContextProvider
import com.salik.agent.core.agent.ParsedPhoneIntent
import com.salik.agent.core.agent.PendingConfirmation
import com.salik.agent.core.agent.PhoneIntentParser
import com.salik.agent.core.agent.PolicyDecision
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.ResearchPdfPipeline
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.agent.tools.GeneratePdfTool
import com.salik.agent.core.agent.tools.ZipInspector
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.core.text.MessageFormatter
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.local.db.ChatRepository
import com.salik.agent.data.local.db.ConversationEntity
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.model.AgentIntelligenceMode
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.service.ScreenSnapshotHolder
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMoodController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

data class FailoverAlert(
    val fromKeyLabel: String,
    val statusCode: Int,
    val toTargetLabel: String
)

data class ChatAttachment(
    val id: String,
    val isImage: Boolean,
    val displayName: String,
    val mimeType: String,
    val uriString: String? = null,
    val base64Data: String? = null,
    val extractedText: String? = null
)

data class ChatScreenState(
    val preferences: UserPreferences = UserPreferences(),
    val vault: VaultSnapshot = VaultSnapshot(),
    val activeConversationId: String? = null,
    val activeConversationTitle: String? = null,
    val messages: List<MessageEntity> = emptyList(),
    val conversations: List<ConversationEntity> = emptyList(),
    val searchQuery: String = "",
    val showArchived: Boolean = false,
    val isStreaming: Boolean = false,
    val failoverAlert: FailoverAlert? = null,
    val lastError: String? = null,
    val isLoading: Boolean = true,
    val pendingConfirmation: PendingConfirmation? = null,
    val pendingConfirmationGoal: String? = null
) {
    val hasCloudKey: Boolean
        get() {
            val hasGemini = vault.activeGeminiKeyCount > 0
            val hasOpenAi = preferences.openAiEnabled &&
                preferences.openAiBaseUrl.startsWith("https://", ignoreCase = true) &&
                preferences.openAiModel.isNotBlank() &&
                vault.hasOpenAiKey &&
                !vault.openAiKeyCorrupted
            return hasGemini || hasOpenAi
        }

    val isLocalModelActive: Boolean
        get() = LocalModelCatalog.isLocalModelKey(preferences.textModel)

    val hasConfiguredProvider: Boolean
        get() = true
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val settingsRepository: SettingsRepository,
    private val keyVaultRepository: KeyVaultRepository,
    private val chatRepository: ChatRepository,
    private val failoverRouter: LlmFailoverRouter,
    private val toolRegistry: ToolRegistry? = null,
    private val policyEngine: PolicyEngine? = null,
    private val modelGateway: AgentModelGateway? = null,
    private val appContext: Context? = null,
    private val autonomousRunner: AutonomousPhoneTaskRunner? = null,
    private val memoryRepository: com.salik.agent.data.local.db.MemoryRepository? = null,
    private val universalExecutorProvider: (() -> com.salik.agent.automation.UniversalAgentExecutor?)? = null,
    private val universalEnabledProvider: () -> Boolean = { true }
) : ViewModel() {

    private val activeConversationId = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val showArchived = MutableStateFlow(false)
    private val isStreaming = MutableStateFlow(false)
    private val failoverAlert = MutableStateFlow<FailoverAlert?>(null)
    private val lastError = MutableStateFlow<String?>(null)
    private val pendingConfirmation = MutableStateFlow<Pair<PendingConfirmation, String>?>(null)

    private var streamJob: Job? = null

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

    private val _attachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    val attachments: StateFlow<List<ChatAttachment>> = _attachments.asStateFlow()

    private val conversationsFlow = combine(searchQuery, showArchived) { q, arch -> q to arch }
        .flatMapLatest { (q, arch) -> chatRepository.observeConversations(q, arch) }

    private val messagesFlow = activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else chatRepository.observeMessages(id)
    }

    private val configFlow = combine(
        settingsRepository.preferencesFlow,
        keyVaultRepository.vaultFlow
    ) { prefs, vault -> prefs to vault }

    private val transientFlow = combine(
        isStreaming,
        failoverAlert,
        lastError,
        combine(searchQuery, showArchived, pendingConfirmation) { q, arch, conf -> Triple(q, arch, conf) }
    ) { streaming, failover, error, extra ->
        TransientUi(streaming, failover, error, extra.first, extra.second, extra.third)
    }

    private data class TransientUi(
        val streaming: Boolean,
        val failover: FailoverAlert?,
        val error: String?,
        val query: String,
        val archived: Boolean,
        val pendingConfirm: Pair<PendingConfirmation, String>?
    )

    val uiState: StateFlow<ChatScreenState> = combine(
        configFlow,
        activeConversationId,
        messagesFlow,
        conversationsFlow,
        transientFlow
    ) { (prefs, vault), activeId, messages, conversations, transient ->
        val activeTitle = conversations.firstOrNull { it.id == activeId }?.title
        ChatScreenState(
            preferences = prefs,
            vault = vault,
            activeConversationId = activeId,
            activeConversationTitle = activeTitle,
            messages = messages,
            conversations = conversations,
            searchQuery = transient.query,
            showArchived = transient.archived,
            isStreaming = transient.streaming,
            failoverAlert = transient.failover,
            lastError = transient.error,
            isLoading = false,
            pendingConfirmation = transient.pendingConfirm?.first,
            pendingConfirmationGoal = transient.pendingConfirm?.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatScreenState(isLoading = true)
    )

    fun updateComposerText(value: String) {
        _composerText.value = value
    }

    fun appendDictationText(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        val current = _composerText.value
        _composerText.value = if (current.isBlank()) clean else "${current.trimEnd()} $clean"
    }

    fun attachImageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = queryDisplayName(context, uri) ?: "image.jpg"
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val encoded = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bitmap = BitmapFactory.decodeStream(stream) ?: return@use null
                    val maxDim = 1024
                    val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
                        val ratio = maxDim.toFloat() / maxOf(bitmap.width, bitmap.height)
                        Bitmap.createScaledBitmap(
                            bitmap,
                            (bitmap.width * ratio).toInt().coerceAtLeast(1),
                            (bitmap.height * ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else bitmap
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
                    if (scaled !== bitmap) scaled.recycle()
                    bitmap.recycle()
                    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                }
            }.getOrNull()
            val attachment = ChatAttachment(
                id = "img_${System.currentTimeMillis()}",
                isImage = true,
                displayName = name,
                mimeType = if (mime.startsWith("image/")) mime else "image/jpeg",
                uriString = uri.toString(),
                base64Data = encoded
            )
            _attachments.value = (_attachments.value + attachment).takeLast(4)
        }
    }

    fun attachCameraBitmap(bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            val attachment = ChatAttachment(
                id = "cam_${System.currentTimeMillis()}",
                isImage = true,
                displayName = "camera_photo.jpg",
                mimeType = "image/jpeg",
                base64Data = b64
            )
            _attachments.value = (_attachments.value + attachment).takeLast(4)
        }
    }

    fun attachDocumentFromUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = queryDisplayName(context, uri) ?: "document"
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val extracted = runCatching {
                val isZip = name.endsWith(".zip", ignoreCase = true) ||
                    mime.equals("application/zip", ignoreCase = true) ||
                    mime.equals("application/x-zip-compressed", ignoreCase = true)
                val isTextLike = mime.startsWith("text/") ||
                    name.endsWith(".txt", ignoreCase = true) ||
                    name.endsWith(".md", ignoreCase = true) ||
                    name.endsWith(".csv", ignoreCase = true) ||
                    name.endsWith(".json", ignoreCase = true) ||
                    name.endsWith(".xml", ignoreCase = true)
                when {
                    isZip -> {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val inspected = ZipInspector.inspect(stream)
                            buildString {
                                append("ZIP Archive: $name (${inspected.entryCount} file(s))\n")
                                inspected.entries.forEach { entry ->
                                    append("- ${entry.safeName} (${entry.sizeBytes} bytes)\n")
                                }
                                if (inspected.extractedCombinedText.isNotBlank()) {
                                    append("\nExtracted text:\n")
                                    append(inspected.extractedCombinedText)
                                }
                            }.trim()
                        }
                    }
                    isTextLike -> {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                            it.readText().take(8_000)
                        }
                    }
                    else -> {
                        "Attached binary file ($mime): $name"
                    }
                }
            }.getOrNull()
            val attachment = ChatAttachment(
                id = "doc_${System.currentTimeMillis()}",
                isImage = false,
                displayName = name,
                mimeType = mime,
                uriString = uri.toString(),
                extractedText = extracted
            )
            _attachments.value = (_attachments.value + attachment).takeLast(4)
        }
    }

    fun removeAttachment(id: String) {
        _attachments.value = _attachments.value.filterNot { it.id == id }
    }

    fun approvePendingPhoneAction() {
        val pair = pendingConfirmation.value ?: return
        pendingConfirmation.value = null
        launchAutonomousTurn(pair.second, approvedForSend = true)
    }

    fun denyPendingPhoneAction() {
        pendingConfirmation.value = null
        autonomousRunner?.cancel()
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setShowArchived(archived: Boolean) {
        showArchived.value = archived
    }

    fun setIntelligenceMode(mode: AgentIntelligenceMode) {
        viewModelScope.launch { settingsRepository.setIntelligenceMode(mode) }
    }

    fun setSpeechLanguage(language: SpeechLanguage) {
        viewModelScope.launch { settingsRepository.setSpeechLanguage(language) }
    }

    fun setDictationAutoSend(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDictationAutoSend(enabled) }
    }

    fun switchToFastOfflineModel() {
        viewModelScope.launch {
            settingsRepository.setTextModel("${LocalModelCatalog.LOCAL_MODEL_PREFIX}qwen2.5-0.5b-instruct")
            lastError.value = null
        }
    }

    suspend fun getActiveGeminiApiKey(): String? {
        val vault = keyVaultRepository.vaultFlow.first()
        val eligible = vault.geminiKeys.filter { it.enabled && it.status == KeyHealthStatus.READY }
        return eligible.firstNotNullOfOrNull { entry ->
            keyVaultRepository.getDecryptedGeminiKey(entry.id).getOrNull()?.takeIf { it.isNotBlank() }
        }
    }

    fun startNewConversation() {
        stopStreaming()
        activeConversationId.value = null
        failoverAlert.value = null
        lastError.value = null
        pendingConfirmation.value = null
        _attachments.value = emptyList()
        SalikMoodController.setState(RobotState.IDLE)
    }

    fun selectConversation(id: String) {
        stopStreaming()
        activeConversationId.value = id
        failoverAlert.value = null
        lastError.value = null
    }

    fun renameConversation(id: String, newTitle: String) {
        viewModelScope.launch { chatRepository.renameConversation(id, newTitle) }
    }

    fun setConversationArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            chatRepository.setArchived(id, archived)
            if (archived && activeConversationId.value == id) {
                activeConversationId.value = null
            }
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            if (activeConversationId.value == id) {
                stopStreaming()
                activeConversationId.value = null
            }
            chatRepository.deleteConversation(id)
        }
    }

    fun dismissFailoverAlert() {
        failoverAlert.value = null
    }

    fun stopStreaming() {
        failoverRouter.cancelLocalGeneration()
        autonomousRunner?.cancel()
        streamJob?.cancel()
        streamJob = null
        isStreaming.value = false
        SalikMoodController.setState(RobotState.IDLE)
    }

    fun sendMessage() {
        val rawText = _composerText.value.trim()
        val currentAttachments = _attachments.value
        if ((rawText.isEmpty() && currentAttachments.isEmpty()) || isStreaming.value) return
        _composerText.value = ""
        _attachments.value = emptyList()

        val displayPrompt = buildString {
            if (currentAttachments.isNotEmpty()) {
                append(currentAttachments.joinToString(" ") { if (it.isImage) "[Image: ${it.displayName}]" else "[File: ${it.displayName}]" })
                if (rawText.isNotEmpty()) append("\n")
            }
            append(rawText)
        }.trim()

        val fileContextBlock = currentAttachments
            .filter { !it.isImage && !it.extractedText.isNullOrBlank() }
            .joinToString("\n\n") { "Attached file (${it.displayName}):\n${it.extractedText}" }
        val firstImage = currentAttachments.firstOrNull { it.isImage && !it.base64Data.isNullOrBlank() }
        val promptForModel = if (fileContextBlock.isNotBlank()) {
            "$rawText\n\n$fileContextBlock".trim()
        } else {
            rawText.ifBlank { "Describe the attached image carefully." }
        }

        // Route ZIP + PDF export requests through a real 4-step live-progress workflow
        val zipAttachment = currentAttachments.firstOrNull {
            !it.isImage && (it.displayName.endsWith(".zip", ignoreCase = true) ||
                it.mimeType.contains("zip", ignoreCase = true))
        }
        val asksForPdf = ResearchPdfPipeline.isPdfRequest(rawText)
        if (zipAttachment != null && asksForPdf && appContext != null) {
            launchZipToPdfWorkflow(
                zipAttachment = zipAttachment,
                userPrompt = displayPrompt,
                ctx = appContext
            )
            return
        }

        // Route general PDF / report requests immediately through the real 3-step pipeline
        if (asksForPdf && currentAttachments.isEmpty() && appContext != null) {
            launchResearchPdfWorkflow(
                userRequest = rawText,
                ctx = appContext
            )
            return
        }

        // Route recognized commands through UniversalAgentExecutor when enabled & Accessibility is connected
        if (currentAttachments.isEmpty() && tryLaunchUniversalTurn(rawText)) {
            return
        }

        // Route multi-step WhatsApp / YouTube / Open-and-Search commands straight through AutonomousPhoneTaskRunner
        if (currentAttachments.isEmpty() && autonomousRunner != null) {
            val parsed = PhoneIntentParser.parse(rawText)
            if (parsed !is ParsedPhoneIntent.GenericMultiStep) {
                launchAutonomousTurn(rawText, approvedForSend = false)
                return
            }
        }

        launchChatTurn(
            userPrompt = displayPrompt,
            modelPrompt = promptForModel,
            imageBase64 = firstImage?.base64Data,
            imageMimeType = firstImage?.mimeType,
            appendUserMessage = true
        )
    }

    fun sendDirectPrompt(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || isStreaming.value) return
        _composerText.value = ""
        if (tryLaunchUniversalTurn(text)) {
            return
        }
        if (autonomousRunner != null) {
            val parsed = PhoneIntentParser.parse(text)
            if (parsed !is ParsedPhoneIntent.GenericMultiStep) {
                launchAutonomousTurn(text, approvedForSend = false)
                return
            }
        }
        launchChatTurn(userPrompt = text, modelPrompt = text, appendUserMessage = true)
    }

    private fun tryLaunchUniversalTurn(rawText: String): Boolean {
        if (!universalEnabledProvider()) return false
        val executor = universalExecutorProvider?.invoke() ?: return false
        val routed = com.salik.agent.automation.CommandRouter.route(rawText)
        if (routed.isEmpty() || routed.any { it is com.salik.agent.automation.AgentTool.Unknown }) return false
        launchUniversalTurn(rawText, executor)
        return true
    }

    private fun launchUniversalTurn(
        rawCommand: String,
        executor: com.salik.agent.automation.UniversalAgentExecutor
    ) {
        failoverAlert.value = null
        lastError.value = null
        isStreaming.value = true
        SalikMoodController.setState(RobotState.EXECUTING)

        streamJob = viewModelScope.launch {
            var conversationId = activeConversationId.value
            var assistantMsgId = ""
            try {
                if (conversationId == null) {
                    val created = chatRepository.createConversation(rawCommand)
                    conversationId = created.id
                    activeConversationId.value = created.id
                }
                chatRepository.addUserMessage(conversationId, rawCommand)
                val streamingMsg = chatRepository.createStreamingModelMessage(
                    conversationId = conversationId,
                    modelUsed = "Universal Agent",
                    providerLabel = "Accessibility"
                )
                assistantMsgId = streamingMsg.id
                val output = withContext(Dispatchers.IO) {
                    executor.runCommand(rawCommand)
                }
                chatRepository.updateMessage(
                    id = assistantMsgId,
                    conversationId = conversationId,
                    content = output.ifBlank { "Done." },
                    status = MessageEntity.STATUS_COMPLETE,
                    modelUsed = "Universal Agent",
                    providerLabel = "Accessibility"
                )
            } catch (e: CancellationException) {
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = "Cancelled.",
                        status = MessageEntity.STATUS_CANCELLED,
                        modelUsed = "Universal Agent",
                        providerLabel = "Accessibility"
                    )
                }
                throw e
            } catch (err: Throwable) {
                val safeMsg = KeyMasker.redactSecrets(err.message ?: "Universal automation failed")
                lastError.value = safeMsg
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = safeMsg,
                        status = MessageEntity.STATUS_FAILED,
                        modelUsed = "Universal Agent",
                        providerLabel = "Accessibility",
                        errorMessage = safeMsg
                    )
                }
            } finally {
                isStreaming.value = false
                SalikMoodController.setState(RobotState.IDLE)
            }
        }
    }

    fun retryLastTurn() {
        if (isStreaming.value) return
        val lastUser = uiState.value.messages.lastOrNull { it.role == MessageEntity.ROLE_USER } ?: return
        launchChatTurn(userPrompt = lastUser.content, modelPrompt = lastUser.content, appendUserMessage = false)
    }

    private fun launchAutonomousTurn(goal: String, approvedForSend: Boolean) {
        val runner = autonomousRunner ?: return
        failoverAlert.value = null
        lastError.value = null
        isStreaming.value = true
        SalikMoodController.setState(RobotState.EXECUTING)

        streamJob = viewModelScope.launch {
            var conversationId = activeConversationId.value
            var assistantMsgId = ""
            val stepLines = mutableListOf<String>()
            try {
                if (conversationId == null) {
                    val created = chatRepository.createConversation(goal)
                    conversationId = created.id
                    activeConversationId.value = created.id
                }
                if (!approvedForSend) {
                    chatRepository.addUserMessage(conversationId, goal)
                }
                val streamingMsg = chatRepository.createStreamingModelMessage(
                    conversationId = conversationId,
                    modelUsed = "Phone Automation",
                    providerLabel = "Salik Runner"
                )
                assistantMsgId = streamingMsg.id

                val finalState = withContext(Dispatchers.IO) {
                    runner.runGoal(goal, approvedForSend = approvedForSend) { step ->
                        stepLines.add("${step.stepNumber}. [${step.status}] ${step.title} — ${step.detail}")
                        val liveBody = stepLines.joinToString("\n")
                        viewModelScope.launch {
                            chatRepository.updateMessage(
                                id = assistantMsgId,
                                conversationId = conversationId,
                                content = liveBody,
                                status = MessageEntity.STATUS_STREAMING,
                                modelUsed = "Phone Automation",
                                providerLabel = "Salik Runner"
                            )
                        }
                    }
                }
                val finalBody = buildString {
                    if (stepLines.isNotEmpty()) {
                        append(stepLines.joinToString("\n"))
                        append("\n\n")
                    }
                    append("Result [${finalState.finalStatus}]: ${finalState.summary}")
                }
                chatRepository.updateMessage(
                    id = assistantMsgId,
                    conversationId = conversationId,
                    content = finalBody,
                    status = MessageEntity.STATUS_COMPLETE,
                    modelUsed = "Phone Automation",
                    providerLabel = "Salik Runner"
                )
                finalState.pendingConfirmation?.let { conf ->
                    pendingConfirmation.value = conf to goal
                }
                SalikMoodController.setTemporaryState(
                    if (finalState.finalStatus == com.salik.agent.core.agent.StepStatus.VERIFIED) RobotState.SUCCESS else RobotState.IDLE,
                    RobotState.IDLE,
                    durationMs = 2_000L
                )
            } catch (_: CancellationException) {
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = stepLines.joinToString("\n").ifBlank { "Cancelled." },
                        status = MessageEntity.STATUS_CANCELLED,
                        modelUsed = "Phone Automation",
                        providerLabel = "Salik Runner"
                    )
                }
            } finally {
                isStreaming.value = false
                streamJob = null
            }
        }
    }

    private fun launchZipToPdfWorkflow(
        zipAttachment: ChatAttachment,
        userPrompt: String,
        ctx: Context
    ) {
        failoverAlert.value = null
        lastError.value = null
        isStreaming.value = true
        SalikMoodController.setState(RobotState.EXECUTING)

        streamJob = viewModelScope.launch {
            var conversationId = activeConversationId.value
            var assistantMsgId = ""
            val steps = mutableListOf<String>()
            suspend fun emit(line: String) {
                steps.add(line)
                val cid = conversationId
                if (cid != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = cid,
                        content = steps.joinToString("\n"),
                        status = MessageEntity.STATUS_STREAMING,
                        modelUsed = "File/PDF Engine",
                        providerLabel = "Salik On-Device"
                    )
                }
            }
            try {
                if (conversationId == null) {
                    val created = chatRepository.createConversation(userPrompt)
                    conversationId = created.id
                    activeConversationId.value = created.id
                }
                chatRepository.addUserMessage(conversationId, userPrompt)
                val msg = chatRepository.createStreamingModelMessage(
                    conversationId = conversationId,
                    modelUsed = "File/PDF Engine",
                    providerLabel = "Salik On-Device"
                )
                assistantMsgId = msg.id

                emit("1. [OBSERVED] Opening ZIP archive: ${zipAttachment.displayName}...")
                val bodyText = withContext(Dispatchers.IO) {
                    val uri = zipAttachment.uriString?.let { Uri.parse(it) }
                    val inspected = if (uri != null) {
                        ctx.contentResolver.openInputStream(uri)?.use { ZipInspector.inspect(it) }
                    } else null
                    val listing = inspected?.entries?.joinToString("\n") { "- ${it.safeName} (${it.sizeBytes} bytes)" }.orEmpty()
                    val text = inspected?.extractedCombinedText.orEmpty().ifBlank { zipAttachment.extractedText.orEmpty() }
                    Triple(inspected?.entryCount ?: 0, listing, text)
                }
                emit("2. [VERIFIED] Extracted ${bodyText.first} safe file(s) from archive.")
                emit("3. [OBSERVED] Formatting PDF report with Android PdfDocument...")
                val baseName = zipAttachment.displayName.substringBeforeLast('.').ifBlank { "salik_zip_report" }
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_").take(42) + "_report.pdf"
                val pdfBody = buildString {
                    append("Source Archive: ${zipAttachment.displayName}\n")
                    append("Files Inspected: ${bodyText.first}\n\n")
                    if (bodyText.second.isNotBlank()) {
                        append("Archive Contents:\n")
                        append(bodyText.second)
                        append("\n\n")
                    }
                    if (bodyText.third.isNotBlank()) {
                        append("Extracted Text:\n")
                        append(bodyText.third)
                    } else {
                        append("No readable UTF-8 text files were found inside the archive.")
                    }
                }
                val saved = withContext(Dispatchers.IO) {
                    GeneratePdfTool.savePdfToDownloads(
                        context = ctx,
                        fileName = baseName,
                        title = "Report: ${zipAttachment.displayName}",
                        body = pdfBody
                    )
                }
                emit("4. [VERIFIED] PDF saved: ${saved.location} (${saved.sizeBytes} bytes).")
                val cardToken = ResearchPdfPipeline.encodePdfCard(saved.fileName, saved.location, saved.uriString)
                chatRepository.updateMessage(
                    id = assistantMsgId,
                    conversationId = conversationId,
                    content = steps.joinToString("\n") + "\n\nReady to open or share from your Downloads/SalikAgent folder.\n$cardToken",
                    status = MessageEntity.STATUS_COMPLETE,
                    modelUsed = "File/PDF Engine",
                    providerLabel = "Salik On-Device"
                )
                SalikMoodController.setTemporaryState(RobotState.SUCCESS, RobotState.IDLE, durationMs = 2_000L)
            } catch (err: Throwable) {
                val safeErr = KeyMasker.redactSecrets(err.message ?: "ZIP to PDF failed")
                lastError.value = safeErr
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = steps.joinToString("\n") + "\n\nFailed: $safeErr",
                        status = MessageEntity.STATUS_FAILED,
                        modelUsed = "File/PDF Engine",
                        providerLabel = "Salik On-Device",
                        errorMessage = safeErr
                    )
                }
            } finally {
                isStreaming.value = false
                streamJob = null
            }
        }
    }

    private fun launchResearchPdfWorkflow(
        userRequest: String,
        ctx: Context
    ) {
        failoverAlert.value = null
        lastError.value = null
        isStreaming.value = true
        SalikMoodController.setState(RobotState.EXECUTING)

        streamJob = viewModelScope.launch {
            var conversationId = activeConversationId.value
            var assistantMsgId = ""
            val steps = mutableListOf<String>()
            try {
                if (conversationId == null) {
                    val created = chatRepository.createConversation(userRequest)
                    conversationId = created.id
                    activeConversationId.value = created.id
                }
                chatRepository.addUserMessage(conversationId, userRequest)
                val msg = chatRepository.createStreamingModelMessage(
                    conversationId = conversationId,
                    modelUsed = "Research PDF Pipeline",
                    providerLabel = "Salik On-Device"
                )
                assistantMsgId = msg.id

                val pipeline = ResearchPdfPipeline(context = ctx, failoverRouter = failoverRouter)
                val result = pipeline.run(userRequest) { step, total, detail ->
                    steps.add("Step $step/$total: $detail")
                    val cid = conversationId
                    if (cid != null) {
                        chatRepository.updateMessage(
                            id = assistantMsgId,
                            conversationId = cid,
                            content = steps.joinToString("\n"),
                            status = MessageEntity.STATUS_STREAMING,
                            modelUsed = "Research PDF Pipeline",
                            providerLabel = "Salik On-Device"
                        )
                    }
                }
                val cardToken = ResearchPdfPipeline.encodePdfCard(result.fileName, result.location, result.uriString)
                val finalBody = buildString {
                    append("PDF created: ").append(result.fileName)
                    append(" (").append((result.sizeBytes / 1024L).coerceAtLeast(1L)).append(" KB)\n")
                    append("Saved to: ").append(result.location).append("\n\n")
                    append(MessageFormatter.cleanPlainText(result.summary))
                    append("\n").append(cardToken)
                }
                chatRepository.updateMessage(
                    id = assistantMsgId,
                    conversationId = conversationId,
                    content = finalBody,
                    status = MessageEntity.STATUS_COMPLETE,
                    modelUsed = "Research PDF Pipeline",
                    providerLabel = "Salik On-Device"
                )
                SalikMoodController.setTemporaryState(RobotState.SUCCESS, RobotState.IDLE, durationMs = 2_000L)
            } catch (_: CancellationException) {
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = steps.joinToString("\n").ifBlank { "PDF task cancelled." },
                        status = MessageEntity.STATUS_CANCELLED,
                        modelUsed = "Research PDF Pipeline",
                        providerLabel = "Salik On-Device"
                    )
                }
            } catch (err: Throwable) {
                val safeErr = KeyMasker.redactSecrets(err.message ?: "PDF generation failed")
                lastError.value = safeErr
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = steps.joinToString("\n") + "\n\nFailed: $safeErr",
                        status = MessageEntity.STATUS_FAILED,
                        modelUsed = "Research PDF Pipeline",
                        providerLabel = "Salik On-Device",
                        errorMessage = safeErr
                    )
                }
            } finally {
                isStreaming.value = false
                streamJob = null
            }
        }
    }

    private fun launchChatTurn(
        userPrompt: String,
        modelPrompt: String = userPrompt,
        imageBase64: String? = null,
        imageMimeType: String? = null,
        appendUserMessage: Boolean
    ) {
        failoverAlert.value = null
        lastError.value = null
        isStreaming.value = true
        SalikMoodController.setState(RobotState.THINKING)

        streamJob = viewModelScope.launch {
            var conversationId = activeConversationId.value
            var assistantMsgId = ""
            var accumulated = ""
            val currentState = uiState.value
            var usedModel = currentState.preferences.textModel
            var usedProvider = "Gemini API"

            try {
                if (conversationId == null) {
                    val created = chatRepository.createConversation(userPrompt)
                    conversationId = created.id
                    activeConversationId.value = created.id
                }
                if (appendUserMessage) {
                    chatRepository.addUserMessage(conversationId, userPrompt)
                }

                val existingTurns = chatRepository.getMessagesOnce(conversationId)
                    .filter { it.role == MessageEntity.ROLE_USER || (it.role == MessageEntity.ROLE_MODEL && it.content.isNotBlank()) }
                    .map { ChatTurn(role = it.role, text = it.content) }
                val historyTurns = if (existingTurns.isNotEmpty()) {
                    existingTurns.dropLast(1) + ChatTurn(
                        role = "user",
                        text = modelPrompt,
                        inlineImageBase64 = imageBase64,
                        inlineImageMimeType = imageMimeType
                    )
                } else {
                    listOf(ChatTurn(role = "user", text = modelPrompt, inlineImageBase64 = imageBase64, inlineImageMimeType = imageMimeType))
                }

                val streamingMsg = chatRepository.createStreamingModelMessage(
                    conversationId = conversationId,
                    modelUsed = usedModel,
                    providerLabel = usedProvider
                )
                assistantMsgId = streamingMsg.id

                val resolvedMode = resolveEffectiveMode(modelPrompt, currentState.preferences.intelligenceMode)
                val modeInstruction = when (resolvedMode) {
                    AgentIntelligenceMode.FAST -> "Mode: FAST. Give a concise, direct, low-latency answer."
                    AgentIntelligenceMode.THINKING -> "Mode: THINKING. Plan step by step, verify assumptions, and double-check calculations or tool results before answering."
                    AgentIntelligenceMode.DEEP_RESEARCH -> "Mode: DEEP RESEARCH. Use web search tools when available, compare multiple sources, and synthesize a structured, cited report."
                    AgentIntelligenceMode.AUTO -> DEFAULT_SYSTEM_INSTRUCTION
                }

                val memoryContext = runCatching {
                    memoryRepository?.buildPromptContext(modelPrompt, limit = 5).orEmpty()
                }.getOrDefault("")
                val extraParts = buildList {
                    add(modeInstruction)
                    add(DEFAULT_SYSTEM_INSTRUCTION)
                    if (memoryContext.isNotBlank()) add(memoryContext)
                }.joinToString("\n\n")

                val systemInstruction = DeviceContextProvider.buildSystemInstruction(
                    context = appContext,
                    language = currentState.preferences.language,
                    extraInstruction = extraParts
                )

                val canUseToolLoop = imageBase64.isNullOrBlank() &&
                    toolRegistry != null &&
                    policyEngine != null &&
                    modelGateway != null &&
                    currentState.vault.activeGeminiKeyCount > 0 &&
                    !LocalModelCatalog.isLocalModelKey(currentState.preferences.textModel)

                if (canUseToolLoop) {
                    val toolOutcome = runGeminiToolLoop(
                        systemInstruction = systemInstruction,
                        historyTurns = historyTurns,
                        conversationId = conversationId,
                        assistantMsgId = assistantMsgId,
                        usedModel = usedModel
                    )
                    if (toolOutcome != null) {
                        accumulated = toolOutcome
                        chatRepository.updateMessage(
                            id = assistantMsgId,
                            conversationId = conversationId,
                            content = accumulated,
                            status = MessageEntity.STATUS_COMPLETE,
                            modelUsed = usedModel,
                            providerLabel = "Gemini Tools"
                        )
                        SalikMoodController.setTemporaryState(RobotState.SUCCESS, RobotState.IDLE, durationMs = 2_200L)
                        return@launch
                    }
                }

                var lastPersistMs = 0L
                failoverRouter.streamChat(
                    systemInstruction = systemInstruction,
                    history = historyTurns
                ).collect { event ->
                    when (event) {
                        is LlmStreamEvent.FailoverNotice -> {
                            failoverAlert.value = FailoverAlert(
                                fromKeyLabel = event.fromKeyLabel,
                                statusCode = event.statusCode,
                                toTargetLabel = event.toTargetLabel
                            )
                        }
                        is LlmStreamEvent.Delta -> {
                            if (accumulated.isEmpty()) {
                                SalikMoodController.setState(RobotState.WRITING)
                            }
                            accumulated += event.text
                            usedModel = event.model
                            usedProvider = event.providerLabel
                            val now = System.currentTimeMillis()
                            if (now - lastPersistMs >= STREAM_PERSIST_INTERVAL_MS) {
                                chatRepository.updateMessage(
                                    id = assistantMsgId,
                                    conversationId = conversationId,
                                    content = accumulated,
                                    status = MessageEntity.STATUS_STREAMING,
                                    modelUsed = usedModel,
                                    providerLabel = usedProvider
                                )
                                lastPersistMs = now
                            }
                        }
                        is LlmStreamEvent.Completed -> {
                            usedModel = event.model
                            usedProvider = event.providerLabel
                            if (accumulated.isBlank()) {
                                throw IllegalStateException(
                                    "Model $usedModel returned an empty response. Try gemini-3.5-flash-lite or another configured service."
                                )
                            }
                            chatRepository.updateMessage(
                                id = assistantMsgId,
                                conversationId = conversationId,
                                content = accumulated,
                                status = MessageEntity.STATUS_COMPLETE,
                                modelUsed = usedModel,
                                providerLabel = usedProvider
                            )
                            SalikMoodController.setTemporaryState(RobotState.SUCCESS, RobotState.IDLE, durationMs = 2_200L)
                        }
                    }
                }
            } catch (_: CancellationException) {
                SalikMoodController.setState(RobotState.IDLE)
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = accumulated,
                        status = MessageEntity.STATUS_CANCELLED,
                        modelUsed = usedModel,
                        providerLabel = usedProvider
                    )
                }
            } catch (err: Throwable) {
                SalikMoodController.setTemporaryState(RobotState.ERROR, RobotState.IDLE, durationMs = 3_000L)
                val safeMsg = formatActionableError(err)
                lastError.value = safeMsg
                if (conversationId != null && assistantMsgId.isNotEmpty()) {
                    chatRepository.updateMessage(
                        id = assistantMsgId,
                        conversationId = conversationId,
                        content = accumulated,
                        status = MessageEntity.STATUS_FAILED,
                        modelUsed = usedModel,
                        providerLabel = usedProvider,
                        errorMessage = safeMsg
                    )
                }
            } finally {
                isStreaming.value = false
                streamJob = null
            }
        }
    }

    private suspend fun runGeminiToolLoop(
        systemInstruction: String,
        historyTurns: List<ChatTurn>,
        conversationId: String,
        assistantMsgId: String,
        usedModel: String
    ): String? {
        val registry = toolRegistry ?: return null
        val policy = policyEngine ?: return null
        val gateway = modelGateway ?: return null

        val transcript = JSONArray()
        historyTurns.takeLast(16).forEach { turn ->
            val role = if (turn.role == MessageEntity.ROLE_MODEL) "model" else "user"
            transcript.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", turn.text)))
            )
        }
        val toolsJson = registry.toGeminiToolsJson()
        val executedTools = mutableListOf<String>()

        repeat(MAX_TOOL_ROUNDS) {
            val response = gateway.generateWithTools(
                systemInstruction = systemInstruction,
                transcript = transcript,
                toolsJson = toolsJson
            ).getOrElse {
                return null
            }

            if (response.functionCalls.isEmpty()) {
                return response.text.trim().ifEmpty {
                    if (executedTools.isNotEmpty()) {
                        "Done (${executedTools.joinToString(", ")})."
                    } else {
                        null
                    }
                }
            }

            // >>>>>>>>>> CHANGE_START: Forward exact model parts with thoughtSignature >>>>>>>>>>
            val modelParts = com.salik.agent.domain.ai.ThoughtSignatureHistoryManager.buildModelParts(
                rawParts = response.rawModelParts,
                fallbackText = response.text,
                fallbackCalls = response.functionCalls.map { call ->
                    Triple(call.name, call.args, call.thoughtSignature)
                }
            )
            transcript.put(JSONObject().put("role", "model").put("parts", modelParts))
            // <<<<<<<<<< CHANGE_END <<<<<<<<<<

            SalikMoodController.setState(RobotState.EXECUTING)
            val snap = ScreenSnapshotHolder.latestSnapshot
            val execCtx = ToolExecutionContext(
                taskId = conversationId,
                activePackageName = snap.packageName,
                activeScreenText = snap.combinedText,
                hasPasswordField = snap.hasPasswordField
            )

            val responseParts = JSONArray()
            for (call in response.functionCalls) {
                executedTools.add(call.name)
                chatRepository.updateMessage(
                    id = assistantMsgId,
                    conversationId = conversationId,
                    content = "Running ${call.name}…",
                    status = MessageEntity.STATUS_STREAMING,
                    modelUsed = usedModel,
                    providerLabel = "Gemini Tools"
                )
                val tool = registry.get(call.name)
                val resultJson = if (tool == null) {
                    JSONObject().put("error", "Unknown tool: ${call.name}")
                } else {
                    when (val decision = policy.evaluate(tool, call.args, execCtx)) {
                        is PolicyDecision.Allow -> {
                            val res = runCatching { tool.execute(call.args, execCtx) }.getOrElse { err ->
                                com.salik.agent.core.agent.ToolResult(
                                    success = false,
                                    verifiedEvidence = false,
                                    outputText = KeyMasker.redactSecrets(err.message ?: "Tool failed")
                                )
                            }
                            res.toModelResponseObject()
                        }
                        is PolicyDecision.RequireApproval -> {
                            JSONObject()
                                .put("success", false)
                                .put("needs_approval", true)
                                .put("message", "Owner approval required for ${decision.targetSummary}: ${decision.exactContent}.")
                        }
                        is PolicyDecision.BlockSensitive -> {
                            JSONObject()
                                .put("success", false)
                                .put("blocked", true)
                                .put("message", decision.reason)
                        }
                    }
                }
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject()
                            .put("name", call.name)
                            .put("response", resultJson)
                    )
                )
            }
            transcript.put(JSONObject().put("role", "user").put("parts", responseParts))
        }
        return "Completed tools: ${executedTools.joinToString(", ")}."
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    override fun onCleared() {
        stopStreaming()
        super.onCleared()
    }

    companion object {
        private const val STREAM_PERSIST_INTERVAL_MS = 120L
        private const val MAX_TOOL_ROUNDS = 15
        private const val DEFAULT_SYSTEM_INSTRUCTION =
            "Prefer concise, well-structured answers with clear units and verified tool outputs. Strictly mirror the exact language and script of the user's message. Never use em dashes, en dashes, or horizontal divider lines (---)."

        fun resolveEffectiveMode(prompt: String, selected: AgentIntelligenceMode): AgentIntelligenceMode {
            if (selected != AgentIntelligenceMode.AUTO) return selected
            val p = prompt.lowercase()
            return when {
                p.contains("research") || p.contains("compare") || p.contains("latest news") ||
                    p.contains("تحقیق") || p.contains("موازنہ") || p.contains("तुलना") ||
                    p.contains("रिसर्च") -> AgentIntelligenceMode.DEEP_RESEARCH
                p.contains("code") || p.contains("debug") || p.contains("solve") ||
                    p.contains("plan") || p.contains("calculate") || p.contains("step by step") ||
                    p.contains("حساب") || p.contains("منصوبہ") || prompt.length > 180 -> AgentIntelligenceMode.THINKING
                else -> AgentIntelligenceMode.FAST
            }
        }

        fun formatActionableError(err: Throwable): String {
            val raw = KeyMasker.redactSecrets(err.message ?: "Request failed")
            return when {
                raw.contains("NO_KEYS_CONFIGURED", ignoreCase = true) ->
                    "NO_KEYS_CONFIGURED"
                raw.contains("404") || raw.contains("not found", ignoreCase = true) ||
                    raw.contains("no longer available", ignoreCase = true) ->
                    "Model unavailable (HTTP 404). Open Services / Models and switch to gemini-3.5-flash-lite or another active provider."
                raw.contains("401") || raw.contains("403") || raw.contains("API_KEY_INVALID", ignoreCase = true) ->
                    "Invalid or unauthorized API key. Verify your API key in Settings."
                raw.contains("429") || raw.contains("quota", ignoreCase = true) ->
                    "Rate limit reached (HTTP 429). Wait a moment or add a fallback provider in Services."
                else -> raw
            }
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val keyVaultRepository: KeyVaultRepository,
        private val chatRepository: ChatRepository,
        private val failoverRouter: LlmFailoverRouter,
        private val toolRegistry: ToolRegistry? = null,
        private val policyEngine: PolicyEngine? = null,
        private val modelGateway: AgentModelGateway? = null,
        private val appContext: Context? = null,
        private val autonomousRunner: AutonomousPhoneTaskRunner? = null,
        private val memoryRepository: com.salik.agent.data.local.db.MemoryRepository? = null,
        private val universalExecutorProvider: (() -> com.salik.agent.automation.UniversalAgentExecutor?)? = null,
        private val universalEnabledProvider: () -> Boolean = { true }
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(
                settingsRepository = settingsRepository,
                keyVaultRepository = keyVaultRepository,
                chatRepository = chatRepository,
                failoverRouter = failoverRouter,
                toolRegistry = toolRegistry,
                policyEngine = policyEngine,
                modelGateway = modelGateway,
                appContext = appContext,
                autonomousRunner = autonomousRunner,
                memoryRepository = memoryRepository,
                universalExecutorProvider = universalExecutorProvider,
                universalEnabledProvider = universalEnabledProvider
            ) as T
        }
    }
}
