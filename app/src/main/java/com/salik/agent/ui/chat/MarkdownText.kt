package com.salik.agent.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.theme.JetBrainsMonoFontFamily
import com.salik.agent.ui.theme.ScriptTypography
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
    data class TextBlock(val raw: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    val cleaned = remember(markdown) { com.salik.agent.core.text.MessageFormatter.cleanPlainText(markdown) }
    val blocks = remember(cleaned) { splitMarkdownBlocks(cleaned) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.CodeBlock -> CodeBlockCard(
                    language = block.language,
                    code = block.code
                )
                is MarkdownBlock.TextBlock -> {
                    val lines = block.raw.lines()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        lines.forEach { line ->
                            MarkdownLine(line = line, textColor = textColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownLine(line: String, textColor: Color) {
    val trimmed = line.trimStart()
    if (trimmed.isEmpty()) return
    val layoutDir = ScriptTypography.layoutDirectionFor(trimmed)
    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        when {
            trimmed.startsWith("### ") -> {
                val content = trimmed.removePrefix("### ")
                Text(
                    text = parseInlineStyles(content),
                    style = ScriptTypography.styleFor(
                        content,
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    ),
                    color = textColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            trimmed.startsWith("## ") -> {
                val content = trimmed.removePrefix("## ")
                Text(
                    text = parseInlineStyles(content),
                    style = ScriptTypography.styleFor(
                        content,
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    ),
                    color = textColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            trimmed.startsWith("# ") -> {
                val content = trimmed.removePrefix("# ")
                Text(
                    text = parseInlineStyles(content),
                    style = ScriptTypography.styleFor(
                        content,
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    ),
                    color = textColor,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            trimmed.startsWith("> ") -> {
                val content = trimmed.removePrefix("> ")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = parseInlineStyles(content),
                        style = ScriptTypography.styleFor(
                            content,
                            MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic)
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                val content = trimmed.drop(2)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = parseInlineStyles(content),
                        style = ScriptTypography.styleFor(content, MaterialTheme.typography.bodyMedium),
                        color = textColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            else -> Text(
                text = parseInlineStyles(line),
                style = ScriptTypography.styleFor(line, MaterialTheme.typography.bodyMedium),
                color = textColor,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    val strings = LocalSalikStrings.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800L)
            copied = false
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = language.ifBlank { "code" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = if (copied) strings.chatCopied else strings.chatCopyCode,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (copied) strings.chatCopied else strings.chatCopyCode,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = code,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun splitMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()
    val lines = raw.lines()
    val buffer = StringBuilder()
    var inCode = false
    var codeLang = ""

    fun flushText() {
        val text = buffer.toString().trimEnd()
        if (text.isNotEmpty()) {
            result.add(MarkdownBlock.TextBlock(text))
        }
        buffer.clear()
    }

    fun flushCode() {
        result.add(MarkdownBlock.CodeBlock(language = codeLang, code = buffer.toString().trimEnd('\n')))
        buffer.clear()
        codeLang = ""
    }

    lines.forEach { line ->
        if (line.trimStart().startsWith("```")) {
            if (inCode) {
                flushCode()
                inCode = false
            } else {
                flushText()
                codeLang = line.trimStart().removePrefix("```").trim()
                inCode = true
            }
        } else {
            if (buffer.isNotEmpty()) buffer.append('\n')
            buffer.append(line)
        }
    }

    if (inCode) flushCode() else flushText()
    return if (result.isEmpty() && raw.isNotEmpty()) {
        listOf(MarkdownBlock.TextBlock(raw))
    } else {
        result
    }
}

@Composable
private fun parseInlineStyles(text: String): AnnotatedString {
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val codeFg = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        val startIdx = length
                        append(text.substring(i + 2, end))
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), startIdx, length)
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        val startIdx = length
                        append(text.substring(i + 1, end))
                        addStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                background = codeBg,
                                color = codeFg
                            ),
                            startIdx,
                            length
                        )
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '*' && (i + 1 < text.length && text[i + 1] != ' ') -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        val startIdx = length
                        append(text.substring(i + 1, end))
                        addStyle(SpanStyle(fontStyle = FontStyle.Italic), startIdx, length)
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
}
