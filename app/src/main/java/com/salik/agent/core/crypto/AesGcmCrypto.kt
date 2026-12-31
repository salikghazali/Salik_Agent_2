package com.salik.agent.core.crypto

import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Pure AES-256-GCM encryption helper used by [AndroidKeystoreCipherEngine]
 * and unit tests. Stores payload as Base64(12-byte IV || ciphertext || 16-byte GCM tag).
 */
object AesGcmCrypto {
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128

    fun encrypt(plainText: String, secretKey: SecretKey): String {
        require(plainText.isNotEmpty()) { "Secret value must not be empty" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        require(iv != null && iv.size == IV_LENGTH_BYTES) {
            "Cipher did not generate a 12-byte GCM IV"
        }
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val packed = ByteBuffer.allocate(iv.size + cipherBytes.size)
            .put(iv)
            .put(cipherBytes)
            .array()
        return Base64.getEncoder().encodeToString(packed)
    }

    fun decrypt(encodedPayload: String, secretKey: SecretKey): String {
        require(encodedPayload.isNotBlank()) { "Encrypted payload is empty" }
        val packed = Base64.getDecoder().decode(encodedPayload)
        val minLength = IV_LENGTH_BYTES + (TAG_LENGTH_BITS / 8)
        require(packed.size > minLength) { "Encrypted payload is truncated or invalid" }
        val iv = packed.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherBytes = packed.copyOfRange(IV_LENGTH_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, StandardCharsets.UTF_8)
    }
}
