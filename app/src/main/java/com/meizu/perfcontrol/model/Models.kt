package com.meizu.perfcontrol.model

enum class ThermalStatusLevel(
    val label: String,
    val level: Int
) {
    NONE("正常", 0),
    LIGHT("軽度", 1),
    MODERATE("中度", 2),
    SEVERE("高温", 3),
    CRITICAL("危険", 4),
    EMERGENCY("緊急", 5),
    SHUTDOWN("停止直前", 6);

    companion object {
        fun fromPlatformStatus(status: Int): ThermalStatusLevel {
            return entries.firstOrNull { it.level == status } ?: NONE
        }
    }
}

enum class ThermalCategory {
    SOC, CPU, GPU, BATTERY, SKIN, OTHER
}

data class ThermalSensorInfo(
    val zoneName: String,
    val type: String,
    val tempC: Float,
    val category: ThermalCategory
)

data class MonitorSnapshot(
    val timestampMs: Long,
    val cpuTempC: Float?,
    val cpuFreqMhz: Int?,
    val cpuUsagePct: Int?,
    val gpuTempC: Float?,
    val gpuFreqMhz: Int?,
    val gpuUsagePct: Int?,
    val thermalHeadroom: Float?,
    val thermalStatus: ThermalStatusLevel,
    val availableSensors: List<ThermalSensorInfo>,
    val batteryTempC: Float,
    val batteryVoltageMv: Int,
    val batteryLevelPct: Int,
    val batteryCurrentMa: Int?,
    val batteryMaxCapacityMah: Int?,
    val isCharging: Boolean,
    val chargingStatusText: String,
    val ramUsedBytes: Long,
    val ramTotalBytes: Long,
    val romUsedBytes: Long,
    val romTotalBytes: Long,
    val pingMs: Int?,
    val downloadBytesPerSec: Long,
    val uploadBytesPerSec: Long
) {
    val batteryVoltageV: Float get() = batteryVoltageMv / 1000f
    val ramUsedRatio: Float get() = if (ramTotalBytes > 0) (ramUsedBytes.toFloat() / ramTotalBytes).coerceIn(0f, 1f) else 0f
    val romUsedRatio: Float get() = if (romTotalBytes > 0) (romUsedBytes.toFloat() / romTotalBytes).coerceIn(0f, 1f) else 0f
}
