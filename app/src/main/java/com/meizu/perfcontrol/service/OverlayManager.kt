package com.meizu.perfcontrol.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.meizu.perfcontrol.model.MonitorSnapshot
import com.meizu.perfcontrol.model.ThermalStatusLevel
import java.util.Locale

class OverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var infoText: TextView? = null

    val isShowing: Boolean get() = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (rootView != null) return
        if (!Settings.canDrawOverlays(context)) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.argb(215, 20, 24, 32))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(130, 88, 166, 255))
            }
        }

        val tv = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            text = "Bat --°C | --V | RAM --%"
        }
        container.addView(tv)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(90)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        container.setOnTouchListener { _: View, event: MotionEvent ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            rootView = container
            infoText = tv
        }
    }

    fun update(snapshot: MonitorSnapshot?) {
        val tv = infoText ?: return
        if (snapshot == null) return

        val cpuPart = snapshot.cpuTempC?.let {
            "CPU ${String.format(Locale.US, "%.1f", it)}°"
        } ?: "Therm ${snapshot.thermalStatus.level}"
        val batPart = "Bat ${String.format(Locale.US, "%.1f", snapshot.batteryTempC)}°"
        val voltPart = "${String.format(Locale.US, "%.2f", snapshot.batteryVoltageV)}V"
        val ramPct = (snapshot.ramUsedRatio * 100f).toInt()

        tv.text = "$cpuPart | $batPart | $voltPart | RAM ${ramPct}%"
        tv.setTextColor(
            when {
                snapshot.batteryTempC >= 44f || snapshot.thermalStatus.level >= ThermalStatusLevel.SEVERE.level ->
                    Color.rgb(255, 95, 95)
                snapshot.batteryTempC >= 40f || snapshot.thermalStatus.level >= ThermalStatusLevel.LIGHT.level ->
                    Color.rgb(255, 200, 75)
                else -> Color.WHITE
            }
        )
    }

    fun hide() {
        val v = rootView ?: return
        runCatching { windowManager.removeView(v) }
        rootView = null
        infoText = null
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
