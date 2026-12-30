package com.meizu.perfcontrol

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
                var selectedTab by remember { mutableIntStateOf(0) }
                val snapshot by controller.snapshot.collectAsState()
                val showMetricLabels by controller.showMetricLabels.collectAsState()
                val pollIntervalMs by controller.pollIntervalMs.collectAsState()
                val serviceRunning by controller.serviceRunning.collectAsState()
                val overlayVisible by controller.overlayVisible.collectAsState()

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
                            title = { Text(if (selectedTab == 0) "Meizu Monitor" else "設定") },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.Speed, contentDescription = "モニター") },
                                label = { Text("モニター") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Settings, contentDescription = "設定") },
                                label = { Text("設定") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            0 -> DashboardScreen(
                                snapshot = snapshot,
                                showMetricLabels = showMetricLabels
                            )
                            1 -> SettingsScreen(
                                snapshot = snapshot,
                                isDarkTheme = isDarkTheme,
                                showMetricLabels = showMetricLabels,
                                pollIntervalMs = pollIntervalMs,
                                serviceRunning = serviceRunning,
                                overlayVisible = overlayVisible,
                                onToggleTheme = { controller.toggleTheme() },
                                onToggleMetricLabels = { controller.setShowMetricLabels(it) },
                                onChangePollInterval = { controller.setPollIntervalMs(it) },
                                onToggleService = { toggleMonitorService(it) },
                                onToggleOverlay = { toggleOverlay(it) }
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
