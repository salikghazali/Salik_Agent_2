package com.salik.agent.core.agent.tools

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.service.SalikAccessibilityService
import com.salik.agent.service.ScreenSnapshotHolder
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

object SafeUrlValidator {
    fun isAllowedWebUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        val hostPart = trimmed.substringAfter("://").substringBefore('/').substringBefore('?')
        return hostPart.isNotBlank() && !hostPart.contains(' ')
    }

    fun isAllowedDeeplink(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.contains(' ')) return false
        val lower = trimmed.lowercase()
        return lower.startsWith("https://") ||
            lower.startsWith("http://") ||
            lower.startsWith("whatsapp://") ||
            lower.startsWith("youtube://") ||
            lower.startsWith("vnd.youtube:")
    }
}

private suspend fun performWithVerify(
    svc: SalikAccessibilityService,
    actionLabel: String,
    action: suspend () -> Boolean
): ToolResult {
    val beforeHash = svc.readCurrentScreen()?.hash ?: "none"
    repeat(3) { attempt ->
        val ok = action()
        if (!ok) {
            if (attempt == 2) {
                return ToolResult(false, false, "Gesture/action '$actionLabel' was rejected after 3 attempts.", actionLabel)
            }
            delay(250L)
            return@repeat
        }
        delay(450L)
        val after = svc.readCurrentScreen()
        val afterHash = after?.hash ?: "none"
        if (afterHash != beforeHash) {
            return ToolResult(
                success = true,
                verifiedEvidence = true,
                outputText = "Action '$actionLabel' verified: screen changed ($beforeHash -> $afterHash). pkg=${after?.packageName.orEmpty()}",
                targetSummary = actionLabel,
                dataIsUntrusted = true
            )
        }
    }
    val finalSnap = svc.readCurrentScreen()
    return ToolResult(
        success = true,
        verifiedEvidence = false,
        outputText = "Action '$actionLabel' dispatched, but screen hash stayed unchanged ($beforeHash). pkg=${finalSnap?.packageName.orEmpty()}",
        targetSummary = actionLabel,
        dataIsUntrusted = true
    )
}

class TapTool(private val longPress: Boolean = false) : AgentTool {
    override val name = if (longPress) "long_press" else "tap"
    override val description = if (longPress) {
        "Long-press a UI element by numeric element_id or (x, y) coordinates."
    } else {
        "Tap a UI element by numeric element_id or (x, y) coordinates."
    }
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("element_id", JSONObject().put("type", "INTEGER").put("description", "Element #id from read_screen"))
                .put("x", JSONObject().put("type", "NUMBER"))
                .put("y", JSONObject().put("type", "NUMBER"))
                .put("label", JSONObject().put("type", "STRING").put("description", "Visible label of the target element"))
        )

    override fun describeInvocation(args: JSONObject): Pair<String, String> {
        val id = args.optInt("element_id", -1)
        val label = args.optString("label").ifBlank {
            if (id > 0) ScreenSnapshotHolder.findElement(id)?.label.orEmpty() else ""
        }
        val target = if (id > 0) "#$id $label".trim() else "(${args.optDouble("x", 0.0).toInt()}, ${args.optDouble("y", 0.0).toInt()}) $label".trim()
        return "$name $target" to "Target element: $target"
    }

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val id = args.optInt("element_id", -1)
        val (x, y, targetDesc) = if (id > 0) {
            val elem = ScreenSnapshotHolder.findElement(id)
                ?: return ToolResult(false, false, "Element #$id not found in latest snapshot. Call read_screen first.")
            Triple(elem.bounds.centerX().toFloat(), elem.bounds.centerY().toFloat(), "#$id ${elem.label}")
        } else if (args.has("x") && args.has("y")) {
            val px = args.optDouble("x").toFloat()
            val py = args.optDouble("y").toFloat()
            Triple(px, py, "(${px.toInt()},${py.toInt()})")
        } else {
            return ToolResult(false, false, "Provide either element_id or both x and y coordinates.")
        }
        val duration = if (longPress) 700L else 80L
        return performWithVerify(svc, "$name $targetDesc") { svc.performTap(x, y, duration) }
    }
}

