package com.salik.agent.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class PendingActionApproval(
    val requestId: String,
    val actionLabel: String,
    val details: String,
    val argsHash: String,
    val createdAtMs: Long,
    val expiresAtMs: Long
)

/**
 * Coordinates fail-closed approvals for sensitive Universal Agent actions (e.g., WhatsApp send,
 * file delete) across:
 * 1. Android Notification action buttons (Approve / Deny) usable even while another app is open.
 * 2. Live Voice confirmation phrases in Urdu, Roman Urdu, Hindi, and English.
 * 3. In-app approval banners.
 *
 * Every request is bound to a SHA-256 hash of (actionLabel, details) and expires fail-closed.
 */
class ActionApprovalBridge(
    private val context: Context? = null,
    private val defaultTimeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val notificationPoster: ((PendingActionApproval) -> Unit)? = null,
    private val notificationCanceller: ((String) -> Unit)? = null
) {
    private val deferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val _pendingRequest = MutableStateFlow<PendingActionApproval?>(null)
    val pendingRequest: StateFlow<PendingActionApproval?> = _pendingRequest.asStateFlow()

    suspend fun requestApproval(
        actionLabel: String,
        details: String,
        timeoutMs: Long = defaultTimeoutMs
    ): Boolean {
        val safeDetails = KeyMasker.redactOtpCodes(KeyMasker.redactSecrets(details))
        val requestId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val req = PendingActionApproval(
            requestId = requestId,
            actionLabel = actionLabel,
            details = safeDetails,
            argsHash = computeArgsHash(actionLabel, safeDetails),
            createdAtMs = now,
            expiresAtMs = now + timeoutMs
        )

        // Cancel any previous stale pending request fail-closed so only one active gate exists.
        _pendingRequest.value?.let { previous ->
            resolveInternal(previous.requestId, approved = false, source = "superseded")
        }

        val deferred = CompletableDeferred<Boolean>()
        deferreds[requestId] = deferred
        _pendingRequest.value = req
        AutomationDebugLog.approval("Bridge", "Requested $actionLabel (hash=${req.argsHash.take(8)})")

        if (notificationPoster != null) {
            runCatching { notificationPoster?.invoke(req) }
        } else {
            postApprovalNotification(req)
        }

        val decision = withTimeoutOrNull(timeoutMs) {
            deferred.await()
        }
        if (decision == null) {
            AutomationDebugLog.approval("Bridge", "Expired fail-closed: $actionLabel")
            cleanupRequest(requestId)
            return false
        }
        return decision
    }

    /**
     * Resolves a pending request by ID and optional args hash verification.
     * Returns true if the request was active and resolved.
     */
    fun resolveDecision(
        requestId: String,
        approved: Boolean,
        expectedHash: String? = null,
        source: String = "ui"
    ): Boolean {
        val current = _pendingRequest.value
        if (current != null && current.requestId == requestId) {
            if (System.currentTimeMillis() > current.expiresAtMs) {
                AutomationDebugLog.approval("Bridge", "Rejected expired approval ($source)")
                resolveInternal(requestId, approved = false, source = "expired")
                return false
            }
            if (!expectedHash.isNullOrBlank() && expectedHash != current.argsHash) {
                AutomationDebugLog.error("Bridge", "Approval hash mismatch — blocked ($source)")
                resolveInternal(requestId, approved = false, source = "hash_mismatch")
                return false
            }
        }
        return resolveInternal(requestId, approved = approved, source = source)
    }

    /**
     * Attempts to resolve the active pending approval from a Live Voice transcript
     * in Urdu, Roman Urdu, Hindi, or English.
     * Returns true if approved, false if denied/cancelled, or null if unrelated speech.
     */
    fun resolveFromVoice(transcript: String): Boolean? {
        val active = _pendingRequest.value ?: return null
        val decision = classifyVoiceDecision(transcript) ?: return null
        resolveDecision(active.requestId, approved = decision, expectedHash = active.argsHash, source = "live_voice")
        return decision
    }

    fun cancelActive(reason: String = "cancelled") {
        val active = _pendingRequest.value ?: return
        resolveInternal(active.requestId, approved = false, source = reason)
    }

    private fun resolveInternal(requestId: String, approved: Boolean, source: String): Boolean {
        val deferred = deferreds.remove(requestId)
        val cleared = if (_pendingRequest.value?.requestId == requestId) {
            _pendingRequest.value = null
            true
        } else {
            false
        }
        if (notificationCanceller != null) {
            runCatching { notificationCanceller?.invoke(requestId) }
        } else {
            cancelNotification(requestId)
        }
        val label = if (approved) "APPROVED" else "DENIED"
        AutomationDebugLog.approval("Bridge", "$label via $source (id=${requestId.take(6)})")
        return deferred?.complete(approved) == true || cleared
    }

    private fun cleanupRequest(requestId: String) {
        deferreds.remove(requestId)
        if (_pendingRequest.value?.requestId == requestId) {
            _pendingRequest.value = null
        }
        if (notificationCanceller != null) {
            runCatching { notificationCanceller?.invoke(requestId) }
        } else {
            cancelNotification(requestId)
        }
    }

    private fun postApprovalNotification(req: PendingActionApproval) {
        val ctx = context ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Action Approvals",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Approve or deny sensitive automation actions"
            }
            nm.createNotificationChannel(channel)

            val approveIntent = Intent(ctx, ActionApprovalReceiver::class.java).apply {
                action = ActionApprovalReceiver.ACTION_APPROVE
                putExtra(ActionApprovalReceiver.EXTRA_REQUEST_ID, req.requestId)
                putExtra(ActionApprovalReceiver.EXTRA_ARGS_HASH, req.argsHash)
            }
            val denyIntent = Intent(ctx, ActionApprovalReceiver::class.java).apply {
                action = ActionApprovalReceiver.ACTION_DENY
                putExtra(ActionApprovalReceiver.EXTRA_REQUEST_ID, req.requestId)
                putExtra(ActionApprovalReceiver.EXTRA_ARGS_HASH, req.argsHash)
            }
            val reqCodeBase = req.requestId.hashCode() and 0x7FFF
            val approvePi = PendingIntent.getBroadcast(
                ctx,
                reqCodeBase * 2,
                approveIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val denyPi = PendingIntent.getBroadcast(
                ctx,
                reqCodeBase * 2 + 1,
                denyIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Approve: ${req.actionLabel.replace('_', ' ')}")
                .setContentText(req.details.take(160))
                .setStyle(NotificationCompat.BigTextStyle().bigText("${req.details}\n\nSay 'Yes, send it' in Live Voice or tap below."))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setTimeoutAfter((req.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(1_000L))
                .addAction(android.R.drawable.ic_menu_send, "Approve", approvePi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Deny", denyPi)
                .build()

            nm.notify(notificationIdFor(req.requestId), notification)
        }
    }

    private fun cancelNotification(requestId: String) {
        val ctx = context ?: return
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.cancel(notificationIdFor(requestId))
        }
    }

    companion object {
        const val CHANNEL_ID = "salik_action_approvals"
        const val DEFAULT_TIMEOUT_MS = 60_000L

        fun notificationIdFor(requestId: String): Int = 48_000 + (requestId.hashCode() and 0x0FFF)

        fun computeArgsHash(actionLabel: String, details: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest("$actionLabel|$details".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        private val DENY_PATTERNS = listOf(
            Regex("""\b(no|cancel|deny|stop|abort|don'?t send|do not send|nahi|nahin|mat bhejo|mat bhej|roko|ruk jao)\b""", RegexOption.IGNORE_CASE),
            Regex("""(نہیں|منسوخ|رکو|مت بھیجو|بند کرو|نہ بھیجو)"""),
            Regex("""(नहीं|रद्द|मत भेजो|रुको|रोको)""")
        )

        private val APPROVE_PATTERNS = listOf(
            Regex("""\b(yes|approve|confirm|send it|go ahead|do it|haan|han|bhej do|bhejo|theek hai|thik hai|kar do)\b""", RegexOption.IGNORE_CASE),
            Regex("""(ہاں|جی ہاں|بھیج دو|بھیجیں|منظور|ٹھیک ہے|کر دو)"""),
            Regex("""(हाँ|हां|भेज दो|भेजो|ठीक है|कर दो|मंजूर)""")
        )

        /**
         * Classifies a spoken transcript as approval (true), denial (false), or unrelated (null).
         * Checks deny phrases FIRST so "No, don't send it" always resolves fail-closed.
         */
        fun classifyVoiceDecision(transcript: String): Boolean? {
            val clean = transcript.trim()
            if (clean.isEmpty()) return null
            if (DENY_PATTERNS.any { it.containsMatchIn(clean) }) return false
            if (APPROVE_PATTERNS.any { it.containsMatchIn(clean) }) return true
            return null
        }
    }
}
