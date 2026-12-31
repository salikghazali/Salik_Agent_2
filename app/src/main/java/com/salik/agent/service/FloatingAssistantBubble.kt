package com.salik.agent.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.ImageView
import com.salik.agent.MainActivity
import com.salik.agent.R
import com.salik.agent.service.system.SalikQuickTileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Optional floating assistant bubble using the new Salik Orb Pod icon.
 * Automatically hides while Salik Agent itself is in the foreground OR while
 * a full-screen voice overlay is open so it never covers the app's own UI.
 */
class FloatingAssistantBubble(
    private val context: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var bubbleView: ImageView? = null

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _isVisible = MutableStateFlow(false)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()

    @Volatile
    private var appInForeground: Boolean = true

    @Volatile
    private var overlaySuppressed: Boolean = false

    fun setVisible(enabled: Boolean) {
        _isEnabled.value = enabled
        refreshVisibility()
    }

    fun setAppForeground(inForeground: Boolean) {
        appInForeground = inForeground
        refreshVisibility()
    }

    fun setOverlaySuppressed(suppressed: Boolean) {
        overlaySuppressed = suppressed
        refreshVisibility()
    }

    private fun refreshVisibility() {
        mainHandler.post {
            val shouldShow = _isEnabled.value && !appInForeground && !overlaySuppressed
            if (shouldShow) show() else hide()
        }
    }

    private fun show() {
        if (bubbleView != null) return
        if (!Settings.canDrawOverlays(context)) {
            _isVisible.value = false
            _isEnabled.value = false
            return
        }

        val density = context.resources.displayMetrics.density
        val sizePx = (54 * density).toInt()
        val padPx = (4 * density).toInt()
        val marginPx = (16 * density).toInt()

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = marginPx
            y = (140 * density).toInt()
        }

        val view = ImageView(context).apply {
            setImageResource(R.drawable.ic_salik_orb_pod)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(padPx, padPx, padPx, padPx)
            contentDescription = "Open Salik Live Voice"
            elevation = 8f * density
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke((2.2f * density).toInt(), Color.parseColor("#8474F6"))
            }
            clipToOutline = true
        }

        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragged = false

        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (downRawX - event.rawX).toInt()
                    val dy = (downRawY - event.rawY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) dragged = true
                    params.x = (initialX + dx).coerceAtLeast(0)
                    params.y = (initialY + dy).coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(v, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        v.performClick()
                        val openIntent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(SalikQuickTileService.EXTRA_OPEN_LIVE, true)
                        }
                        runCatching { context.startActivity(openIntent) }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(view, params)
            bubbleView = view
            _isVisible.value = true
        }.onFailure {
            _isVisible.value = false
        }
    }

    private fun hide() {
        val view = bubbleView ?: return
        bubbleView = null
        _isVisible.value = false
        runCatching {
            windowManager.removeView(view)
        }
    }
}