class SwipeScrollTool(private val isScroll: Boolean) : AgentTool {
    override val name = if (isScroll) "scroll" else "swipe"
    override val description = if (isScroll) {
        "Scroll the screen in direction: up, down, left, or right."
    } else {
        "Swipe from (start_x, start_y) to (end_x, end_y)."
    }
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = if (isScroll) {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put("direction", JSONObject().put("type", "STRING").put("description", "up, down, left, right"))
            )
            .put("required", JSONArray().put("direction"))
    } else {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("start_x", JSONObject().put("type", "NUMBER"))
                    .put("start_y", JSONObject().put("type", "NUMBER"))
                    .put("end_x", JSONObject().put("type", "NUMBER"))
                    .put("end_y", JSONObject().put("type", "NUMBER"))
            )
            .put("required", JSONArray().put("start_x").put("start_y").put("end_x").put("end_y"))
    }

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val dm = svc.resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val coords = if (isScroll) {
            when (args.optString("direction", "down").lowercase()) {
                "up" -> listOf(w * 0.5f, h * 0.30f, w * 0.5f, h * 0.75f)
                "left" -> listOf(w * 0.20f, h * 0.50f, w * 0.80f, h * 0.50f)
                "right" -> listOf(w * 0.80f, h * 0.50f, w * 0.20f, h * 0.50f)
                else -> listOf(w * 0.5f, h * 0.75f, w * 0.5f, h * 0.30f)
            }
        } else {
            listOf(
                args.optDouble("start_x").toFloat(),
                args.optDouble("start_y").toFloat(),
                args.optDouble("end_x").toFloat(),
                args.optDouble("end_y").toFloat()
            )
        }
        val label = if (isScroll) "scroll ${args.optString("direction", "down")}" else "swipe"
        return performWithVerify(svc, label) { svc.performSwipe(coords[0], coords[1], coords[2], coords[3]) }
    }
}

class TypeTextTool : AgentTool {
    override val name = "type_text"
    override val description = "Type text into an editable field by optional element_id or currently focused input. Optionally press Enter/Search."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("element_id", JSONObject().put("type", "INTEGER"))
                .put("text", JSONObject().put("type", "STRING"))
                .put("press_enter", JSONObject().put("type", "BOOLEAN").put("description", "Press IME Enter/Search after typing (default true)"))
        )
        .put("required", JSONArray().put("text"))

    override fun describeInvocation(args: JSONObject): Pair<String, String> {
        val text = args.optString("text")
        val id = args.optInt("element_id", -1)
        val target = if (id > 0) "field #$id" else "focused field"
        return "type_text into $target" to text
    }

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val text = args.optString("text")
        val id = args.optInt("element_id", -1).takeIf { it > 0 }
        val pressEnter = args.optBoolean("press_enter", true)
        return performWithVerify(svc, "type_text") { svc.performTypeText(id, text, pressEnter) }
    }
}

class GlobalNavTool(
    override val name: String,
    override val description: String,
    private val globalAction: Int
) : AgentTool {
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        return performWithVerify(svc, name) { svc.performGlobalNav(globalAction) }
    }

    companion object {
        fun back() = GlobalNavTool("back", "Press the Android Back button.", AccessibilityService.GLOBAL_ACTION_BACK)
        fun home() = GlobalNavTool("home", "Go to the Android Home screen.", AccessibilityService.GLOBAL_ACTION_HOME)
        fun recents() = GlobalNavTool("recents", "Open Android Recents overview.", AccessibilityService.GLOBAL_ACTION_RECENTS)
        fun notifications() = GlobalNavTool("notifications", "Pull down the notification shade.", AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
    }
}

class OpenAppTool(private val context: Context) : AgentTool {
    override val name = "open_app"
    override val description = "Open an installed app by app name (e.g. Settings, Calculator) or package name."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("app", JSONObject().put("type", "STRING").put("description", "App name or package name"))
        )
        .put("required", JSONArray().put("app"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val query = args.optString("app").trim()
        if (query.isEmpty()) return ToolResult(false, false, "Parameter 'app' is required.")
        val pm = this.context.packageManager
        val direct = pm.getLaunchIntentForPackage(query)
        val launchIntent = direct ?: run {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(mainIntent, 0)
            val match = resolved.firstOrNull { info ->
                val label = info.loadLabel(pm)?.toString().orEmpty()
                label.equals(query, ignoreCase = true) ||
                    label.contains(query, ignoreCase = true) ||
                    info.activityInfo.packageName.equals(query, ignoreCase = true)
            }
            match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        } ?: return ToolResult(false, false, "Could not find launchable app matching '$query'.", query)

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            this.context.startActivity(launchIntent)
            delay(1_000L)
            val pkg = SalikAccessibilityService.instance?.readCurrentScreen()?.packageName.orEmpty()
            ToolResult(
                success = true,
                verifiedEvidence = pkg.isNotBlank() && pkg == launchIntent.`package`,
                outputText = "Launched '$query'. Active package: $pkg",
                targetSummary = query
            )
        }.getOrElse { err ->
            ToolResult(false, false, "Failed to open '$query': ${err.message}", query)
        }
    }
}

