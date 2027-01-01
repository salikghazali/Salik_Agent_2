package com.salik.agent.domain.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.salik.agent.service.SalikAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PermissionSnapshot(
    val accessibilityGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val micGranted: Boolean = false,
    val notificationsGranted: Boolean = false,
    val updatedAtMs: Long = 0L
)

/**
 * Reactive permission state holder so revoking a permission immediately updates Dashboard StateFlow.
 */
class PermissionMonitor(
    initial: PermissionSnapshot = PermissionSnapshot()
) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<PermissionSnapshot> = _state.asStateFlow()

    fun refreshFromContext(context: Context) {
        val access = SalikAccessibilityService.isConnected.value
        val overlay = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        val mic = runCatching {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else true
        _state.value = PermissionSnapshot(
            accessibilityGranted = access,
            overlayGranted = overlay,
            micGranted = mic,
            notificationsGranted = notif,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun update(snapshot: PermissionSnapshot) {
        _state.value = snapshot
    }
}
