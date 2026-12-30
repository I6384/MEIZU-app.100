package com.meizu.perfcontrol

import android.content.Context
import com.meizu.perfcontrol.engine.HardwareMonitor
import com.meizu.perfcontrol.model.MonitorSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PerfController(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("meizu_monitor_prefs", Context.MODE_PRIVATE)
    private val monitor = HardwareMonitor(appContext)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow<MonitorSnapshot?>(null)
    val snapshot: StateFlow<MonitorSnapshot?> = _snapshot.asStateFlow()

    private val _pollIntervalMs = MutableStateFlow(prefs.getLong(KEY_POLL_MS, 1000L))
    val pollIntervalMs: StateFlow<Long> = _pollIntervalMs.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _isDarkTheme = MutableStateFlow(prefs.getBoolean(KEY_DARK_THEME, false))
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _showMetricLabels = MutableStateFlow(prefs.getBoolean(KEY_SHOW_LABELS, true))
    val showMetricLabels: StateFlow<Boolean> = _showMetricLabels.asStateFlow()

    private var lastPingTimeMs = 0L

    init {
        pollOnce()
    }

    fun pollOnce() {
        val now = System.currentTimeMillis()
        if (now - lastPingTimeMs >= 2500L) {
            lastPingTimeMs = now
            ioScope.launch {
                monitor.measurePingMs()
            }
        }
        _snapshot.value = monitor.readSnapshot()
    }

    fun setPollIntervalMs(ms: Long) {
        val clamped = ms.coerceIn(500L, 10_000L)
        _pollIntervalMs.value = clamped
        prefs.edit().putLong(KEY_POLL_MS, clamped).apply()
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

    fun setShowMetricLabels(show: Boolean) {
        _showMetricLabels.value = show
        prefs.edit().putBoolean(KEY_SHOW_LABELS, show).apply()
    }

    companion object {
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_SHOW_LABELS = "show_metric_labels"
        private const val KEY_POLL_MS = "poll_interval_ms"
    }
}
