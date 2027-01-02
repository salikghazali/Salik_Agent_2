package com.salik.agent.data.remote

import com.salik.agent.core.crypto.KeyMasker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class ZariaEndpointConfig(
    val cloudBaseUrl: String = "",
    val webhookUrl: String = "",
    val apiToken: String = "",
    val webhookSecret: String = ""
)

data class ZariaCloudTaskRecord(
    val id: String,
    val title: String,
    val status: String,
    val payloadSummary: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ZariaApiResult<T>(
    val ok: Boolean,
    val code: Int = 0,
    val data: T? = null,
    val message: String = ""
)

/**
 * Strict HTTPS-only URL validator blocking unsafe schemes, embedded credentials,
 * loopback, link-local metadata, and private RFC1918 addresses.
 */
object ZariaUrlValidator {

    private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9._-]{1,64}$")

    fun isValidTaskId(taskId: String): Boolean = SAFE_ID_REGEX.matches(taskId.trim())

    fun validateHttpsEndpoint(rawUrl: String): Result<HttpUrl> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Endpoint URL is required."))
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid URL format."))
        if (!parsed.isHttps) {
            return Result.failure(IllegalArgumentException("Only HTTPS endpoints are allowed."))
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("URLs must not embed credentials."))
        }
        val host = parsed.host.lowercase()
        if (isBlockedHost(host)) {
            return Result.failure(IllegalArgumentException("Private or loopback hosts are blocked."))
        }
        return Result.success(parsed)
    }

    private fun isBlockedHost(host: String): Boolean {
        if (host.isBlank() ||
            host == "localhost" ||
            host.endsWith(".local") ||
            host.endsWith(".localhost") ||
            host == "0.0.0.0" ||
            host == "::1"
        ) {
            return true
        }
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { part -> part.toIntOrNull() in 0..255 }) {
            val a = ipv4Parts[0].toInt()
            val b = ipv4Parts[1].toInt()
            if (a == 10 || a == 127 || a == 0) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
        }
        if (host.contains(':')) {
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
            if (addr != null && (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isAnyLocalAddress)) {
                return true
            }
        }
        return false
    }
}

/**
 * OkHttp client module connecting Zaria with secure HTTPS cloud storage endpoints
 * and HMAC-SHA256 signed webhook endpoints for automated task management.
 */
class ZariaCloudWebhookClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {

