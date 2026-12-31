package com.salik.agent.ui.home

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.PastelIconBadge
import com.salik.agent.ui.components.SalikFeedback
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelAmberBg
import com.salik.agent.ui.theme.PastelAmberInk
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.theme.PastelPinkBg
import com.salik.agent.ui.theme.PastelPinkInk
import com.salik.agent.ui.theme.PastelSkyBg
import com.salik.agent.ui.theme.PastelSkyInk

private data class QuickActionSpec(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val bgLight: Color,
    val bgDark: Color,
    val iconTint: Color,
    val onClick: () -> Unit
)

/**
 * Clean 2x4 Aurora Pro Pastel Glass Quick Actions grid wired to real Android
 * system intents, flashlight toggle, voice overlay, and grounded chat prompts.
 */
@Composable
fun QuickActionsDashboardGrid(
    context: Context,
    language: AppLanguage,
    onVoiceCommand: () -> Unit,
    onRunPrompt: (String) -> Unit
) {
    val glass = LocalGlassTokens.current
    var torchOn by remember { mutableStateOf(false) }

    val actions = remember(language, torchOn) {
        listOf(
            QuickActionSpec(
                id = "call",
                label = when (language) {
                    AppLanguage.URDU -> "کال کریں"
                    AppLanguage.HINDI -> "कॉल करें"
                    AppLanguage.ENGLISH -> "Call"
                },
                icon = Icons.Outlined.Call,
                bgLight = PastelMintBg,
                bgDark = Color(0xFF173428),
                iconTint = PastelMintInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    launchSafe(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))
                }
            ),
            QuickActionSpec(
                id = "sms",
                label = when (language) {
                    AppLanguage.URDU -> "میسج"
                    AppLanguage.HINDI -> "संदेश"
                    AppLanguage.ENGLISH -> "Message"
                },
                icon = Icons.Outlined.Sms,
                bgLight = PastelSkyBg,
                bgDark = Color(0xFF1C2E4A),
                iconTint = PastelSkyInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    launchSafe(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))
                }
            ),
            QuickActionSpec(
                id = "flashlight",
                label = when (language) {
                    AppLanguage.URDU -> if (torchOn) "ٹارچ آف" else "ٹارچ آن"
                    AppLanguage.HINDI -> if (torchOn) "टॉर्च बंद" else "टॉर्च चालू"
                    AppLanguage.ENGLISH -> if (torchOn) "Torch Off" else "Flashlight"
                },
                icon = Icons.Outlined.FlashlightOn,
                bgLight = PastelAmberBg,
                bgDark = Color(0xFF3A2D15),
                iconTint = PastelAmberInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    val next = !torchOn
                    val ok = toggleTorch(context, next)
                    if (ok) torchOn = next
                    else Toast.makeText(context, "Flashlight unavailable on this device", Toast.LENGTH_SHORT).show()
                }
            ),
            QuickActionSpec(
                id = "alarm",
                label = when (language) {
                    AppLanguage.URDU -> "الارم"
                    AppLanguage.HINDI -> "अलार्म"
                    AppLanguage.ENGLISH -> "Set Alarm"
                },
                icon = Icons.Outlined.Alarm,
                bgLight = PastelPinkBg,
                bgDark = Color(0xFF3A1E2D),
                iconTint = PastelPinkInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    launchSafe(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
                }
            ),
            QuickActionSpec(
                id = "device_status",
                label = when (language) {
                    AppLanguage.URDU -> "فون اسٹیٹس"
                    AppLanguage.HINDI -> "फ़ोन स्टेटस"
                    AppLanguage.ENGLISH -> "Device Status"
                },
                icon = Icons.Outlined.PhoneAndroid,
                bgLight = PastelLavenderBg,
                bgDark = Color(0xFF28234A),
                iconTint = PastelLavenderInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    onRunPrompt(
                        when (language) {
                            AppLanguage.URDU -> "میرے فون کا لائیو اسٹیٹس، بیٹری، اسٹوریج اور وقت بتائیں"
                            AppLanguage.HINDI -> "मेरे फ़ोन का लाइव स्टेटस, बैटरी, स्टोरेज और समय बताएं"
                            AppLanguage.ENGLISH -> "Give me my live device status, battery, storage, RAM, and current time"
                        }
                    )
                }
            ),
            QuickActionSpec(
                id = "smart_home",
                label = when (language) {
                    AppLanguage.URDU -> "اسمارٹ ہوم"
                    AppLanguage.HINDI -> "स्मार्ट होम"
                    AppLanguage.ENGLISH -> "Smart Home"
                },
                icon = Icons.Outlined.Home,
                bgLight = PastelMintBg,
                bgDark = Color(0xFF173428),
                iconTint = PastelMintInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    val homeApp = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.chromecast.app")
                    if (homeApp != null) {
                        launchSafe(context, homeApp)
                    } else {
                        onRunPrompt(
                            when (language) {
                                AppLanguage.URDU -> "میرے اسمارٹ ہوم آلات کے لئے تیز آٹومیشن آئیڈیاز اور کنٹرول پلان بنائیں"
                                AppLanguage.HINDI -> "मेरे स्मार्ट होम डिवाइस के लिए ऑटोमेशन प्लान बनाएं"
                                AppLanguage.ENGLISH -> "Help me plan smart home controls and daily automation routines"
                            }
                        )
                    }
                }
            ),
            QuickActionSpec(
                id = "calendar",
                label = when (language) {
                    AppLanguage.URDU -> "کیلنڈر"
                    AppLanguage.HINDI -> "कैलेंडर"
                    AppLanguage.ENGLISH -> "New Event"
                },
                icon = Icons.Outlined.CalendarToday,
                bgLight = PastelSkyBg,
                bgDark = Color(0xFF1C2E4A),
                iconTint = PastelSkyInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    val calIntent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                    launchSafe(context, calIntent)
                }
            ),
            QuickActionSpec(
                id = "voice",
                label = when (language) {
                    AppLanguage.URDU -> "آواز کمانڈ"
                    AppLanguage.HINDI -> "वॉइस कमांड"
                    AppLanguage.ENGLISH -> "Voice Task"
                },
                icon = Icons.Outlined.Mic,
                bgLight = PastelLavenderBg,
                bgDark = Color(0xFF28234A),
                iconTint = PastelLavenderInk,
                onClick = {
                    SalikFeedback.triggerTap(context)
                    onVoiceCommand()
                }
            )
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = when (language) {
                AppLanguage.URDU -> "فوری ایکشنز"
                AppLanguage.HINDI -> "त्वरित क्रियाएँ"
                AppLanguage.ENGLISH -> "Quick Actions"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        actions.chunked(4).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { item ->
                    Surface(
                        onClick = item.onClick,
                        shape = RoundedCornerShape(18.dp),
                        color = glass.cardFill,
                        shadowElevation = if (glass.isDark) 0.dp else 3.dp,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 82.dp)
                            .testTag("quick_action_${item.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                        ) {
                            PastelIconBadge(
                                icon = item.icon,
                                backgroundColor = if (glass.isDark) item.bgDark else item.bgLight,
                                iconTint = item.iconTint,
                                size = 34.dp,
                                cornerRadius = 11.dp,
                                iconSize = 18.dp
                            )
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (rowItems.size < 4) {
                    repeat(4 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun launchSafe(context: Context, intent: Intent) {
    runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Toast.makeText(context, "No compatible app found for this action", Toast.LENGTH_SHORT).show()
    }
}

private fun toggleTorch(context: Context, enabled: Boolean): Boolean = runCatching {
    val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
    val cameraId = cm.cameraIdList.firstOrNull { id ->
        cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    } ?: return false
    cm.setTorchMode(cameraId, enabled)
    true
}.getOrDefault(false)
