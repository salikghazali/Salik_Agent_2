package com.salik.agent

import com.salik.agent.core.agent.ParsedPhoneIntent
import com.salik.agent.core.agent.PhoneIntentParser
import com.salik.agent.core.agent.ResearchPdfPipeline
import com.salik.agent.core.export.DocumentExporter
import com.salik.agent.core.text.MessageFormatter
import com.salik.agent.data.finance.SmsExpenseParser
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.data.localai.ThinkTagParser
import com.salik.agent.data.model.SpeechLanguage
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.remote.ModelFilter
import com.salik.agent.service.live.GeminiTranscribeClient
import com.salik.agent.service.telegram.TelegramBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies all 9 fixes from the Master Fix Prompt:
 * 1. Offline local models default + relaxed RAM guard
 * 2. Telegram / In-App real PDF pipeline & status queries
 * 3. Telegram voice note auto-transcribe & voice reply triggers
 * 4. Smart WhatsApp multi-step intent parsing
 * 5. Live Session duplex rejection & normalization
 * 6. India finance SMS parser & INR grouping
 * 7. Auto-Speak preference default
 * 8. Clean dash-free formatting & safe Telegram HTML
 * 9. Multimodal Gemini audio transcribe JSON with Urdu-first bias
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MasterFixPromptTest {

    @Test
    fun localModelsPreferCompactQwen05bAndRelaxedRamGuard() {
        val recommended = LocalModelCatalog.models.firstOrNull { it.isDefaultRecommended }
        assertEquals("qwen2.5-0.5b-instruct", recommended?.id)
        // Compact 0.5B must fit comfortably even on 1091 MB free RAM devices
        val minRam05b = ThinkTagParser.recommendedMinRamMb(480L)
        assertTrue("Expected <= 600 MB min RAM for compact model, got $minRam05b", minRam05b <= 600L)
        // Heavy Q8 1.5B must not hard-block at 1091 MB free RAM
        val minRam15b = ThinkTagParser.recommendedMinRamMb(1500L)
        assertTrue("Expected <= 1000 MB min RAM for 1.5B model, got $minRam15b", minRam15b <= 1000L)
    }

    @Test
    fun phoneIntentParserHandlesOpenWhatsAppSearchAndSend() {
        val parsed = PhoneIntentParser.parse("Open WhatsApp search papa and send msg salam")
        assertTrue("Expected SendWhatsAppMessage, got $parsed", parsed is ParsedPhoneIntent.SendWhatsAppMessage)
        val wa = parsed as ParsedPhoneIntent.SendWhatsAppMessage
        assertEquals("papa", wa.recipient.lowercase())
        assertEquals("salam", wa.message.lowercase())
    }

    @Test
    fun modelFilterRejectsDuplexAndNormalizesToGeminiLive1() {
        assertFalse(ModelFilter.isLiveModelId("gemini-live-duplex-1"))
        assertFalse(ModelFilter.isLiveModelId("models/gemini-live-duplex-preview"))
        assertEquals("gemini-live-1", ModelFilter.normalizeGeminiLiveModel("gemini-live-duplex-1"))
        assertEquals("gemini-live-1", ModelFilter.normalizeGeminiLiveModel("custom-duplex-test"))
    }

    @Test
    fun messageFormatterStripsDashesDividersAndEscapesTelegramHtml() {
        val dirty = "### Report — India\n---\n**Total**: <₹1,25,000> – Paid\n- Item A"
        val clean = MessageFormatter.cleanPlainText(dirty)
        assertFalse(clean.contains("—"))
        assertFalse(clean.contains("–"))
        assertFalse(clean.contains("---"))
        val plain = MessageFormatter.toPlainReadable(dirty)
        assertFalse(plain.contains("###"))
        assertFalse(plain.contains("**"))

        val html = MessageFormatter.toTelegramHtml(dirty)
        assertTrue(html.contains("&lt;₹1,25,000&gt;"))
        assertTrue(html.contains("<b>Total</b>"))
        assertFalse(html.contains("<₹"))
    }

    @Test
    fun researchPdfPipelineDetectsTriggersAndParsesPdfCardMeta() {
        assertTrue(ResearchPdfPipeline.isPdfRequest("Make a PDF report on AI in India"))
        assertTrue(ResearchPdfPipeline.isPdfRequest("اردو میں رپورٹ کی پی ڈی ایف بناؤ"))
        assertTrue(ResearchPdfPipeline.isPdfRequest("AI पर पीडीएफ बनाओ"))
        val topic = ResearchPdfPipeline.extractTopic("Make a PDF report on Solar Energy in India")
        assertTrue(topic.contains("Solar", ignoreCase = true))

        val encoded = "Done.\n" + ResearchPdfPipeline.encodePdfCard(
            "solar.pdf",
            "Downloads/SalikAgent/solar.pdf",
            "content://media/external/downloads/42"
        )
        val (body, meta) = ResearchPdfPipeline.parsePdfCard(encoded)
        assertEquals("Done.", body)
        assertEquals("solar.pdf", meta?.fileName)
        assertEquals("content://media/external/downloads/42", meta?.uriString)
    }

    @Test
    fun documentExporterDetectsUrduRtlAndDevanagariScripts() {
        assertTrue(DocumentExporter.containsRtlScript("سلام دنیا"))
        assertFalse(DocumentExporter.containsRtlScript("Hello world"))
        assertTrue(DocumentExporter.containsDevanagariScript("नमस्ते भारत"))
        assertFalse(DocumentExporter.containsDevanagariScript("Hello world"))
    }

    @Test
    fun telegramDetectsStatusAndVoiceReplyRequestsAndBuildsWav() {
        assertTrue(TelegramBridge.isStatusQuery("kya hua"))
        assertTrue(TelegramBridge.isStatusQuery("/status"))
        assertTrue(TelegramBridge.isStatusQuery("کیا ہوا"))
        assertTrue(TelegramBridge.wantsVoiceReply("voice mein batao"))
        assertTrue(TelegramBridge.wantsVoiceReply("bol kar batao"))
        assertTrue(TelegramBridge.wantsVoiceReply("آواز میں جواب دو"))

        val wav = TelegramBridge.buildWavBytes(ByteArray(200), 24_000)
        assertEquals('R'.code.toByte(), wav[0])
        assertEquals('I'.code.toByte(), wav[1])
        assertEquals('F'.code.toByte(), wav[2])
        assertEquals('F'.code.toByte(), wav[3])
        assertEquals(244, wav.size)
    }

    @Test
    fun indiaFinanceFormatterUsesIndianGroupingAndBanks() {
        assertEquals("₹1,25,000", SmsExpenseParser.formatInr(125000.0))
        val parsed = SmsExpenseParser.parseMessage(
            id = "tx_1",
            sender = "HDFCBK",
            body = "Rs.1,250.00 debited from a/c XX4321 via UPI to SWIGGY on 31-12-26",
            timestampMs = 1700000000000L
        )
        assertEquals("INR", parsed?.currency)
        assertEquals(1250.0, parsed?.amount ?: 0.0, 0.01)
    }

    @Test
    fun autoSpeakDefaultIsOffAndTranscribeSupportsOggWithUrduFirstBias() {
        assertFalse(UserPreferences().autoSpeakReplies)
        val req = GeminiTranscribeClient.buildBatchTranscribeRequestJson(
            audioBase64 = "T2dnUw==",
            speechLanguage = SpeechLanguage.AUTO,
            mimeType = "audio/ogg"
        )
        val parts = req.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        val prompt = parts.getJSONObject(0).getString("text")
        val inlineData = parts.getJSONObject(1).getJSONObject("inlineData")
        assertEquals("audio/ogg", inlineData.getString("mimeType"))
        assertTrue("Expected Urdu-first bias in AUTO prompt: $prompt", prompt.contains("Urdu", ignoreCase = true))
    }
}
