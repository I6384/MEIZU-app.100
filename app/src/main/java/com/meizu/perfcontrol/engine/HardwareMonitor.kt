package com.meizu.perfcontrol.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.meizu.perfcontrol.model.MonitorSnapshot
import com.meizu.perfcontrol.model.ThermalCategory
import com.meizu.perfcontrol.model.ThermalStatusLevel
import java.io.File

class HardwareMonitor(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    fun readSnapshot(): MonitorSnapshot {
        // 1. Battery (temp, voltage, level, current) via Android API
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = rawTemp / 10f
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPct = if (level >= 0 && scale > 0) (level * 100) / scale else 0

        val currentNowRaw = runCatching {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        }.getOrNull()
        val currentMa = currentNowRaw?.let {
            if (it == Int.MIN_VALUE) null
            else if (kotlin.math.abs(it) > 10_000) it / 1000 else it
        }

        // 2. Thermal Status & Headroom (Android 10+ / 11+ non-root API)
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ThermalStatusLevel.fromPlatformStatus(powerManager.currentThermalStatus)
        } else {
            ThermalStatusLevel.NONE
        }

        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { powerManager.getThermalHeadroom(0) }
                .getOrNull()
                ?.takeIf { !it.isNaN() && it >= 0f }
        } else {
            null
        }

        // 3. Best-effort non-root sysfs thermal read (if SELinux allows any zones)
        val (cpuTempC, gpuTempC) = readReadableSysfsTemps()

        // 4. RAM usage
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val ramTotal = memInfo.totalMem
        val ramUsed = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L)

        // 5. ROM (Internal storage) usage
        val statFs = StatFs(Environment.getDataDirectory().path)
        val romTotal = statFs.totalBytes
        val romUsed = (statFs.totalBytes - statFs.availableBytes).coerceAtLeast(0L)

        return MonitorSnapshot(
            timestampMs = System.currentTimeMillis(),
            cpuTempC = cpuTempC,
            gpuTempC = gpuTempC,
            thermalHeadroom = headroom,
            thermalStatus = thermalStatus,
            batteryTempC = batteryTempC,
            batteryVoltageMv = voltageMv,
            batteryLevelPct = levelPct,
            batteryCurrentMa = currentMa,
            ramUsedBytes = ramUsed,
            ramTotalBytes = ramTotal,
            romUsedBytes = romUsed,
            romTotalBytes = romTotal
        )
    }

    private fun readReadableSysfsTemps(): Pair<Float?, Float?> {
        var maxCpu: Float? = null
        var maxGpu: Float? = null
        runCatching {
            val thermalDir = File("/sys/class/thermal")
            val zones = thermalDir.listFiles { f -> f.name.startsWith("thermal_zone") } ?: return@runCatching
            for (z in zones) {
                val type = runCatching { File(z, "type").readText().trim() }.getOrNull() ?: continue
                val tempRaw = runCatching { File(z, "temp").readText().trim() }.getOrNull() ?: continue
                val temp = SysfsParser.parseThermalTemp(tempRaw) ?: continue
                if (temp <= -40f || temp >= 150f) continue
                when (SysfsParser.classifyThermalZone(type)) {
                    ThermalCategory.CPU, ThermalCategory.SOC -> {
                        if (maxCpu == null || temp > maxCpu!!) maxCpu = temp
                    }
                    ThermalCategory.GPU -> {
                        if (maxGpu == null || temp > maxGpu!!) maxGpu = temp
                    }
                    else -> Unit
                }
            }
        }
        return maxCpu to maxGpu
    }
}
