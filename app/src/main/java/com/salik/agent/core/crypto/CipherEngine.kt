package com.salik.agent.core.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Abstraction for encrypting/decrypting owner API keys at rest.
 * Production uses [AndroidKeystoreCipherEngine] exclusively.
 */
interface CipherEngine {
    val providerLabel: String
    fun encrypt(plainText: String): String
    fun decrypt(encodedPayload: String): String
}

/**
 * Hardware/OS-backed Android Keystore AES-256-GCM encryption engine.
 * The master key never leaves AndroidKeyStore and is never logged or exported.
 */
class AndroidKeystoreCipherEngine(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : CipherEngine {

    override val providerLabel: String = "Android Keystore · AES-256-GCM"

    override fun encrypt(plainText: String): String {
        return AesGcmCrypto.encrypt(plainText, getOrCreateSecretKey())
    }

    override fun decrypt(encodedPayload: String): String {
        return AesGcmCrypto.decrypt(encodedPayload, getOrCreateSecretKey())
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "salik_agent_master_key_v1"
    }
}
