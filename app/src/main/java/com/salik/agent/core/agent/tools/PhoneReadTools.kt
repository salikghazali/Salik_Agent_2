package com.salik.agent.core.agent.tools

import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.service.SalikAccessibilityService
import kotlinx.coroutines.delay
import org.json.JSONObject

class ReadScreenTool : AgentTool {
    override val name = "read_screen"
    override val description = "Read visible UI elements on the current screen with numeric IDs and coordinates."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled. Ask the user to enable it in Settings.")
        val snapshot = svc.readCurrentScreen()
            ?: return ToolResult(false, false, "Screen cannot be read right now (device may be locked or no active window).")
        return ToolResult(
            success = true,
            verifiedEvidence = !snapshot.isEmpty,
            outputText = snapshot.formatForModel(),
            targetSummary = snapshot.packageName,
            dataIsUntrusted = true
        )
    }
}

class TakeScreenshotTool : AgentTool {
    override val name = "take_screenshot"
    override val description = "Take a JPEG screenshot of the current screen when the element tree is empty or visual inspection is needed."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val b64 = svc.captureScreenshotJpegBase64()
            ?: return ToolResult(false, false, "Screenshot capture failed or device is locked.")
        val snap = svc.readCurrentScreen()
        return ToolResult(
            success = true,
            verifiedEvidence = true,
            outputText = "Screenshot captured (${b64.length} base64 chars) for package=${snap?.packageName.orEmpty()}.",
            targetSummary = snap?.packageName.orEmpty(),
            screenshotBase64Jpeg = b64,
            dataIsUntrusted = true
        )
    }
}

class WaitForElementTool : AgentTool {
    override val name = "wait_for_element"
    override val description = "Wait up to timeout_ms (max 10000) until an element containing text appears on screen."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("text", JSONObject().put("type", "STRING").put("description", "Text or description to wait for"))
                .put("timeout_ms", JSONObject().put("type", "INTEGER").put("description", "Timeout in ms (default 5000)"))
        )
        .put("required", org.json.JSONArray().put("text"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val svc = SalikAccessibilityService.instance
            ?: return ToolResult(false, false, "Accessibility service is not enabled.")
        val needle = args.optString("text").trim()
        if (needle.isEmpty()) return ToolResult(false, false, "Parameter 'text' is required.")
        val timeoutMs = args.optLong("timeout_ms", 5000L).coerceIn(500L, 10_000L)
        val deadline = System.currentTimeMillis() + timeoutMs

        while (System.currentTimeMillis() < deadline) {
            val snap = svc.readCurrentScreen()
            if (snap != null) {
                val found = snap.elements.firstOrNull {
                    it.label.contains(needle, ignoreCase = true)
                }
                if (found != null) {
                    return ToolResult(
                        success = true,
                        verifiedEvidence = true,
                        outputText = "Found element: ${found.formatLine()} on ${snap.packageName}",
                        targetSummary = found.label,
                        dataIsUntrusted = true
                    )
                }
            }
            delay(400L)
        }
        return ToolResult(
            success = false,
            verifiedEvidence = false,
            outputText = "Timed out after ${timeoutMs}ms waiting for '$needle'.",
            targetSummary = needle
        )
    }
}
