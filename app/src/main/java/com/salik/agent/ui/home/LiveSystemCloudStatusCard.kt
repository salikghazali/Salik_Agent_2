package com.salik.agent.ui.home

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.components.GlassCard
import com.salik.agent.ui.theme.AuroraLavender
import com.salik.agent.ui.theme.FreeGreen
import com.salik.agent.ui.theme.LocalGlassTokens
import com.salik.agent.ui.theme.PastelAmberInk
import com.salik.agent.ui.theme.PastelSkyInk
import java.util.Locale

private data class LiveSystemMetrics(
    val ramText: String,
    val storageText: String,
    val networkText: String
)

/**
 * Modern Agent Dashboard real-time status card for phone system controls,
 * local app automations, and cloud services status (API Key Vault & Telegram Bot).
 */
@Composable
fun LiveSystemCloudStatusCard(
    context: Context,
    language: AppLanguage,
    toolCount: Int,
    activeGeminiKeys: Int,
    totalGeminiKeys: Int,
    telegramRunning: Boolean,
    onOpenKeyVault: () -> Unit,
    onOpenVoiceVisualizer: () -> Unit
) {
    val glass = LocalGlassTokens.current
    val metrics = remember(context) { readLiveMetrics(context) }

    GlassCard(
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(18.dp)
    ) {
        Text(
            text = when (language) {
                AppLanguage.URDU -> "سسٹم، آٹومیشن اور کلاؤڈ اسٹیٹس"
                AppLanguage.HINDI -> "सिस्टम, ऑटोमेशन और क्लाउड स्टेटस"
                AppLanguage.ENGLISH -> "System, Automation & Cloud Status"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )

        StatusMetricRow(
            icon = Icons.Outlined.Memory,
            label = when (language) {
                AppLanguage.URDU -> "ریم (RAM)"
                AppLanguage.HINDI -> "रैम (RAM)"
                AppLanguage.ENGLISH -> "Memory (RAM)"
            },
            value = metrics.ramText,
            valueColor = PastelSkyInk
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        StatusMetricRow(
            icon = Icons.Outlined.Storage,
            label = when (language) {
                AppLanguage.URDU -> "خالی اسٹوریج"
                AppLanguage.HINDI -> "खाली स्टोरेज"
                AppLanguage.ENGLISH -> "Internal Storage"
            },
            value = metrics.storageText,
            valueColor = AuroraLavender
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        StatusMetricRow(
            icon = Icons.Outlined.Wifi,
            label = when (language) {
                AppLanguage.URDU -> "نیٹ ورک کنکشن"
                AppLanguage.HINDI -> "नेटवर्क कनेक्शन"
                AppLanguage.ENGLISH -> "Network"
            },
            value = metrics.networkText,
            valueColor = if (metrics.networkText.contains("Offline", true)) PastelAmberInk else FreeGreen
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        StatusMetricRow(
            icon = Icons.Outlined.CloudDone,
            label = when (language) {
                AppLanguage.URDU -> "لوکل آٹومیشن / کلاؤڈ"
                AppLanguage.HINDI -> "लोकल ऑटोमेशन / क्लाउड"
                AppLanguage.ENGLISH -> "Automations & Cloud"
            },
            value = "$toolCount tools · ${if (telegramRunning) "TG On" else "TG Off"} · $activeGeminiKeys/$totalGeminiKeys keys",
            valueColor = if (activeGeminiKeys > 0) FreeGreen else PastelAmberInk
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                onClick = onOpenKeyVault,
                shape = RoundedCornerShape(16.dp),
                color = if (glass.isDark) Color(0xFF28234A) else Color(0xFFEEECFF),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dashboard_open_key_vault")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = AuroraLavender, modifier = Modifier.size(16.dp))
                    Text(
                        text = when (language) {
                            AppLanguage.URDU -> "API کی والٹ"
                            AppLanguage.HINDI -> "API की वॉल्ट"
                            AppLanguage.ENGLISH -> "API Key Vault"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                onClick = onOpenVoiceVisualizer,
                shape = RoundedCornerShape(16.dp),
                color = if (glass.isDark) Color(0xFF1C2E4A) else Color(0xFFE7F3FF),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dashboard_open_voice_visualizer")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = PastelSkyInk, modifier = Modifier.size(16.dp))
                    Text(
                        text = when (language) {
                            AppLanguage.URDU -> "وائس ویو فارم"
                            AppLanguage.HINDI -> "विज़ुअलाइज़र"
                            AppLanguage.ENGLISH -> "Voice Studio"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusMetricRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun readLiveMetrics(context: Context): LiveSystemMetrics {
    val ram = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching "—"
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val availGb = info.availMem / (1024.0 * 1024.0 * 1024.0)
        val totalGb = info.totalMem / (1024.0 * 1024.0 * 1024.0)
        String.format(Locale.ENGLISH, "%.1f GB free / %.1f GB", availGb, totalGb)
    }.getOrDefault("—")

    val storage = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        String.format(Locale.ENGLISH, "%.1f GB free / %.1f GB", freeGb, totalGb)
    }.getOrDefault("—")

    val network = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching "Offline"
        val net = cm.activeNetwork ?: return@runCatching "Offline"
        val caps = cm.getNetworkCapabilities(net) ?: return@runCatching "Offline"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Online"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular Online"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
    }.getOrDefault("Offline")

    return LiveSystemMetrics(ramText = ram, storageText = storage, networkText = network)
}
