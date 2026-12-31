package com.salik.agent

import com.salik.agent.core.logging.EncryptedLogExporter
import com.salik.agent.core.logging.TelemetryLogEntry
import com.salik.agent.data.finance.SmsExpenseParser
import com.salik.agent.data.finance.TxCategory
import com.salik.agent.data.finance.TxType
import com.salik.agent.data.model.AgentIntelligenceMode
import com.salik.agent.data.remote.ServiceProviderClient
import com.salik.agent.data.remote.ServicesCatalog
import com.salik.agent.data.remote.SseParser
import com.salik.agent.service.alwayson.AgentHealthSnapshot
import com.salik.agent.ui.chat.ChatViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SalikSuperAgentV3Test {

    @Test
    fun servicesCatalog_hasAll18UniqueProvidersAndLocalNeedsNoKey() {
        assertEquals(18, ServicesCatalog.allProviders.size)
        assertEquals(18, ServicesCatalog.allProviders.map { it.id }.toSet().size)
        val local = ServicesCatalog.findById(ServicesCatalog.ID_LOCAL)
        assertNotNull(local)
        assertFalse(local!!.requiresApiKey)
        val gemini = ServicesCatalog.findById(ServicesCatalog.ID_GEMINI)
        assertEquals("gemini-3.5-flash-lite", gemini?.defaultModelId)
    }

    @Test
    fun smsExpenseParser_parsesIncomeExpenseAndExcludesOtp() {
        val otp = SmsExpenseParser.parseMessage(
            id = "1",
            sender = "HDFC",
            body = "Your OTP verification code is 492018. Do not share INR 0.",
            timestampMs = 1_700_000_000_000L
        )
        assertNull(otp)

        val debit = SmsExpenseParser.parseMessage(
            id = "2",
            sender = "HDFC",
            body = "Rs. 2,450.50 debited via UPI at Swiggy on 31-Dec.",
            timestampMs = 1_700_000_000_000L
        )
        assertNotNull(debit)
        assertEquals(TxType.EXPENSE, debit!!.type)
        assertEquals("INR", debit.currency)
        assertEquals(2450.50, debit.amount, 0.001)
        assertEquals(TxCategory.FOOD, debit.category)

        val credit = SmsExpenseParser.parseMessage(
            id = "3",
            sender = "SBI",
            body = "₹50,000 credited to your A/c via NEFT salary deposit.",
            timestampMs = 1_700_000_000_000L
        )
        assertNotNull(credit)
        assertEquals(TxType.INCOME, credit!!.type)
        assertEquals("INR", credit.currency)
        assertEquals(50000.0, credit.amount, 0.001)

        val summary = SmsExpenseParser.summarize(listOf(debit, credit), skippedOtpCount = 1)
        assertEquals(50000.0, summary.totalIncome, 0.001)
        assertEquals(2450.50, summary.totalExpense, 0.001)
        assertEquals(1, summary.skippedOtpCount)
        assertEquals("₹1,25,000", SmsExpenseParser.formatInr(125000.0))
    }

    @Test
    fun serviceProviderClient_parsesModelsAndAnthropicDelta() {
        val modelsJson = """{"data":[{"id":"deepseek-chat"},{"id":"deepseek-reasoner"},{"id":"deepseek-chat"}]}"""
        assertEquals(
            listOf("deepseek-chat", "deepseek-reasoner"),
            ServiceProviderClient.parseOpenAiModels(modelsJson)
        )
        val deltaJson = """{"type":"content_block_delta","delta":{"type":"text_delta","text":"Hello"}}"""
        assertEquals("Hello", ServiceProviderClient.parseAnthropicDelta(deltaJson))
    }

    @Test
    fun sseParser_detectsGeminiBlockAndFinishReason() {
        assertEquals(
            "Blocked by safety filter (SAFETY).",
            SseParser.parseGeminiEmptyReason("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        )
        assertEquals(
            "Response stopped early (MAX_TOKENS).",
            SseParser.parseGeminiEmptyReason("""{"candidates":[{"finishReason":"MAX_TOKENS"}]}""")
        )
    }

    @Test
    fun encryptedLogExporter_redactsSecretsAndOtps() {
        val plain = EncryptedLogExporter.buildSanitizedPlainJson(
            activeModel = "gemini-3.5-flash-lite",
            toolCount = 31,
            health = AgentHealthSnapshot(serviceAlive = true, lastJobSummary = "OK"),
            entries = listOf(
                TelemetryLogEntry(
                    timestampMs = 123L,
                    level = "INFO",
                    component = "Test",
                    message = "Key AIzaSySECRET12345678901234567890 and OTP is 987654"
                )
            )
        )
        assertFalse(plain.contains("AIzaSySECRET12345678901234567890"))
        assertFalse(plain.contains("987654"))
        assertTrue(plain.contains("gemini-3.5-flash-lite"))
    }

    @Test
    fun resolveEffectiveMode_autoRoutesFastThinkingAndResearch() {
        assertEquals(
            AgentIntelligenceMode.FAST,
            ChatViewModel.resolveEffectiveMode("hi", AgentIntelligenceMode.AUTO)
        )
        assertEquals(
            AgentIntelligenceMode.DEEP_RESEARCH,
            ChatViewModel.resolveEffectiveMode("research latest Android 16 release news", AgentIntelligenceMode.AUTO)
        )
        assertEquals(
            AgentIntelligenceMode.THINKING,
            ChatViewModel.resolveEffectiveMode("debug and solve this Kotlin architecture problem step by step", AgentIntelligenceMode.AUTO)
        )
        assertEquals(
            AgentIntelligenceMode.FAST,
            ChatViewModel.resolveEffectiveMode("research everything", AgentIntelligenceMode.FAST)
        )
    }
}
