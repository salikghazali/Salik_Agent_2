package com.salik.agent.service.alwayson

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.salik.agent.MainActivity
import com.salik.agent.R
import com.salik.agent.SalikApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Always-on background agent monitor using foregroundServiceType="specialUse"
 * (never dataSync, which Android 15+ caps at 6h/24h and blocks at boot).
 * Writes a real heartbeat every 60 seconds and implements onTimeout safely.
 */
class AlwaysOnAgentService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var heartbeatJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val graph = (application as SalikApp).appGraph
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch { graph.healthStore.recordHeartbeat(alive = false) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }

        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            graph.healthStore.recordHeartbeat(alive = true)
            val tgState = graph.telegramBridge.state.value
            if (!tgState.running && tgState.ownerChatId.isNotBlank()) {
                graph.telegramBridge.start(tgState.ownerChatId)
            }
            while (isActive) {
                delay(60_000L)
                graph.healthStore.recordHeartbeat(alive = true)
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val graph = (application as SalikApp).appGraph
        serviceScope.launch {
            graph.healthStore.recordError("System stopped service via onTimeout (type=$fgsType).")
            graph.healthStore.recordHeartbeat(alive = false)
        }
        stopSelf()
    }

    override fun onDestroy() {
        val graph = (application as SalikApp).appGraph
        serviceScope.launch { graph.healthStore.recordHeartbeat(alive = false) }
        heartbeatJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.always_on_notif_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AlwaysOnAgentService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(getString(R.string.always_on_notif_title))
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.live_notif_stop), stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "salik_always_on"
        private const val NOTIFICATION_ID = 4202
        const val ACTION_START = "com.salik.agent.alwayson.START"
        const val ACTION_STOP = "com.salik.agent.alwayson.STOP"

        fun start(context: Context) {
            context.startForegroundService(
                Intent(context, AlwaysOnAgentService::class.java).setAction(ACTION_START)
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, AlwaysOnAgentService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
