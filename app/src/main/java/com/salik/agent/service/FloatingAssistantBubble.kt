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
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import com.salik.agent.MainActivity
import com.salik.agent.R
import com.salik.agent.service.system.SalikQuickTileService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Draggable floating Salik Pearl Orb overlay.
 * - Idle mode: single compact Pearl Orb shortcut that opens Salik Live Voice.
 * - Active Live mode: compact draggable pill with Orb + Mute + Screen Vision + red STOP.
 * Automatically hides while Salik Agent itself is in the foreground.
 */
class FloatingAssistantBubble(
    private val context: Context,
    private val onToggleMute: (() -> Unit)? = null,
    private val onToggleScreenVision: (() -> Unit)? = null,
    private val onStopLive: (() -> Unit)? = null
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: View? = null
    private var muteButton: ImageButton? = null
    private var screenButton: ImageButton? = null
    private var currentRenderedLiveMode = false

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _isVisible = MutableStateFlow(false)
    val isVisible: StateFlow<Boolean> = _isVisible.asStateFlow()

    @Volatile
    private var appInForeground: Boolean = true

    @Volatile
    private var overlaySuppressed: Boolean = false

    @Volatile
    private var liveActive: Boolean = false

    @Volatile
    private var liveMuted: Boolean = false

    @Volatile
    private var liveScreenSharing: Boolean = false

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

    fun setLiveActive(active: Boolean, muted: Boolean, screenSharing: Boolean) {
        liveActive = active
        liveMuted = muted
        liveScreenSharing = screenSharing
        refreshVisibility()
    }

    private fun refreshVisibility() {
        mainHandler.post {
            val shouldShow = (_isEnabled.value || liveActive) && !appInForeground && !overlaySuppressed
            if (!shouldShow) {
                hide()
            } else {
                if (rootView != null && currentRenderedLiveMode != liveActive) {
                    hide()
                }
                if (rootView == null) {
                    show(liveMode = liveActive)
                } else {
                    updateLiveButtons()
                }
            }
        }
    }

    private fun show(liveMode: Boolean) {
        if (rootView != null) return
        if (!Settings.canDrawOverlays(context)) {
            _isVisible.value = false
            if (!liveMode) _isEnabled.value = false
            return
        }

        val density = context.resources.displayMetrics.density
        val orbSizePx = (48 * density).toInt()
        val actionSizePx = (40 * density).toInt()
        val padPx = (4 * density).toInt()
        val marginPx = (16 * density).toInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = marginPx
            y = (140 * density).toInt()
        }

        val orbView = ImageView(context).apply {
            setImageResource(R.drawable.ic_salik_orb_pod)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(padPx, padPx, padPx, padPx)
            contentDescription = "Open Salik Live Voice"
            layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke((2f * density).toInt(), Color.parseColor("#8474F6"))
            }
            clipToOutline = true
        }

        val container: View = if (!liveMode) {
            orbView.elevation = 8f * density
            attachDragAndTap(orbView, params) { openLiveActivity() }
            orbView
        } else {
            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                elevation = 10f * density
                setPadding((6 * density).toInt(), (5 * density).toInt(), (6 * density).toInt(), (5 * density).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 999f * density
                    setColor(Color.parseColor("#F5FFFFFF"))
                    setStroke((1.5f * density).toInt(), Color.parseColor("#8474F6"))
                }
            }
            attachDragAndTap(orbView, params) { openLiveActivity() }
            pill.addView(orbView)

            val muteBtn = ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(actionSizePx, actionSizePx).apply {
                    leftMargin = (6 * density).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#EFEFFE"))
                }
                setColorFilter(Color.parseColor("#3B3486"))
                contentDescription = "Toggle microphone mute"
                setOnClickListener {
                    liveMuted = !liveMuted
                    updateLiveButtons()
                    onToggleMute?.invoke()
                }
            }
            muteButton = muteBtn
            pill.addView(muteBtn)

            val visionBtn = ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(actionSizePx, actionSizePx).apply {
                    leftMargin = (6 * density).toInt()
                }
                setImageResource(android.R.drawable.ic_menu_view)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#EFEFFE"))
                }
                contentDescription = "Toggle screen vision"
                setOnClickListener {
                    liveScreenSharing = !liveScreenSharing
                    updateLiveButtons()
                    onToggleScreenVision?.invoke()
                }
            }
            screenButton = visionBtn
            pill.addView(visionBtn)

            val stopBtn = ImageButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(actionSizePx, actionSizePx).apply {
                    leftMargin = (6 * density).toInt()
                }
                setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                setColorFilter(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#D92D20"))
                }
                contentDescription = "Stop live session"
                setOnClickListener {
                    liveActive = false
                    onStopLive?.invoke()
                    hide()
                }
            }
            pill.addView(stopBtn)
            attachDragAndTap(pill, params) { /* individual buttons handle taps */ }
            pill
        }

        currentRenderedLiveMode = liveMode
        runCatching {
            windowManager.addView(container, params)
            rootView = container
            updateLiveButtons()
            _isVisible.value = true
        }.onFailure {
            _isVisible.value = false
        }
    }

    private fun updateLiveButtons() {
        val density = context.resources.displayMetrics.density
        muteButton?.let { btn ->
            btn.setImageResource(
                if (liveMuted) android.R.drawable.stat_notify_call_mute
                else android.R.drawable.ic_btn_speak_now
            )
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (liveMuted) Color.parseColor("#FEE4E2") else Color.parseColor("#EFEFFE"))
            }
            btn.setColorFilter(if (liveMuted) Color.parseColor("#B42318") else Color.parseColor("#3B3486"))
        }
        screenButton?.let { btn ->
            btn.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (liveScreenSharing) Color.parseColor("#D1FADF") else Color.parseColor("#EFEFFE"))
                if (liveScreenSharing) setStroke((1f * density).toInt(), Color.parseColor("#027A48"))
            }
            btn.setColorFilter(if (liveScreenSharing) Color.parseColor("#027A48") else Color.parseColor("#3B3486"))
        }
    }

    private fun attachDragAndTap(view: View, params: WindowManager.LayoutParams, onTap: () -> Unit) {
        var initialX = 0
        var initialY = 0
        var downRawX = 0f
        var downRawY = 0f
        var dragged = false

        view.setOnTouchListener { v, event ->
            val targetLayout = rootView ?: v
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
                    runCatching { windowManager.updateViewLayout(targetLayout, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        v.performClick()
                        onTap()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun openLiveActivity() {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(SalikQuickTileService.EXTRA_OPEN_LIVE, true)
        }
        runCatching { context.startActivity(openIntent) }
    }

    private fun hide() {
        val view = rootView ?: return
        rootView = null
        muteButton = null
        screenButton = null
        _isVisible.value = false
        runCatching {
            windowManager.removeView(view)
        }
    }
}