    suspend fun saveCloudTaskRecord(
        config: ZariaEndpointConfig,
        record: ZariaCloudTaskRecord
    ): ZariaApiResult<ZariaCloudTaskRecord> = withContext(Dispatchers.IO) {
        val baseUrl = ZariaUrlValidator.validateHttpsEndpoint(config.cloudBaseUrl)
            .getOrElse { return@withContext ZariaApiResult(false, message = it.message ?: "Invalid cloud URL") }
        val cleanId = record.id.trim()
        if (!ZariaUrlValidator.isValidTaskId(cleanId)) {
            return@withContext ZariaApiResult(false, message = "Task ID may only contain letters, numbers, '.', '_', or '-'.")
        }
        val endpoint = baseUrl.newBuilder()
            .addPathSegment("tasks")
            .addPathSegment(cleanId)
            .build()

        val bodyJson = JSONObject().apply {
            put("id", cleanId)
            put("title", record.title.trim())
            put("status", record.status.trim())
            put("payloadSummary", record.payloadSummary.trim())
            put("updatedAtMs", record.updatedAtMs)
        }.toString()

        val request = buildBaseRequest(endpoint, config.apiToken)
            .put(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeSafely(request, config.apiToken, config.webhookSecret) { _, _ ->
            record.copy(id = cleanId)
        }
    }

    suspend fun fetchCloudTaskRecords(
        config: ZariaEndpointConfig
    ): ZariaApiResult<List<ZariaCloudTaskRecord>> = withContext(Dispatchers.IO) {
        val baseUrl = ZariaUrlValidator.validateHttpsEndpoint(config.cloudBaseUrl)
            .getOrElse { return@withContext ZariaApiResult(false, message = it.message ?: "Invalid cloud URL") }
        val endpoint = baseUrl.newBuilder()
            .addPathSegment("tasks")
            .build()

        val request = buildBaseRequest(endpoint, config.apiToken)
            .get()
            .build()

        executeSafely(request, config.apiToken, config.webhookSecret) { _, body ->
            parseTaskRecords(body)
        }
    }

    suspend fun triggerTaskWebhook(
        config: ZariaEndpointConfig,
        eventType: String,
        taskId: String,
        summary: String,
        metadata: Map<String, String> = emptyMap(),
        idempotencyKey: String = UUID.randomUUID().toString(),
        timestampEpochSec: Long = System.currentTimeMillis() / 1000L
    ): ZariaApiResult<String> = withContext(Dispatchers.IO) {
        val webhookUrl = ZariaUrlValidator.validateHttpsEndpoint(config.webhookUrl)
            .getOrElse { return@withContext ZariaApiResult(false, message = it.message ?: "Invalid webhook URL") }

        val cleanEvent = eventType.trim().ifEmpty { "task.updated" }
        val payload = JSONObject().apply {
            put("source", "zaria")
            put("event", cleanEvent)
            put("taskId", taskId.trim())
            put("summary", summary.trim())
            put("timestamp", timestampEpochSec)
            if (metadata.isNotEmpty()) {
                val metaObj = JSONObject()
                metadata.forEach { (k, v) ->
                    if (k.isNotBlank()) metaObj.put(k.trim(), v)
                }
                put("metadata", metaObj)
            }
        }.toString()

        val builder = buildBaseRequest(webhookUrl, config.apiToken)
            .header("X-Zaria-Event", cleanEvent)
            .header("X-Zaria-Timestamp", timestampEpochSec.toString())
            .header("Idempotency-Key", idempotencyKey)

        val secret = config.webhookSecret.trim()
        if (secret.isNotEmpty()) {
            val signedPayload = "$timestampEpochSec.$payload"
            builder.header("X-Zaria-Signature-256", "sha256=${computeHmacSha256Hex(secret, signedPayload)}")
        }

        val request = builder
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeSafely(request, config.apiToken, secret) { code, body ->
            body.ifBlank { "Webhook delivered (HTTP $code)" }
        }
    }

    private fun buildBaseRequest(url: HttpUrl, apiToken: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Zaria-Android/1.0")
        val token = apiToken.trim()
        if (token.isNotEmpty()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder
    }

    private fun <T> executeSafely(
        request: Request,
        apiToken: String,
        webhookSecret: String,
        parser: (code: Int, body: String) -> T
    ): ZariaApiResult<T> {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    ZariaApiResult(
                        ok = true,
                        code = response.code,
                        data = parser(response.code, rawBody),
                        message = "HTTP ${response.code}"
                    )
                } else {
                    ZariaApiResult(
                        ok = false,
                        code = response.code,
                        message = redact("HTTP ${response.code}: ${rawBody.take(200)}", apiToken, webhookSecret)
                    )
                }
            }
        } catch (io: IOException) {
            ZariaApiResult(
                ok = false,
                message = redact(io.message ?: "Network error", apiToken, webhookSecret)
            )
        } catch (err: Exception) {
            ZariaApiResult(
                ok = false,
                message = redact(err.message ?: "Request failed", apiToken, webhookSecret)
            )
        }
    }

    private fun redact(raw: String, apiToken: String, webhookSecret: String): String {
        var clean = KeyMasker.redactSecrets(raw)
        if (apiToken.length >= 6) clean = clean.replace(apiToken, "[REDACTED]")
        if (webhookSecret.length >= 6) clean = clean.replace(webhookSecret, "[REDACTED]")
        return clean
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        internal fun computeHmacSha256Hex(secret: String, data: String): String {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            val digest = mac.doFinal(data.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        internal fun parseTaskRecords(rawJson: String): List<ZariaCloudTaskRecord> {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return emptyList()
            val array = if (trimmed.startsWith("[")) {
                JSONArray(trimmed)
            } else {
                JSONObject(trimmed).optJSONArray("tasks") ?: return emptyList()
            }
            return buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    add(
                        ZariaCloudTaskRecord(
                            id = id,
                            title = obj.optString("title", id),
                            status = obj.optString("status", "UNKNOWN"),
                            payloadSummary = obj.optString("payloadSummary", ""),
                            updatedAtMs = obj.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
        }
    }
}
