package com.salik.agent.ui.chat

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.salik.agent.core.agent.AgentModelGateway
import com.salik.agent.core.agent.DeviceContextProvider
import com.salik.agent.core.agent.PolicyDecision
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.local.db.ChatRepository
import com.salik.agent.data.local.db.ConversationEntity
import com.salik.agent.data.local.db.MessageEntity
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.model.AgentIntelligenceMode
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.service.ScreenSnapshotHolder
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMoodController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class FailoverAlert(
    val fromKeyLabel: String,
    val statusCode: Int,
    val toTargetLabel: String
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
    val isLoading: Boolean = true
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
    private val appContext: Context? = null
) : ViewModel() {

    private val activeConversationId = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val showArchived = MutableStateFlow(false)
    private val isStreaming = MutableStateFlow(false)
    private val failoverAlert = MutableStateFlow<FailoverAlert?>(null)
    private val lastError = MutableStateFlow<String?>(null)

    private var streamJob: Job? = null

    private val _composerText = MutableStateFlow("")
    val composerText: StateFlow<String> = _composerText.asStateFlow()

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
        searchQuery,
        showArchived
    ) { streaming, failover, error, query, archived ->
        TransientUi(streaming, failover, error, query, archived)
    }

    private data class TransientUi(
        val streaming: Boolean,
        val failover: FailoverAlert?,
        val error: String?,
        val query: String,
        val archived: Boolean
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
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatScreenState(isLoading = true)
    )

    fun updateComposerText(value: String) {
        _composerText.value = value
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

    fun startNewConversation() {
        stopStreaming()
        activeConversationId.value = null
        failoverAlert.value = null
        lastError.value = null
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
        streamJob?.cancel()
        streamJob = null
        isStreaming.value = false
        SalikMoodController.setState(RobotState.IDLE)
    }

    fun sendMessage() {
        val text = _composerText.value.trim()
        if (text.isEmpty() || isStreaming.value) return
        _composerText.value = ""
        launchChatTurn(userPrompt = text, appendUserMessage = true)
    }

    fun sendDirectPrompt(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || isStreaming.value) return
        _composerText.value = ""
        launchChatTurn(userPrompt = text, appendUserMessage = true)
    }

    fun retryLastTurn() {
        if (isStreaming.value) return
        val lastUser = uiState.value.messages.lastOrNull { it.role == MessageEntity.ROLE_USER } ?: return
        launchChatTurn(userPrompt = lastUser.content, appendUserMessage = false)
    }

    private fun launchChatTurn(userPrompt: String, appendUserMessage: Boolean) {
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

                val historyTurns = chatRepository.getMessagesOnce(conversationId)
                    .filter { it.role == MessageEntity.ROLE_USER || (it.role == MessageEntity.ROLE_MODEL && it.content.isNotBlank()) }
                    .map { ChatTurn(role = it.role, text = it.content) }

                val streamingMsg = chatRepository.createStreamingModelMessage(
                    conversationId = conversationId,
                    modelUsed = usedModel,
                    providerLabel = usedProvider
                )
                assistantMsgId = streamingMsg.id

                val resolvedMode = resolveEffectiveMode(userPrompt, currentState.preferences.intelligenceMode)
                val modeInstruction = when (resolvedMode) {
                    AgentIntelligenceMode.FAST -> "Mode: FAST. Give a concise, direct, low-latency answer."
                    AgentIntelligenceMode.THINKING -> "Mode: THINKING. Plan step by step, verify assumptions, and double-check calculations or tool results before answering."
                    AgentIntelligenceMode.DEEP_RESEARCH -> "Mode: DEEP RESEARCH. Use web search tools when available, compare multiple sources, and synthesize a structured, cited report."
                    AgentIntelligenceMode.AUTO -> DEFAULT_SYSTEM_INSTRUCTION
                }

                val systemInstruction = DeviceContextProvider.buildSystemInstruction(
                    context = appContext,
                    language = currentState.preferences.language,
                    extraInstruction = "$modeInstruction\n$DEFAULT_SYSTEM_INSTRUCTION"
                )

                // Use real Gemini Function Calling loop whenever a cloud Gemini key & ToolRegistry are active!
                val canUseToolLoop = toolRegistry != null &&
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

                // Fallback: SSE streaming chat (OpenAI-compatible / local offline model / direct fallback)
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

    /**
     * Runs up to [MAX_TOOL_ROUNDS] real Gemini function-calling steps so live device
     * questions ("Current time", "Device status", "Turn on flashlight", etc.) execute
     * real Android tools and return grounded answers.
     * Returns null if the model gateway fails with a failover-eligible error so the
     * caller can gracefully fall back to [failoverRouter.streamChat].
     */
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

            // Append model functionCall turn
            val modelParts = JSONArray()
            if (response.text.isNotBlank()) {
                modelParts.put(JSONObject().put("text", response.text))
            }
            response.functionCalls.forEach { call ->
                modelParts.put(
                    JSONObject().put(
                        "functionCall",
                        JSONObject().put("name", call.name).put("args", call.args)
                    )
                )
            }
            transcript.put(JSONObject().put("role", "model").put("parts", modelParts))

            // Execute each requested tool through PolicyEngine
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
                                .put("message", "Owner approval required for ${decision.targetSummary}: ${decision.exactContent}. Please ask the user before proceeding or run this from the Tasks screen.")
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

    override fun onCleared() {
        stopStreaming()
        super.onCleared()
    }

    companion object {
        private const val STREAM_PERSIST_INTERVAL_MS = 120L
        private const val MAX_TOOL_ROUNDS = 4
        private const val DEFAULT_SYSTEM_INSTRUCTION =
            "Prefer concise, well-structured answers with clear units and verified tool outputs."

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
        private val appContext: Context? = null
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
                appContext = appContext
            ) as T
        }
    }
}
