package com.meizu.perfcontrol.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.meizu.perfcontrol.model.MonitorSnapshot
import com.meizu.perfcontrol.model.ThermalCategory
import com.meizu.perfcontrol.model.ThermalStatusLevel
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

class HardwareMonitor(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    private var prevCpuTotal: Long = 0L
    private var prevCpuIdle: Long = 0L
    private var prevNetTimeMs: Long = 0L
    private var prevRxBytes: Long = -1L
    private var prevTxBytes: Long = -1L

    @Volatile
    var latestPingMs: Int? = null
        private set

    fun measurePingMs(): Int? {
        val targets = listOf("1.1.1.1" to 443, "8.8.8.8" to 53)
        for ((host, port) in targets) {
            val rtt = runCatching {
                val startNs = System.nanoTime()
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(host, port), 1500)
                }
                ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
            }.getOrNull()
            if (rtt != null) {
                latestPingMs = rtt
                return rtt
            }
        }
        latestPingMs = null
        return null
    }

    fun readSnapshot(): MonitorSnapshot {
        val nowMs = System.currentTimeMillis()

        // 1. Battery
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

        // 2. Thermal Status & Headroom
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

        // 3. Best-effort non-root sysfs reads
        val (cpuTempC, gpuTempC) = readReadableSysfsTemps()
        val (cpuFreqMhz, cpuFreqRatioPct) = readCpuFreqAndRatio()
        val cpuUsagePct = readCpuUsageFromProcStat() ?: cpuFreqRatioPct
        val (gpuFreqMhz, gpuUsagePct) = readGpuFreqAndUsage()

        // 4. RAM & ROM
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)
        val ramTotal = memInfo.totalMem
        val ramUsed = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val romTotal = statFs.totalBytes
        val romUsed = (statFs.totalBytes - statFs.availableBytes).coerceAtLeast(0L)

        // 5. Network DL / UL throughput
        val (dlBps, ulBps) = readNetworkThroughput(nowMs)

        return MonitorSnapshot(
            timestampMs = nowMs,
            cpuTempC = cpuTempC,
            cpuFreqMhz = cpuFreqMhz,
            cpuUsagePct = cpuUsagePct,
            gpuTempC = gpuTempC,
            gpuFreqMhz = gpuFreqMhz,
            gpuUsagePct = gpuUsagePct,
            thermalHeadroom = headroom,
            thermalStatus = thermalStatus,
            batteryTempC = batteryTempC,
            batteryVoltageMv = voltageMv,
            batteryLevelPct = levelPct,
            batteryCurrentMa = currentMa,
            ramUsedBytes = ramUsed,
            ramTotalBytes = ramTotal,
            romUsedBytes = romUsed,
            romTotalBytes = romTotal,
            pingMs = latestPingMs,
            downloadBytesPerSec = dlBps,
            uploadBytesPerSec = ulBps
        )
    }

    private fun readNetworkThroughput(nowMs: Long): Pair<Long, Long> {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) {
            return 0L to 0L
        }
        if (prevRxBytes < 0L || prevNetTimeMs <= 0L) {
            prevRxBytes = rx
            prevTxBytes = tx
            prevNetTimeMs = nowMs
            return 0L to 0L
        }
        val elapsedMs = (nowMs - prevNetTimeMs).coerceAtLeast(1L)
        val dlBps = (((rx - prevRxBytes).coerceAtLeast(0L)) * 1000L) / elapsedMs
        val ulBps = (((tx - prevTxBytes).coerceAtLeast(0L)) * 1000L) / elapsedMs
        prevRxBytes = rx
        prevTxBytes = tx
        prevNetTimeMs = nowMs
        return dlBps to ulBps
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

    private fun readCpuFreqAndRatio(): Pair<Int?, Int?> {
        var maxCurKhz = 0L
        var sumCurKhz = 0L
        var sumMaxKhz = 0L
        var count = 0

        runCatching {
            for (i in 0 until 8) {
                val curFile = File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
                val maxFile = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
                val cur = runCatching { curFile.readText().trim().toLongOrNull() }.getOrNull() ?: continue
                val max = runCatching { maxFile.readText().trim().toLongOrNull() }.getOrNull() ?: cur
                if (cur > maxCurKhz) maxCurKhz = cur
                sumCurKhz += cur
                sumMaxKhz += max.coerceAtLeast(1L)
                count++
            }
        }

        if (count == 0) return null to null
        val freqMhz = (maxCurKhz / 1000L).toInt()
        val ratioPct = ((sumCurKhz.toDouble() / sumMaxKhz.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        return freqMhz to ratioPct
    }

    private fun readCpuUsageFromProcStat(): Int? {
        val line = runCatching { File("/proc/stat").bufferedReader().use { it.readLine() } }.getOrNull()
            ?: return null
        val (total, idle) = SysfsParser.parseProcStatCpuLine(line) ?: return null
        val diffTotal = total - prevCpuTotal
        val diffIdle = idle - prevCpuIdle
        prevCpuTotal = total
        prevCpuIdle = idle
        if (diffTotal <= 0L || prevCpuTotal == diffTotal) return null
        val usedPct = (((diffTotal - diffIdle).toDouble() / diffTotal.toDouble()) * 100.0).toInt()
        return usedPct.coerceIn(0, 100)
    }

    private fun readGpuFreqAndUsage(): Pair<Int?, Int?> {
        var freqMhz: Int? = null
        var maxHz = 0L
        var curHz = 0L

        runCatching {
            val curRaw = File("/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq").readText().trim().toLongOrNull()
                ?: File("/sys/class/kgsl/kgsl-3d0/gpuclk").readText().trim().toLongOrNull()
            if (curRaw != null && curRaw > 0L) {
                curHz = curRaw
                freqMhz = (curRaw / 1_000_000L).toInt()
            }
            maxHz = File("/sys/class/kgsl/kgsl-3d0/devfreq/max_freq").readText().trim().toLongOrNull() ?: 0L
        }

        val busyPct = runCatching {
            val raw = File("/sys/class/kgsl/kgsl-3d0/gpubusy").readText()
            SysfsParser.parseGpuBusy(raw)
        }.getOrNull() ?: if (curHz > 0L && maxHz > 0L) {
            ((curHz.toDouble() / maxHz.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else {
            null
        }

        return freqMhz to busyPct
    }
}
