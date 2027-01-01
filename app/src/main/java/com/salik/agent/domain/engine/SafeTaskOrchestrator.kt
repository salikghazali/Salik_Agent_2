package com.salik.agent.domain.engine

import com.salik.agent.data.local.entity.ApprovalEntity
import com.salik.agent.data.local.entity.EvidenceEntity
import com.salik.agent.domain.security.SecurityGuards
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

class SafeTaskOrchestrator(
    private val saveApproval: suspend (ApprovalEntity) -> Unit,
    private val saveEvidence: suspend (EvidenceEntity) -> Unit,
    private val updateTaskStatus: suspend (taskId: String, status: TaskStatus) -> Unit,
    private val invalidateApproval: (suspend (taskId: String, stepId: String, currentHash: String) -> Unit)? = null,
    private val delayFn: suspend (Long) -> Unit = { delay(it) }
) {
    private val executedIdempotencyKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()

    suspend fun submitApproval(taskId: String, stepId: String, messageContent: String): ApprovalEntity {
        val hash = SecurityGuards.sha256(messageContent)
        val approval = ApprovalEntity(
            id = "$taskId:$stepId:${System.currentTimeMillis()}",
            taskId = taskId,
            stepId = stepId,
            payloadHash = hash,
            status = "PENDING",
            createdAt = System.currentTimeMillis()
        )
        saveApproval(approval)
        updateTaskStatus(taskId, TaskStatus.WAITING_APPROVAL)
        return approval
    }

    /**
     * Executes an approved external send action enforcing:
     * 1. SHA-256 content-hash integrity (invalidates approval if modified after approval)
     * 2. Accessibility snapshot version freshness (blocks stale screen actions)
     * 3. Idempotency key deduplication (double approval cannot trigger double send)
     * 4. Mandatory non-blank EvidenceEntity before marking task COMPLETED
     */
    suspend fun executeApprovedSend(
        taskId: String,
        stepId: String,
        currentContent: String,
        approvedHash: String,
        accessibilitySnapshotVersion: Long,
        expectedSnapshotVersion: Long,
        sendAction: suspend () -> EvidenceEntity
    ): Boolean {
        val currentHash = SecurityGuards.sha256(currentContent)
        if (currentHash != approvedHash) {
            invalidateApproval?.invoke(taskId, stepId, currentHash)
            throw IllegalStateException("Message changed after approval. Re-approval required.")
        }
        if (accessibilitySnapshotVersion != expectedSnapshotVersion) {
            throw IllegalStateException("Stale screen snapshot. Refusing action.")
        }
        val idempotencyKey = "send:$taskId:$stepId:$currentHash"
        if (!executedIdempotencyKeys.add(idempotencyKey)) {
            return false
        }
        return try {
            val evidence = sendAction()
            require(evidence.reference.isNotBlank() && evidence.type.isNotBlank()) {
                "Evidence reference is required before marking send action COMPLETED."
            }
            saveEvidence(evidence)
            updateTaskStatus(taskId, TaskStatus.COMPLETED)
            true
        } catch (err: Throwable) {
            executedIdempotencyKeys.remove(idempotencyKey)
            updateTaskStatus(taskId, TaskStatus.FAILED)
            throw err
        }
    }

    suspend fun cancelTask(taskId: String) {
        updateTaskStatus(taskId, TaskStatus.CANCELLED)
    }

    suspend fun <T> retryWithBackoff(
        maxAttempts: Int = 4,
        baseDelayMs: Long = 500L,
        block: suspend () -> T
    ): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: Exception) {
                attempt++
                val isRetryable = e.message?.contains("429") == true ||
                    e.message?.contains("Timeout", ignoreCase = true) == true
                if (!isRetryable || attempt >= maxAttempts) throw e
                val jitter = Random.nextLong(0L, 201L)
                val backoffMs = (baseDelayMs * (1L shl attempt)) + jitter
                delayFn(backoffMs)
            }
        }
    }
}
