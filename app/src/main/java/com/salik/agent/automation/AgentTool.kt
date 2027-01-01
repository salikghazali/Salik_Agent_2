package com.salik.agent.automation

sealed class AgentTool {
    data class OpenApp(val packageName: String) : AgentTool()
    data class GoogleSearch(val query: String) : AgentTool()
    data class YouTubeSearch(val query: String) : AgentTool()
    data class SearchInApp(val appPackage: String?, val query: String) : AgentTool()
    data class TapText(val text: String) : AgentTool()
    data class TapDesc(val desc: String) : AgentTool()
    data class TypeText(val text: String, val submit: Boolean = false) : AgentTool()
    data object PressBack : AgentTool()
    data object PressHome : AgentTool()
    data class Scroll(val forward: Boolean = true) : AgentTool()
    data class Wait(val ms: Long) : AgentTool()
    data object ReadScreen : AgentTool()
    data class OpenUrl(val url: String) : AgentTool()
    data class SearchFiles(val query: String) : AgentTool()
    data class SendMessage(val app: String, val target: String, val message: String) : AgentTool()
    data class DeleteFile(val uri: String) : AgentTool()
    data class Unknown(val raw: String) : AgentTool()
}

object AppPackages {
    val map: Map<String, String> = mapOf(
        "whatsapp" to "com.whatsapp",
        "واٹس ایپ" to "com.whatsapp",
        "واٹساپ" to "com.whatsapp",
        "व्हाट्सएप" to "com.whatsapp",
        "youtube" to "com.google.android.youtube",
        "یوٹیوب" to "com.google.android.youtube",
        "यूट्यूब" to "com.google.android.youtube",
        "google" to "com.google.android.googlequicksearchbox",
        "گوگل" to "com.google.android.googlequicksearchbox",
        "गूगल" to "com.google.android.googlequicksearchbox",
        "chrome" to "com.android.chrome",
        "کروم" to "com.android.chrome",
        "क्रोम" to "com.android.chrome",
        "settings" to "com.android.settings",
        "سیٹنگز" to "com.android.settings",
        "सेटिंग्स" to "com.android.settings",
        "files" to "com.google.android.documentsui",
        "فائل" to "com.google.android.documentsui",
        "फ़ाइल" to "com.google.android.documentsui",
        "gallery" to "com.google.android.apps.photos",
        "گیلری" to "com.google.android.apps.photos",
        "गैलरी" to "com.google.android.apps.photos"
    )

    fun resolve(name: String): String? {
        val n = name.lowercase().trim()
        map[n]?.let { return it }
        map.entries.firstOrNull { n.contains(it.key) }?.let { return it.value }
        return if (n.contains(".") && !n.contains(" ")) n else null
    }
}

/**
 * Deterministic multilingual command router (Urdu, Roman Urdu, Hindi, English)
 * producing typed [AgentTool] calls for the [UniversalAgentExecutor].
 */
object CommandRouter {

    private val WHATSAPP_SEND_REGEX = Regex(
        "(?:واٹس ایپ|whatsapp|व्हाट्सएप).*?(?:پر|par|pe|पर)\\s*(.+?)\\s*(?:کو|ko|को)\\s*(?:میسج|message|بھیج|بھیجو|send|भेजो)?\\s*(.*)",
        RegexOption.IGNORE_CASE
    )

    fun route(raw: String): List<AgentTool> {
        val c = raw.trim()
        val l = c.lowercase()
        if (c.isEmpty()) return listOf(AgentTool.ReadScreen)

        WHATSAPP_SEND_REGEX.find(c)?.let { m ->
            val target = m.groupValues[1].trim()
            val msg = m.groupValues[2]
                .replace(Regex("(?:\\s+(?:بھیجو|بھیج|بھیجیں|send|भेजो|کرو|karo))+$", RegexOption.IGNORE_CASE), "")
                .trim(' ', '.', '۔', ',')
            if (target.isNotBlank() && msg.isNotBlank()) {
                return listOf(AgentTool.SendMessage("whatsapp", target, msg))
            }
        }

        if (l.contains("youtube") || l.contains("یوٹیوب") || l.contains("यूट्यूब")) {
            val q = extractQuery(
                c,
                listOf("youtube", "یوٹیوب", "यूट्यूब", "پر", "par", "pe", "पर", "سرچ", "search", "ڈھونڈ", "dhoond", "खोजो", "کرو", "karo")
            )
            if (q.isNotBlank()) return listOf(AgentTool.YouTubeSearch(q))
        }

        if (l.contains("google") || l.contains("گوگل") || l.contains("गूगल")) {
            val q = extractQuery(
                c,
                listOf("google", "گوگل", "गूगल", "پر", "par", "pe", "पर", "سرچ", "search", "کرو", "karo", "खोजो")
            )
            if (q.isNotBlank()) return listOf(AgentTool.GoogleSearch(q))
        }

        if (l.contains("file") || l.contains("فائل") || l.contains("فائلز") || l.contains("फ़ाइल")) {
            val q = extractQuery(
                c,
                listOf("file", "files", "فائل", "فائلز", "फ़ाइल", "ڈھونڈ", "dhoond", "search", "تلاش", "کرو", "karo", "खोजो")
            )
            if (q.isNotBlank()) return listOf(AgentTool.SearchFiles(q))
        }

        if (l.contains("open") || l.contains("کھولو") || l.contains("اوپن") || l.contains("खोलो")) {
            val appName = extractQuery(c, listOf("open", "کھولو", "اوپن", "खोलो", "app", "ایپ", "ऐप"))
            AppPackages.resolve(appName)?.let { return listOf(AgentTool.OpenApp(it)) }
        }

        if (l == "back" || l.contains("واپس") || l.contains("پیچھے") || l.contains("पीछे")) {
            return listOf(AgentTool.PressBack)
        }
        if (l == "home" || l.contains("ہوم") || l.contains("مین سکرین") || l.contains("होम")) {
            return listOf(AgentTool.PressHome)
        }
        if (l.contains("scroll down") || l.contains("نیچے") || l.contains("नीचे")) {
            return listOf(AgentTool.Scroll(true))
        }
        if (l.contains("scroll up") || l.contains("اوپر") || l.contains("ऊपर")) {
            return listOf(AgentTool.Scroll(false))
        }
        if (l.contains("read screen") || l.contains("سکرین پڑھو") || l.contains("اسکرین پڑھو")) {
            return listOf(AgentTool.ReadScreen)
        }

        if (l.contains("search") || l.contains("سرچ") || l.contains("تلاش") || l.contains("खोजो")) {
            val q = extractQuery(c, listOf("search", "سرچ", "تلاش", "खोजो", "کرو", "karo", "میں", "mein", "में"))
            if (q.isNotBlank()) return listOf(AgentTool.SearchInApp(null, q))
        }

        return listOf(AgentTool.GoogleSearch(c))
    }

    private fun extractQuery(text: String, stopWords: List<String>): String {
        var t = text
        stopWords.forEach { w ->
            val pattern = if (w.all { it.isLetterOrDigit() && it.code < 128 }) {
                Regex("(?i)\\b${Regex.escape(w)}\\b")
            } else {
                Regex(Regex.escape(w))
            }
            t = t.replace(pattern, " ")
        }
        return t.replace(Regex("\\s+"), " ").trim(' ', '؟', '?', '.', ',')
    }
}
