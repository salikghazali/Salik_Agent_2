package com.salik.agent.core.agent.tools

import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.core.network.PrivateNetworkBlocker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class WebFetchTool(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()
) : AgentTool {
    override val name = "web_fetch"
    override val description = "Fetch readable text from a public http/https webpage URL with source citation. Private network addresses are blocked."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject().put("url", JSONObject().put("type", "STRING")))
        .put("required", JSONArray().put("url"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult =
        withContext(Dispatchers.IO) {
            val rawUrl = args.optString("url").trim()
            val uri = PrivateNetworkBlocker.validatePublicHttpUrl(rawUrl).getOrElse { err ->
                return@withContext ToolResult(false, false, "Blocked URL: ${err.message}", rawUrl.take(80))
            }
            PrivateNetworkBlocker.validateResolvedHost(uri.host).getOrElse { err ->
                return@withContext ToolResult(false, false, "Blocked host: ${err.message}", uri.host)
            }
            val request = Request.Builder()
                .url(uri.toString())
                .header("User-Agent", "SalikAgent/1.0")
                .build()

            runCatching {
                httpClient.newCall(request).execute().use { response ->
                    val status = response.code
                    val raw = response.body?.string().orEmpty().take(MAX_RAW_CHARS)
                    if (!response.isSuccessful) {
                        return@use ToolResult(false, false, "HTTP $status fetching $rawUrl", rawUrl.take(80))
                    }
                    val text = stripHtml(raw).take(MAX_OUTPUT_CHARS)
                    ToolResult(
                        success = true,
                        verifiedEvidence = true,
                        outputText = "Source: $rawUrl (HTTP $status)\n\n$text",
                        targetSummary = uri.host,
                        dataIsUntrusted = true
                    )
                }
            }.getOrElse { err ->
                ToolResult(false, false, "Fetch failed: ${err.message}", uri.host)
            }
        }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("(?is)<(script|style|noscript).*?</\\1>"), " ")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    companion object {
        private const val MAX_RAW_CHARS = 80_000
        private const val MAX_OUTPUT_CHARS = 6_000
    }
}
