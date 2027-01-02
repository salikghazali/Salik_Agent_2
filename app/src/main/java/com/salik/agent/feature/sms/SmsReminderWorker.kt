package com.salik.agent.feature.sms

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
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.salik.agent.MainActivity
import com.salik.agent.SalikApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

const val SMS_REMINDER_CHANNEL_ID = "sms_reminders"
const val ACTION_SMS_MARK_PAID = "com.salik.agent.sms.ACTION_MARK_PAID"
const val ACTION_SMS_SNOOZE_DAY = "com.salik.agent.sms.ACTION_SNOOZE_DAY"
const val EXTRA_SMS_LOCAL_ID = "smsLocalId"
const val EXTRA_SMS_TITLE = "title"
const val EXTRA_SMS_BODY = "body"

/**
 * Fires privacy-safe bill/task reminder notifications on channel `sms_reminders`
 * with Mark Paid, Snooze 1 day, and View SMS actions. Never displays OTP codes.
 */
class SmsReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val title = inputData.getString(EXTRA_SMS_TITLE) ?: "SMS Reminder"
        val body = inputData.getString(EXTRA_SMS_BODY).orEmpty()
        val smsLocalId = inputData.getString(EXTRA_SMS_LOCAL_ID).orEmpty()
        if (smsLocalId.isNotBlank()) {
            showNotification(title, body, smsLocalId)
        }
        return Result.success()
    }

    private fun showNotification(title: String, body: String, smsLocalId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    SMS_REMINDER_CHANNEL_ID,
                    "SMS Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }

        val notifId = smsLocalId.hashCode()
        val viewIntent = PendingIntent.getActivity(
            applicationContext,
            notifId,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_SMS_LOCAL_ID, smsLocalId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markPaidIntent = PendingIntent.getBroadcast(
            applicationContext,
            notifId + 1,
            Intent(applicationContext, SmsReminderActionReceiver::class.java).apply {
                action = ACTION_SMS_MARK_PAID
                putExtra(EXTRA_SMS_LOCAL_ID, smsLocalId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            applicationContext,
            notifId + 2,
            Intent(applicationContext, SmsReminderActionReceiver::class.java).apply {
                action = ACTION_SMS_SNOOZE_DAY
                putExtra(EXTRA_SMS_LOCAL_ID, smsLocalId)
                putExtra(EXTRA_SMS_TITLE, title)
                putExtra(EXTRA_SMS_BODY, body)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, SMS_REMINDER_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(viewIntent)
            .setAutoCancel(true)
            .addAction(0, "Mark Paid", markPaidIntent)
            .addAction(0, "Snooze 1d", snoozeIntent)
            .addAction(0, "View SMS", viewIntent)
            .build()

        nm.notify(notifId, notification)
    }
}

class SmsReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val smsLocalId = intent.getStringExtra(EXTRA_SMS_LOCAL_ID).orEmpty()
        if (smsLocalId.isBlank()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(smsLocalId.hashCode())

        when (intent.action) {
            ACTION_SMS_MARK_PAID -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val dao = (context.applicationContext as? SalikApp)?.appGraph?.smsDao
                        dao?.markPaid(smsLocalId, true)
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_SMS_SNOOZE_DAY -> {
                val title = intent.getStringExtra(EXTRA_SMS_TITLE) ?: "SMS Reminder"
                val body = intent.getStringExtra(EXTRA_SMS_BODY).orEmpty()
                val req = OneTimeWorkRequestBuilder<SmsReminderWorker>()
                    .setInitialDelay(24, TimeUnit.HOURS)
                    .setInputData(
                        Data.Builder()
                            .putString(EXTRA_SMS_LOCAL_ID, smsLocalId)
                            .putString(EXTRA_SMS_TITLE, title)
                            .putString(EXTRA_SMS_BODY, body)
                            .build()
                    )
                    .build()
                runCatching {
                    WorkManager.getInstance(context).enqueueUniqueWork(
                        "sms_snooze_$smsLocalId",
                        ExistingWorkPolicy.REPLACE,
                        req
                    )
                }
            }
        }
    }
}
