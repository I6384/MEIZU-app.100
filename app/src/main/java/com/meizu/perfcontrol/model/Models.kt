package com.meizu.perfcontrol.model

import kotlinx.serialization.Serializable

@Serializable
enum class PerfProfile(
    val displayName: String,
    val shortName: String,
    val description: String
) {
    STOCK(
        displayName = "通常 (Stock)",
        shortName = "通常",
        description = "標準ガバナー(schedutil)とサーマル保護を有効化"
    ),
    PERFORMANCE(
        displayName = "高負荷 (Performance)",
        shortName = "高負荷",
        description = "下限クロック引き上げ・Fixed Performance・サーマル緩和"
    ),
    EXTREME(
        displayName = "極限解除 (Extreme)",
        shortName = "極限",
        description = "全クラスタ/GPU最大固定・サーマルサービス/デーモン停止"
    ),
    COOLDOWN(
        displayName = "冷却セーフ (Cooldown)",
        shortName = "冷却",
        description = "上限クロック抑制・サーマル保護を強制復元"
    )
}

enum class ThermalCategory {
    SOC, CPU, GPU, BATTERY, SKIN, OTHER
}

data class ThermalZoneReading(
    val zoneName: String,
    val type: String,
    val tempC: Float,
    val category: ThermalCategory,
    val mode: String? = null
)

data class CpuClusterInfo(
    val policyName: String,
    val label: String,
    val relatedCpus: String,
    val curFreqKhz: Long,
    val minFreqKhz: Long,
    val maxFreqKhz: Long,
    val hardwareMinKhz: Long,
    val hardwareMaxKhz: Long,
    val governor: String,
    val availableGovernors: List<String>,
    val availableFreqsKhz: List<Long>
)

data class GpuInfo(
    val curFreqHz: Long,
    val minFreqHz: Long,
    val maxFreqHz: Long,
    val hardwareMinHz: Long,
    val hardwareMaxHz: Long,
    val governor: String,
    val availableGovernors: List<String>,
    val availableFreqsHz: List<Long>,
    val throttlingEnabled: Boolean?
)

data class TelemetrySnapshot(
    val timestampMs: Long,
    val batteryTempC: Float,
    val socPeakTempC: Float,
    val gpuTempC: Float?,
    val skinTempC: Float?,
    val thermalZones: List<ThermalZoneReading>,
    val cpuClusters: List<CpuClusterInfo>,
    val gpu: GpuInfo?,
    val isSimulated: Boolean = false
)

@Serializable
data class ThermalGuardConfig(
    val enabled: Boolean = true,
    val pollIntervalMs: Long = 2000L,
    val batteryWarnC: Float = 42.0f,
    val batteryCriticalC: Float = 45.0f,
    val socWarnC: Float = 85.0f,
    val socCriticalC: Float = 95.0f,
    val hysteresisC: Float = 3.0f,
    val autoRestoreAfterCooldown: Boolean = false,
    val criticalTargetProfile: PerfProfile = PerfProfile.COOLDOWN
)

enum class ThermalGuardState {
    NORMAL,
    WARNING,
    CRITICAL_TRIGGERED
}

@Serializable
data class CustomCommand(
    val id: String,
    val name: String,
    val command: String,
    val attachedProfile: PerfProfile? = null,
    val enabled: Boolean = true
)

data class ShellResult(
    val command: String,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val isDryRun: Boolean = false
) {
    val isSuccess: Boolean get() = exitCode == 0
}

data class CommandLogEntry(
    val timestampMs: Long,
    val command: String,
    val exitCode: Int,
    val output: String,
    val isDryRun: Boolean
)
