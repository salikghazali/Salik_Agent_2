package com.salik.agent.feature.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.salik.agent.SalikApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Listens for incoming SMS messages when enabled in Super SMS settings.
 * Never logs raw message body, OTP codes, or card numbers.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val processor = SmsProcessorLocator.processor
            ?: (context.applicationContext as? SalikApp)?.appGraph?.smsProcessor
            ?: return

        val grouped = messages.groupBy { it.originatingAddress.orEmpty() }
        if (grouped.isEmpty()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                grouped.forEach { (sender, parts) ->
                    val body = parts.joinToString("") { it.messageBody.orEmpty() }
                    val timestamp = parts.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
                    if (body.isNotBlank()) {
                        processor.onIncomingSms(
                            RawSms(
                                smsId = timestamp + sender.hashCode().toLong(),
                                sender = sender.ifBlank { "Unknown" },
                                body = body,
                                timestamp = timestamp
                            )
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
