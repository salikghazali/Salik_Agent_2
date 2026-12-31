package com.salik.agent.core.agent.tools

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.core.export.DocumentExporter
import com.salik.agent.core.export.ExportFormat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Pure JVM-safe ZIP inspection helper with Zip-Slip path sanitization
 * and entry size limits so malformed archives can never exhaust memory.
 */
object ZipInspector {
    private const val MAX_ENTRIES = 60
    private const val MAX_TEXT_PER_ENTRY = 4_000
    private const val MAX_TOTAL_TEXT = 16_000

    private val TEXT_EXTENSIONS = setOf("txt", "md", "csv", "json", "xml", "html", "htm", "log", "yaml", "yml", "ini", "kt", "java", "py", "js", "ts")

    data class ZipEntryInfo(
        val safeName: String,
        val sizeBytes: Long,
        val textPreview: String?
    )

    data class ZipInspectionResult(
        val entryCount: Int,
        val entries: List<ZipEntryInfo>,
        val extractedCombinedText: String
    )

    fun isSafeZipEntryName(name: String): Boolean {
        val cleaned = name.replace('\\', '/')
        if (cleaned.startsWith("/")) return false
        if (cleaned.split('/').any { it == ".." }) return false
        return cleaned.isNotBlank()
    }

    fun inspect(inputStream: InputStream): ZipInspectionResult {
        val entries = mutableListOf<ZipEntryInfo>()
        val combined = StringBuilder()
        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && entries.size < MAX_ENTRIES) {
                val rawName = entry.name.orEmpty()
                if (!entry.isDirectory && isSafeZipEntryName(rawName)) {
                    val ext = rawName.substringAfterLast('.', "").lowercase()
                    val isText = ext in TEXT_EXTENSIONS
                    val buffer = ByteArray(2048)
                    val out = if (isText) ByteArrayOutputStream() else null
                    var totalBytes = 0L
                    while (true) {
                        val read = zis.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (out != null && out.size() < MAX_TEXT_PER_ENTRY) {
                            val remain = MAX_TEXT_PER_ENTRY - out.size()
                            out.write(buffer, 0, read.coerceAtMost(remain))
                        }
                        if (totalBytes > 5_000_000L) break // safety guard
                    }
                    val preview = out?.toString(Charsets.UTF_8.name())?.trim()?.takeIf { it.isNotEmpty() }
                    entries.add(ZipEntryInfo(rawName, totalBytes, preview))
                    if (preview != null && combined.length < MAX_TOTAL_TEXT) {
                        combined.append("--- ").append(rawName).append(" ---\n")
                            .append(preview.take(MAX_TOTAL_TEXT - combined.length))
                            .append("\n\n")
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return ZipInspectionResult(
            entryCount = entries.size,
            entries = entries,
            extractedCombinedText = combined.toString().trim()
        )
    }
}

class InspectZipTool(private val context: Context) : AgentTool {
    override val name = "inspect_zip"
    override val description = "Open a ZIP archive (content:// URI or local file path), list all safe entries, and extract readable text content."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("source", JSONObject().put("type", "STRING").put("description", "content:// URI or local path to a .zip file"))
        )
        .put("required", JSONArray().put("source"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val source = args.optString("source").trim()
        if (source.isEmpty()) return ToolResult(false, false, "Parameter 'source' is required.")
        return runCatching {
            val stream = openSourceStream(this.context, source)
                ?: return@runCatching ToolResult(false, false, "Unable to open ZIP source: $source")
            val result = stream.use { ZipInspector.inspect(it) }
            val listing = result.entries.joinToString("\n") { "• ${it.safeName} (${it.sizeBytes} bytes)" }
            val output = buildString {
                append("ZIP inspected: ${result.entryCount} file(s) found.\n")
                append(listing)
                if (result.extractedCombinedText.isNotBlank()) {
                    append("\n\nExtracted text:\n")
                    append(result.extractedCombinedText)
                }
            }
            ToolResult(
                success = true,
                verifiedEvidence = true,
                outputText = output,
                targetSummary = "zip (${result.entryCount} files)",
                dataIsUntrusted = true
            )
        }.getOrElse { err ->
            ToolResult(false, false, "Failed to inspect ZIP: ${err.message}")
        }
    }
}

class ExtractFileTextTool(private val context: Context) : AgentTool {
    override val name = "extract_file_text"
    override val description = "Extract readable text from a TXT, CSV, JSON, XML, MD, or ZIP file URI/path."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject().put("source", JSONObject().put("type", "STRING").put("description", "content:// URI or local file path"))
        )
        .put("required", JSONArray().put("source"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val source = args.optString("source").trim()
        if (source.isEmpty()) return ToolResult(false, false, "Parameter 'source' is required.")
        return runCatching {
            val stream = openSourceStream(this.context, source)
                ?: return@runCatching ToolResult(false, false, "Cannot open file: $source")
            val text = if (source.endsWith(".zip", ignoreCase = true)) {
                stream.use { ZipInspector.inspect(it).extractedCombinedText }
            } else {
                stream.bufferedReader(Charsets.UTF_8).use { it.readText().take(12_000) }
            }
            ToolResult(
                success = true,
                verifiedEvidence = text.isNotBlank(),
                outputText = text.ifBlank { "(File contains no readable UTF-8 text.)" },
                targetSummary = source.substringAfterLast('/'),
                dataIsUntrusted = true
            )
        }.getOrElse { err ->
            ToolResult(false, false, "Failed to read file: ${err.message}")
        }
    }
}

class GeneratePdfTool(private val context: Context) : AgentTool {
    override val name = "generate_pdf"
    override val description = "Generate a clean downloadable PDF document using Android PdfDocument and save it to Downloads/SalikAgent."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("title", JSONObject().put("type", "STRING").put("description", "PDF title"))
                .put("content", JSONObject().put("type", "STRING").put("description", "Full body text for the PDF"))
                .put("filename", JSONObject().put("type", "STRING").put("description", "Optional base filename without .pdf"))
        )
        .put("required", JSONArray().put("title").put("content"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val title = args.optString("title").trim().ifEmpty { "Salik Document" }
        val content = args.optString("content").trim()
        if (content.isEmpty()) return ToolResult(false, false, "Parameter 'content' is required.")
        val rawName = args.optString("filename").trim().ifEmpty { title }
        val safeFileName = rawName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .take(48)
            .ifEmpty { "salik_export_${System.currentTimeMillis()}" } + ".pdf"

        return runCatching {
            val saved = savePdfToDownloads(this.context, safeFileName, title, content)
            ToolResult(
                success = true,
                verifiedEvidence = true,
                outputText = "PDF created and verified: $safeFileName (${saved.sizeBytes} bytes) saved to ${saved.location}.",
                targetSummary = safeFileName
            )
        }.getOrElse { err ->
            ToolResult(false, false, "PDF generation failed: ${err.message}")
        }
    }

    companion object {
        data class SavedPdfResult(
            val fileName: String,
            val location: String,
            val sizeBytes: Long,
            val uriString: String?,
            val pdfBytes: ByteArray = ByteArray(0)
        )

        fun resolveTypefaceForText(context: Context, text: String): android.graphics.Typeface? = runCatching {
            val fontRes = when {
                DocumentExporter.containsRtlScript(text) -> com.salik.agent.R.font.jameel_noori_nastaleeq
                DocumentExporter.containsDevanagariScript(text) -> com.salik.agent.R.font.noto_sans_devanagari
                else -> null
            }
            fontRes?.let { androidx.core.content.res.ResourcesCompat.getFont(context, it) }
        }.getOrNull()

        fun savePdfToDownloads(
            context: Context,
            fileName: String,
            title: String,
            body: String
        ): SavedPdfResult {
            val bytesOut = ByteArrayOutputStream()
            val typeface = resolveTypefaceForText(context, "$title\n$body")
            DocumentExporter.export(ExportFormat.PDF, title, body, bytesOut, typeface = typeface)
            val pdfBytes = bytesOut.toByteArray()

            // API 29+ scoped MediaStore Downloads (zero storage permission needed!)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SalikAgent")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = runCatching { resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull()
                if (uri != null) {
                    val wrote = runCatching {
                        resolver.openOutputStream(uri)?.use { it.write(pdfBytes) }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        true
                    }.getOrDefault(false)
                    if (wrote) {
                        return SavedPdfResult(
                            fileName = fileName,
                            location = "Downloads/SalikAgent/$fileName",
                            sizeBytes = pdfBytes.size.toLong(),
                            uriString = uri.toString(),
                            pdfBytes = pdfBytes
                        )
                    }
                }
            }

            // Fallback: app-specific external/internal files dir
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "SalikAgent")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, fileName)
            FileOutputStream(file).use { it.write(pdfBytes) }
            return SavedPdfResult(
                fileName = fileName,
                location = file.absolutePath,
                sizeBytes = pdfBytes.size.toLong(),
                uriString = fileToContentUri(context, file).toString(),
                pdfBytes = pdfBytes
            )
        }

        fun fileToContentUri(context: Context, file: File): Uri {
            val authority = "${context.packageName}.fileprovider"
            return FileProvider.getUriForFile(context, authority, file)
        }
    }
}

private fun openSourceStream(context: Context, source: String): InputStream? {
    return if (source.startsWith("content://") || source.startsWith("file://")) {
        context.contentResolver.openInputStream(Uri.parse(source))
    } else {
        val file = File(source)
        if (file.exists() && file.canRead()) FileInputStream(file) else null
    }
}
