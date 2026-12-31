package com.salik.agent.service.live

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
import kotlinx.coroutines.launch

/**
 * Foreground service (type: microphone) started ONLY while the user initiates Live voice
 * from the visible app. Shows an ongoing notification with Mute and Stop actions.
 */
class LiveVoiceService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val liveClient = (application as SalikApp).appGraph.liveClient
        when (intent?.action) {
            ACTION_STOP -> {
                liveClient.stopSession()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                liveClient.toggleMute()
                updateNotification(liveClient.uiState.value.muted)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val notification = buildNotification(isMuted = liveClient.uiState.value.muted)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                liveClient.startSession()
                observeLiveState(liveClient)
            }
        }
        return START_NOT_STICKY
    }

    private fun observeLiveState(liveClient: GeminiLiveClient) {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            liveClient.uiState.collect { st ->
                if (st.connectionState == LiveConnectionState.STOPPED) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    updateNotification(st.muted)
                }
            }
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.live_notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun updateNotification(isMuted: Boolean) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(isMuted))
    }

    private fun buildNotification(isMuted: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val muteIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LiveVoiceService::class.java).setAction(ACTION_TOGGLE_MUTE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, LiveVoiceService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val muteLabel = if (isMuted) getString(R.string.live_notif_unmute) else getString(R.string.live_notif_mute)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.live_notif_title))
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, muteLabel, muteIntent)
            .addAction(0, getString(R.string.live_notif_stop), stopIntent)
            .build()
    }

    override fun onDestroy() {
        stateJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "salik_live_voice"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.salik.agent.live.START"
        const val ACTION_STOP = "com.salik.agent.live.STOP"
        const val ACTION_TOGGLE_MUTE = "com.salik.agent.live.TOGGLE_MUTE"

        fun start(context: Context) {
            val intent = Intent(context, LiveVoiceService::class.java).setAction(ACTION_START)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LiveVoiceService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
