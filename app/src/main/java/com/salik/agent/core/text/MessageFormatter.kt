package com.salik.agent.core.text

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Normalizes AI replies for clean, clutter-free rendering in both Jetpack Compose and Telegram.
 *
 * - Strips stray horizontal divider lines (`---`, `***`, `___`).
 * - Replaces intrusive em/en dashes (`—`, `–`) with natural punctuation/spaces.
 * - Converts `###` heading prefixes cleanly without leaking raw markdown noise.
 * - Formats bold (`**text**`) and italic (`*text*`) cleanly as Compose [AnnotatedString]
 *   or properly HTML-escaped Telegram `<b>` / `<i>` markup.
 */
object MessageFormatter {

    private val DIVIDER_LINE_REGEX = Regex("""^\s*[-*_]{3,}\s*$""")
    private val HEADING_PREFIX_REGEX = Regex("""^#{1,6}\s*""")
    private val BOLD_INLINE_REGEX = Regex("""\*\*([^*]+?)\*\*""")
    private val ITALIC_INLINE_REGEX = Regex("""(?<!\*)\*([^*\n]+?)\*(?!\*)""")
    private val MULTI_BLANK_LINES_REGEX = Regex("""\n{3,}""")

    /**
     * Cleans raw assistant output by removing decorative dividers and em/en dashes.
     */
    fun cleanPlainText(raw: String): String {
        if (raw.isEmpty()) return ""
        val lines = raw.lines()
            .filterNot { DIVIDER_LINE_REGEX.matches(it) }
            .map { line ->
                line
                    .replace(" — ", ", ")
                    .replace(" – ", ", ")
                    .replace("—", " ")
                    .replace("–", "-")
                    .trimEnd()
            }
        return lines.joinToString("\n")
            .replace(MULTI_BLANK_LINES_REGEX, "\n\n")
            .trim()
    }

    /**
     * Converts raw assistant text into clean plain text with zero raw `**`, `###`, or `---` noise.
     */
    fun toPlainReadable(raw: String): String {
        val cleaned = cleanPlainText(raw)
        return cleaned.lines().joinToString("\n") { line ->
            val strippedHeading = HEADING_PREFIX_REGEX.replace(line.trimStart(), "")
            strippedHeading
                .replace(BOLD_INLINE_REGEX, "$1")
                .replace(ITALIC_INLINE_REGEX, "$1")
                .replace("**", "")
                .replace("###", "")
                .trimEnd()
        }.replace(MULTI_BLANK_LINES_REGEX, "\n\n").trim()
    }

    /**
     * Produces safe HTML for Telegram (`parse_mode=HTML`):
     * escapes all user/model `<`, `>`, `&` first, then converts markdown headings/bold/italic
     * to valid `<b>...</b>` and `<i>...</i>` tags without leaking raw `**`, `###`, or `---`.
     */
    fun toTelegramHtml(raw: String): String {
        val cleaned = cleanPlainText(raw)
        val outLines = cleaned.lines().map { rawLine ->
            val trimmed = rawLine.trimStart()
            if (HEADING_PREFIX_REGEX.containsMatchIn(trimmed)) {
                val headingBody = HEADING_PREFIX_REGEX.replace(trimmed, "")
                    .replace("**", "")
                    .trim()
                "<b>${escapeHtml(headingBody)}</b>"
            } else {
                val escaped = escapeHtml(rawLine)
                val withBullets = if (escaped.trimStart().startsWith("- ") || escaped.trimStart().startsWith("* ")) {
                    val indent = escaped.takeWhile { it == ' ' }
                    val rest = escaped.trimStart().drop(2)
                    "$indent• $rest"
                } else {
                    escaped
                }
                val withBold = BOLD_INLINE_REGEX.replace(withBullets) { m ->
                    "<b>${m.groupValues[1]}</b>"
                }
                ITALIC_INLINE_REGEX.replace(withBold) { m ->
                    "<i>${m.groupValues[1]}</i>"
                }.replace("**", "")
            }
        }
        return outLines.joinToString("\n")
            .replace(MULTI_BLANK_LINES_REGEX, "\n\n")
            .trim()
    }

    /**
     * Converts a single line of text into a clean Compose [AnnotatedString] with bold/italic spans
     * and zero leaked raw `**` or `###` markers.
     */
    fun toAnnotatedString(raw: String): AnnotatedString {
        val cleaned = cleanPlainText(raw)
        val lines = cleaned.lines()
        return buildAnnotatedString {
            lines.forEachIndexed { idx, rawLine ->
                if (idx > 0) append('\n')
                val trimmed = rawLine.trimStart()
                if (HEADING_PREFIX_REGEX.containsMatchIn(trimmed)) {
                    val headingText = HEADING_PREFIX_REGEX.replace(trimmed, "").replace("**", "").trim()
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(headingText)
                    }
                } else {
                    var i = 0
                    while (i < rawLine.length) {
                        when {
                            rawLine.startsWith("**", i) -> {
                                val end = rawLine.indexOf("**", i + 2)
                                if (end > i + 2) {
                                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                        append(rawLine.substring(i + 2, end))
                                    }
                                    i = end + 2
                                } else {
                                    i += 2 // skip stray unclosed **
                                }
                            }
                            rawLine[i] == '*' && i + 1 < rawLine.length && rawLine[i + 1] != ' ' -> {
                                val end = rawLine.indexOf('*', i + 1)
                                if (end > i + 1) {
                                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                        append(rawLine.substring(i + 1, end))
                                    }
                                    i = end + 1
                                } else {
                                    append(rawLine[i])
                                    i++
                                }
                            }
                            else -> {
                                append(rawLine[i])
                                i++
                            }
                        }
                    }
                }
            }
        }
    }

    fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
