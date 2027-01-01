package com.salik.agent.automation

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UiNode(
    val text: String,
    val desc: String,
    val viewId: String,
    val className: String,
    val packageName: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val focused: Boolean,
    val bounds: String,
    val depth: Int
)

data class ScreenSnapshot(
    val packageName: String,
    val timestamp: Long,
    val version: Long,
    val nodes: List<UiNode>,
    val summary: String
)

/**
 * Universal Accessibility UI Engine controlling any Android app via live view trees,
 * polling waits, clickable-ancestor traversal, IME actions, and structured snapshots.
 */
class UniversalUiEngine(private val service: AccessibilityService) {

    private val _snapshotVersion = MutableStateFlow(0L)
    val snapshotVersion: StateFlow<Long> = _snapshotVersion.asStateFlow()

    @Volatile
    var lastEventTime: Long = 0L
        private set

    fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            lastEventTime = System.currentTimeMillis()
            _snapshotVersion.value = _snapshotVersion.value + 1
        }
    }

    fun root(): AccessibilityNodeInfo? = service.rootInActiveWindow
    fun currentPackage(): String? = root()?.packageName?.toString()

    fun startIntent(intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        service.startActivity(intent)
        true
    }.getOrDefault(false)

    fun launchApp(pkg: String): Boolean {
        val intent = service.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return startIntent(intent)
    }

    fun openUrl(url: String): Boolean =
        startIntent(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    suspend fun waitForPackage(pkg: String, timeoutMs: Long = 5_000L): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (currentPackage() == pkg) return true
            delay(100L)
        }
        return false
    }

    fun findFirst(
        root: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 5_000) {
            val node = queue.removeFirst()
            visited++
            if (predicate(node)) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    suspend fun waitForNode(
        timeoutMs: Long = 3_500L,
        intervalMs: Long = 130L,
        rootProvider: () -> AccessibilityNodeInfo? = { root() },
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            rootProvider()?.let { r ->
                findFirst(r, predicate)?.let { return it }
            }
            delay(intervalMs)
        }
        return null
    }

    fun findByTextOrDesc(
        texts: List<String>,
        root: AccessibilityNodeInfo? = root()
    ): AccessibilityNodeInfo? = findFirst(root) { node ->
        val t = node.text?.toString().orEmpty()
        val d = node.contentDescription?.toString().orEmpty()
        node.isVisibleToUser && texts.any {
            t.equals(it, ignoreCase = true) ||
                d.equals(it, ignoreCase = true) ||
                t.contains(it, ignoreCase = true) ||
                d.contains(it, ignoreCase = true)
        }
    }

    fun findByViewIdContains(
        parts: List<String>,
        root: AccessibilityNodeInfo? = root()
    ): AccessibilityNodeInfo? = findFirst(root) { node ->
        node.isVisibleToUser && parts.any {
            node.viewIdResourceName.orEmpty().contains(it, ignoreCase = true)
        }
    }

    fun findEditable(root: AccessibilityNodeInfo? = root()): AccessibilityNodeInfo? =
        findFirst(root) { node ->
            node.isVisibleToUser && !node.isPassword && (
                node.isEditable ||
                    node.className?.toString()?.contains("EditText", ignoreCase = true) == true ||
                    (node.viewIdResourceName.orEmpty().contains("search", ignoreCase = true) && node.isFocusable)
                )
        }

    fun clickNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 7) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
            depth++
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickText(texts: List<String>): Boolean = clickNode(findByTextOrDesc(texts))

    fun setText(node: AccessibilityNodeInfo?, value: String): Boolean {
        if (node == null || node.isPassword) return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun imeEnter(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        } else {
            false
        }
    }

    fun scroll(forward: Boolean = true): Boolean {
        val r = root() ?: return false
        val scrollable = findFirst(r) { it.isScrollable && it.isVisibleToUser } ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return scrollable.performAction(action)
    }

    fun back(): Boolean = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
    fun home(): Boolean = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
    fun recents(): Boolean = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)

    fun snapshot(maxNodes: Int = 250): ScreenSnapshot {
        val r = root()
        val out = mutableListOf<UiNode>()
        if (r != null) {
            val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
            queue.add(r to 0)
            while (queue.isNotEmpty() && out.size < maxNodes) {
                val (node, depth) = queue.removeFirst()
                if (node.isVisibleToUser) {
                    val b = Rect().also { node.getBoundsInScreen(it) }
                    val text = if (node.isPassword) "[PASSWORD]" else node.text?.toString().orEmpty().take(180)
                    val desc = node.contentDescription?.toString().orEmpty().take(180)
                    if (text.isNotBlank() || desc.isNotBlank() || node.isEditable || node.isClickable) {
                        out.add(
                            UiNode(
                                text = text,
                                desc = desc,
                                viewId = node.viewIdResourceName.orEmpty(),
                                className = node.className?.toString().orEmpty(),
                                packageName = node.packageName?.toString().orEmpty(),
                                clickable = node.isClickable,
                                editable = node.isEditable,
                                scrollable = node.isScrollable,
                                focused = node.isFocused,
                                bounds = "${b.left},${b.top},${b.right},${b.bottom}",
                                depth = depth
                            )
                        )
                    }
                }
                if (depth < 18) {
                    for (i in 0 until node.childCount) {
                        node.getChild(i)?.let { queue.add(it to depth + 1) }
                    }
                }
            }
        }
        val pkg = r?.packageName?.toString().orEmpty()
        val summary = out.joinToString("\n") { n ->
            buildString {
                if (n.text.isNotBlank()) append("text=\"${n.text}\" ")
                if (n.desc.isNotBlank()) append("desc=\"${n.desc}\" ")
                if (n.editable) append("[editable] ")
                if (n.clickable) append("[clickable] ")
                if (n.scrollable) append("[scrollable] ")
                append("id=${n.viewId.takeLast(45)}")
            }
        }.take(6_000)
        return ScreenSnapshot(pkg, System.currentTimeMillis(), _snapshotVersion.value, out, summary)
    }
}
