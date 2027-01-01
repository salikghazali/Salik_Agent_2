package com.salik.agent.service.live

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.salik.agent.MainActivity
import com.salik.agent.R
import com.salik.agent.SalikApp
import com.salik.agent.core.logging.EncryptedLogExporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (microphone, plus mediaProjection ONLY after explicit user consent).
 * Android 14+ compliant: never passes FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION before
 * receiving a MediaProjection permission Intent from MediaProjectionManager.
 */
class LiveVoiceService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        runCatching { ensureChannel() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val appGraph = (application as? SalikApp)?.appGraph
        val liveClient = appGraph?.liveClient
        if (liveClient == null || appGraph == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> {
                runCatching { liveClient.stopSession() }
                appGraph.assistantBubble.setLiveActive(active = false, muted = false, screenSharing = false)
                runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                runCatching {
                    liveClient.toggleMute()
                    val st = liveClient.uiState.value
                    updateNotification(st.muted)
                    appGraph.assistantBubble.setLiveActive(active = true, muted = st.muted, screenSharing = st.screenSharing)
                }
                return START_NOT_STICKY
            }
            ACTION_START_PROJECTION -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val projData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || projData == null) {
                    return START_NOT_STICKY
                }
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val notification = buildNotification(isMuted = liveClient.uiState.value.muted)
                val fgsTypes = if (hasMic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    0
                }
                val promoted = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(NOTIFICATION_ID, notification, fgsTypes)
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }
                if (promoted.isFailure) {
                    EncryptedLogExporter.record(
                        "LiveService",
                        "MediaProjection FGS promote failed: ${promoted.exceptionOrNull()?.message}",
                        level = "WARN"
                    )
                    return START_NOT_STICKY
                }
                liveClient.startMediaProjectionShare(resultCode, projData)
                observeLiveState(liveClient, appGraph.assistantBubble)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val hasMic = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasMic) {
                    EncryptedLogExporter.record("LiveService", "Missing RECORD_AUDIO; staying idle", level = "WARN")
                    stopSelf()
                    return START_NOT_STICKY
                }

                val notification = buildNotification(isMuted = liveClient.uiState.value.muted)
                val fgResult = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }
                if (fgResult.isFailure) {
                    EncryptedLogExporter.record(
                        "LiveService",
                        "Foreground start failed: ${fgResult.exceptionOrNull()?.message}",
                        level = "WARN"
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }
                runCatching { liveClient.startSession() }
                observeLiveState(liveClient, appGraph.assistantBubble)
            }
        }
        return START_NOT_STICKY
    }

    private fun observeLiveState(
        liveClient: GeminiLiveClient,
        assistantBubble: com.salik.agent.service.FloatingAssistantBubble
    ) {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            liveClient.uiState.collect { st ->
                val isActive = st.connectionState == LiveConnectionState.CONNECTING ||
                    st.connectionState == LiveConnectionState.SETUP_SENT ||
                    st.connectionState == LiveConnectionState.CONNECTED ||
                    st.connectionState == LiveConnectionState.RECONNECTING
                assistantBubble.setLiveActive(
                    active = isActive,
                    muted = st.muted,
                    screenSharing = st.screenSharing
                )
                if (st.connectionState == LiveConnectionState.STOPPED ||
                    st.connectionState == LiveConnectionState.ERROR
                ) {
                    runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                    stopSelf()
                } else {
                    runCatching { updateNotification(st.muted) }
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
        const val ACTION_START_PROJECTION = "com.salik.agent.live.START_PROJECTION"
        const val ACTION_STOP = "com.salik.agent.live.STOP"
        const val ACTION_TOGGLE_MUTE = "com.salik.agent.live.TOGGLE_MUTE"
        const val EXTRA_RESULT_CODE = "extra_projection_result_code"
        const val EXTRA_RESULT_DATA = "extra_projection_result_data"

        fun start(context: Context): Boolean {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) return false
            val intent = Intent(context, LiveVoiceService::class.java).setAction(ACTION_START)
            return runCatching {
                context.startForegroundService(intent)
                true
            }.getOrElse { err ->
                EncryptedLogExporter.record(
                    "LiveService",
                    "startForegroundService blocked: ${err.message}",
                    level = "WARN"
                )
                false
            }
        }

        fun startProjection(context: Context, resultCode: Int, data: Intent): Boolean {
            val intent = Intent(context, LiveVoiceService::class.java)
                .setAction(ACTION_START_PROJECTION)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)
            return runCatching {
                context.startForegroundService(intent)
                true
            }.getOrElse { err ->
                EncryptedLogExporter.record(
                    "LiveService",
                    "startProjection FGS blocked: ${err.message}",
                    level = "WARN"
                )
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LiveVoiceService::class.java).setAction(ACTION_STOP)
            runCatching {
                context.startService(intent)
            }.onFailure {
                runCatching { context.stopService(intent) }
            }
        }
    }
}
