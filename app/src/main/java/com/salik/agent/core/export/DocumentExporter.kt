package com.salik.agent.core.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    PDF("pdf", "application/pdf", "PDF"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "XLSX"),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "PPTX"),
    HTML("html", "text/html", "HTML")
}

/**
 * Generates real, standards-compliant PDF, HTML, DOCX, XLSX, and PPTX documents
 * using Android PdfDocument and pure Kotlin OpenXML ZIP packaging (zero extra bloat).
 */
object DocumentExporter {

    fun export(
        format: ExportFormat,
        title: String,
        body: String,
        outputStream: OutputStream
    ) {
        when (format) {
            ExportFormat.PDF -> writePdf(title, body, outputStream)
            ExportFormat.HTML -> writeHtml(title, body, outputStream)
            ExportFormat.DOCX -> writeDocx(title, body, outputStream)
            ExportFormat.XLSX -> writeXlsx(title, body, outputStream)
            ExportFormat.PPTX -> writePptx(title, body, outputStream)
        }
    }

    private fun writePdf(title: String, body: String, out: OutputStream) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val titlePaint = Paint().apply { color = Color.BLACK; textSize = 18f; isFakeBoldText = true; isAntiAlias = true }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f; isAntiAlias = true }

        val lines = wrapLines(body, maxChars = 78)
        var pageNum = 1
        var lineIdx = 0
        while (lineIdx < lines.size || pageNum == 1) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            val canvas = page.canvas
            var y = 60f
            if (pageNum == 1) {
                canvas.drawText(title.take(64), margin, y, titlePaint)
                y += 30f
            }
            while (lineIdx < lines.size && y < pageHeight - 50f) {
                canvas.drawText(lines[lineIdx], margin, y, bodyPaint)
                y += 16f
                lineIdx++
            }
            doc.finishPage(page)
            pageNum++
            if (lineIdx >= lines.size) break
        }
        doc.writeTo(out)
        doc.close()
    }

    private fun writeHtml(title: String, body: String, out: OutputStream) {
        val safeTitle = escXml(title)
        val safeBody = escXml(body).replace("\n", "<br/>\n")
        val html = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>$safeTitle</title>
              <style>body{font-family:system-ui,sans-serif;max-width:760px;margin:2rem auto;padding:0 1rem;line-height:1.6;color:#111}h1{border-bottom:1px solid #ddd;padding-bottom:.4rem}</style>
            </head>
            <body><h1>$safeTitle</h1><div>$safeBody</div></body>
            </html>
        """.trimIndent()
        out.write(html.toByteArray(Charsets.UTF_8))
    }

    private fun writeDocx(title: String, body: String, out: OutputStream) {
        val paragraphs = buildString {
            append("""<w:p><w:r><w:rPr><w:b/><w:sz w:val="32"/></w:rPr><w:t>${escXml(title)}</w:t></w:r></w:p>""")
            body.lines().forEach { line ->
                append("""<w:p><w:r><w:t xml:space="preserve">${escXml(line)}</w:t></w:r></w:p>""")
            }
        }
        val entries = mapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            "word/document.xml" to """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$paragraphs<w:sectPr/></w:body></w:document>"""
        )
        writeZip(out, entries)
    }

    private fun writeXlsx(title: String, body: String, out: OutputStream) {
        val rows = buildString {
            append("""<row r="1"><c r="A1" t="inlineStr"><is><t>${escXml(title)}</t></is></c></row>""")
            body.lines().forEachIndexed { idx, line ->
                val rowNum = idx + 2
                append("""<row r="$rowNum"><c r="A$rowNum" t="inlineStr"><is><t>${escXml(line)}</t></is></c></row>""")
            }
        }
        val entries = mapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            "xl/workbook.xml" to """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Salik" sheetId="1" r:id="rId1"/></sheets></workbook>""",
            "xl/_rels/workbook.xml.rels" to """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""",
            "xl/worksheets/sheet1.xml" to """<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rows</sheetData></worksheet>"""
        )
        writeZip(out, entries)
    }

    private fun writePptx(title: String, body: String, out: OutputStream) {
        val textRuns = body.lines().take(12).joinToString("") {
            """<a:p><a:r><a:rPr lang="en-US" sz="1800"/><a:t>${escXml(it)}</a:t></a:r></a:p>"""
        }
        val entries = mapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/><Override PartName="/ppt/slides/slide1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/></Relationships>""",
            "ppt/presentation.xml" to """<?xml version="1.0" encoding="UTF-8"?><p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst><p:sldSz cx="9144000" cy="6858000"/></p:presentation>""",
            "ppt/_rels/presentation.xml.rels" to """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/></Relationships>""",
            "ppt/slides/slide1.xml" to """<?xml version="1.0" encoding="UTF-8"?><p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:txBody><a:bodyPr/><a:p><a:r><a:rPr lang="en-US" sz="2800" b="1"/><a:t>${escXml(title)}</a:t></a:r></a:p>$textRuns</p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
        )
        writeZip(out, entries)
    }

    private fun writeZip(out: OutputStream, entries: Map<String, String>) {
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    private fun wrapLines(text: String, maxChars: Int): List<String> {
        val result = mutableListOf<String>()
        text.lines().forEach { line ->
            if (line.length <= maxChars) {
                result.add(line)
            } else {
                var rest = line
                while (rest.length > maxChars) {
                    val split = rest.lastIndexOf(' ', maxChars).takeIf { it > 0 } ?: maxChars
                    result.add(rest.substring(0, split))
                    rest = rest.substring(split).trimStart()
                }
                if (rest.isNotEmpty()) result.add(rest)
            }
        }
        return result
    }

    private fun escXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
