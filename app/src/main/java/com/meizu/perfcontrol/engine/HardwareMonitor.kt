package com.meizu.perfcontrol.engine

import com.meizu.perfcontrol.model.CpuClusterInfo
import com.meizu.perfcontrol.model.GpuInfo
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalCategory
import com.meizu.perfcontrol.model.ThermalZoneReading
import com.meizu.perfcontrol.shell.ShellExecutor
import kotlin.math.sin

class HardwareMonitor(
    private val shell: ShellExecutor
) {
    private var simTick = 0

    companion object {
        private val TELEMETRY_SCRIPT = """
            echo "===BATTERY==="
            if [ -r /sys/class/power_supply/battery/temp ]; then
              echo "temp=$(cat /sys/class/power_supply/battery/temp 2>/dev/null)"
            fi
            echo "===THERMAL==="
            for z in /sys/class/thermal/thermal_zone*; do
              [ -d "${'$'}z" ] || continue
              zn=${'$'}{z##*/}
              tp=$(cat "${'$'}z/type" 2>/dev/null)
              tm=$(cat "${'$'}z/temp" 2>/dev/null)
              md=$(cat "${'$'}z/mode" 2>/dev/null)
              [ -n "${'$'}tm" ] && echo "${'$'}zn|${'$'}tp|${'$'}tm|${'$'}md"
            done
            echo "===CPU==="
            for p in /sys/devices/system/cpu/cpufreq/policy*; do
              [ -d "${'$'}p" ] || continue
              pn=${'$'}{p##*/}
              rc=$(cat "${'$'}p/related_cpus" 2>/dev/null)
              cf=$(cat "${'$'}p/scaling_cur_freq" 2>/dev/null)
              mn=$(cat "${'$'}p/scaling_min_freq" 2>/dev/null)
              mx=$(cat "${'$'}p/scaling_max_freq" 2>/dev/null)
              hmn=$(cat "${'$'}p/cpuinfo_min_freq" 2>/dev/null)
              hmx=$(cat "${'$'}p/cpuinfo_max_freq" 2>/dev/null)
              gv=$(cat "${'$'}p/scaling_governor" 2>/dev/null)
              ag=$(cat "${'$'}p/scaling_available_governors" 2>/dev/null)
              af=$(cat "${'$'}p/scaling_available_frequencies" 2>/dev/null)
              echo "${'$'}pn|${'$'}rc|${'$'}cf|${'$'}mn|${'$'}mx|${'$'}hmn|${'$'}hmx|${'$'}gv|${'$'}ag|${'$'}af"
            done
            echo "===GPU==="
            if [ -d /sys/class/kgsl/kgsl-3d0/devfreq ]; then
              g="/sys/class/kgsl/kgsl-3d0/devfreq"
              gcf=$(cat "${'$'}g/cur_freq" 2>/dev/null)
              gmn=$(cat "${'$'}g/min_freq" 2>/dev/null)
              gmx=$(cat "${'$'}g/max_freq" 2>/dev/null)
              ggv=$(cat "${'$'}g/governor" 2>/dev/null)
              gag=$(cat "${'$'}g/available_governors" 2>/dev/null)
              gaf=$(cat "${'$'}g/available_frequencies" 2>/dev/null)
              gth=$(cat "/sys/class/kgsl/kgsl-3d0/throttling" 2>/dev/null)
              echo "${'$'}gcf|${'$'}gmn|${'$'}gmx|${'$'}ggv|${'$'}gag|${'$'}gaf|${'$'}gth"
            fi
        """.trimIndent()
    }

    suspend fun readSnapshot(): TelemetrySnapshot {
        if (shell.dryRun) {
            return createSimulatedSnapshot()
        }
        val res = shell.exec(TELEMETRY_SCRIPT)
        if (!res.isSuccess || res.stdout.isBlank()) {
            return createSimulatedSnapshot()
        }
        val parsed = SysfsParser.parseBatchedTelemetry(res.stdout)
        return if (parsed.thermalZones.isEmpty() && parsed.cpuClusters.isEmpty()) {
            createSimulatedSnapshot()
        } else {
            parsed
        }
    }

    private fun createSimulatedSnapshot(): TelemetrySnapshot {
        simTick++
        val wave = sin(simTick * 0.35).toFloat()
        val socTemp = 64.5f + wave * 6.0f
        val gpuTemp = 58.0f + wave * 5.0f
        val batTemp = 36.8f + wave * 1.4f
        val skinTemp = 39.2f + wave * 1.5f

        val zones = listOf(
            ThermalZoneReading("thermal_zone0", "cpu-1-0-usr", socTemp, ThermalCategory.CPU, "enabled"),
            ThermalZoneReading("thermal_zone12", "gpuss-0-usr", gpuTemp, ThermalCategory.GPU, "enabled"),
            ThermalZoneReading("thermal_zone25", "socd", socTemp - 2.0f, ThermalCategory.SOC, "enabled"),
            ThermalZoneReading("thermal_zone30", "xo-therm-adc", skinTemp, ThermalCategory.SKIN, "enabled"),
            ThermalZoneReading("thermal_zone34", "battery", batTemp, ThermalCategory.BATTERY, "enabled")
        )

        val clusters = listOf(
            CpuClusterInfo(
                policyName = "policy0",
                label = "Efficiency (A520) [policy0]",
                relatedCpus = "0 1",
                curFreqKhz = 1_516_800L,
                minFreqKhz = 307_200L,
                maxFreqKhz = 2_265_600L,
                hardwareMinKhz = 307_200L,
                hardwareMaxKhz = 2_265_600L,
                governor = "schedutil",
                availableGovernors = listOf("schedutil", "performance", "powersave"),
                availableFreqsKhz = listOf(307_200L, 844_800L, 1_516_800L, 2_265_600L)
            ),
            CpuClusterInfo(
                policyName = "policy2",
                label = "Performance (A720) [policy2]",
                relatedCpus = "2 3 4 5 6",
                curFreqKhz = 2_496_000L,
                minFreqKhz = 518_400L,
                maxFreqKhz = 3_148_800L,
                hardwareMinKhz = 518_400L,
                hardwareMaxKhz = 3_148_800L,
                governor = "schedutil",
                availableGovernors = listOf("schedutil", "performance", "powersave"),
                availableFreqsKhz = listOf(518_400L, 1_363_200L, 2_496_000L, 3_148_800L)
            ),
            CpuClusterInfo(
                policyName = "policy7",
                label = "Prime (X4) [policy7]",
                relatedCpus = "7",
                curFreqKhz = 2_841_600L,
                minFreqKhz = 691_200L,
                maxFreqKhz = 3_302_400L,
                hardwareMinKhz = 691_200L,
                hardwareMaxKhz = 3_302_400L,
                governor = "schedutil",
                availableGovernors = listOf("schedutil", "performance", "powersave"),
                availableFreqsKhz = listOf(691_200L, 1_651_200L, 2_841_600L, 3_302_400L)
            )
        )

        val gpu = GpuInfo(
            curFreqHz = 680_000_000L,
            minFreqHz = 220_000_000L,
            maxFreqHz = 903_000_000L,
            hardwareMinHz = 220_000_000L,
            hardwareMaxHz = 903_000_000L,
            governor = "msm-adreno-tz",
            availableGovernors = listOf("msm-adreno-tz", "performance", "powersave"),
            availableFreqsHz = listOf(220_000_000L, 443_000_000L, 680_000_000L, 903_000_000L),
            throttlingEnabled = true
        )

        return TelemetrySnapshot(
            timestampMs = System.currentTimeMillis(),
            batteryTempC = batTemp,
            socPeakTempC = socTemp,
            gpuTempC = gpuTemp,
            skinTempC = skinTemp,
            thermalZones = zones,
            cpuClusters = clusters,
            gpu = gpu,
            isSimulated = true
        )
    }
}
