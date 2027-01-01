package com.salik.agent.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.salik.agent.SalikApp

/**
 * Handles Approve / Deny action buttons directly from high-priority approval notifications
 * so the owner can confirm or reject sensitive actions while another app (e.g. WhatsApp) is open.
 * Registered with android:exported="false" so external apps cannot forge approvals.
 */
class ActionApprovalReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val requestId = intent.getStringExtra(EXTRA_REQUEST_ID) ?: return
        val argsHash = intent.getStringExtra(EXTRA_ARGS_HASH)
        val app = context.applicationContext as? SalikApp ?: return
        val bridge = app.appGraph.actionApprovalBridge

        when (action) {
            ACTION_APPROVE -> bridge.resolveDecision(
                requestId = requestId,
                approved = true,
                expectedHash = argsHash,
                source = "notification"
            )
            ACTION_DENY -> bridge.resolveDecision(
                requestId = requestId,
                approved = false,
                expectedHash = argsHash,
                source = "notification"
            )
        }
    }

    companion object {
        const val ACTION_APPROVE = "com.salik.agent.ACTION_APPROVE_AUTOMATION"
        const val ACTION_DENY = "com.salik.agent.ACTION_DENY_AUTOMATION"
        const val EXTRA_REQUEST_ID = "extra_request_id"
        const val EXTRA_ARGS_HASH = "extra_args_hash"
    }
}
