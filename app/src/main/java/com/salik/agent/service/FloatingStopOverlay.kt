package com.salik.agent.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button

/**
 * Displays a persistent red floating STOP button (minimum 48dp touch target)
 * while Salik is actively controlling the phone. Safe no-op if overlay
 * permission is not granted.
 */
class FloatingStopOverlay(
    private val context: Context,
    private val onStopRequested: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var stopButton: Button? = null

    fun setVisible(visible: Boolean) {
        mainHandler.post {
            if (visible) show() else hide()
        }
    }

    private fun show() {
        if (stopButton != null) return
        if (!Settings.canDrawOverlays(context)) return

        val density = context.resources.displayMetrics.density
        val minHeightPx = (48 * density).toInt()
        val horizPadPx = (18 * density).toInt()
        val marginPx = (16 * density).toInt()

        val button = Button(context).apply {
            text = "STOP"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = true
            minHeight = minHeightPx
            minimumHeight = minHeightPx
            minWidth = (88 * density).toInt()
            minimumWidth = (88 * density).toInt()
            setPadding(horizPadPx, 0, horizPadPx, 0)
            contentDescription = "Stop phone control immediately"
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * density
                setColor(Color.parseColor("#DC2626"))
                setStroke((1.5f * density).toInt(), Color.parseColor("#FCA5A5"))
            }
            setOnClickListener {
                onStopRequested()
                hide()
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = marginPx
            y = marginPx * 4
        }

        runCatching {
            windowManager.addView(button, params)
            stopButton = button
        }
    }

    private fun hide() {
        val view = stopButton ?: return
        stopButton = null
        runCatching {
            windowManager.removeView(view)
        }
    }
}
