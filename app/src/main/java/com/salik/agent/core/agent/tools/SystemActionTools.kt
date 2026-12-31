package com.salik.agent.core.agent.tools

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class GetCurrentTimeTool : AgentTool {
    override val name = "get_current_time"
    override val description = "Get the exact current local time, date, day of week, and timezone on the user's phone."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val text = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy · hh:mm:ss a (z)", Locale.ENGLISH))
        return ToolResult(true, true, text, "current_time")
    }
}

class GetBatteryInfoTool(private val appContext: Context) : AgentTool {
    override val name = "get_battery_info"
    override val description = "Read the phone's real battery percentage, charging status, and temperature."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val info = DeviceDiagnosticsHelper.readBatteryLine(appContext)
        return ToolResult(true, true, "Battery: $info", "battery_info")
    }
}

class GetStorageInfoTool(private val appContext: Context) : AgentTool {
    override val name = "get_storage_info"
    override val description = "Read the phone's real internal storage space and available RAM."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val storage = DeviceDiagnosticsHelper.readStorageLine()
        val ram = DeviceDiagnosticsHelper.readRamLine(appContext)
        return ToolResult(true, true, "Storage: $storage | RAM: $ram", "storage_info")
    }
}

class GetNetworkInfoTool(private val appContext: Context) : AgentTool {
    override val name = "get_network_info"
    override val description = "Check whether the phone is currently connected to Wi-Fi, cellular data, or offline."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val net = DeviceDiagnosticsHelper.readNetworkLine(appContext)
        return ToolResult(true, true, "Network: $net", "network_info")
    }
}

class ToggleFlashlightTool(private val appContext: Context) : AgentTool {
    override val name = "toggle_flashlight"
    override val description = "Turn the device camera flashlight (torch) on or off."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put(
                "enabled",
                JSONObject().put("type", "BOOLEAN").put("description", "true to turn on, false to turn off")
            )
        )
        .put("required", JSONArray().put("enabled"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val enabled = args.optBoolean("enabled", true)
        return runCatching {
            val cm = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return ToolResult(false, false, "Camera flashlight service unavailable.", "flashlight")
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ToolResult(false, false, "No flashlight unit found on this device.", "flashlight")
            cm.setTorchMode(cameraId, enabled)
            ToolResult(
                success = true,
                verifiedEvidence = true,
                outputText = "Flashlight turned ${if (enabled) "ON" else "OFF"}.",
                targetSummary = "flashlight_${if (enabled) "on" else "off"}"
            )
        }.getOrElse { err ->
            ToolResult(false, false, "Could not toggle flashlight: ${err.message}", "flashlight")
        }
    }
}

class SetAlarmTool(private val appContext: Context) : AgentTool {
    override val name = "set_alarm"
    override val description = "Open the Android Clock app to set an alarm with hour (0-23), minute (0-59), and optional label."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("hour", JSONObject().put("type", "INTEGER"))
                .put("minute", JSONObject().put("type", "INTEGER"))
                .put("label", JSONObject().put("type", "STRING"))
        )
        .put("required", JSONArray().put("hour").put("minute"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val hour = args.optInt("hour", 7).coerceIn(0, 23)
        val minute = args.optInt("minute", 0).coerceIn(0, 59)
        val label = args.optString("label", "Salik Alarm")
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            ToolResult(true, true, String.format(Locale.ENGLISH, "Opened alarm setup for %02d:%02d (%s).", hour, minute, label), "set_alarm")
        }.getOrElse { err ->
            ToolResult(false, false, "Could not open Clock alarm intent: ${err.message}", "set_alarm")
        }
    }
}

class AddCalendarEventTool(private val appContext: Context) : AgentTool {
    override val name = "add_calendar_event"
    override val description = "Open the user's Calendar app pre-filled with a new event title and description."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("title", JSONObject().put("type", "STRING"))
                .put("description", JSONObject().put("type", "STRING"))
                .put("location", JSONObject().put("type", "STRING"))
        )
        .put("required", JSONArray().put("title"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val title = args.optString("title").trim()
        if (title.isEmpty()) return ToolResult(false, false, "Event title is required.")
        val intent = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).apply {
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, args.optString("description"))
            putExtra(CalendarContract.Events.EVENT_LOCATION, args.optString("location"))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            ToolResult(true, true, "Opened Calendar with event '$title'.", "calendar_event")
        }.getOrElse { err ->
            ToolResult(false, false, "Could not open Calendar: ${err.message}", "calendar_event")
        }
    }
}

