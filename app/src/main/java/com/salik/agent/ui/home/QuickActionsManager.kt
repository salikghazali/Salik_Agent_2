package com.salik.agent.ui.home

import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.salik.agent.core.util.safeStartActivity
import com.salik.agent.data.model.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.quickActionsDataStore by preferencesDataStore(name = "home_quick_actions_prefs")

enum class HomeQuickAction(
    val id: String,
    val titleEn: String,
    val titleUr: String,
    val titleHi: String,
    val defaultEnabled: Boolean
) {
    FLASHLIGHT("flashlight", "Flashlight", "ٹارچ", "टॉर्च", true),
    WIFI("wifi", "Wi-Fi", "وائی فائی", "वाई-फ़ाई", true),
    SILENT_MODE("silent_mode", "Silent Mode", "سائلنٹ موڈ", "साइलेंट मोड", true),
    BLUETOOTH("bluetooth", "Bluetooth", "بلوٹوتھ", "ब्लूटूथ", true),
    INTERNET_PANEL("internet", "Internet", "انٹرنیٹ", "इंटरनेट", false),
    SOUND_SETTINGS("sound", "Sound", "آواز", "साउंड", false),
    DISPLAY_SETTINGS("display", "Display", "ڈسپلے", "डिस्प्ले", false),
    BATTERY_SETTINGS("battery", "Battery", "بیٹری", "बैटरी", false);

    fun titleFor(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> titleUr
        AppLanguage.HINDI -> titleHi
        AppLanguage.ENGLISH -> titleEn
    }

    companion object {
        val DEFAULT_ORDER: List<HomeQuickAction> = entries.filter { it.defaultEnabled }

        fun fromId(id: String): HomeQuickAction? = entries.firstOrNull { it.id == id }
    }
}

/**
 * Persists user-customized quick action visibility and ordering on the Home screen.
 */
class QuickActionsPreferences(private val context: Context) {

    private val enabledIdsKey = stringPreferencesKey("enabled_quick_action_ids")

    val enabledActions: Flow<List<HomeQuickAction>> =
        context.quickActionsDataStore.data.map { prefs ->
            val raw = prefs[enabledIdsKey] ?: return@map HomeQuickAction.DEFAULT_ORDER
            if (raw == EMPTY_SENTINEL) return@map emptyList()
            raw.split(',')
                .mapNotNull { HomeQuickAction.fromId(it.trim()) }
                .distinct()
        }

    suspend fun setActionEnabled(action: HomeQuickAction, enabled: Boolean) {
        context.quickActionsDataStore.edit { prefs ->
            val current = parseList(prefs[enabledIdsKey]).toMutableList()
            if (enabled) {
                if (action !in current) current.add(action)
            } else {
                current.remove(action)
            }
            prefs[enabledIdsKey] = encodeList(current)
        }
    }

    suspend fun moveAction(action: HomeQuickAction, delta: Int) {
        context.quickActionsDataStore.edit { prefs ->
            val current = parseList(prefs[enabledIdsKey]).toMutableList()
            val index = current.indexOf(action)
            if (index < 0) return@edit
            val target = (index + delta).coerceIn(0, current.lastIndex)
            if (target == index) return@edit
            current.removeAt(index)
            current.add(target, action)
            prefs[enabledIdsKey] = encodeList(current)
        }
    }

    suspend fun resetDefaults() {
        context.quickActionsDataStore.edit { prefs ->
            prefs[enabledIdsKey] = encodeList(HomeQuickAction.DEFAULT_ORDER)
        }
    }

    private fun parseList(raw: String?): List<HomeQuickAction> {
        if (raw == null) return HomeQuickAction.DEFAULT_ORDER
        if (raw == EMPTY_SENTINEL) return emptyList()
        return raw.split(',').mapNotNull { HomeQuickAction.fromId(it.trim()) }.distinct()
    }

    private fun encodeList(list: List<HomeQuickAction>): String =
        if (list.isEmpty()) EMPTY_SENTINEL else list.joinToString(",") { it.id }

