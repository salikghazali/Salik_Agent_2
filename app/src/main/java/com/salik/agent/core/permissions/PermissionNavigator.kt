// >>>>>>>>>> CHANGE_START: Working Permission & Settings Navigator >>>>>>>>>>
package com.salik.agent.core.permissions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * Safe Android Settings & Permission navigator.
 * Always sets FLAG_ACTIVITY_NEW_TASK, wraps in runCatching, and falls back to App Details.
 */
object PermissionNavigator {
    private fun launchSafe(context: Context, intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrElse { false }
    }

    fun openAppDetailsSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        return launchSafe(context, intent)
    }

    fun openAccessibilitySettings(context: Context): Boolean =
        launchSafe(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) ||
            openAppDetailsSettings(context)

    fun openNotificationListenerSettings(context: Context): Boolean =
        launchSafe(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) ||
            openAppDetailsSettings(context)

    fun openAppNotificationSettings(context: Context): Boolean {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
        }
        return launchSafe(context, intent) || openAppDetailsSettings(context)
    }

    fun openOverlaySettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        return launchSafe(context, intent) || openAppDetailsSettings(context)
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", context.packageName, null)
            }
            if (launchSafe(context, intent)) return true
        }
        return openAppDetailsSettings(context)
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        return launchSafe(context, intent) || openAppDetailsSettings(context)
    }
}

@Composable
fun rememberRuntimePermissionRequester(
    onResult: (Map<String, Boolean>) -> Unit = {}
): (Array<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> onResult(result) }
    return { permissions ->
        runCatching { launcher.launch(permissions) }
    }
}

fun hasPermission(context: Context, permission: String): Boolean =
    runCatching {
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

@Composable
fun PermissionActionRow(
    title: String,
    granted: Boolean,
    grantedLabel: String = "Granted",
    grantLabel: String = "Grant",
    testTag: String? = null,
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        if (granted) {
            Text(
                text = grantedLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            TextButton(
                onClick = onRequest,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            ) {
                Text(grantLabel)
            }
        }
    }
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
