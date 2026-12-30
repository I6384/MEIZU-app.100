package com.meizu.perfcontrol

import android.content.Context
import com.meizu.perfcontrol.engine.HardwareMonitor
import com.meizu.perfcontrol.model.MonitorSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PerfController(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("meizu_monitor_prefs", Context.MODE_PRIVATE)
    private val monitor = HardwareMonitor(appContext)

    private val _snapshot = MutableStateFlow<MonitorSnapshot?>(null)
    val snapshot: StateFlow<MonitorSnapshot?> = _snapshot.asStateFlow()

    private val _tempHistory = MutableStateFlow<List<Pair<Float, Float>>>(emptyList())
    val tempHistory: StateFlow<List<Pair<Float, Float>>> = _tempHistory.asStateFlow()

    private val _pollIntervalMs = MutableStateFlow(1000L)
    val pollIntervalMs: StateFlow<Long> = _pollIntervalMs.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(prefs.getBoolean(KEY_DARK_THEME, true))
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    init {
        pollOnce()
    }

    fun pollOnce() {
        val snap = monitor.readSnapshot()
        _snapshot.value = snap
        val primaryTemp = snap.cpuTempC ?: snap.batteryTempC
        _tempHistory.value = (_tempHistory.value + (primaryTemp to snap.batteryTempC)).takeLast(45)
    }

    fun setPollIntervalMs(ms: Long) {
        _pollIntervalMs.value = ms.coerceIn(500L, 10_000L)
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
    }

    fun setOverlayVisible(visible: Boolean) {
        _overlayVisible.value = visible
    }

    fun toggleTheme() {
        val next = !_isDarkTheme.value
        _isDarkTheme.value = next
        prefs.edit().putBoolean(KEY_DARK_THEME, next).apply()
    }

    companion object {
        private const val KEY_DARK_THEME = "dark_theme"
    }
}
