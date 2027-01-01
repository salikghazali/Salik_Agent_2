package com.salik.agent.automation

import kotlinx.coroutines.delay

data class ToolResult(
    val ok: Boolean,
    val message: String,
    val requiresApproval: Boolean = false
)

/**
 * Executes typed [AgentTool] plans with bounded retries, package allow-listing,
 * and a strict fail-closed Approval Gate for destructive/external actions
 * (SendMessage, DeleteFile).
 */
class UniversalAgentExecutor(
    private val engine: UniversalUiEngine,
    private val files: FileSearchEngine,
    private val whatsapp: WhatsAppAdapter = WhatsAppAdapter(engine),
    private val youtube: YouTubeAdapter = YouTubeAdapter(engine),
    private val google: GoogleAdapter = GoogleAdapter(engine),
    private val genericSearch: GenericSearchAdapter = GenericSearchAdapter(engine),
    private val approvalCallback: suspend (actionLabel: String, details: String) -> Boolean = { _, _ -> false },
    private val isPackageAllowed: (String) -> Boolean = { true },
    private val whatsAppSmartFallbackEnabled: () -> Boolean = { true }
) {
    suspend fun runCommand(raw: String): String {
        val tools = CommandRouter.route(raw)
        AutomationDebugLog.automation("Router", "Plan (${tools.size} step(s)) for: ${raw.take(80)}")
        val log = StringBuilder()
        for (tool in tools.take(MAX_STEPS)) {
            val res = executeWithRetry(tool)
            val status = if (res.ok) "OK" else "FAIL"
            AutomationDebugLog.automation(tool::class.simpleName ?: "Tool", "$status — ${res.message}")
            log.appendLine("${tool::class.simpleName}: $status — ${res.message}")
            if (!res.ok) break
        }
        return log.toString().trim()
    }

    private suspend fun executeWithRetry(tool: AgentTool, attempts: Int = 2): ToolResult {
        var last = ToolResult(false, "Not executed")
        repeat(attempts) { idx ->
            last = execute(tool)
            if (last.ok || last.requiresApproval) return last
            if (idx < attempts - 1) {
                AutomationDebugLog.automation("Retry", "Retrying ${tool::class.simpleName} after: ${last.message}")
                delay(700L)
            }
        }
        return last
    }

    suspend fun execute(tool: AgentTool): ToolResult {
        return when (tool) {
        is AgentTool.OpenApp -> {
            if (!isPackageAllowed(tool.packageName)) {
                ToolResult(false, "Blocked by Allowed Apps setting: ${tool.packageName}")
            } else {
                val ok = engine.launchApp(tool.packageName) &&
                    engine.waitForPackage(tool.packageName, 5_000L)
                ToolResult(ok, if (ok) "Opened ${tool.packageName}" else "Failed to open ${tool.packageName}")
            }
        }

        is AgentTool.GoogleSearch -> {
            val ok = google.search(tool.query)
            delay(900L)
            ToolResult(ok, if (ok) "Google search: ${tool.query}" else "Google search failed")
        }

        is AgentTool.YouTubeSearch -> {
            val ok = youtube.search(tool.query)
            ToolResult(ok, if (ok) "YouTube search: ${tool.query}" else "YouTube search failed")
        }

        is AgentTool.SearchInApp -> {
            val pkg = tool.appPackage
            if (pkg != null && !isPackageAllowed(pkg)) {
                ToolResult(false, "Blocked by Allowed Apps setting: $pkg")
            } else {
                val ok = if (pkg == "com.whatsapp") {
                    whatsapp.searchContact(tool.query, whatsAppSmartFallbackEnabled())
                } else {
                    if (pkg != null) {
                        engine.launchApp(pkg)
                        engine.waitForPackage(pkg, 4_000L)
                        delay(500L)
                    }
                    genericSearch.searchInCurrentApp(tool.query)
                }
                ToolResult(ok, if (ok) "Searched '${tool.query}'" else "Search failed in app")
            }
        }

        is AgentTool.TapText -> {
            val ok = engine.clickText(listOf(tool.text))
            delay(500L)
            ToolResult(ok, if (ok) "Tapped '${tool.text}'" else "Text not found: ${tool.text}")
        }

        is AgentTool.TapDesc -> {
            val node = engine.findByTextOrDesc(listOf(tool.desc))
            val ok = engine.clickNode(node)
            delay(500L)
            ToolResult(ok, if (ok) "Tapped desc '${tool.desc}'" else "Description not found: ${tool.desc}")
        }

        is AgentTool.TypeText -> {
            val field = engine.waitForNode(2_000L, 120L) { it.isEditable && it.isVisibleToUser && !it.isPassword }
            val ok = engine.setText(field, tool.text)
            if (ok && tool.submit) {
                if (!engine.imeEnter(field)) {
                    engine.clickText(listOf("Search", "Go", "Send", "بھیجیں"))
                }
            }
            delay(450L)
            ToolResult(ok, if (ok) "Typed '${tool.text}'" else "No editable field found")
        }

        AgentTool.PressBack -> ToolResult(engine.back(), "Back pressed")
        AgentTool.PressHome -> ToolResult(engine.home(), "Home pressed")

        is AgentTool.Scroll -> {
            val ok = engine.scroll(tool.forward)
            delay(500L)
            ToolResult(ok, if (ok) "Scrolled down" else "Scrolled up")
        }

        is AgentTool.Wait -> {
            delay(tool.ms.coerceIn(0L, 10_000L))
            ToolResult(true, "Waited ${tool.ms}ms")
        }

        AgentTool.ReadScreen -> {
            val snap = engine.snapshot()
            ToolResult(true, "Screen ${snap.packageName}:\n${snap.summary.take(1_500)}")
        }

        is AgentTool.OpenUrl -> {
            val safe = tool.url.startsWith("https://", ignoreCase = true) ||
                tool.url.startsWith("http://", ignoreCase = true)
            if (!safe) {
                ToolResult(false, "Blocked non-HTTP URL scheme")
            } else {
                val ok = engine.openUrl(tool.url)
                delay(1_000L)
                ToolResult(ok, if (ok) "Opened URL" else "URL open failed")
            }
        }

        is AgentTool.SearchFiles -> {
            val hits = files.search(tool.query)
            if (hits.isEmpty()) {
                ToolResult(false, "No files found for '${tool.query}'")
            } else {
                files.open(hits.first())
                ToolResult(true, "Found ${hits.size}: ${hits.joinToString { it.name }.take(300)}")
            }
        }

        is AgentTool.SendMessage -> {
            if (tool.app.lowercase() != "whatsapp") {
                return ToolResult(false, "Send currently supports WhatsApp only")
            }
            if (!isPackageAllowed("com.whatsapp")) {
                return ToolResult(false, "WhatsApp is disabled in Allowed Apps")
            }
            val approved = approvalCallback("send_message", "Send '${tool.message}' to ${tool.target} on WhatsApp")
            if (!approved) {
                return ToolResult(
                    ok = false,
                    message = "Approval pending or cancelled — message not sent",
                    requiresApproval = true
                )
            }
            val ok = whatsapp.sendMessage(
                target = tool.target,
                message = tool.message,
                smartFallbackEnabled = whatsAppSmartFallbackEnabled(),
                approve = { true }
            )
            ToolResult(ok, if (ok) "Message sent to ${tool.target}" else "Send failed")
        }

        is AgentTool.DeleteFile -> {
            val approved = approvalCallback("delete_file", "Delete file: ${tool.uri}")
            if (!approved) {
                return ToolResult(
                    ok = false,
                    message = "Approval pending or cancelled — file not deleted",
                    requiresApproval = true
                )
            }
            ToolResult(false, "Delete execution requires SAF document confirmation", requiresApproval = true)
        }

        is AgentTool.Unknown -> ToolResult(false, "Unknown command: ${tool.raw}")
        }
    }

    companion object {
        const val MAX_STEPS = 12
    }
}
