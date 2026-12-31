package com.salik.agent

import com.salik.agent.core.crypto.AesGcmCrypto
import com.salik.agent.core.crypto.KeyMasker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class AesGcmCryptoAndMaskerTest {

    private fun generateTestKey(): SecretKey {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256)
        return generator.generateKey()
    }

    @Test
    fun `encrypt and decrypt round trip returns exact secret`() {
        val key = generateTestKey()
        val secret = "AIzaSyTestFakeValueForRoundTripCheck_999"

        val encrypted = AesGcmCrypto.encrypt(secret, key)
        assertFalse(encrypted.contains(secret))

        val decrypted = AesGcmCrypto.decrypt(encrypted, key)
        assertEquals(secret, decrypted)
    }

    @Test
    fun `encrypt produces unique ciphertext per invocation due to random IV`() {
        val key = generateTestKey()
        val secret = "AIzaSySameInputEveryTime_12345678"

        val first = AesGcmCrypto.encrypt(secret, key)
        val second = AesGcmCrypto.encrypt(secret, key)

        assertNotEquals(first, second)
        assertEquals(secret, AesGcmCrypto.decrypt(first, key))
        assertEquals(secret, AesGcmCrypto.decrypt(second, key))
    }

    @Test
    fun `tampered ciphertext is rejected by GCM authentication tag`() {
        val key = generateTestKey()
        val encrypted = AesGcmCrypto.encrypt("AIzaSyTamperCheckSecret_123456", key)
        val raw = Base64.getDecoder().decode(encrypted)
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = Base64.getEncoder().encodeToString(raw)

        try {
            AesGcmCrypto.decrypt(tampered, key)
            fail("Expected AEADBadTagException for tampered ciphertext")
        } catch (_: AEADBadTagException) {
            // Expected
        }
    }

    @Test
    fun `mask hides middle characters safely`() {
        assertEquals("AIza••••6789", KeyMasker.mask("AIzaSyExampleKey123456789"))
        assertEquals("••••", KeyMasker.mask("short"))
    }

    @Test
    fun `redactSecrets removes gemini bearer and sk secrets`() {
        val input = "key=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz header=Bearer eyJhbGciOiJIUzI1NiJ9.token openai=sk-1234567890abcdefghijklmnop"
        val redacted = KeyMasker.redactSecrets(input)

        assertFalse(redacted.contains("AIzaSyAbCd"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("sk-1234567890"))
        assertTrue(redacted.contains("AIza[REDACTED]"))
        assertTrue(redacted.contains("Bearer [REDACTED]"))
        assertTrue(redacted.contains("sk-[REDACTED]"))
    }
}
