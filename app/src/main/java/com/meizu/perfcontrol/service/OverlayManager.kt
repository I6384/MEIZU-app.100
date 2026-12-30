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
import com.meizu.perfcontrol.model.PerfProfile
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalGuardState
import kotlin.math.abs

class OverlayManager(
    private val context: Context,
    private val onCycleProfile: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: LinearLayout? = null
    private var tempText: TextView? = null
    private var profileBadge: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    val isShowing: Boolean get() = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (rootView != null) return
        if (!Settings.canDrawOverlays(context)) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = dp(10)
            val padV = dp(6)
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.argb(215, 20, 24, 32))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.argb(120, 90, 180, 255))
            }
        }

        val tvTemp = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            text = "SoC --°C | Bat --°C"
        }

        val tvProfile = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            val pH = dp(8)
            val pV = dp(3)
            setPadding(pH, pV, pH, pV)
            background = GradientDrawable().apply {
                setColor(Color.rgb(45, 110, 220))
                cornerRadius = dp(10).toFloat()
            }
            text = "通常"
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(8)
            }
            layoutParams = lp
            setOnClickListener { onCycleProfile() }
        }

        container.addView(tvTemp)
        container.addView(tvProfile)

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
        var moved = false

        container.setOnTouchListener { _: View, event: MotionEvent ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onCycleProfile()
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            rootView = container
            tempText = tvTemp
            profileBadge = tvProfile
            layoutParams = params
        }
    }

    fun update(
        snapshot: TelemetrySnapshot?,
        profile: PerfProfile,
        guardState: ThermalGuardState
    ) {
        val tvTemp = tempText ?: return
        val tvProfile = profileBadge ?: return

        if (snapshot != null) {
            val soc = String.format("%.1f", snapshot.socPeakTempC)
            val bat = String.format("%.1f", snapshot.batteryTempC)
            val maxCpuGhz = snapshot.cpuClusters.maxOfOrNull { it.curFreqKhz }?.let {
                String.format("%.2fG", it / 1_000_000f)
            } ?: "--"
            tvTemp.text = "SoC ${soc}°C  Bat ${bat}°C  $maxCpuGhz"
            tvTemp.setTextColor(
                when (guardState) {
                    ThermalGuardState.CRITICAL_TRIGGERED -> Color.rgb(255, 95, 95)
                    ThermalGuardState.WARNING -> Color.rgb(255, 200, 75)
                    ThermalGuardState.NORMAL -> Color.WHITE
                }
            )
        }

        tvProfile.text = profile.shortName
        val badgeColor = when (profile) {
            PerfProfile.STOCK -> Color.rgb(55, 125, 220)
            PerfProfile.PERFORMANCE -> Color.rgb(235, 140, 30)
            PerfProfile.EXTREME -> Color.rgb(220, 50, 65)
            PerfProfile.COOLDOWN -> Color.rgb(40, 165, 130)
        }
        (tvProfile.background as? GradientDrawable)?.setColor(badgeColor)
    }

    fun hide() {
        val v = rootView ?: return
        runCatching { windowManager.removeView(v) }
        rootView = null
        tempText = null
        profileBadge = null
        layoutParams = null
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
