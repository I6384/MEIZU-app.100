package com.meizu.perfcontrol

import android.content.Context
import com.meizu.perfcontrol.data.SettingsRepository
import com.meizu.perfcontrol.engine.HardwareMonitor
import com.meizu.perfcontrol.engine.ProfileEngine
import com.meizu.perfcontrol.model.CommandLogEntry
import com.meizu.perfcontrol.model.CustomCommand
import com.meizu.perfcontrol.model.PerfProfile
import com.meizu.perfcontrol.model.ShellResult
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalGuardConfig
import com.meizu.perfcontrol.model.ThermalGuardState
import com.meizu.perfcontrol.shell.PersistentRootShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PerfController(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repo = SettingsRepository(context)
    val shell = PersistentRootShell()
    private val monitor = HardwareMonitor(shell)
    private val engine = ProfileEngine(shell)

    private val _telemetry = MutableStateFlow<TelemetrySnapshot?>(null)
    val telemetry: StateFlow<TelemetrySnapshot?> = _telemetry.asStateFlow()

    private val _tempHistory = MutableStateFlow<List<Pair<Float, Float>>>(emptyList())
    val tempHistory: StateFlow<List<Pair<Float, Float>>> = _tempHistory.asStateFlow()

    private val _activeProfile = MutableStateFlow(repo.loadLastProfile())
    val activeProfile: StateFlow<PerfProfile> = _activeProfile.asStateFlow()

    private val _guardConfig = MutableStateFlow(repo.loadThermalGuardConfig())
    val guardConfig: StateFlow<ThermalGuardConfig> = _guardConfig.asStateFlow()

    private val _guardState = MutableStateFlow(ThermalGuardState.NORMAL)
    val guardState: StateFlow<ThermalGuardState> = _guardState.asStateFlow()

    private val _rootAvailable = MutableStateFlow(false)
    val rootAvailable: StateFlow<Boolean> = _rootAvailable.asStateFlow()

    private val _dryRun = MutableStateFlow(repo.loadDryRun())
    val dryRun: StateFlow<Boolean> = _dryRun.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _customCommands = MutableStateFlow(repo.loadCustomCommands())
    val customCommands: StateFlow<List<CustomCommand>> = _customCommands.asStateFlow()

    private val _logs = MutableStateFlow<List<CommandLogEntry>>(emptyList())
    val logs: StateFlow<List<CommandLogEntry>> = _logs.asStateFlow()

    private var profileBeforeCritical: PerfProfile? = null

    init {
        shell.dryRun = _dryRun.value
        scope.launch {
            refreshRootStatus()
            pollOnce()
        }
    }

    suspend fun refreshRootStatus() {
        _rootAvailable.value = shell.isRootAvailable()
    }

    fun setDryRun(enabled: Boolean) {
        _dryRun.value = enabled
        shell.dryRun = enabled
        repo.saveDryRun(enabled)
        scope.launch {
            refreshRootStatus()
            pollOnce()
        }
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
    }

    fun setOverlayVisible(visible: Boolean) {
        _overlayVisible.value = visible
    }

    suspend fun pollOnce() {
        val snap = monitor.readSnapshot()
        _telemetry.value = snap

        val updatedHist = (_tempHistory.value + (snap.socPeakTempC to snap.batteryTempC)).takeLast(45)
        _tempHistory.value = updatedHist

        val prevGuard = _guardState.value
        val nextGuard = ProfileEngine.evaluateThermalGuard(snap, _guardConfig.value, prevGuard)
        _guardState.value = nextGuard

        if (nextGuard == ThermalGuardState.CRITICAL_TRIGGERED && prevGuard != ThermalGuardState.CRITICAL_TRIGGERED) {
            val target = _guardConfig.value.criticalTargetProfile
            if (_activeProfile.value != target) {
                profileBeforeCritical = _activeProfile.value
                appendLog(
                    ShellResult(
                        command = "[THERMAL GUARD] 温度閾値超過 (SoC=${snap.socPeakTempC.toInt()}℃, Bat=${snap.batteryTempC.toInt()}℃) -> ${target.displayName} へ自動切替",
                        exitCode = 0,
                        stdout = "",
                        stderr = "",
                        isDryRun = shell.dryRun
                    )
                )
                applyProfile(target)
            }
        } else if (prevGuard == ThermalGuardState.CRITICAL_TRIGGERED &&
            nextGuard != ThermalGuardState.CRITICAL_TRIGGERED &&
            _guardConfig.value.autoRestoreAfterCooldown
        ) {
            val restoreTo = profileBeforeCritical
            profileBeforeCritical = null
            if (restoreTo != null && _activeProfile.value != restoreTo) {
                applyProfile(restoreTo)
            }
        }
    }

    suspend fun applyProfile(profile: PerfProfile) {
        val snap = _telemetry.value ?: monitor.readSnapshot()
        val results = engine.applyProfile(
            profile = profile,
            clusters = snap.cpuClusters,
            gpu = snap.gpu,
            customCommands = _customCommands.value
        )
        _activeProfile.value = profile
        repo.saveLastProfile(profile)
        results.forEach { appendLog(it) }
        pollOnce()
    }

    fun updateGuardConfig(config: ThermalGuardConfig) {
        _guardConfig.value = config
        repo.saveThermalGuardConfig(config)
    }

    suspend fun setCpuCluster(
        policyName: String,
        governor: String? = null,
        minFreqKhz: Long? = null,
        maxFreqKhz: Long? = null
    ) {
        val results = engine.setCpuCluster(policyName, governor, minFreqKhz, maxFreqKhz)
        results.forEach { appendLog(it) }
        pollOnce()
    }

    suspend fun setGpu(
        governor: String? = null,
        minFreqHz: Long? = null,
        maxFreqHz: Long? = null,
        throttlingEnabled: Boolean? = null
    ) {
        val results = engine.setGpu(governor, minFreqHz, maxFreqHz, throttlingEnabled)
        results.forEach { appendLog(it) }
        pollOnce()
    }

    suspend fun runCustomCommand(cmd: String) {
        val res = shell.exec(cmd)
        appendLog(res)
    }

    fun saveCustomCommand(cmd: CustomCommand) {
        val list = _customCommands.value.toMutableList()
        val idx = list.indexOfFirst { it.id == cmd.id }
        if (idx >= 0) list[idx] = cmd else list.add(cmd)
        _customCommands.value = list
        repo.saveCustomCommands(list)
    }

    fun deleteCustomCommand(id: String) {
        val list = _customCommands.value.filterNot { it.id == id }
        _customCommands.value = list
        repo.saveCustomCommands(list)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun appendLog(result: ShellResult) {
        val output = listOf(result.stdout, result.stderr).filter { it.isNotBlank() }.joinToString("\n")
        val entry = CommandLogEntry(
            timestampMs = System.currentTimeMillis(),
            command = result.command,
            exitCode = result.exitCode,
            output = output,
            isDryRun = result.isDryRun
        )
        _logs.value = (listOf(entry) + _logs.value).take(120)
    }
}
