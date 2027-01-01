package com.salik.agent.domain.engine

import com.salik.agent.data.local.entity.ApprovalEntity
import com.salik.agent.data.local.entity.EvidenceEntity
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmStreamEvent
import com.salik.agent.domain.ai.AiRequest
import com.salik.agent.domain.ai.MultiProviderGateway
import kotlinx.coroutines.flow.catch

/**
 * Routes external/mutating plugin actions (mail reply, calendar invite, external share)
 * through [SafeTaskOrchestrator] so every action enforces SHA-256 approval hash,
 * idempotency, and mandatory [EvidenceEntity] before marking COMPLETED.
 */
class PluginActionBridge(
    private val orchestrator: SafeTaskOrchestrator,
    private val gateway: MultiProviderGateway? = null
) {
    suspend fun requestMailReplyApproval(
        taskId: String,
        stepId: String,
        draftBody: String
    ): ApprovalEntity = orchestrator.submitApproval(taskId, stepId, draftBody)

    suspend fun executeMailReply(
        taskId: String,
        stepId: String,
        draftBody: String,
        approvedHash: String,
        snapshotVersion: Long,
        expectedVersion: Long,
        sendViaProvider: suspend () -> String
    ): Boolean = orchestrator.executeApprovedSend(
        taskId = taskId,
        stepId = stepId,
        currentContent = draftBody,
        approvedHash = approvedHash,
        accessibilitySnapshotVersion = snapshotVersion,
        expectedSnapshotVersion = expectedVersion,
        sendAction = {
            val msgId = sendViaProvider()
            EvidenceEntity(
                id = "ev_${System.currentTimeMillis()}",
                taskId = taskId,
                stepId = stepId,
                type = "MAIL_PROVIDER_MESSAGE_ID",
                reference = msgId,
                createdAt = System.currentTimeMillis()
            )
        }
    )

    suspend fun askContextQuestion(
        contextLabel: String,
        contextBody: String,
        userQuestion: String,
        failoverRouter: LlmFailoverRouter? = null
    ): String {
        val safePrompt = "Context ($contextLabel):\n${contextBody.take(4000)}\n\nUser Question: $userQuestion"
        if (failoverRouter != null) {
            val sb = StringBuilder()
            var errorMsg: String? = null
            failoverRouter.streamChat(
                systemInstruction = "Answer concisely and accurately in the user's language (Urdu, Hindi, or English) using only the provided $contextLabel context. Never claim an external send happened without approval.",
                history = listOf(ChatTurn(role = "user", text = safePrompt))
            ).catch { err ->
                errorMsg = if (err.message == "NO_KEYS_CONFIGURED") {
                    "No AI API key configured. Add a Gemini key in Settings -> API Keys & Vault."
                } else {
                    err.message ?: "Unable to reach AI provider."
                }
            }.collect { event ->
                if (event is LlmStreamEvent.Delta) {
                    sb.append(event.text)
                }
            }
            if (sb.isNotBlank()) return sb.toString().trim()
            if (errorMsg != null) return errorMsg!!
        }
        val gw = gateway
        if (gw != null) {
            return runCatching {
                gw.execute(AiRequest("gemini", "gemini-3.5-flash-lite", safePrompt)).text
            }.getOrElse { err ->
                err.message ?: "Unable to reach AI gateway."
            }
        }
        return "Add a Gemini API key in Settings -> API Keys & Vault to ask about $contextLabel."
    }
}
