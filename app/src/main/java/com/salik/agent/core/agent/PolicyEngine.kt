package com.salik.agent.core.agent

import org.json.JSONObject

sealed interface PolicyDecision {
    data class Allow(val tier: RiskTier) : PolicyDecision
    data class RequireApproval(
        val tier: RiskTier,
        val targetSummary: String,
        val exactContent: String
    ) : PolicyDecision
    data class BlockSensitive(
        val tier: RiskTier,
        val reason: String
    ) : PolicyDecision
}

/**
 * Detects banking, UPI, wallet, password, and OTP screens so phone control
 * refuses to act on sensitive owner credentials or financial surfaces.
 */
object SensitiveScreenDetector {
    private val sensitivePackageTokens = listOf(
        "bank", "upi", "paytm", "phonepe", "gpay", "tez", "bhim", "paisa", "easypaisa",
        "jazzcash", "sadapay", "nayapay", "meezan", "hbl", "ubl", "alfalah",
        "allied", "mcb", "askari", "raast", "paypal", "payoneer", "wise", "stripe",
        "binance", "coinbase", "wallet", "authenticator", "bitwarden", "1password", "keepass"
    )

    private val sensitiveTextPatterns = listOf(
        Regex("(?i)\\b(otp|one[- ]time password|verification code|2fa code|pin code)\\b"),
        Regex("(?i)\\b(cvv|cvc|card number|iban|account balance|transfer funds|upi pin)\\b"),
        Regex("(?i)\\b(enter password|current password|new password|confirm password)\\b"),
        Regex("(?i)(پاس ورڈ|او ٹی پی|خفیہ کوڈ|بینک پن|ٹرانسفر رقم)")
    )

    fun isSensitivePackage(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return sensitivePackageTokens.any { lower.contains(it) }
    }

    fun isSensitiveScreen(
        packageName: String,
        screenText: String,
        hasPasswordField: Boolean
    ): Boolean {
        if (hasPasswordField) return true
        if (packageName.isNotBlank() && isSensitivePackage(packageName)) return true
        if (screenText.isNotBlank() && sensitiveTextPatterns.any { it.containsMatchIn(screenText) }) {
            return true
        }
        return false
    }
}

/**
 * Evaluates every tool invocation against safety risk tiers before execution.
 * - LOW_READ: automatic.
 * - MEDIUM_ACTION: automatic ONLY on non-sensitive screens (blocks banking/UPI/password/OTP).
 * - HIGH_APPROVAL: always requires explicit owner approval showing exact target and content.
 * - BLOCKED_SENSITIVE: unconditionally refused.
 */
class PolicyEngine {
    private val highRiskKeywords = listOf(
        "send", "delete", "remove", "uninstall", "install", "post", "publish",
        "buy", "purchase", "pay", "transfer", "checkout", "confirm order",
        "بھیجیں", "حذف", "خریدیں", "ادائیگی", "انسٹال"
    )

    private val financialTypeKeywords = listOf(
        "buy", "purchase", "pay", "transfer", "checkout", "confirm order",
        "خریدیں", "ادائیگی"
    )

    private val actionToolsSubjectToSensitiveCheck = setOf(
        "tap", "tap_node", "long_press", "swipe", "scroll", "type_text",
        "open_url", "open_url_or_deeplink", "send_message", "delete_item", "install_app"
    )

    fun evaluate(
        tool: AgentTool,
        args: JSONObject,
        context: ToolExecutionContext
    ): PolicyDecision {
        // 1. Unconditionally blocked tier
        if (tool.baseRiskTier == RiskTier.BLOCKED_SENSITIVE) {
            return PolicyDecision.BlockSensitive(
                tier = RiskTier.BLOCKED_SENSITIVE,
                reason = "Blocked by safety policy: ${tool.name} is restricted."
            )
        }

        // 2. Refuse actions on banking, UPI, password, and OTP screens
        if (tool.name in actionToolsSubjectToSensitiveCheck) {
            val isSensitive = SensitiveScreenDetector.isSensitiveScreen(
                packageName = context.activePackageName,
                screenText = context.activeScreenText,
                hasPasswordField = context.hasPasswordField
            )
            if (isSensitive) {
                return PolicyDecision.BlockSensitive(
                    tier = RiskTier.BLOCKED_SENSITIVE,
                    reason = "Refused action on sensitive screen (banking/UPI/password/OTP detected)."
                )
            }
        }

        val (targetSummary, exactContent) = tool.describeInvocation(args)

        // 3. Explicit HIGH_APPROVAL tools ALWAYS require owner approval
        if (tool.baseRiskTier == RiskTier.HIGH_APPROVAL) {
            return PolicyDecision.RequireApproval(
                tier = RiskTier.HIGH_APPROVAL,
                targetSummary = targetSummary,
                exactContent = exactContent
            )
        }

        // 4. Escalate tap/tap_node/long_press if target label indicates irreversible/financial action;
        //    keep benign typing (e.g. YouTube search or WhatsApp drafts containing 'send') smooth while gating financial words.
        if (tool.name == "tap" || tool.name == "tap_node" || tool.name == "long_press") {
            val combined = "${args.optString("label")} $targetSummary".lowercase()
            if (highRiskKeywords.any { combined.contains(it) }) {
                return PolicyDecision.RequireApproval(
                    tier = RiskTier.HIGH_APPROVAL,
                    targetSummary = targetSummary,
                    exactContent = exactContent
                )
            }
        } else if (tool.name == "type_text") {
            val typed = args.optString("text").lowercase()
            if (financialTypeKeywords.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(typed) }) {
                return PolicyDecision.RequireApproval(
                    tier = RiskTier.HIGH_APPROVAL,
                    targetSummary = targetSummary,
                    exactContent = exactContent
                )
            }
        }

        // 5. LOW_READ & safe MEDIUM_ACTION proceed automatically
        return PolicyDecision.Allow(tool.baseRiskTier)
    }
}
