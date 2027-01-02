package com.salik.agent.domain.approval

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.salik.agent.automation.ActionApprovalBridge
import com.salik.agent.automation.AutomationDebugLog
import com.salik.agent.core.crypto.KeyMasker
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// >>>>>>>>>> CHANGE_START: Non-exiting notification and voice approval manager >>>>>>>>>>
data class PendingAction(
    val id: String,
    val title: String,
    val description: String,
    val onApproved: () -> Unit,
    val onDenied: () -> Unit = {}
)

/**
 * Coordinates non-exiting approval notifications and voice confirmations for mutating
 * agent actions (Send, Call, Delete, Pay). Normal click/navigation actions never prompt.
 */
object ConfirmationManager {
    const val CHANNEL_ID = "salik_action_confirmations"
    const val ACTION_APPROVE = "com.salik.agent.domain.approval.ACTION_APPROVE"
    const val ACTION_DENY = "com.salik.agent.domain.approval.ACTION_DENY"
    const val EXTRA_ACTION_ID = "extra_action_id"

    private val pendingActions = ConcurrentHashMap<String, PendingAction>()
    @Volatile
    private var latestActionId: String? = null

    /**
     * Registers a pending mutating action and posts a high-priority approval notification
     * (when `POST_NOTIFICATIONS` is granted on API 33+). Returns the generated action ID.
     * Secrets and OTP codes are redacted before display or logging.
     */
    fun requestApproval(
        context: Context,
        title: String,
        description: String,
        onApproved: () -> Unit,
        onDenied: () -> Unit = {},
        actionId: String = UUID.randomUUID().toString()
    ): String {
        val safeTitle = KeyMasker.redactOtpCodes(title).take(80)
        val safeDescription = KeyMasker.redactOtpCodes(description).take(240)
        val action = PendingAction(
            id = actionId,
            title = safeTitle,
            description = safeDescription,
            onApproved = onApproved,
            onDenied = onDenied
        )
        pendingActions[actionId] = action
        latestActionId = actionId
        AutomationDebugLog.approval("ConfirmMgr", "Pending: $safeTitle (id=${actionId.take(6)})")
        postNotification(context.applicationContext, action)
        return actionId
    }

    /**
     * Executes and removes the pending action callback exactly once.
     * Returns true if a matching pending action existed.
     */
    fun approve(context: Context?, actionId: String): Boolean {
        val action = pendingActions.remove(actionId) ?: return false
        if (latestActionId == actionId) latestActionId = pendingActions.keys.firstOrNull()
        cancelNotification(context, actionId)
        AutomationDebugLog.approval("ConfirmMgr", "APPROVED (id=${actionId.take(6)})")
        action.onApproved()
        return true
    }

    /**
     * Rejects and removes the pending action callback exactly once.
     * Returns true if a matching pending action existed.
     */
    fun deny(context: Context?, actionId: String): Boolean {
        val action = pendingActions.remove(actionId) ?: return false
        if (latestActionId == actionId) latestActionId = pendingActions.keys.firstOrNull()
        cancelNotification(context, actionId)
        AutomationDebugLog.approval("ConfirmMgr", "DENIED (id=${actionId.take(6)})")
        action.onDenied()
        return true
    }

    /**
     * Resolves the most recent pending action from a Live Voice transcript in
     * Urdu, Roman Urdu, Hindi, or English. Returns true/false when matched, null otherwise.
     */
    fun resolveFromVoice(context: Context?, transcript: String): Boolean? {
        val activeId = latestActionId ?: pendingActions.keys.firstOrNull() ?: return null
        val decision = ActionApprovalBridge.classifyVoiceDecision(transcript) ?: return null
        if (decision) {
            approve(context, activeId)
        } else {
            deny(context, activeId)
        }
        return decision
    }

    fun hasPending(actionId: String? = null): Boolean =
        if (actionId == null) pendingActions.isNotEmpty() else pendingActions.containsKey(actionId)

    fun cancel(context: Context?, actionId: String) {
        pendingActions.remove(actionId)
        if (latestActionId == actionId) latestActionId = pendingActions.keys.firstOrNull()
        cancelNotification(context, actionId)
    }

    fun clearAllForTest() {
        pendingActions.clear()
        latestActionId = null
    }

    private fun postNotification(context: Context, action: PendingAction) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Action Confirmations",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Approve or deny sensitive agent actions without leaving your app"
            }
            nm.createNotificationChannel(channel)

            val reqBase = action.id.hashCode() and 0x7FFF
            val approveIntent = Intent(context, ApprovalReceiver::class.java).apply {
                this.action = ACTION_APPROVE
                putExtra(EXTRA_ACTION_ID, action.id)
            }
            val denyIntent = Intent(context, ApprovalReceiver::class.java).apply {
                this.action = ACTION_DENY
                putExtra(EXTRA_ACTION_ID, action.id)
            }
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val approvePi = PendingIntent.getBroadcast(context, reqBase * 2, approveIntent, flags)
            val denyPi = PendingIntent.getBroadcast(context, reqBase * 2 + 1, denyIntent, flags)

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(action.title)
                .setContentText(action.description.take(160))
                .setStyle(NotificationCompat.BigTextStyle().bigText(action.description))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .addAction(android.R.drawable.ic_menu_send, "Approve", approvePi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Deny", denyPi)
                .build()
            nm.notify(notificationId(action.id), notification)
        }
    }

    private fun cancelNotification(context: Context?, actionId: String) {
        val ctx = context ?: return
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            nm.cancel(notificationId(actionId))
        }
    }

    internal fun notificationId(actionId: String): Int =
        0x410000 + (actionId.hashCode() and 0xFFFF)
}

/**
 * Internal non-exported receiver handling Approve / Deny notification actions.
 */
class ApprovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actionId = intent.getStringExtra(ConfirmationManager.EXTRA_ACTION_ID)
            ?.takeIf { it.isNotBlank() } ?: return
        when (intent.action) {
            ConfirmationManager.ACTION_APPROVE -> ConfirmationManager.approve(context, actionId)
            ConfirmationManager.ACTION_DENY -> ConfirmationManager.deny(context, actionId)
        }
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
