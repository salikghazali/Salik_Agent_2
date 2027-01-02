package com.salik.agent.domain.engine

import com.salik.agent.automation.AgentTool
import com.salik.agent.automation.CommandRouter

// >>>>>>>>>> CHANGE_START: Compound multilingual command decomposer >>>>>>>>>>
data class DecompositionPlan(
    val steps: List<AgentTool>,
    val approvalRequiredIndices: Set<Int>
) {
    val requiresAnyApproval: Boolean get() = approvalRequiredIndices.isNotEmpty()
}

/**
 * Decomposes compound natural-language commands (English, Urdu, Roman Urdu, Hindi)
 * into an ordered list of atomic [AgentTool] steps in a single agent turn.
 *
 * Clicking/tapping/opening/searching are normal accessibility actions and NEVER ask
 * for permission. Only mutating actions (Send, Call, Delete, Pay) require approval.
 */
object CompoundCommandDecomposer {
    private const val WHATSAPP_PACKAGE = "com.whatsapp"

    private val EN_WA_COMPOUND_MSG = Regex(
        "(?i)open\\s+whatsapp[,\\s]+(?:and\\s+)?(?:search|find)\\s+(.+?)[,\\s]+(?:and\\s+)?send(?:\\s+(?:a\\s+)?message)?\\s+(.+)"
    )
    private val MULTI_WA_SEND = Regex(
        "(?:واٹس ایپ|واٹساپ|whatsapp|व्हाट्सएप).*?(?:پر|par|pe|पर)\\s*(.+?)\\s*(?:کو|ko|को)\\s*(?:میسج|مسیج|message|मैसेज|بھیج|بھیجو|send|भेजो)?\\s*(.+)",
        RegexOption.IGNORE_CASE
    )
    private val EN_WA_COMPOUND_CALL = Regex(
        "(?i)open\\s+whatsapp[,\\s]+(?:and\\s+)?(?:search|find)\\s+(.+?)[,\\s]+(?:and\\s+)?(?:make\\s+a\\s+)?call\\b"
    )
    private val MULTI_WA_CALL = Regex(
        "(?:واٹس ایپ|واٹساپ|whatsapp|व्हाट्सएप).*?(?:پر|par|pe|पर)\\s*(.+?)\\s*(?:کو|ko|को)\\s*(?:کال|call|कॉल)(?:\\s+(?:کرو|کر|لگاؤ|karo|करो))?",
        RegexOption.IGNORE_CASE
    )
    private val CLAUSE_SPLITTER = Regex(
        "\\s*(?:,|;|\\bthen\\b|\\band then\\b|\\bphir\\b|پھر|फिर)\\s*",
        RegexOption.IGNORE_CASE
    )
    private val MUTATING_VERBS = setOf("send", "call", "delete", "pay", "transfer", "remove")
    private val TRAILING_SEND_VERBS = Regex(
        "(?:\\s+(?:بھیجو|بھیج|بھیجیں|send|भेजो|کرو|karo|करो))+$",
        RegexOption.IGNORE_CASE
    )

    fun decompose(raw: String): List<AgentTool> = decomposeWithPlan(raw).steps

    fun decomposeWithPlan(raw: String): DecompositionPlan {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) {
            return DecompositionPlan(listOf(AgentTool.ReadScreen), emptySet())
        }

        // 1. Compound WhatsApp message (English explicit multi-step)
        EN_WA_COMPOUND_MSG.find(cleaned)?.let { m ->
            val target = cleanTarget(m.groupValues[1])
            val message = cleanMessage(m.groupValues[2])
            if (target.isNotBlank() && message.isNotBlank()) {
                return buildWhatsAppMessagePlan(target, message)
            }
        }

        // 2. Compound WhatsApp call (English explicit multi-step)
        EN_WA_COMPOUND_CALL.find(cleaned)?.let { m ->
            val target = cleanTarget(m.groupValues[1])
            if (target.isNotBlank()) {
                return buildWhatsAppCallPlan(target)
            }
        }

        // 3. Multilingual WhatsApp call (Urdu / Roman Urdu / Hindi)
        MULTI_WA_CALL.find(cleaned)?.let { m ->
            val target = cleanTarget(m.groupValues[1])
            if (target.isNotBlank()) {
                return buildWhatsAppCallPlan(target)
            }
        }

