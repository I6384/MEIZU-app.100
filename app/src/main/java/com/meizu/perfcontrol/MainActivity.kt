package com.meizu.perfcontrol

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.meizu.perfcontrol.service.MonitorService
import com.meizu.perfcontrol.ui.DashboardScreen
import com.meizu.perfcontrol.ui.MeizuPerfTheme
import com.meizu.perfcontrol.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val controller = (application as PerfControlApp).controller

        setContent {
            val isDarkTheme by controller.isDarkTheme.collectAsState()

            MeizuPerfTheme(darkTheme = isDarkTheme) {
                var showSettings by remember { mutableStateOf(false) }
                val snapshot by controller.snapshot.collectAsState()
                val showMetricLabels by controller.showMetricLabels.collectAsState()
                val pollIntervalMs by controller.pollIntervalMs.collectAsState()
                val serviceRunning by controller.serviceRunning.collectAsState()
                val overlayVisible by controller.overlayVisible.collectAsState()
                val selectedCpuZone by controller.selectedCpuZone.collectAsState()
                val selectedGpuZone by controller.selectedGpuZone.collectAsState()

                BackHandler(enabled = showSettings) {
                    showSettings = false
                }

                LaunchedEffect(serviceRunning, pollIntervalMs) {
                    if (!serviceRunning) {
                        while (isActive) {
                            controller.pollOnce()
                            delay(pollIntervalMs)
                        }
                    }
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            title = { Text(if (showSettings) "設定" else "Meizu Monitor") },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            ),
                            navigationIcon = {
                                if (showSettings) {
                                    IconButton(onClick = { showSettings = false }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "戻る"
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (!showSettings) {
                                    IconButton(onClick = { showSettings = true }) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "設定"
                                        )
                                    }
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (showSettings) {
                            SettingsScreen(
                                snapshot = snapshot,
                                isDarkTheme = isDarkTheme,
                                showMetricLabels = showMetricLabels,
                                pollIntervalMs = pollIntervalMs,
                                serviceRunning = serviceRunning,
                                overlayVisible = overlayVisible,
                                selectedCpuZone = selectedCpuZone,
                                selectedGpuZone = selectedGpuZone,
                                onToggleTheme = { controller.toggleTheme() },
                                onToggleMetricLabels = { controller.setShowMetricLabels(it) },
                                onChangePollInterval = { controller.setPollIntervalMs(it) },
                                onToggleService = { toggleMonitorService(it) },
                                onToggleOverlay = { toggleOverlay(it) },
                                onSelectCpuZone = { controller.setSelectedCpuZone(it) },
                                onSelectGpuZone = { controller.setSelectedGpuZone(it) }
                            )
                        } else {
                            DashboardScreen(
                                snapshot = snapshot,
                                showMetricLabels = showMetricLabels
                            )
                        }
                    }
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun toggleMonitorService(enable: Boolean) {
        if (enable) {
            requestNotificationPermissionIfNeeded()
            val intent = Intent(this, MonitorService::class.java).apply {
                action = MonitorService.ACTION_START
            }
            ContextCompat.startForegroundService(this, intent)
        } else {
            val intent = Intent(this, MonitorService::class.java).apply {
                action = MonitorService.ACTION_STOP
            }
            startService(intent)
        }
    }

    private fun toggleOverlay(enable: Boolean) {
        if (enable && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            return
        }
        requestNotificationPermissionIfNeeded()
        val intent = Intent(this, MonitorService::class.java).apply {
            action = if (enable) MonitorService.ACTION_SHOW_OVERLAY else MonitorService.ACTION_HIDE_OVERLAY
        }
        ContextCompat.startForegroundService(this, intent)
    }
}
