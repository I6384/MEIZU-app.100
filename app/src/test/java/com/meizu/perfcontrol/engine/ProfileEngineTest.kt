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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeShellExecutor : ShellExecutor {
    override var dryRun: Boolean = false
    val executed = mutableListOf<String>()

    override suspend fun isRootAvailable(): Boolean = true

    override suspend fun exec(command: String): ShellResult {
        executed.add(command)
        return ShellResult(command, 0, "ok", "")
    }

    override suspend fun execBatch(commands: List<String>): List<ShellResult> {
        return commands.map { exec(it) }
    }
}

class ProfileEngineTest {

    private val sampleClusters = listOf(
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
            availableGovernors = listOf("schedutil", "performance"),
            availableFreqsKhz = listOf(691_200L, 2_000_000L, 3_302_400L)
        )
    )

    private val sampleGpu = GpuInfo(
        curFreqHz = 680_000_000L,
        minFreqHz = 220_000_000L,
        maxFreqHz = 903_000_000L,
        hardwareMinHz = 220_000_000L,
        hardwareMaxHz = 903_000_000L,
        governor = "msm-adreno-tz",
        availableGovernors = listOf("msm-adreno-tz", "performance"),
        availableFreqsHz = listOf(220_000_000L, 680_000_000L, 903_000_000L),
        throttlingEnabled = true
    )

    @Test
    fun extremeProfile_unlocksMaxFreqAndDisablesThermal() = runTest {
        val fake = FakeShellExecutor()
        val engine = ProfileEngine(fake)
        val extra = listOf(
            CustomCommand("1", "Extra", "setprop persist.sys.perf 1", PerfProfile.EXTREME, true)
        )

        engine.applyProfile(PerfProfile.EXTREME, sampleClusters, sampleGpu, extra)

        assertTrue(fake.executed.any { it.contains("echo 'performance' > /sys/devices/system/cpu/cpufreq/policy7/scaling_governor") })
        assertTrue(fake.executed.any { it.contains("echo 3302400 > /sys/devices/system/cpu/cpufreq/policy7/scaling_min_freq") })
        assertTrue(fake.executed.any { it.contains("echo 0 > /sys/class/kgsl/kgsl-3d0/throttling") })
        assertTrue(fake.executed.any { it.contains("cmd thermalservice override-status 0") })
        assertTrue(fake.executed.any { it == "setprop persist.sys.perf 1" })
    }

    @Test
    fun evaluateThermalGuard_respectsThresholdsAndHysteresis() {
        val cfg = ThermalGuardConfig(
            enabled = true,
            batteryWarnC = 42f,
            batteryCriticalC = 45f,
            socWarnC = 85f,
            socCriticalC = 95f,
            hysteresisC = 3f
        )

        fun snap(bat: Float, soc: Float) = TelemetrySnapshot(
            timestampMs = 0L,
            batteryTempC = bat,
            socPeakTempC = soc,
            gpuTempC = null,
            skinTempC = null,
            thermalZones = emptyList(),
            cpuClusters = emptyList(),
            gpu = null
        )

        assertEquals(
            ThermalGuardState.NORMAL,
            ProfileEngine.evaluateThermalGuard(snap(38f, 70f), cfg, ThermalGuardState.NORMAL)
        )
        assertEquals(
            ThermalGuardState.WARNING,
            ProfileEngine.evaluateThermalGuard(snap(42.5f, 70f), cfg, ThermalGuardState.NORMAL)
        )
        assertEquals(
            ThermalGuardState.CRITICAL_TRIGGERED,
            ProfileEngine.evaluateThermalGuard(snap(45.1f, 70f), cfg, ThermalGuardState.WARNING)
        )
        // Hysteresis: 43.0 > (45 - 3 = 42.0), so stays CRITICAL_TRIGGERED
        assertEquals(
            ThermalGuardState.CRITICAL_TRIGGERED,
            ProfileEngine.evaluateThermalGuard(snap(43.0f, 70f), cfg, ThermalGuardState.CRITICAL_TRIGGERED)
        )
        // Recovered: 41.5 <= 42.0 and 70 <= 92.0
        assertEquals(
            ThermalGuardState.NORMAL,
            ProfileEngine.evaluateThermalGuard(snap(41.5f, 70f), cfg, ThermalGuardState.CRITICAL_TRIGGERED)
        )
    }
}
