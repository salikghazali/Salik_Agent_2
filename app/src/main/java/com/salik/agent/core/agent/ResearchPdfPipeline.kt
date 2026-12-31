package com.salik.agent.core.agent

import android.content.Context
import com.salik.agent.core.agent.tools.GeneratePdfTool
import com.salik.agent.core.agent.tools.WebSearchTool
import com.salik.agent.core.export.DocumentExporter
import com.salik.agent.core.text.MessageFormatter
import com.salik.agent.data.remote.ChatTurn
import com.salik.agent.data.remote.LlmFailoverRouter
import com.salik.agent.data.remote.LlmStreamEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

data class PdfPipelineResult(
    val title: String,
    val fileName: String,
    val location: String,
    val uriString: String?,
    val pdfBytes: ByteArray,
    val summary: String,
    val sizeBytes: Long
)

/**
 * Shared real 3-step Research -> Draft -> RTL-safe PDF pipeline used by both
 * In-App Chat and Telegram Bridge so PDF requests execute immediately with zero empty promises.
 */
class ResearchPdfPipeline(
    private val context: Context,
    private val webSearchTool: WebSearchTool = WebSearchTool(),
    private val failoverRouter: LlmFailoverRouter? = null
) {

    suspend fun run(
        userRequest: String,
        onProgress: suspend (step: Int, total: Int, detail: String) -> Unit = { _, _, _ -> }
    ): PdfPipelineResult {
        val ctx = currentCoroutineContext()
        ctx.ensureActive()

        val topic = extractTopic(userRequest)
        val safeBaseName = topic
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(40)
            .ifEmpty { "salik_report_${System.currentTimeMillis() % 100_000}" }
        val fileName = "$safeBaseName.pdf"

        // Step 1/3: Live web research via DuckDuckGo (gracefully tolerates offline)
        onProgress(1, 3, "Researching \"$topic\" on the web...")
        val researchNotes = runCatching {
            val res = webSearchTool.execute(
                JSONObject().put("query", topic).put("max_results", 5),
                ToolExecutionContext(taskId = "pdf_pipeline")
            )
            if (res.success && res.outputText.isNotBlank()) {
                res.outputText.take(3_500)
            } else {
                ""
            }
        }.getOrDefault("")
        ctx.ensureActive()

        // Step 2/3: Draft structured report in the user's exact requested language & script
        onProgress(2, 3, "Drafting structured report in your requested language...")
        val draftedBody = draftReportBody(userRequest, topic, researchNotes)
        val cleanBody = MessageFormatter.cleanPlainText(draftedBody)
        ctx.ensureActive()

        // Step 3/3: Render real RTL-safe PDF with bundled Urdu/Devanagari fonts
        onProgress(3, 3, "Generating PDF document ($fileName)...")
        val reportTitle = buildReportTitle(topic, cleanBody)
        val saved = GeneratePdfTool.savePdfToDownloads(
            context = context,
            fileName = fileName,
            title = reportTitle,
            body = cleanBody
        )
        ctx.ensureActive()

        val summary = cleanBody.lines().filter { it.isNotBlank() }.take(3).joinToString(" ").take(260)
        return PdfPipelineResult(
            title = reportTitle,
            fileName = saved.fileName,
            location = saved.location,
            uriString = saved.uriString,
            pdfBytes = saved.pdfBytes,
            summary = summary.ifBlank { "PDF report ready: ${saved.fileName}" },
            sizeBytes = saved.sizeBytes
        )
    }

    private suspend fun draftReportBody(
        userRequest: String,
        topic: String,
        researchNotes: String
    ): String {
        val router = failoverRouter
        if (router != null) {
            val system = buildString {
                append("You are Salik Agent drafting a polished, factual report that will be saved directly as a PDF. ")
                append("STRICT LANGUAGE RULE: Mirror the exact language and script requested by the user ")
                append("(if they ask in Urdu script or ask 'in Urdu', write strictly in Urdu Nastaleeq script; ")
                append("if Roman Urdu, write in Roman Urdu; if Hindi Devanagari, write in Hindi; if English, write in English). ")
                append("Do NOT use markdown hashtags (#), em dashes, en dashes, or horizontal divider lines (---). ")
                append("Use clean short headings, concise paragraphs, and simple bullet points starting with '• '.")
            }
            val userPrompt = buildString {
                append("Request: ").append(userRequest).append("\n")
                append("Topic: ").append(topic).append("\n")
                if (researchNotes.isNotBlank()) {
                    append("\nVerified web research snippets (cite relevant sources cleanly at the bottom):\n")
                    append(researchNotes)
                } else {
                    append("\nWeb search returned no snippets (possibly offline). Draft a helpful, accurate overview from your knowledge.")
                }
            }
            val sb = StringBuilder()
            val streamed = runCatching {
                router.streamChat(
                    systemInstruction = system,
                    history = listOf(ChatTurn(role = "user", text = userPrompt))
                ).collect { ev ->
                    if (ev is LlmStreamEvent.Delta) sb.append(ev.text)
                }
                sb.toString().trim()
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }.getOrDefault("")
            if (streamed.isNotBlank()) return streamed
        }

        // Offline / fallback structured report built directly from research snippets
        return buildString {
            append("Report: ").append(topic).append("\n\n")
            if (researchNotes.isNotBlank()) {
                val stripped = researchNotes
                    .replace(Regex("(?s)<untrusted_data[^>]*>"), "")
                    .replace("</untrusted_data>", "")
                    .trim()
                append("Key Findings:\n\n")
                append(stripped)
            } else {
                append("Overview:\n")
                append("This PDF summarizes the request: ").append(userRequest).append("\n")
                append("Connect an online AI provider or internet access to include live web citations.")
            }
        }
    }

    companion object {
        const val PDF_CARD_PREFIX = "[PDF_CARD:"

        private val PDF_TRIGGERS = listOf(
            "pdf", "report bana", "report bna", "report create", "make a report", "generate report",
            "پی ڈی ایف", "رپورٹ", "पीडीएफ", "रिपोर्ट"
        )

        fun isPdfRequest(rawText: String): Boolean {
            val lower = rawText.lowercase()
            return PDF_TRIGGERS.any { lower.contains(it) }
        }

        fun extractTopic(rawText: String): String {
            val cleaned = rawText
                .replace(
                    Regex("(?i)\\b(please|pls|banao|bana|bna|do|karo|create|make|generate|write|send|give|me|a|an|the|pdf|report|file|document|of|on|about|in|urdu|hindi|english|roman|ka|ki|ke|par|pe|mein|me|for)\\b"),
                    " "
                )
                .replace(Regex("(پی ڈی ایف|رپورٹ|بناؤ|بنائیں|بھیجیں|دیں|اردو|ہندی|انگریزی|میں|پر|کی|کا)"), " ")
                .replace(Regex("(पीडीएफ|रिपोर्ट|बनाओ|बनाएँ|भेजो|हिंदी|उर्दू|अंग्रेजी|में|पर|की|का)"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trim('.', '?', '!', ',', ':', ';', '"', '\'')
            return cleaned.take(70).ifBlank { "Salik Summary Report" }
        }

        private fun buildReportTitle(topic: String, body: String): String {
            val firstHeading = body.lines().firstOrNull { it.isNotBlank() && it.length in 4..64 }
            return if (firstHeading != null && DocumentExporter.containsRtlScript(firstHeading)) {
                firstHeading
            } else {
                topic.replaceFirstChar { it.uppercaseChar() }
            }
        }

        fun encodePdfCard(fileName: String, location: String, uriString: String?): String {
            val safeName = fileName.replace("|", "_").replace("]", "")
            val safeLoc = location.replace("|", "_").replace("]", "")
            val safeUri = uriString.orEmpty().replace("|", "_").replace("]", "")
            return "$PDF_CARD_PREFIX$safeName|$safeLoc|$safeUri]"
        }

        data class PdfCardMeta(val fileName: String, val location: String, val uriString: String)

        fun parsePdfCard(content: String): Pair<String, PdfCardMeta?> {
            val idx = content.indexOf(PDF_CARD_PREFIX)
            if (idx == -1) return content to null
            val end = content.indexOf(']', startIndex = idx)
            if (end == -1) return content to null
            val raw = content.substring(idx + PDF_CARD_PREFIX.length, end)
            val parts = raw.split('|')
            if (parts.size < 2) return content to null
            val meta = PdfCardMeta(
                fileName = parts[0],
                location = parts[1],
                uriString = parts.getOrNull(2).orEmpty()
            )
            val stripped = (content.substring(0, idx) + content.substring(end + 1)).trim()
            return stripped to meta
        }
    }
}
