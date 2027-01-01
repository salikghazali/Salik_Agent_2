package com.salik.agent.automation

import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.delay

class WhatsAppAdapter(private val engine: UniversalUiEngine) {
    private val pkg = "com.whatsapp"

    suspend fun ensureOpen(): Boolean {
        if (engine.currentPackage() == pkg) return true
        if (!engine.launchApp(pkg)) return false
        return engine.waitForPackage(pkg, 5_000L)
    }

    /**
     * Searches contacts using polling waits and a Meta AI guard fallback:
     * if WhatsApp routes the pill tap into Meta AI, presses back and retries via toolbar search icon.
     */
    suspend fun searchContact(query: String, smartFallbackEnabled: Boolean = true): Boolean {
        if (!ensureOpen()) return false
        delay(700L)

        var clicked = engine.clickText(listOf("Ask Meta AI or Search", "Search", "تلاش", "खोजें"))
        if (!clicked) {
            val icon = engine.findByViewIdContains(listOf("menuitem_search", "search"))
                ?: engine.findByTextOrDesc(listOf("Search", "تلاش", "खोजें"))
            clicked = engine.clickNode(icon)
        }
        if (!clicked) return false

        var field = engine.waitForNode(3_200L, 150L) { n ->
            n.packageName?.toString() == pkg && n.isVisibleToUser && !n.isPassword && (
                n.viewIdResourceName.orEmpty().contains("search_src_text", ignoreCase = true) ||
                    n.viewIdResourceName.orEmpty().contains("search_input", ignoreCase = true) ||
                    (n.isEditable && n.className?.toString()?.contains("EditText", ignoreCase = true) == true)
                )
        }

        if (smartFallbackEnabled && field == null && engine.snapshot().summary.contains("Meta AI", ignoreCase = true)) {
            engine.back()
            delay(450L)
            val retryIcon = engine.findByViewIdContains(listOf("menuitem_search", "search"))
                ?: engine.findByTextOrDesc(listOf("Search", "تلاش", "खोजें"))
            engine.clickNode(retryIcon)
            field = engine.waitForNode(2_500L, 150L) { n ->
                n.packageName?.toString() == pkg && n.isEditable && !n.isPassword
            }
        }
        if (field == null) return false

        val ok = engine.setText(field, query)
        delay(800L)
        return ok
    }

    suspend fun sendMessage(
        target: String,
        message: String,
        smartFallbackEnabled: Boolean = true,
        approve: suspend () -> Boolean
    ): Boolean {
        if (!searchContact(target, smartFallbackEnabled)) return false

        val contact = engine.waitForNode(2_500L, 150L) { n ->
            n.packageName?.toString() == pkg && n.isVisibleToUser && (
                n.text?.toString().orEmpty().contains(target, ignoreCase = true) ||
                    n.contentDescription?.toString().orEmpty().contains(target, ignoreCase = true)
                )
        } ?: return false
        engine.clickNode(contact)
        delay(900L)

        val msgField = engine.waitForNode(3_000L, 150L) { n ->
            n.packageName?.toString() == pkg && n.isVisibleToUser && n.isEditable && !n.isPassword
        } ?: return false
        engine.setText(msgField, message)
        delay(400L)

        if (!approve()) return false

        val sendBtn = engine.findByViewIdContains(listOf("send"))
            ?: engine.findByTextOrDesc(listOf("Send", "بھیجیں", "भेजें"))
        val clicked = engine.clickNode(sendBtn)
        delay(600L)
        return clicked
    }
}

class YouTubeAdapter(private val engine: UniversalUiEngine) {
    private val pkg = "com.google.android.youtube"

    suspend fun search(query: String): Boolean {
        if (engine.currentPackage() == pkg || engine.launchApp(pkg)) {
            engine.waitForPackage(pkg, 3_000L)
            delay(600L)
            val searchIcon = engine.findByViewIdContains(listOf("search"))
                ?: engine.findByTextOrDesc(listOf("Search", "تلاش", "खोजें"))
            if (engine.clickNode(searchIcon)) {
                val field = engine.waitForNode(2_500L, 150L) { n ->
                    n.packageName?.toString() == pkg && n.isEditable && !n.isPassword
                }
                if (field != null) {
                    engine.setText(field, query)
                    if (!engine.imeEnter(field)) {
                        engine.clickText(listOf("Search", "تلاش", "Go"))
                    }
                    delay(900L)
                    return true
                }
            }
        }
        val url = "https://www.youtube.com/results?search_query=${Uri.encode(query)}"
        engine.openUrl(url)
        delay(1_200L)
        return true
    }
}

class GoogleAdapter(private val engine: UniversalUiEngine) {
    suspend fun search(query: String): Boolean {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
        }
        if (engine.startIntent(intent)) return true
        return engine.openUrl("https://www.google.com/search?q=${Uri.encode(query)}")
    }
}

class GenericSearchAdapter(private val engine: UniversalUiEngine) {
    suspend fun searchInCurrentApp(query: String): Boolean {
        val pkg = engine.currentPackage()
        var clicked = engine.clickText(
            listOf("Search", "تلاش", "سرچ", "खोजें", "Ask Meta AI or Search", "Search or type URL")
        )
        if (!clicked) {
            val icon = engine.findByViewIdContains(listOf("search"))
                ?: engine.findByTextOrDesc(listOf("Search", "تلاش", "खोजें"))
            clicked = engine.clickNode(icon)
        }
        if (!clicked) return false

        val field = engine.waitForNode(3_000L, 150L) { n ->
            (pkg == null || n.packageName?.toString() == pkg) && n.isVisibleToUser && !n.isPassword && (
                n.isEditable || n.viewIdResourceName.orEmpty().contains("search", ignoreCase = true)
                )
        } ?: return false

        val ok = engine.setText(field, query)
        delay(500L)
        if (!engine.imeEnter(field)) {
            engine.clickText(listOf("Search", "تلاش", "Go"))
        }
        delay(800L)
        return ok
    }
}
