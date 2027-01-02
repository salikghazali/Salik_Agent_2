package com.salik.agent.feature.settings

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.core.i18n.SmsAppStrings
import com.salik.agent.core.i18n.SmsStrKey
import com.salik.agent.core.permissions.PermissionActionRow
import com.salik.agent.core.permissions.PermissionNavigator
import com.salik.agent.core.permissions.hasPermission
import com.salik.agent.core.permissions.rememberRuntimePermissionRequester
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.feature.sms.SmsSettingsStore
import com.salik.agent.feature.sms.SuperSmsSettings
import com.salik.agent.service.SalikAccessibilityService
import com.salik.agent.service.notifications.SalikNotificationListenerService
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch

// >>>>>>>>>> CHANGE_START: SyncedSmsSettingsSection (strict UR/HI/EN + working Settings intents) >>>>>>>>>>
/**
 * Synced Super SMS configuration + real working Android permission actions
 * mounted inside Settings → Integrations.
 */
@Composable
fun SyncedSmsSettingsSection(
    settingsStore: SmsSettingsStore,
    language: AppLanguage = AppLanguage.ENGLISH,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle(SuperSmsSettings())
    val accessibilityConnected by SalikAccessibilityService.isConnected.collectAsStateWithLifecycle()

    var readSmsGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.READ_SMS)) }
    var receiveSmsGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.RECEIVE_SMS)) }
    var calendarGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.WRITE_CALENDAR)) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            } else true
        )
    }
    var overlayGranted by remember { mutableStateOf(runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)) }
    var notifListenerGranted by remember { mutableStateOf(SalikNotificationListenerService.isConnected.value) }

    fun refreshPermissions() {
        readSmsGranted = hasPermission(context, Manifest.permission.READ_SMS)
        receiveSmsGranted = hasPermission(context, Manifest.permission.RECEIVE_SMS)
        calendarGranted = hasPermission(context, Manifest.permission.WRITE_CALENDAR)
        notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else true
        overlayGranted = runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        notifListenerGranted = SalikNotificationListenerService.isConnected.value
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestPermissions = rememberRuntimePermissionRequester {
        refreshPermissions()
    }

    val grantLabel = SmsAppStrings.get(SmsStrKey.GRANT, language)
    val grantedLabel = SmsAppStrings.get(SmsStrKey.GRANTED, language)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("synced_sms_settings_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = SmsAppStrings.get(SmsStrKey.SUPER_SMS_SETTINGS_TITLE, language),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            SmsSettingToggle(SmsAppStrings.get(SmsStrKey.TOGGLE_ENABLE_SMS, language), settings.enabled, "sms_toggle_enabled") {
                scope.launch { settingsStore.setEnabled(it) }
            }
            SmsSettingToggle(SmsAppStrings.get(SmsStrKey.TOGGLE_AUTO_PARSE, language), settings.autoParseNewSms, "sms_toggle_autoparse") {
                scope.launch { settingsStore.setAutoParseNewSms(it) }
            }
            SmsSettingToggle(SmsAppStrings.get(SmsStrKey.TOGGLE_AUTO_COPY_OTP, language), settings.autoCopyOtp, "sms_toggle_autocopy_otp") {
                scope.launch { settingsStore.setAutoCopyOtp(it) }
            }
            SmsSettingToggle(SmsAppStrings.get(SmsStrKey.TOGGLE_AUTO_REMIND_BILLS, language), settings.autoRemindBills, "sms_toggle_autoremind") {
                scope.launch { settingsStore.setAutoRemindBills(it) }
            }
            SmsSettingToggle(SmsAppStrings.get(SmsStrKey.TOGGLE_AUTO_SAVE_TRAVEL, language), settings.autoSaveTravelCalendar, "sms_toggle_autotravel") {
                scope.launch { settingsStore.setAutoSaveTravelCalendar(it) }
            }
            SmsSettingToggle(SmsAppStrings.get(SmsStrKey.TOGGLE_HIDE_SPAM, language), settings.hideSpamFromMain, "sms_toggle_hidespam") {
                scope.launch { settingsStore.setHideSpamFromMain(it) }
            }

            Text(
                text = SmsAppStrings.get(SmsStrKey.SUMMARY_LANGUAGE, language),
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmsSettingsStore.ALLOWED_LANGUAGES.forEach { lang ->
                    val chipText = when (lang) {
                        "Urdu" -> SmsAppStrings.get(SmsStrKey.LANG_URDU, language)
                        "Roman" -> SmsAppStrings.get(SmsStrKey.LANG_ROMAN, language)
                        "English" -> SmsAppStrings.get(SmsStrKey.LANG_ENGLISH, language)
                        else -> SmsAppStrings.get(SmsStrKey.LANG_AUTO, language)
                    }
                    FilterChip(
                        selected = settings.aiSummaryLanguage == lang,
                        onClick = { scope.launch { settingsStore.setAiSummaryLanguage(lang) } },
                        label = { Text(chipText, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sms_lang_chip_${lang.lowercase()}")
                    )
                }
            }

            HorizontalDivider()

            Text(
                text = SmsAppStrings.get(SmsStrKey.PERMISSIONS, language),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )

            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_SMS, language),
                granted = readSmsGranted && receiveSmsGranted,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_sms"
            ) {
                requestPermissions(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
            }
            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_CALENDAR, language),
                granted = calendarGranted,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_calendar"
            ) {
                requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
            }
            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_NOTIFICATIONS, language),
                granted = notifGranted,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_notifications"
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                } else {
                    PermissionNavigator.openAppNotificationSettings(context)
                }
            }
            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_ACCESSIBILITY, language),
                granted = accessibilityConnected,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_accessibility"
            ) {
                PermissionNavigator.openAccessibilitySettings(context)
            }
            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_NOTIFICATION_LISTENER, language),
                granted = notifListenerGranted,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_notif_listener"
            ) {
                PermissionNavigator.openNotificationListenerSettings(context)
            }
            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_OVERLAY, language),
                granted = overlayGranted,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_overlay"
            ) {
                PermissionNavigator.openOverlaySettings(context)
            }
            PermissionActionRow(
                title = SmsAppStrings.get(SmsStrKey.ENABLE_BATTERY, language),
                granted = false,
                grantLabel = grantLabel,
                grantedLabel = grantedLabel,
                testTag = "perm_row_battery"
            ) {
                PermissionNavigator.openBatteryOptimizationSettings(context)
            }
            TextButton(
                onClick = { PermissionNavigator.openAppDetailsSettings(context) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("perm_open_app_details")
            ) {
                Text(SmsAppStrings.get(SmsStrKey.OPEN_APP_SETTINGS, language))
            }
        }
    }
}

@Composable
private fun SmsSettingToggle(
    title: String,
    checked: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
