package com.salik.agent.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

class SalikAccessibilityService : AccessibilityService() {

    lateinit var universalEngine: com.salik.agent.automation.UniversalUiEngine
        private set

    fun isUniversalEngineReady(): Boolean = ::universalEngine.isInitialized

    override fun onServiceConnected() {
        super.onServiceConnected()
        universalEngine = com.salik.agent.automation.UniversalUiEngine(this)
        instance = this
        _isConnected.value = true
        com.salik.agent.automation.AutomationDebugLog.automation("Accessibility", "Service connected; UniversalUiEngine ready")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (::universalEngine.isInitialized) {
            universalEngine.onAccessibilityEvent(event)
        }
    }

    override fun onInterrupt() {
        com.salik.agent.automation.AutomationDebugLog.automation("Accessibility", "Service interrupted")
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
            _isConnected.value = false
            com.salik.agent.automation.AutomationDebugLog.automation("Accessibility", "Service disconnected")
        }
        super.onDestroy()
    }

    fun isDeviceLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    fun readCurrentScreen(): ScreenSnapshot? {
        if (isDeviceLocked()) return null
        val root = rootInActiveWindow ?: return null
        return ScreenSnapshotHolder.buildSnapshot(root)
    }

    suspend fun performTap(x: Float, y: Float, durationMs: Long = 80L): Boolean {
        if (isDeviceLocked() || x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(40L, 1200L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun performTapNode(elementId: Int? = null, labelQuery: String? = null): Boolean {
        if (isDeviceLocked()) return false
        val root = rootInActiveWindow ?: return false
        val node = when {
            elementId != null && elementId > 0 -> findNodeBySnapshotId(root, elementId)
            !labelQuery.isNullOrBlank() -> findNodeByLabel(root, labelQuery.trim())
            else -> null
        }
        if (node != null) {
            var current: AccessibilityNodeInfo? = node
            var hops = 0
            while (current != null && hops < 6) {
                if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                current = current.parent
                hops++
            }
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                return performTap(rect.centerX().toFloat(), rect.centerY().toFloat(), durationMs = 80L)
            }
        }
        // Fallback to cached snapshot bounds if live tree changed slightly
        if (elementId != null && elementId > 0) {
            val cached = ScreenSnapshotHolder.findElement(elementId) ?: return false
            return performTap(cached.bounds.centerX().toFloat(), cached.bounds.centerY().toFloat(), durationMs = 80L)
        }
        if (!labelQuery.isNullOrBlank()) {
            val q = labelQuery.trim()
            val cached = ScreenSnapshotHolder.latestSnapshot.elements.firstOrNull {
                it.label.equals(q, ignoreCase = true) || it.label.contains(q, ignoreCase = true)
            } ?: return false
            return performTap(cached.bounds.centerX().toFloat(), cached.bounds.centerY().toFloat(), durationMs = 80L)
        }
        return false
    }

    suspend fun performSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 320L
    ): Boolean {
        if (isDeviceLocked()) return false
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1500L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    fun performTypeText(elementId: Int?, text: String, pressEnter: Boolean = false): Boolean {
        if (isDeviceLocked()) return false
        val root = rootInActiveWindow ?: return false
        val targetNode = if (elementId != null) {
            findNodeBySnapshotId(root, elementId)
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditable(root)
        } ?: return false

        if (targetNode.isPassword) return false

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var entered = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!entered) {
            // Clipboard paste fallback for apps whose custom EditText rejects ACTION_SET_TEXT
            entered = runCatching {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@runCatching false
                cm.setPrimaryClip(ClipData.newPlainText("salik_input", text))
                targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }.getOrDefault(false)
        }
        if (entered && pressEnter && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }
        }
        return entered
    }

    fun performGlobalNav(action: Int): Boolean {
        if (isDeviceLocked()) return false
        return performGlobalAction(action)
    }

    suspend fun captureScreenshotJpegBase64(maxWidth: Int = 720, quality: Int = 65): String? {
        if (isDeviceLocked()) return null
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val base64 = runCatching {
                            val buffer = screenshot.hardwareBuffer
                            val colorSpace = screenshot.colorSpace
                            val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)
                            buffer.close()
                            if (hwBitmap == null) return@runCatching null
                            val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            val scaled = if (swBitmap.width > maxWidth) {
                                val ratio = maxWidth.toFloat() / swBitmap.width.toFloat()
                                val targetH = (swBitmap.height * ratio).toInt().coerceAtLeast(1)
                                Bitmap.createScaledBitmap(swBitmap, maxWidth, targetH, true).also {
                                    if (it !== swBitmap) swBitmap.recycle()
                                }
                            } else {
                                swBitmap
                            }
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                            scaled.recycle()
                            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        }.getOrNull()
                        if (cont.isActive) cont.resume(base64)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean {
        return suspendCancellableCoroutine { cont ->
            val accepted = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!accepted && cont.isActive) {
                cont.resume(false)
            }
        }
    }

    private fun findNodeBySnapshotId(root: AccessibilityNodeInfo, targetId: Int): AccessibilityNodeInfo? {
        val targetElem = ScreenSnapshotHolder.findElement(targetId) ?: return null
        val targetRect = targetElem.bounds
        val rect = android.graphics.Rect()

        fun search(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 24) return null
            node.getBoundsInScreen(rect)
            if (rect == targetRect && (node.isEditable || node.isClickable)) {
                return node
            }
            for (i in 0 until node.childCount) {
                val found = search(node.getChild(i), depth + 1)
                if (found != null) return found
            }
            return null
        }
        return search(root, 0)
    }

    private fun findNodeByLabel(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        var partialMatch: AccessibilityNodeInfo? = null
        fun search(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 24) return null
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val exact = text.equals(query, ignoreCase = true) || desc.equals(query, ignoreCase = true)
            if (exact) return node
            val partial = text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true)
            if (partial && (partialMatch == null || node.isClickable)) {
                partialMatch = node
            }
            for (i in 0 until node.childCount) {
                val found = search(node.getChild(i), depth + 1)
                if (found != null) return found
            }
            return null
        }
        return search(root, 0) ?: partialMatch
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?, depth: Int = 0): AccessibilityNodeInfo? {
        if (node == null || depth > 24) return null
        if (node.isEditable && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return null
    }

    companion object {
        @Volatile
        var instance: SalikAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
