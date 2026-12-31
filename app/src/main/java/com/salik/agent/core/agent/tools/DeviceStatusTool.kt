package com.salik.agent.core.agent.tools

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import org.json.JSONObject
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Low-risk read tool returning verified live device diagnostics:
 * date/time/timezone, model, Android version, battery, RAM, storage, and network.
 */
class DeviceStatusTool(
    private val appContext: Context? = null
) : AgentTool {
    override val name: String = "get_device_status"
    override val description: String =
        "Read live Android device status including local date/time, timezone, device model, Android version, battery level, RAM usage, storage free space, and network connectivity."
    override val baseRiskTier: RiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val timeFormatted = now.format(DateTimeFormatter.ofPattern("EEEE, yyyy-MM-dd hh:mm:ss a z", Locale.ENGLISH))
        val parts = mutableListOf(
            "time=$timeFormatted",
            "device=${Build.MANUFACTURER} ${Build.MODEL}",
            "android=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        )
        if (appContext != null) {
            parts.add("battery=${DeviceDiagnosticsHelper.readBatteryLine(appContext)}")
            parts.add("ram=${DeviceDiagnosticsHelper.readRamLine(appContext)}")
            parts.add("storage=${DeviceDiagnosticsHelper.readStorageLine()}")
            parts.add("network=${DeviceDiagnosticsHelper.readNetworkLine(appContext)}")
        }
        return ToolResult(
            success = true,
            verifiedEvidence = true,
            targetSummary = "device_status",
            outputText = parts.joinToString(" | ")
        )
    }
}

internal object DeviceDiagnosticsHelper {
    fun readBatteryLine(context: Context): String = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return "unavailable"
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val stateLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
            else -> "unknown"
        }
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        if (pct >= 0) "$pct% ($stateLabel, ${tempC}C)" else stateLabel
    }.getOrDefault("unavailable")

    fun readRamLine(context: Context): String = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return "unavailable"
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val totalMb = mem.totalMem / (1024L * 1024L)
        val availMb = mem.availMem / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        "${usedMb}MB used / ${totalMb}MB total (${availMb}MB free)"
    }.getOrDefault("unavailable")

    fun readStorageLine(): String = runCatching {
        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)
        val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        String.format(Locale.ENGLISH, "%.1f GB free / %.1f GB total", freeGb, totalGb)
    }.getOrDefault("unavailable")

    fun readNetworkLine(context: Context): String = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "unavailable"
        val network = cm.activeNetwork ?: return "offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "offline"
        when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet connected"
            else -> "Connected"
        }
    }.getOrDefault("unavailable")
}
