package com.salik.agent.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.security.MessageDigest

data class ScreenElement(
    val id: Int,
    val className: String,
    val viewId: String,
    val text: String,
    val contentDesc: String,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val password: Boolean,
    val focused: Boolean = false
) {
    val label: String
        get() = when {
            text.isNotBlank() -> text
            contentDesc.isNotBlank() -> contentDesc
            viewId.isNotBlank() -> viewId.substringAfterLast('/')
            else -> className.substringAfterLast('.')
        }

    fun formatLine(): String {
        val flags = buildList {
            if (clickable) add("tap")
            if (editable) add("edit")
            if (scrollable) add("scroll")
            if (password) add("PASSWORD")
            if (focused) add("focused")
        }.joinToString(",")
        val flagsPart = if (flags.isNotEmpty()) " [$flags]" else ""
        return "#$id $label (${bounds.centerX()},${bounds.centerY()})$flagsPart"
    }
}

data class ScreenSnapshot(
    val packageName: String,
    val elements: List<ScreenElement>,
    val hasPasswordField: Boolean,
    val combinedText: String,
    val hash: String,
    val capturedAtMs: Long = System.currentTimeMillis()
) {
    val isEmpty: Boolean get() = elements.isEmpty()

    fun formatForModel(maxElements: Int = 80): String {
        if (elements.isEmpty()) {
            return "package=$packageName\nEMPTY_ELEMENT_TREE: No accessibility nodes visible. Consider calling take_screenshot and tapping by coordinates."
        }
        val header = "package=$packageName elements=${elements.size} hasPassword=$hasPasswordField hash=$hash"
        val body = elements.take(maxElements).joinToString("\n") { it.formatLine() }
        val suffix = if (elements.size > maxElements) "\n…(${elements.size - maxElements} more elements omitted)" else ""
        return "$header\n$body$suffix"
    }
}

/**
 * Holds the latest snapshot of UI nodes with stable numeric IDs so tool calls
 * can reference `#id` reliably and verify screen changes after every action.
 */
object ScreenSnapshotHolder {
    @Volatile
    var latestSnapshot: ScreenSnapshot = ScreenSnapshot(
        packageName = "",
        elements = emptyList(),
        hasPasswordField = false,
        combinedText = "",
        hash = "empty"
    )
        private set

    fun buildSnapshot(root: AccessibilityNodeInfo?): ScreenSnapshot {
        if (root == null) {
            return ScreenSnapshot(
                packageName = "",
                elements = emptyList(),
                hasPasswordField = false,
                combinedText = "",
                hash = "empty"
            ).also { latestSnapshot = it }
        }

        val elements = mutableListOf<ScreenElement>()
        val textParts = mutableListOf<String>()
        var hasPassword = false
        var nextId = 1
        val pkg = root.packageName?.toString().orEmpty()

        fun visit(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 24 || elements.size >= 160) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val viewId = node.viewIdResourceName?.toString().orEmpty()
            val isPassword = node.isPassword
            if (isPassword) hasPassword = true

            val visible = rect.width() > 0 && rect.height() > 0
            val meaningful = text.isNotEmpty() || desc.isNotEmpty() ||
                node.isClickable || node.isEditable || node.isScrollable || isPassword

            if (visible && meaningful) {
                elements.add(
                    ScreenElement(
                        id = nextId++,
                        className = node.className?.toString().orEmpty(),
                        viewId = viewId,
                        text = text.take(120),
                        contentDesc = desc.take(120),
                        bounds = rect,
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable,
                        password = isPassword,
                        focused = node.isFocused
                    )
                )
                if (text.isNotEmpty() && !isPassword) textParts.add(text.take(80))
                if (desc.isNotEmpty() && !isPassword) textParts.add(desc.take(80))
            }

            val count = node.childCount
            for (i in 0 until count) {
                val child = node.getChild(i)
                visit(child, depth + 1)
            }
        }

        visit(root, 0)
        val combined = textParts.joinToString(" | ").take(2000)
        val hashSource = "$pkg|${elements.joinToString(";") { "${it.id}:${it.label}:${it.bounds.centerX()}x${it.bounds.centerY()}" }}"
        val hash = sha256Short(hashSource)

        return ScreenSnapshot(
            packageName = pkg,
            elements = elements,
            hasPasswordField = hasPassword,
            combinedText = combined,
            hash = hash
        ).also { latestSnapshot = it }
    }

    fun findElement(id: Int): ScreenElement? =
        latestSnapshot.elements.firstOrNull { it.id == id }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