class OpenUrlTool(private val context: Context) : AgentTool {
    override val name = "open_url"
    override val description = "Open a safe web URL (http:// or https:// only)."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("url", JSONObject().put("type", "STRING").put("description", "Must start with https:// or http://"))
        )
        .put("required", JSONArray().put("url"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val raw = args.optString("url").trim()
        if (!SafeUrlValidator.isAllowedWebUrl(raw)) {
            return ToolResult(
                success = false,
                verifiedEvidence = false,
                outputText = "Blocked unsafe URL scheme. Only http:// and https:// URLs are allowed.",
                targetSummary = raw.take(80)
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(raw)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            this.context.startActivity(intent)
            ToolResult(true, true, "Opened URL: $raw", raw.take(80))
        }.getOrElse { err ->
            ToolResult(false, false, "Failed to open URL: ${err.message}", raw.take(80))
        }
    }
}

class GetScreenUiTreeTool : AgentTool {
    override val name = "get_screen_ui_tree"
    override val description = "Inspect the current foreground screen UI tree with clickable element IDs, labels, bounds, and package name."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val snap = svc.readCurrentScreen()
            ?: return ToolResult(false, false, "Could not read screen (device may be locked or window unavailable).")
        return ToolResult(
            success = true,
            verifiedEvidence = !snap.isEmpty,
            outputText = snap.formatForModel(maxElements = 90),
            targetSummary = snap.packageName,
            dataIsUntrusted = true
        )
    }
}

class TapNodeTool : AgentTool {
    override val name = "tap_node"
    override val description = "Tap a UI element by numeric element_id or visible text/content-description label using ACTION_CLICK with gesture fallback."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("element_id", JSONObject().put("type", "INTEGER").put("description", "Optional #id from get_screen_ui_tree"))
                .put("label", JSONObject().put("type", "STRING").put("description", "Visible text or content description to tap"))
        )

    override fun describeInvocation(args: JSONObject): Pair<String, String> {
        val id = args.optInt("element_id", -1)
        val label = args.optString("label").ifBlank {
            if (id > 0) ScreenSnapshotHolder.findElement(id)?.label.orEmpty() else ""
        }
        val target = if (id > 0) "#$id $label".trim() else label
        return "tap_node $target" to "Target node: $target"
    }

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val id = args.optInt("element_id", -1).takeIf { it > 0 }
        val label = args.optString("label").trim().takeIf { it.isNotEmpty() }
        if (id == null && label == null) {
            return ToolResult(false, false, "Provide element_id or label to tap.")
        }
        val desc = if (id != null) "#$id ${label.orEmpty()}".trim() else label.orEmpty()
        return performWithVerify(svc, "tap_node $desc") {
            svc.performTapNode(elementId = id, labelQuery = label)
        }
    }
}

class OpenDeeplinkTool(private val context: Context) : AgentTool {
    override val name = "open_url_or_deeplink"
    override val description = "Open a safe URL or app deeplink (https://, http://, whatsapp://, youtube://, vnd.youtube:)."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("url", JSONObject().put("type", "STRING").put("description", "Safe web URL or app deeplink"))
        )
        .put("required", JSONArray().put("url"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val raw = args.optString("url").trim()
        if (!SafeUrlValidator.isAllowedDeeplink(raw)) {
            return ToolResult(
                success = false,
                verifiedEvidence = false,
                outputText = "Blocked unsafe scheme. Allowed: https://, http://, whatsapp://, youtube://, vnd.youtube:",
                targetSummary = raw.take(80)
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(raw)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            this.context.startActivity(intent)
            delay(1_000L)
            val pkg = SalikAccessibilityService.instance?.readCurrentScreen()?.packageName.orEmpty()
            ToolResult(
                success = true,
                verifiedEvidence = true,
                outputText = "Opened deeplink: $raw. Active package: $pkg",
                targetSummary = raw.take(80)
            )
        }.getOrElse { err ->
            ToolResult(false, false, "Failed to open deeplink: ${err.message}", raw.take(80))
        }
    }
}

class WaitMsTool : AgentTool {
    override val name = "wait_ms"
    override val description = "Pause briefly (100 to 5000 ms) to allow an app screen or search results to finish loading."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("ms", JSONObject().put("type", "INTEGER").put("description", "Milliseconds to wait (100-5000)"))
        )

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val ms = args.optLong("ms", 800L).coerceIn(100L, 5_000L)
        delay(ms)
        return ToolResult(true, true, "Waited ${ms}ms.", "${ms}ms")
    }
}