        // 4. Multilingual WhatsApp message (Urdu / Roman Urdu / Hindi)
        MULTI_WA_SEND.find(cleaned)?.let { m ->
            val target = cleanTarget(m.groupValues[1])
            val message = cleanMessage(m.groupValues[2])
            if (target.isNotBlank() && message.isNotBlank()) {
                return buildWhatsAppMessagePlan(target, message)
            }
        }

        // 5. Generic compound clauses split into ordered atomic tools via CommandRouter
        val clauses = cleaned.split(CLAUSE_SPLITTER).map { it.trim() }.filter { it.isNotEmpty() }
        val steps = if (clauses.size > 1) {
            clauses.flatMap { clause ->
                val routed = CommandRouter.route(clause)
                routed.flatMap { tool ->
                    if (tool is AgentTool.SendMessage && tool.app.equals("whatsapp", ignoreCase = true)) {
                        buildWhatsAppMessagePlan(tool.target, tool.message).steps
                    } else {
                        listOf(tool)
                    }
                }
            }
        } else {
            val single = CommandRouter.route(cleaned)
            single.flatMap { tool ->
                if (tool is AgentTool.SendMessage && tool.app.equals("whatsapp", ignoreCase = true)) {
                    buildWhatsAppMessagePlan(tool.target, tool.message).steps
                } else {
                    listOf(tool)
                }
            }
        }

        val approvalIndices = steps.mapIndexedNotNull { idx, tool ->
            if (requiresApproval(tool)) idx else null
        }.toSet()
        return DecompositionPlan(steps = steps, approvalRequiredIndices = approvalIndices)
    }

    /**
     * Clicking/tapping/opening/searching are normal accessibility actions (returns false).
     * Only mutating actions (SendMessage, DeleteFile) require explicit owner approval.
     */
    fun requiresApproval(tool: AgentTool): Boolean = when (tool) {
        is AgentTool.SendMessage,
        is AgentTool.DeleteFile -> true
        is AgentTool.OpenApp,
        is AgentTool.Wait,
        is AgentTool.SearchInApp,
        is AgentTool.TapText,
        is AgentTool.TapDesc,
        is AgentTool.TypeText,
        is AgentTool.PressBack,
        is AgentTool.PressHome,
        is AgentTool.Scroll,
        is AgentTool.ReadScreen,
        is AgentTool.OpenUrl,
        is AgentTool.GoogleSearch,
        is AgentTool.YouTubeSearch,
        is AgentTool.SearchFiles,
        is AgentTool.Unknown -> false
    }

    /**
     * Checks a raw action label (e.g., from LLM tool calls or UI macros) to determine
     * whether it represents a mutating action requiring user confirmation.
     */
    fun isMutatingActionName(actionName: String): Boolean {
        val tokens = actionName.lowercase().split('_', '-', ' ')
        return tokens.any { it in MUTATING_VERBS }
    }

    private fun buildWhatsAppMessagePlan(target: String, message: String): DecompositionPlan {
        val steps = listOf(
            AgentTool.OpenApp(WHATSAPP_PACKAGE),
            AgentTool.Wait(1000L),
            AgentTool.SearchInApp(WHATSAPP_PACKAGE, target),
            AgentTool.TapText(target),
            AgentTool.TypeText(message, submit = false),
            AgentTool.SendMessage("whatsapp", target, message)
        )
        return DecompositionPlan(
            steps = steps,
            approvalRequiredIndices = setOf(steps.lastIndex)
        )
    }

    private fun buildWhatsAppCallPlan(target: String): DecompositionPlan {
        val steps = listOf(
            AgentTool.OpenApp(WHATSAPP_PACKAGE),
            AgentTool.Wait(1000L),
            AgentTool.SearchInApp(WHATSAPP_PACKAGE, target),
            AgentTool.TapText(target),
            AgentTool.TapDesc("Voice call")
        )
        // Only the final mutating Call step requires approval — never Open/Search/Tap contact.
        return DecompositionPlan(
            steps = steps,
            approvalRequiredIndices = setOf(steps.lastIndex)
        )
    }

    private fun cleanTarget(raw: String): String =
        raw.trim(' ', '.', '۔', ',', '"', '\'')

    private fun cleanMessage(raw: String): String =
        raw
            .replace(TRAILING_SEND_VERBS, "")
            .replace(Regex("^(?:that|saying|msg|message|میسج|مسیج|मैसेज)\\s+", RegexOption.IGNORE_CASE), "")
            .trim(' ', '.', '۔', ',', '"', '\'')
}
// <<<<<<<<<< CHANGE_END <<<<<<<<<<
