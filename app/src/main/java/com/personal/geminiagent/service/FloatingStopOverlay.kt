package com.personal.geminiagent.service

import android.annotation.SuppressLint
import android.content.Context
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
import android.widget.LinearLayout
import android.widget.TextView
import com.personal.geminiagent.agent.AgentController

class FloatingStopOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var rootView: LinearLayout? = null
    private var statusView: TextView? = null

    @SuppressLint("ClickableViewAccessibility")
    fun show(initialStatus: String) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            if (rootView != null) {
                statusView?.text = initialStatus
                return@post
            }

            val density = context.resources.displayMetrics.density
            fun dp(v: Int) = (v * density).toInt()

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EE0F172A"))
                    cornerRadius = dp(28).toFloat()
                    setStroke(dp(1), Color.parseColor("#334155"))
                }
                elevation = dp(8).toFloat()
            }

            val statusText = TextView(context).apply {
                text = initialStatus
                setTextColor(Color.WHITE)
                textSize = 12.5f
                maxLines = 1
                setPadding(0, 0, dp(10), 0)
            }

            val stopBtn = TextView(context).apply {
                text = "STOP"
                setTextColor(Color.WHITE)
                textSize = 12.5f
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#DC2626"))
                    cornerRadius = dp(20).toFloat()
                }
                setOnClickListener {
                    AgentController.stop("फ़्लोटिंग STOP बटन दबाया गया")
                }
            }

            container.addView(statusText)
            container.addView(stopBtn)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = dp(12)
                y = dp(90)
            }

            var initialX = 0
            var initialY = 0
            var touchX = 0f
            var touchY = 0f
            container.setOnTouchListener { _: View, event: MotionEvent ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX - (event.rawX - touchX).toInt()
                        params.y = initialY + (event.rawY - touchY).toInt()
                        windowManager.updateViewLayout(container, params)
                        true
                    }
                    else -> false
                }
            }

            windowManager.addView(container, params)
            rootView = container
            statusView = statusText
        }
    }

    fun updateStatus(text: String) {
        mainHandler.post {
            statusView?.text = text.take(36)
        }
    }

    fun hide() {
        mainHandler.post {
            rootView?.let {
                try {
                    windowManager.removeView(it)
                } catch (_: Exception) {
                }
            }
            rootView = null
            statusView = null
        }
    }
}