    companion object {
        private const val EMPTY_SENTINEL = "__EMPTY__"
    }
}

data class QuickToggleDeviceState(
    val torchOn: Boolean = false,
    val torchAvailable: Boolean = false,
    val wifiOn: Boolean = false,
    val wifiConnected: Boolean = false,
    val ringerMode: Int = AudioManager.RINGER_MODE_NORMAL,
    val hasDndPolicyAccess: Boolean = false,
    val bluetoothOn: Boolean = false
)

sealed interface QuickToggleFeedback {
    data object None : QuickToggleFeedback
    data object TorchUnavailable : QuickToggleFeedback
    data object DndAccessRecommended : QuickToggleFeedback
    data object SettingsOpened : QuickToggleFeedback
    data object ActionUnavailable : QuickToggleFeedback
}

/**
 * Reads real Android hardware/system states and performs Play-policy-safe quick toggles
 * for Flashlight, Wi-Fi, Silent/Vibrate mode, and essential device panels.
 */
class DeviceQuickToggleController(private val context: Context) {

    private val cameraManager: CameraManager? =
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager: NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager

    private val torchCameraId: String? = runCatching {
        val cm = cameraManager ?: return@runCatching null
        val ids = cm.cameraIdList
        ids.firstOrNull { id ->
            val chars = cm.getCameraCharacteristics(id)
            chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: ids.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    }.getOrNull()

    fun readSnapshot(currentTorchOn: Boolean = false): QuickToggleDeviceState {
        val wifiConnected = runCatching {
            val active = connectivityManager?.activeNetwork ?: return@runCatching false
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)

        val wifiEnabled = wifiConnected || runCatching {
            @Suppress("DEPRECATION")
            wifiManager?.isWifiEnabled == true
        }.getOrDefault(false)

        val ringer = runCatching {
            audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(AudioManager.RINGER_MODE_NORMAL)

        val hasDnd = runCatching {
            notificationManager?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)

        val btOn = runCatching {
            bluetoothManager?.adapter?.isEnabled == true
        }.getOrDefault(false)

        return QuickToggleDeviceState(
            torchOn = currentTorchOn && torchCameraId != null,
            torchAvailable = torchCameraId != null,
            wifiOn = wifiEnabled,
            wifiConnected = wifiConnected,
            ringerMode = ringer,
            hasDndPolicyAccess = hasDnd,
            bluetoothOn = btOn
        )
    }

    fun registerTorchCallback(onChanged: (Boolean) -> Unit): CameraManager.TorchCallback? {
        val cm = cameraManager ?: return null
        val targetId = torchCameraId ?: return null
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == targetId) {
                    onChanged(enabled)
                }
            }
        }
        return runCatching {
            cm.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
            callback
        }.getOrNull()
    }

    fun unregisterTorchCallback(callback: CameraManager.TorchCallback?) {
        if (callback == null) return
        runCatching { cameraManager?.unregisterTorchCallback(callback) }
    }

    fun registerRingerReceiver(onChanged: () -> Unit): BroadcastReceiver? {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.RINGER_MODE_CHANGED_ACTION) {
                    onChanged()
                }
            }
        }
        return runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiver
        }.getOrNull()
    }

    fun unregisterRingerReceiver(receiver: BroadcastReceiver?) {
        if (receiver == null) return
        runCatching { context.unregisterReceiver(receiver) }
    }

    fun executeAction(
        action: HomeQuickAction,
        currentState: QuickToggleDeviceState,
        onStateChanged: (QuickToggleDeviceState) -> Unit
    ): QuickToggleFeedback {
        return when (action) {
            HomeQuickAction.FLASHLIGHT -> toggleFlashlight(currentState, onStateChanged)
            HomeQuickAction.WIFI -> openPanelWithFallback(
                primary = Intent(Settings.Panel.ACTION_WIFI),
                fallback = Intent(Settings.ACTION_WIFI_SETTINGS)
            )
            HomeQuickAction.SILENT_MODE -> toggleSilentMode(currentState, onStateChanged)
            HomeQuickAction.BLUETOOTH -> openIntentSafe(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            HomeQuickAction.INTERNET_PANEL -> openPanelWithFallback(
                primary = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
                fallback = Intent(Settings.ACTION_WIRELESS_SETTINGS)
            )
            HomeQuickAction.SOUND_SETTINGS -> openIntentSafe(Intent(Settings.ACTION_SOUND_SETTINGS))
            HomeQuickAction.DISPLAY_SETTINGS -> openIntentSafe(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            HomeQuickAction.BATTERY_SETTINGS -> openPanelWithFallback(
                primary = Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                fallback = Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            )
        }
    }

    fun openDndAccessSettings(): Boolean {
        return context.safeStartActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }

    private fun toggleFlashlight(
        currentState: QuickToggleDeviceState,
        onStateChanged: (QuickToggleDeviceState) -> Unit
    ): QuickToggleFeedback {
        val cm = cameraManager ?: return QuickToggleFeedback.TorchUnavailable
        val cameraId = torchCameraId ?: return QuickToggleFeedback.TorchUnavailable
        val next = !currentState.torchOn
        return runCatching {
            cm.setTorchMode(cameraId, next)
            onStateChanged(currentState.copy(torchOn = next))
            QuickToggleFeedback.None
        }.getOrDefault(QuickToggleFeedback.TorchUnavailable)
    }

    private fun toggleSilentMode(
        currentState: QuickToggleDeviceState,
        onStateChanged: (QuickToggleDeviceState) -> Unit
    ): QuickToggleFeedback {
        val am = audioManager ?: return QuickToggleFeedback.ActionUnavailable
        val hasDnd = runCatching {
            notificationManager?.isNotificationPolicyAccessGranted == true
        }.getOrDefault(false)

        return if (hasDnd) {
            val targetMode = if (currentState.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                AudioManager.RINGER_MODE_SILENT
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
            val ok = runCatching {
                am.ringerMode = targetMode
                true
            }.getOrDefault(false)
            if (ok) {
                onStateChanged(readSnapshot(currentState.torchOn))
                QuickToggleFeedback.None
            } else {
                QuickToggleFeedback.DndAccessRecommended
            }
        } else {
            // Safe fallback without DND policy access: toggle Normal <-> Vibrate (zero SecurityException)
            val targetMode = if (currentState.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                AudioManager.RINGER_MODE_VIBRATE
            } else {
                AudioManager.RINGER_MODE_NORMAL
            }
            runCatching { am.ringerMode = targetMode }
            onStateChanged(readSnapshot(currentState.torchOn))
            if (targetMode == AudioManager.RINGER_MODE_VIBRATE) {
                QuickToggleFeedback.DndAccessRecommended
            } else {
                QuickToggleFeedback.None
            }
        }
    }

    private fun openPanelWithFallback(primary: Intent, fallback: Intent): QuickToggleFeedback {
        return if (context.safeStartActivity(primary) || context.safeStartActivity(fallback)) {
            QuickToggleFeedback.SettingsOpened
        } else {
            QuickToggleFeedback.ActionUnavailable
        }
    }

    private fun openIntentSafe(intent: Intent): QuickToggleFeedback {
        return if (context.safeStartActivity(intent)) {
            QuickToggleFeedback.SettingsOpened
        } else {
            QuickToggleFeedback.ActionUnavailable
        }
    }
}

internal fun iconForQuickAction(
    action: HomeQuickAction,
    state: QuickToggleDeviceState
): ImageVector = when (action) {
    HomeQuickAction.FLASHLIGHT -> if (state.torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff
    HomeQuickAction.WIFI -> if (state.wifiOn) Icons.Outlined.Wifi else Icons.Outlined.WifiOff
    HomeQuickAction.SILENT_MODE -> when (state.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> Icons.Outlined.NotificationsOff
        AudioManager.RINGER_MODE_VIBRATE -> Icons.Outlined.Vibration
        else -> Icons.Outlined.NotificationsActive
    }
    HomeQuickAction.BLUETOOTH -> Icons.Outlined.Bluetooth
    HomeQuickAction.INTERNET_PANEL -> Icons.Outlined.SettingsEthernet
    HomeQuickAction.SOUND_SETTINGS -> Icons.AutoMirrored.Outlined.VolumeUp
    HomeQuickAction.DISPLAY_SETTINGS -> Icons.Outlined.Brightness6
    HomeQuickAction.BATTERY_SETTINGS -> Icons.Outlined.BatteryChargingFull
}

internal fun isQuickActionActive(
    action: HomeQuickAction,
    state: QuickToggleDeviceState
): Boolean = when (action) {
    HomeQuickAction.FLASHLIGHT -> state.torchOn
    HomeQuickAction.WIFI -> state.wifiOn
    HomeQuickAction.SILENT_MODE -> state.ringerMode != AudioManager.RINGER_MODE_NORMAL
    HomeQuickAction.BLUETOOTH -> state.bluetoothOn
    else -> false
}

internal fun statusLabelForQuickAction(
    action: HomeQuickAction,
    state: QuickToggleDeviceState,
    language: AppLanguage
): String = when (action) {
    HomeQuickAction.FLASHLIGHT -> when {
        !state.torchAvailable -> when (language) {
            AppLanguage.URDU -> "دستیاب نہیں"
            AppLanguage.HINDI -> "उपलब्ध नहीं"
            AppLanguage.ENGLISH -> "Unavailable"
        }
        state.torchOn -> when (language) {
            AppLanguage.URDU -> "آن"
            AppLanguage.HINDI -> "चालू"
            AppLanguage.ENGLISH -> "On"
        }
        else -> when (language) {
            AppLanguage.URDU -> "آف"
            AppLanguage.HINDI -> "बंद"
            AppLanguage.ENGLISH -> "Off"
        }
    }
    HomeQuickAction.WIFI -> when {
        state.wifiConnected -> when (language) {
            AppLanguage.URDU -> "منسلک"
            AppLanguage.HINDI -> "कनेक्टेड"
            AppLanguage.ENGLISH -> "Connected"
        }
        state.wifiOn -> when (language) {
            AppLanguage.URDU -> "آن · پینل"
            AppLanguage.HINDI -> "चालू · पैनल"
            AppLanguage.ENGLISH -> "On · Panel"
        }
        else -> when (language) {
            AppLanguage.URDU -> "آف · پینل"
            AppLanguage.HINDI -> "बंद · पैनल"
            AppLanguage.ENGLISH -> "Off · Panel"
        }
    }
    HomeQuickAction.SILENT_MODE -> when (state.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> when (language) {
            AppLanguage.URDU -> "سائلنٹ"
            AppLanguage.HINDI -> "साइलेंट"
            AppLanguage.ENGLISH -> "Silent"
        }
        AudioManager.RINGER_MODE_VIBRATE -> when (language) {
            AppLanguage.URDU -> "وائبریٹ"
            AppLanguage.HINDI -> "वाइब्रेट"
            AppLanguage.ENGLISH -> "Vibrate"
        }
        else -> when (language) {
            AppLanguage.URDU -> "رنگ آن"
            AppLanguage.HINDI -> "रिंग चालू"
            AppLanguage.ENGLISH -> "Ring On"
        }
    }
    HomeQuickAction.BLUETOOTH -> if (state.bluetoothOn) {
        when (language) {
            AppLanguage.URDU -> "آن"
            AppLanguage.HINDI -> "चालू"
            AppLanguage.ENGLISH -> "On"
        }
    } else {
        when (language) {
            AppLanguage.URDU -> "آف"
            AppLanguage.HINDI -> "बंद"
            AppLanguage.ENGLISH -> "Off"
        }
    }
    else -> when (language) {
        AppLanguage.URDU -> "کھولیں"
        AppLanguage.HINDI -> "खोलें"
        AppLanguage.ENGLISH -> "Open"
    }
}
