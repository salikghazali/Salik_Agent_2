package com.salik.agent

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.tools.GeneratePdfTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DocumentShareUriTest {

    @Test
    fun fileToContentUri_returnsFileProviderContentUri_neverFileScheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = File(context.filesDir, "SalikAgent").apply { mkdirs() }
        val pdfFile = File(dir, "audit_test.pdf").apply { writeBytes(byteArrayOf(0x25, 0x50, 0x44, 0x46)) }

        val uri = GeneratePdfTool.fileToContentUri(context, pdfFile)

        assertEquals("content", uri.scheme)
        assertNotEquals("file", uri.scheme)
        assertEquals("${context.packageName}.fileprovider", uri.authority)
        assertTrue("Expected PDF filename in content URI: $uri", uri.toString().contains("audit_test.pdf"))
    }
}
