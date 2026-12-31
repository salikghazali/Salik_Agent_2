package com.salik.agent.core.agent.tools

import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.PromptDataBoundary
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
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class WebSearchHit(
    val title: String,
    val url: String,
    val snippet: String
)

/**
 * Keyless DuckDuckGo HTML web search tool with strict SSRF filtering on returned links
 * and untrusted data framing to defend against indirect prompt injection.
 */
class WebSearchTool(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : AgentTool {
    override val name = "web_search"
    override val description = "Search the public web using DuckDuckGo (no API key required) and return titled results with source URLs."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("query", JSONObject().put("type", "STRING"))
                .put("max_results", JSONObject().put("type", "INTEGER"))
        )
        .put("required", JSONArray().put("query"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult =
        withContext(Dispatchers.IO) {
            val query = args.optString("query").trim()
            if (query.isEmpty()) {
                return@withContext ToolResult(false, false, "Search query is empty.", "")
            }
            val limit = args.optInt("max_results", DEFAULT_MAX_RESULTS).coerceIn(1, 8)
            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val searchUrl = "https://html.duckduckgo.com/html/?q=$encoded"
            val request = Request.Builder()
                .url(searchUrl)
                .header("User-Agent", "SalikAgent/1.0")
                .build()

            runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@use ToolResult(false, false, "Search HTTP ${response.code}", query.take(60))
                    }
                    val html = response.body?.string().orEmpty().take(MAX_HTML_CHARS)
                    val hits = parseDuckDuckGoResults(html, limit)
                        .filter { hit -> PrivateNetworkBlocker.validatePublicHttpUrl(hit.url).isSuccess }
                    if (hits.isEmpty()) {
                        return@use ToolResult(true, true, "No public web results found for \"$query\".", query.take(60))
                    }
                    val body = hits.mapIndexed { idx, hit ->
                        val snip = if (hit.snippet.isNotBlank()) "\n${hit.snippet}" else ""
                        "${idx + 1}. ${hit.title}\nURL: ${hit.url}$snip"
                    }.joinToString("\n\n")
                    val framed = PromptDataBoundary.wrapUntrusted("web_search", body)
                    ToolResult(
                        success = true,
                        verifiedEvidence = true,
                        outputText = framed,
                        targetSummary = "${hits.size} results for ${query.take(40)}",
                        dataIsUntrusted = true
                    )
                }
            }.getOrElse { err ->
                ToolResult(false, false, "Search failed: ${err.message}", query.take(60))
            }
        }

    companion object {
        private const val DEFAULT_MAX_RESULTS = 5
        private const val MAX_HTML_CHARS = 120_000
        private val RESULT_LINK_REGEX = Regex(
            pattern = """(?is)<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>"""
        )
        private val SNIPPET_REGEX = Regex(
            pattern = """(?is)<a[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</a>|<div[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</div>"""
        )

        fun parseDuckDuckGoResults(html: String, maxResults: Int = DEFAULT_MAX_RESULTS): List<WebSearchHit> {
            val links = RESULT_LINK_REGEX.findAll(html).toList()
            val snippets = SNIPPET_REGEX.findAll(html).map { m ->
                val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
                cleanHtmlText(raw)
            }.toList()

            val results = mutableListOf<WebSearchHit>()
            for ((index, match) in links.withIndex()) {
                if (results.size >= maxResults) break
                val rawHref = unescapeHtml(match.groupValues[1])
                val resolvedUrl = resolveDuckDuckGoRedirect(rawHref)
                if (!resolvedUrl.startsWith("https://", ignoreCase = true) &&
                    !resolvedUrl.startsWith("http://", ignoreCase = true)
                ) {
                    continue
                }
                val title = cleanHtmlText(match.groupValues[2]).ifEmpty { resolvedUrl }
                val snippet = snippets.getOrNull(index).orEmpty()
                results.add(WebSearchHit(title = title, url = resolvedUrl, snippet = snippet))
            }
            return results
        }

        private fun resolveDuckDuckGoRedirect(href: String): String {
            val uddgIdx = href.indexOf("uddg=")
            if (uddgIdx == -1) {
                return if (href.startsWith("//")) "https:$href" else href
            }
            val rawParam = href.substring(uddgIdx + 5).substringBefore('&')
            return runCatching {
                URLDecoder.decode(rawParam, StandardCharsets.UTF_8.name())
            }.getOrDefault(href)
        }

        private fun cleanHtmlText(raw: String): String =
            unescapeHtml(raw.replace(Regex("(?s)<[^>]+>"), " "))
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun unescapeHtml(raw: String): String =
            raw.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
    }
}
