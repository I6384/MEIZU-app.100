package com.meizu.perfcontrol.engine

import com.meizu.perfcontrol.model.ThermalCategory
import java.util.Locale

object SysfsParser {

    fun parseThermalTemp(raw: String, isBatteryTenths: Boolean = false): Float? {
        val value = raw.trim().toFloatOrNull() ?: return null
        if (value <= -100f || value > 200_000f) return null
        return when {
            isBatteryTenths -> if (value > 1000f) value / 1000f else value / 10f
            value >= 1000f -> value / 1000f
            value <= -1000f -> value / 1000f
            else -> value
        }
    }

    fun classifyThermalZone(type: String): ThermalCategory {
        val t = type.lowercase()
        return when {
            t.contains("battery") || t.contains("batt") -> ThermalCategory.BATTERY
            t.contains("gpu") || t.contains("gpuss") -> ThermalCategory.GPU
            t.contains("skin") || t.contains("xo-therm") || t.contains("quiet-therm") ||
                t.contains("shell") || t.contains("case") -> ThermalCategory.SKIN
            t.contains("cpu") || t.contains("apc") || t.contains("cpuss") -> ThermalCategory.CPU
            t.contains("soc") || t.contains("tsens") || t.contains("nsphvx") ||
                t.contains("ddr") -> ThermalCategory.SOC
            else -> ThermalCategory.OTHER
        }
    }

    /**
     * Parses first line of /proc/stat ("cpu  user nice system idle iowait irq softirq steal ...")
     * Returns Pair(totalTicks, idleTicks).
     */
    fun parseProcStatCpuLine(line: String): Pair<Long, Long>? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 5 || parts[0] != "cpu") return null
        val nums = parts.drop(1).mapNotNull { it.toLongOrNull() }
        if (nums.size < 4) return null
        val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
        val total = nums.sum()
        return total to idle
    }

    /**
     * Parses /sys/class/kgsl/kgsl-3d0/gpubusy ("<busy> <total>") into 0..100%.
     */
    fun parseGpuBusy(raw: String): Int? {
        val parts = raw.trim().split(Regex("\\s+"))
        if (parts.size < 2) return null
        val busy = parts[0].toLongOrNull() ?: return null
        val total = parts[1].toLongOrNull() ?: return null
        if (total <= 0L) return null
        return ((busy.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    fun formatGb(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f GB", gb)
    }

    fun formatPercent(used: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((used.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        val bps = bytesPerSec.coerceAtLeast(0L)
        return when {
            bps >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB/s", bps / (1024.0 * 1024.0))
            bps >= 1024L -> String.format(Locale.US, "%.1f KB/s", bps / 1024.0)
            else -> "$bps B/s"
        }
    }
}
