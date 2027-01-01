package com.salik.agent.domain.security

import android.util.Base64
import com.salik.agent.core.network.PrivateNetworkBlocker
import java.io.File
import java.net.InetAddress
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecurityGuards {

    private val blockedPrefixes = listOf(
        "127.", "10.", "192.168.", "169.254.", "0.", "100.64.", "::1", "fc", "fd", "fe80"
    )

    /**
     * DNS rebinding & SSRF guard checking all resolved addresses against private/loopback/link-local ranges.
     */
    fun isSafeUrlHost(
        host: String,
        resolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) }
    ): Boolean {
        val trimmed = host.trim().lowercase()
        if (trimmed.isEmpty()) return false
        if (trimmed == "localhost" || trimmed.endsWith(".localhost") || trimmed.endsWith(".local")) return false
        val addresses = runCatching { resolver(trimmed) }.getOrNull() ?: return false
        if (addresses.isEmpty()) return false
        return addresses.none { addr ->
            val ip = addr.hostAddress?.lowercase() ?: return@none true
            blockedPrefixes.any { ip.startsWith(it) } ||
                addr.isLoopbackAddress ||
                addr.isSiteLocalAddress ||
                addr.isLinkLocalAddress ||
                addr.isAnyLocalAddress ||
                PrivateNetworkBlocker.isBlockedAddress(addr)
        }
    }

    /**
     * Safe ZIP / workspace path resolution guarding against Zip Slip & path traversal.
     */
    fun safeResolveInsideWorkspace(workspaceRoot: File, entryName: String): File {
        require(!entryName.contains('\u0000')) { "Null byte detected in path" }
        val clean = entryName.replace("\\", "/")
        require(!clean.contains("..") && !clean.startsWith("/")) { "Path traversal detected" }
        val target = File(workspaceRoot, clean).canonicalFile
        val rootCanonical = workspaceRoot.canonicalFile
        require(target.path.startsWith(rootCanonical.path + File.separator)) { "Zip Slip blocked" }
        return target
    }

    fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encryptAesGcm(plainText: String, secretKey: SecretKey): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    fun decryptAesGcm(payload: String, secretKey: SecretKey): String {
        val parts = payload.split(":")
        require(parts.size == 2) { "Invalid AES-GCM payload format" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val data = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }
}