class DialContactTool(private val appContext: Context) : AgentTool {
    override val name = "dial_contact"
    override val description = "Open the Android dialer pre-filled with a phone number (does not place the call without user confirmation)."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("phone_number", JSONObject().put("type", "STRING"))
        )

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val number = args.optString("phone_number").filter { it.isDigit() || it == '+' }
        val uri = if (number.isNotEmpty()) Uri.parse("tel:$number") else Uri.parse("tel:")
        val intent = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(intent)
            ToolResult(true, true, if (number.isNotEmpty()) "Opened dialer with $number." else "Opened Phone dialer.", "dial_contact")
        }.getOrElse { err ->
            ToolResult(false, false, "Could not open dialer: ${err.message}", "dial_contact")
        }
    }
}

class ComposeSmsTool(private val appContext: Context) : AgentTool {
    override val name = "compose_sms"
    override val description = "Open the Messages app pre-filled with a recipient number and SMS body (user confirms sending)."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("phone_number", JSONObject().put("type", "STRING"))
                .put("message", JSONObject().put("type", "STRING"))
        )

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val number = args.optString("phone_number").filter { it.isDigit() || it == '+' }
        val message = args.optString("message")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
            if (message.isNotBlank()) putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            ToolResult(true, true, "Opened SMS draft${if (number.isNotEmpty()) " to $number" else ""}.", "compose_sms")
        }.getOrElse { err ->
            ToolResult(false, false, "Could not open SMS app: ${err.message}", "compose_sms")
        }
    }
}

class ShareTextTool(private val appContext: Context) : AgentTool {
    override val name = "share_text"
    override val description = "Open the Android share sheet with text content."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject().put("text", JSONObject().put("type", "STRING")))
        .put("required", JSONArray().put("text"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val text = args.optString("text")
        if (text.isBlank()) return ToolResult(false, false, "Text is required.")
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(chooser)
            ToolResult(true, true, "Opened Android share sheet.", "share_text")
        }.getOrElse { err ->
            ToolResult(false, false, "Could not open share sheet: ${err.message}", "share_text")
        }
    }
}

class OpenDeviceSettingsTool(private val appContext: Context) : AgentTool {
    override val name = "open_device_settings"
    override val description = "Open a specific Android Settings page: main, wifi, bluetooth, display, sound, battery, or apps."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject().put("section", JSONObject().put("type", "STRING")))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val section = args.optString("section", "main").lowercase(Locale.ENGLISH)
        val action = when (section) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return runCatching {
            appContext.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            ToolResult(true, true, "Opened Android Settings ($section).", "open_settings_$section")
        }.getOrElse { err ->
            ToolResult(false, false, "Could not open settings: ${err.message}", "open_settings_$section")
        }
    }
}

class MediaControlTool(private val appContext: Context) : AgentTool {
    override val name = "control_music"
    override val description = "Control music/media playback: play (with optional search query), pause, resume, next, or previous."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put(
                    "action",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "One of: play, pause, resume, next, previous")
                )
                .put(
                    "query",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "Optional song, artist, or playlist query for play action")
                )
        )
        .put("required", JSONArray().put("action"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val action = args.optString("action", "play").trim().lowercase(Locale.ENGLISH)
        val query = args.optString("query").trim()
        return if (action == "play" && query.isNotEmpty()) {
            val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(SearchManager.QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                appContext.startActivity(intent)
                ToolResult(true, true, "Started music search & play for '$query'.", "music_play_$query")
            }.getOrElse { err ->
                ToolResult(false, false, "Could not start music search: ${err.message}", "control_music")
            }
        } else {
            val keyCode = when (action) {
                "play", "resume" -> KeyEvent.KEYCODE_MEDIA_PLAY
                "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
                "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                else -> return ToolResult(false, false, "Unsupported music action '$action'. Use play, pause, resume, next, or previous.", "control_music")
            }
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return ToolResult(false, false, "Audio service unavailable on this device.", "control_music")
            return runCatching {
                val now = android.os.SystemClock.uptimeMillis()
                audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
                audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
                ToolResult(true, true, "Dispatched media command: $action.", "music_$action")
            }.getOrElse { err ->
                ToolResult(false, false, "Could not dispatch media command '$action': ${err.message}", "control_music")
            }
        }
    }
}
