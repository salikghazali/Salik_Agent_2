package com.salik.agent.core.network

import okhttp3.Dns
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

/**
 * Prevents SSRF and local network access when fetching web pages from agent tools.
 * Blocks non-http(s) schemes, userinfo URLs, localhost, loopback, RFC1918 private ranges,
 * link-local / cloud metadata addresses (169.254.x.x), and IPv6 local ranges.
 */
object PrivateNetworkBlocker {

    fun validatePublicHttpUrl(rawUrl: String): Result<URI> {
        val trimmed = rawUrl.trim()
        val uri = runCatching { URI(trimmed) }.getOrElse {
            return Result.failure(IllegalArgumentException("Malformed URL"))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") {
            return Result.failure(IllegalArgumentException("Only http:// and https:// URLs are allowed"))
        }
        if (uri.rawUserInfo != null) {
            return Result.failure(IllegalArgumentException("URLs with embedded credentials are blocked"))
        }
        val host = uri.host?.lowercase()?.trim().orEmpty()
        if (host.isEmpty()) {
            return Result.failure(IllegalArgumentException("URL host is missing"))
        }
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Blocked private/local host: $host"))
        }
        // Check literal IPs synchronously without DNS when possible
        if (isLiteralBlockedAddress(host)) {
            return Result.failure(IllegalArgumentException("Blocked private/loopback IP: $host"))
        }
        return Result.success(uri)
    }

    fun isBlockedAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress || addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (addr is Inet4Address && bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0 || b0 == 10 || b0 == 127) return true
            if (b0 == 100 && b1 in 64..127) return true // CGNAT 100.64.0.0/10
            if (b0 == 169 && b1 == 254) return true // link-local / metadata
            if (b0 == 172 && b1 in 16..31) return true
            if (b0 == 192 && b1 == 168) return true
        }
        if (addr is Inet6Address && bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 and 0xFE == 0xFC) return true // ULA fc00::/7
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true // fe80::/10
        }
        return false
    }

    private fun isLiteralBlockedAddress(host: String): Boolean {
        val clean = host.removePrefix("[").removeSuffix("]")
        val looksNumeric = clean.all { it.isDigit() || it == '.' } || clean.contains(':')
        if (!looksNumeric) return false
        val addr = runCatching { InetAddress.getByName(clean) }.getOrNull() ?: return true
        return isBlockedAddress(addr)
    }

    fun validateResolvedHost(host: String): Result<List<InetAddress>> {
        val addrs = runCatching { InetAddress.getAllByName(host) }.getOrElse {
            return Result.failure(IllegalArgumentException("Unable to resolve host: $host"))
        }
        if (addrs.isEmpty()) {
            return Result.failure(IllegalArgumentException("Host returned no DNS records: $host"))
        }
        if (addrs.any { isBlockedAddress(it) }) {
            return Result.failure(IllegalArgumentException("Host resolves to a blocked private/local address"))
        }
        return Result.success(addrs.toList())
    }

    /**
     * OkHttp [Dns] implementation that resolves once, rejects any hostname returning
     * private/loopback/link-local/CGNAT/ULA addresses, and pins the validated result
     * straight into the HTTP socket connection to prevent DNS rebinding (TOCTOU).
     */
    fun safeDns(resolver: (String) -> Array<InetAddress> = { InetAddress.getAllByName(it) }): Dns =
        object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val lower = hostname.lowercase().trim()
                if (lower == "localhost" || lower.endsWith(".localhost") || lower.endsWith(".local")) {
                    throw UnknownHostException("Blocked private/local host: $hostname")
                }
                val addrs = resolver(hostname)
                if (addrs.isEmpty()) {
                    throw UnknownHostException("Host returned no DNS records: $hostname")
                }
                if (addrs.any { isBlockedAddress(it) }) {
                    throw UnknownHostException("Blocked private/local address for host: $hostname")
                }
                return addrs.toList()
            }
        }
}
