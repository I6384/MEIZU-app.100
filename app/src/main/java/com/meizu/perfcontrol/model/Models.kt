package com.meizu.perfcontrol.model

enum class ThermalStatusLevel(
    val label: String,
    val level: Int
) {
    NONE("正常 (制限なし)", 0),
    LIGHT("軽度 (Light)", 1),
    MODERATE("中度 (Moderate)", 2),
    SEVERE("高温 (Severe)", 3),
    CRITICAL("危険 (Critical)", 4),
    EMERGENCY("緊急 (Emergency)", 5),
    SHUTDOWN("停止直前 (Shutdown)", 6);

    companion object {
        fun fromPlatformStatus(status: Int): ThermalStatusLevel {
            return entries.firstOrNull { it.level == status } ?: NONE
        }
    }
}

enum class ThermalCategory {
    SOC, CPU, GPU, BATTERY, SKIN, OTHER
}

data class MonitorSnapshot(
    val timestampMs: Long,
    val cpuTempC: Float?,
    val gpuTempC: Float?,
    val thermalHeadroom: Float?,
    val thermalStatus: ThermalStatusLevel,
    val batteryTempC: Float,
    val batteryVoltageMv: Int,
    val batteryLevelPct: Int,
    val batteryCurrentMa: Int?,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val romUsedBytes: Long,
    val romTotalBytes: Long
) {
    val batteryVoltageV: Float get() = batteryVoltageMv / 1000f
    val ramUsedRatio: Float get() = if (ramTotalBytes > 0) (ramUsedBytes.toFloat() / ramTotalBytes).coerceIn(0f, 1f) else 0f
    val romUsedRatio: Float get() = if (romTotalBytes > 0) (romUsedBytes.toFloat() / romTotalBytes).coerceIn(0f, 1f) else 0f
}
