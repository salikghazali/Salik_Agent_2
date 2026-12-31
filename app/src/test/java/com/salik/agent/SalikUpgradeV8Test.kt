package com.salik.agent

import com.salik.agent.core.crypto.KeyMasker
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.localai.LocalLlmClient
import com.salik.agent.data.localai.LocalModelCatalog
import com.salik.agent.service.telegram.ApprovalTokenManager
import com.salik.agent.service.telegram.TelegramApi
import com.salik.agent.service.telegram.TelegramBridge
import org.json.JSONObject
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
class SalikUpgradeV8Test {

    @Test
    fun buildConfigKeyCheck_rejectsPlaceholdersAndAcceptsRealLookingKey() {
        assertFalse(KeyVaultRepository.isUsableBuildConfigKey(""))
        assertFalse(KeyVaultRepository.isUsableBuildConfigKey("MY_GEMINI_API_KEY"))
        assertFalse(KeyVaultRepository.isUsableBuildConfigKey("MY_GEMINI_API_KEY_DEFAULT_VALUE"))
        assertFalse(KeyVaultRepository.isUsableBuildConfigKey("short"))
        assertTrue(KeyVaultRepository.isUsableBuildConfigKey("AIzaSyDUMMY1234567890abcdef"))
    }

    @Test
    fun keyMasker_redactsOtpCodesInEnglishAndUrdu() {
        val en = KeyMasker.redactOtpCodes("Your verification code is 482910 for login")
        assertFalse(en.contains("482910"))
        assertTrue(en.contains("[OTP_REDACTED]"))

        val ur = KeyMasker.redactOtpCodes("آپ کا او ٹی پی 901234 ہے")
        assertFalse(ur.contains("901234"))
        assertTrue(ur.contains("[OTP_REDACTED]"))
    }

    @Test
    fun localModelCatalog_containsFreeModelsAndDetectsPrefix() {
        assertTrue(LocalModelCatalog.models.size >= 5)
        assertTrue(LocalModelCatalog.models.any { it.id == "qwen2.5-1.5b-instruct" && it.isDefaultRecommended })
        assertTrue(LocalModelCatalog.isLocalModelKey("local:gemma-3-1b-it"))
        assertFalse(LocalModelCatalog.isLocalModelKey("gemini-2.5-flash"))
        assertTrue(LocalModelCatalog.cloudFreePresets.size >= 3)
    }

    @Test
    fun localLlmClient_handlesOfflineMathAndMultilingualStatus() {
        val client = LocalLlmClient(context = null, modelDownloader = null)
        assertEquals("120", client.evalSimpleMath("24 * 5"))
        assertEquals("350", client.evalSimpleMath("100 + 250"))
        val urduReply = client.buildOfflineReply("بیٹری کتنی ہے؟", "local:qwen2.5-1.5b-instruct")
        assertTrue(urduReply.contains("آف لائن"))
    }

    @Test
    fun approvalTokenManager_enforcesSingleUseAnd120sExpiry() {
        var fakeNow = 10_000L
        val mgr = ApprovalTokenManager(ttlMs = 120_000L, clockMs = { fakeNow })

        val issued = mgr.issue("appr-1", "phone_dial +92...")
        assertEquals(1, mgr.pendingCount())
        val first = mgr.consume(issued.token)
        assertNotNull(first)
        // Replay must return null
        assertNull(mgr.consume(issued.token))

        val expiring = mgr.issue("appr-2", "sms_send")
        fakeNow += 121_000L
        assertNull(mgr.consume(expiring.token))
    }

    @Test
    fun telegramApi_escapesHtmlAndChunksLongMessages() {
        val escaped = TelegramApi.escapeHtml("<b>a & b > c</b>")
        assertEquals("&lt;b&gt;a &amp; b &gt; c&lt;/b&gt;", escaped)

        val longText = (1..250).joinToString("\n") { "Line $it: Salik Agent Aurora Pro test message." }
        val chunks = TelegramApi.splitLongMessage(longText, maxLen = 3900)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= 3900 })
    }

    @Test
    fun telegramBridge_blocksGroupChatsDuringPairingAndDetectsRemoteKeywords() {
        val groupUpdate = JSONObject()
            .put(
                "message",
                JSONObject()
                    .put("chat", JSONObject().put("id", -10012345L).put("type", "supergroup"))
                    .put("text", "/start")
            )
        assertNull(TelegramBridge.extractPairingChatId(groupUpdate))

        val privateUpdate = JSONObject()
            .put(
                "message",
                JSONObject()
                    .put("chat", JSONObject().put("id", 987654321L).put("type", "private"))
                    .put("text", "/start")
            )
        assertEquals("987654321", TelegramBridge.extractPairingChatId(privateUpdate))

        assertTrue(TelegramBridge.isRemoteControlRequest("check battery status"))
        assertTrue(TelegramBridge.isRemoteControlRequest("بیٹری چیک کریں"))
        assertFalse(TelegramBridge.isRemoteControlRequest("write a short poem about Lahore"))
    }
}
