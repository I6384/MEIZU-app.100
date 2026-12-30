package com.meizu.perfcontrol.engine

import com.meizu.perfcontrol.model.CpuClusterInfo
import com.meizu.perfcontrol.model.CustomCommand
import com.meizu.perfcontrol.model.GpuInfo
import com.meizu.perfcontrol.model.PerfProfile
import com.meizu.perfcontrol.model.ShellResult
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalGuardConfig
import com.meizu.perfcontrol.model.ThermalGuardState
import com.meizu.perfcontrol.shell.ShellExecutor

class ProfileEngine(
    private val shell: ShellExecutor
) {

    fun buildProfileCommands(
        profile: PerfProfile,
        clusters: List<CpuClusterInfo>,
        gpu: GpuInfo?
    ): List<String> {
        val cmds = mutableListOf<String>()

        when (profile) {
            PerfProfile.STOCK -> {
                clusters.forEach { c ->
                    val base = "/sys/devices/system/cpu/cpufreq/${c.policyName}"
                    val gov = if ("schedutil" in c.availableGovernors) "schedutil"
                    else c.availableGovernors.firstOrNull() ?: c.governor
                    cmds += "echo '$gov' > $base/scaling_governor 2>/dev/null"
                    if (c.hardwareMaxKhz > 0) cmds += "echo ${c.hardwareMaxKhz} > $base/scaling_max_freq 2>/dev/null"
                    if (c.hardwareMinKhz > 0) cmds += "echo ${c.hardwareMinKhz} > $base/scaling_min_freq 2>/dev/null"
                }
                if (gpu != null) {
                    val g = "/sys/class/kgsl/kgsl-3d0/devfreq"
                    val gov = if ("msm-adreno-tz" in gpu.availableGovernors) "msm-adreno-tz"
                    else gpu.availableGovernors.firstOrNull() ?: gpu.governor
                    cmds += "echo '$gov' > $g/governor 2>/dev/null"
                    if (gpu.hardwareMaxHz > 0) cmds += "echo ${gpu.hardwareMaxHz} > $g/max_freq 2>/dev/null"
                    if (gpu.hardwareMinHz > 0) cmds += "echo ${gpu.hardwareMinHz} > $g/min_freq 2>/dev/null"
                    cmds += "echo 1 > /sys/class/kgsl/kgsl-3d0/throttling 2>/dev/null"
                }
                cmds += "cmd power set-fixed-performance-mode-enabled false"
                cmds += "cmd thermalservice reset"
                cmds += "for z in /sys/class/thermal/thermal_zone*/mode; do echo enabled > \"${'$'}z\" 2>/dev/null; done; true"
                cmds += "start vendor.thermal-engine 2>/dev/null; start thermal-engine 2>/dev/null; start qti-thermal 2>/dev/null; true"
            }

            PerfProfile.PERFORMANCE -> {
                clusters.forEach { c ->
                    val base = "/sys/devices/system/cpu/cpufreq/${c.policyName}"
                    val gov = if ("schedutil" in c.availableGovernors) "schedutil"
                    else if ("performance" in c.availableGovernors) "performance"
                    else c.governor
                    val targetMin = nearestFreq(c.availableFreqsKhz, (c.hardwareMaxKhz * 0.45).toLong())
                        ?: c.hardwareMinKhz
                    cmds += "echo '$gov' > $base/scaling_governor 2>/dev/null"
                    if (c.hardwareMaxKhz > 0) cmds += "echo ${c.hardwareMaxKhz} > $base/scaling_max_freq 2>/dev/null"
                    if (targetMin > 0) cmds += "echo $targetMin > $base/scaling_min_freq 2>/dev/null"
                }
                if (gpu != null) {
                    val g = "/sys/class/kgsl/kgsl-3d0/devfreq"
                    val gov = if ("msm-adreno-tz" in gpu.availableGovernors) "msm-adreno-tz" else gpu.governor
                    val targetMin = nearestFreq(gpu.availableFreqsHz, (gpu.hardwareMaxHz * 0.5).toLong())
                        ?: gpu.hardwareMinHz
                    cmds += "echo '$gov' > $g/governor 2>/dev/null"
                    if (gpu.hardwareMaxHz > 0) cmds += "echo ${gpu.hardwareMaxHz} > $g/max_freq 2>/dev/null"
                    if (targetMin > 0) cmds += "echo $targetMin > $g/min_freq 2>/dev/null"
                    cmds += "echo 0 > /sys/class/kgsl/kgsl-3d0/throttling 2>/dev/null"
                }
                cmds += "cmd power set-fixed-performance-mode-enabled true"
                cmds += "cmd thermalservice override-status 0"
            }

            PerfProfile.EXTREME -> {
                clusters.forEach { c ->
                    val base = "/sys/devices/system/cpu/cpufreq/${c.policyName}"
                    val gov = if ("performance" in c.availableGovernors) "performance" else c.governor
                    cmds += "echo '$gov' > $base/scaling_governor 2>/dev/null"
                    if (c.hardwareMaxKhz > 0) {
                        cmds += "echo ${c.hardwareMaxKhz} > $base/scaling_max_freq 2>/dev/null"
                        cmds += "echo ${c.hardwareMaxKhz} > $base/scaling_min_freq 2>/dev/null"
                    }
                }
                if (gpu != null) {
                    val g = "/sys/class/kgsl/kgsl-3d0/devfreq"
                    val gov = if ("performance" in gpu.availableGovernors) "performance" else gpu.governor
                    cmds += "echo '$gov' > $g/governor 2>/dev/null"
                    if (gpu.hardwareMaxHz > 0) {
                        cmds += "echo ${gpu.hardwareMaxHz} > $g/max_freq 2>/dev/null"
                        cmds += "echo ${gpu.hardwareMaxHz} > $g/min_freq 2>/dev/null"
                    }
                    cmds += "echo 0 > /sys/class/kgsl/kgsl-3d0/throttling 2>/dev/null"
                }
                cmds += "cmd power set-fixed-performance-mode-enabled true"
                cmds += "cmd thermalservice override-status 0"
                cmds += "stop vendor.thermal-engine 2>/dev/null; stop thermal-engine 2>/dev/null; stop qti-thermal 2>/dev/null; stop mi_thermald 2>/dev/null; true"
                cmds += "for z in /sys/class/thermal/thermal_zone*/mode; do echo disabled > \"${'$'}z\" 2>/dev/null; done; true"
            }

            PerfProfile.COOLDOWN -> {
                clusters.forEach { c ->
                    val base = "/sys/devices/system/cpu/cpufreq/${c.policyName}"
                    val gov = if ("schedutil" in c.availableGovernors) "schedutil"
                    else if ("powersave" in c.availableGovernors) "powersave"
                    else c.governor
                    val safeMax = nearestFreq(c.availableFreqsKhz, (c.hardwareMaxKhz * 0.60).toLong())
                        ?: c.hardwareMaxKhz
                    cmds += "echo '$gov' > $base/scaling_governor 2>/dev/null"
                    if (c.hardwareMinKhz > 0) cmds += "echo ${c.hardwareMinKhz} > $base/scaling_min_freq 2>/dev/null"
                    if (safeMax > 0) cmds += "echo $safeMax > $base/scaling_max_freq 2>/dev/null"
                }
                if (gpu != null) {
                    val g = "/sys/class/kgsl/kgsl-3d0/devfreq"
                    val gov = if ("msm-adreno-tz" in gpu.availableGovernors) "msm-adreno-tz" else gpu.governor
                    val safeMax = nearestFreq(gpu.availableFreqsHz, (gpu.hardwareMaxHz * 0.50).toLong())
                        ?: gpu.hardwareMaxHz
                    cmds += "echo '$gov' > $g/governor 2>/dev/null"
                    if (gpu.hardwareMinHz > 0) cmds += "echo ${gpu.hardwareMinHz} > $g/min_freq 2>/dev/null"
                    if (safeMax > 0) cmds += "echo $safeMax > $g/max_freq 2>/dev/null"
                    cmds += "echo 1 > /sys/class/kgsl/kgsl-3d0/throttling 2>/dev/null"
                }
                cmds += "cmd power set-fixed-performance-mode-enabled false"
                cmds += "cmd thermalservice reset"
                cmds += "for z in /sys/class/thermal/thermal_zone*/mode; do echo enabled > \"${'$'}z\" 2>/dev/null; done; true"
                cmds += "start vendor.thermal-engine 2>/dev/null; start thermal-engine 2>/dev/null; start qti-thermal 2>/dev/null; true"
            }
        }

        return cmds
    }

    suspend fun applyProfile(
        profile: PerfProfile,
        clusters: List<CpuClusterInfo>,
        gpu: GpuInfo?,
        customCommands: List<CustomCommand> = emptyList()
    ): List<ShellResult> {
        val baseCmds = buildProfileCommands(profile, clusters, gpu)
        val extraCmds = customCommands
            .filter { it.enabled && it.attachedProfile == profile && it.command.isNotBlank() }
            .map { it.command }
        return shell.execBatch(baseCmds + extraCmds)
    }

    suspend fun setCpuCluster(
        policyName: String,
        governor: String? = null,
        minFreqKhz: Long? = null,
        maxFreqKhz: Long? = null
    ): List<ShellResult> {
        val base = "/sys/devices/system/cpu/cpufreq/$policyName"
        val cmds = mutableListOf<String>()
        if (governor != null) cmds += "echo '$governor' > $base/scaling_governor"
        if (maxFreqKhz != null) cmds += "echo $maxFreqKhz > $base/scaling_max_freq"
        if (minFreqKhz != null) cmds += "echo $minFreqKhz > $base/scaling_min_freq"
        return shell.execBatch(cmds)
    }

    suspend fun setGpu(
        governor: String? = null,
        minFreqHz: Long? = null,
        maxFreqHz: Long? = null,
        throttlingEnabled: Boolean? = null
    ): List<ShellResult> {
        val g = "/sys/class/kgsl/kgsl-3d0/devfreq"
        val cmds = mutableListOf<String>()
        if (governor != null) cmds += "echo '$governor' > $g/governor"
        if (maxFreqHz != null) cmds += "echo $maxFreqHz > $g/max_freq"
        if (minFreqHz != null) cmds += "echo $minFreqHz > $g/min_freq"
        if (throttlingEnabled != null) {
            cmds += "echo ${if (throttlingEnabled) 1 else 0} > /sys/class/kgsl/kgsl-3d0/throttling"
        }
        return shell.execBatch(cmds)
    }

    companion object {
        fun nearestFreq(available: List<Long>, target: Long): Long? {
            if (available.isEmpty()) return null
            return available.minByOrNull { kotlin.math.abs(it - target) }
        }

        fun evaluateThermalGuard(
            snapshot: TelemetrySnapshot,
            config: ThermalGuardConfig,
            currentState: ThermalGuardState
        ): ThermalGuardState {
            if (!config.enabled) return ThermalGuardState.NORMAL

            val bat = snapshot.batteryTempC
            val soc = snapshot.socPeakTempC

            if (bat >= config.batteryCriticalC || soc >= config.socCriticalC) {
                return ThermalGuardState.CRITICAL_TRIGGERED
            }

            if (currentState == ThermalGuardState.CRITICAL_TRIGGERED) {
                val batRecovered = bat <= (config.batteryCriticalC - config.hysteresisC)
                val socRecovered = soc <= (config.socCriticalC - config.hysteresisC)
                if (!(batRecovered && socRecovered)) {
                    return ThermalGuardState.CRITICAL_TRIGGERED
                }
            }

            return if (bat >= config.batteryWarnC || soc >= config.socWarnC) {
                ThermalGuardState.WARNING
            } else {
                ThermalGuardState.NORMAL
            }
        }
    }
}
