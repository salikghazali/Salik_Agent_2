package com.salik.agent

import com.salik.agent.core.crypto.EncryptedBackupManager
import com.salik.agent.core.export.DocumentExporter
import com.salik.agent.core.export.ExportFormat
import com.salik.agent.core.network.PrivateNetworkBlocker
import com.salik.agent.data.local.db.WorkspaceRepository
import com.salik.agent.service.live.LiveSetupBuilder
import com.salik.agent.service.telegram.TelegramBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase6To10Test {

    @Test
    fun `live realtime video frame encodes jpeg properly`() {
        val frame = LiveSetupBuilder.buildRealtimeVideoFrame("AAAA")
        val video = frame.getJSONObject("realtimeInput").getJSONObject("video")
        assertEquals("image/jpeg", video.getString("mimeType"))
        assertEquals("AAAA", video.getString("data"))
    }

    @Test
    fun `private network blocker rejects local private and non-http urls`() {
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("https://example.com/page").isSuccess)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://docs.python.org").isSuccess)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://127.0.0.1:8080").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://localhost/admin").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://10.0.0.1/").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://172.16.0.5/").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://192.168.1.1/").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://169.254.169.254/latest/meta-data/").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("http://[::1]/").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("file:///etc/passwd").isFailure)
        assertTrue(PrivateNetworkBlocker.validatePublicHttpUrl("javascript:alert(1)").isFailure)
    }

    @Test
    fun `markdown skill parser extracts frontmatter name description tools and body`() {
        val md = """
            ---
            name: Travel Helper
            description: Helps check flights
            tools: [web_fetch, open_url]
            ---
            Always show source links.
        """.trimIndent()
        val parsed = WorkspaceRepository.parseSkillMarkdown(md, "fallback.md")
        assertEquals("Travel Helper", parsed.name)
        assertEquals("Helps check flights", parsed.description)
        assertEquals(listOf("web_fetch", "open_url"), parsed.allowedTools)
        assertEquals("Always show source links.", parsed.instructions)
    }

    @Test
    fun `encrypted backup round-trips and fails on wrong passphrase`() {
        val secret = """{"memories":[{"content":"Prefers Urdu"}]}"""
        assertTrue(EncryptedBackupManager.encryptBackup(secret, "short").isFailure)

        val envelope = EncryptedBackupManager.encryptBackup(secret, "StrongPass#2026").getOrThrow()
        assertFalse(envelope.contains("Prefers Urdu"))

        val decrypted = EncryptedBackupManager.decryptBackup(envelope, "StrongPass#2026").getOrThrow()
        assertEquals(secret, decrypted)
        assertTrue(EncryptedBackupManager.decryptBackup(envelope, "WrongPass#1234").isFailure)
    }

    @Test
    fun `telegram allowlist accepts only exact owner chat id`() {
        assertTrue(TelegramBridge.isValidOwnerId("123456789"))
        assertFalse(TelegramBridge.isValidOwnerId("abc"))
        assertTrue(TelegramBridge.isAllowedSender("123456789", "123456789"))
        assertFalse(TelegramBridge.isAllowedSender("999999999", "123456789"))
        assertFalse(TelegramBridge.isAllowedSender("123456789", ""))
    }

    @Test
    fun `document exporter creates valid docx xlsx pptx zip structures and html`() {
        val htmlOut = ByteArrayOutputStream()
        DocumentExporter.export(ExportFormat.HTML, "Salik <Title>", "Line 1\nLine 2", htmlOut)
        val html = htmlOut.toString(Charsets.UTF_8.name())
        assertTrue(html.contains("&lt;Title&gt;"))
        assertTrue(html.contains("Line 1"))

        listOf(
            ExportFormat.DOCX to "word/document.xml",
            ExportFormat.XLSX to "xl/worksheets/sheet1.xml",
            ExportFormat.PPTX to "ppt/slides/slide1.xml"
        ).forEach { (fmt, requiredEntry) ->
            val out = ByteArrayOutputStream()
            DocumentExporter.export(fmt, "Title", "Row 1\nRow 2", out)
            val entries = mutableSetOf<String>()
            ZipInputStream(out.toByteArray().inputStream()).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    entries.add(e.name)
                }
            }
            assertTrue("Missing $requiredEntry in ${fmt.label}", requiredEntry in entries)
        }
    }
}
