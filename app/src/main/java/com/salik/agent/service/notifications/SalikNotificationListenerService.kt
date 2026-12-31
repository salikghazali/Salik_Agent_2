package com.salik.agent.service.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtMs: Long
)

/**
 * Opt-in per-app notification listener. Only stores notifications from packages
 * explicitly enabled by the owner. Never replies automatically.
 */
class SalikNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        if (pkg !in allowedPackages) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        _recent.update { current ->
            val next = (listOf(
                CapturedNotification(
                    key = sbn.key,
                    packageName = pkg,
                    title = title.take(120),
                    text = text.take(400),
                    postedAtMs = sbn.postTime
                )
            ) + current.filterNot { it.key == sbn.key }).take(40)
            next
        }
    }

    companion object {
        @Volatile
        private var allowedPackages: Set<String> = emptySet()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recent = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val recent: StateFlow<List<CapturedNotification>> = _recent.asStateFlow()

        fun setAllowedPackages(packages: Set<String>) {
            allowedPackages = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }

        fun getAllowedPackages(): Set<String> = allowedPackages

        fun clearCaptured() {
            _recent.value = emptyList()
        }
    }
}
