package com.salik.agent.feature.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.feature.sms.SmsSettingsStore
import com.salik.agent.feature.sms.SuperSmsSettings
import com.salik.agent.ui.components.GlassCard
import kotlinx.coroutines.launch

/**
 * Synced Super SMS configuration card mounted inside Settings → Integrations.
 */
@Composable
fun SyncedSmsSettingsSection(
    settingsStore: SmsSettingsStore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle(SuperSmsSettings())

    var readSmsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var receiveSmsGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var calendarGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
        )
    }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        readSmsGranted = res[Manifest.permission.READ_SMS] == true || readSmsGranted
        receiveSmsGranted = res[Manifest.permission.RECEIVE_SMS] == true || receiveSmsGranted
    }
    val calLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        calendarGranted = res[Manifest.permission.WRITE_CALENDAR] == true
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        notifGranted = ok
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("synced_sms_settings_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Super SMS & Automation",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            SmsSettingToggle("Enable Super SMS", settings.enabled, "sms_toggle_enabled") {
                scope.launch { settingsStore.setEnabled(it) }
            }
            SmsSettingToggle("Auto-Parse New SMS", settings.autoParseNewSms, "sms_toggle_autoparse") {
                scope.launch { settingsStore.setAutoParseNewSms(it) }
            }
            SmsSettingToggle("Auto-Copy OTP (privacy off by default)", settings.autoCopyOtp, "sms_toggle_autocopy_otp") {
                scope.launch { settingsStore.setAutoCopyOtp(it) }
            }
            SmsSettingToggle("Auto-Remind Bills", settings.autoRemindBills, "sms_toggle_autoremind") {
                scope.launch { settingsStore.setAutoRemindBills(it) }
            }
            SmsSettingToggle("Auto-Save Travel to Calendar", settings.autoSaveTravelCalendar, "sms_toggle_autotravel") {
                scope.launch { settingsStore.setAutoSaveTravelCalendar(it) }
            }
            SmsSettingToggle("Hide Spam from Main List", settings.hideSpamFromMain, "sms_toggle_hidespam") {
                scope.launch { settingsStore.setHideSpamFromMain(it) }
            }

            Text(
                text = "AI Summary Language",
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmsSettingsStore.ALLOWED_LANGUAGES.forEach { lang ->
                    FilterChip(
                        selected = settings.aiSummaryLanguage == lang,
                        onClick = { scope.launch { settingsStore.setAiSummaryLanguage(lang) } },
                        label = { Text(lang, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sms_lang_chip_${lang.lowercase()}")
                    )
                }
            }

            HorizontalDivider()

            SmsPermissionRow("READ_SMS", readSmsGranted) {
                runCatching { smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) }
            }
            SmsPermissionRow("RECEIVE_SMS", receiveSmsGranted) {
                runCatching { smsLauncher.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)) }
            }
            SmsPermissionRow("WRITE_CALENDAR", calendarGranted) {
                runCatching { calLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) }
            }
            SmsPermissionRow("POST_NOTIFICATIONS", notifGranted) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                }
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

@Composable
private fun SmsPermissionRow(
    label: String,
    granted: Boolean,
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        if (granted) {
            Text(
                text = "Granted",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            TextButton(onClick = onRequest, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Grant")
            }
        }
    }
}
