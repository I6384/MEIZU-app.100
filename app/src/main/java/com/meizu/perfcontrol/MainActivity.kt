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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.meizu.perfcontrol.service.MonitorService
import com.meizu.perfcontrol.ui.DashboardScreen
import com.meizu.perfcontrol.ui.MeizuPerfTheme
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
                val snapshot by controller.snapshot.collectAsState()
                val tempHistory by controller.tempHistory.collectAsState()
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
                    topBar = {
                        TopAppBar(
                            title = { Text("Meizu Monitor") },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            actions = {
                                IconButton(onClick = { controller.toggleTheme() }) {
                                    Icon(
                                        imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                        contentDescription = "白黒テーマ切替"
                                    )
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
                        DashboardScreen(
                            snapshot = snapshot,
                            tempHistory = tempHistory,
                            pollIntervalMs = pollIntervalMs,
                            serviceRunning = serviceRunning,
                            overlayVisible = overlayVisible,
                            isDarkTheme = isDarkTheme,
                            onChangePollInterval = { controller.setPollIntervalMs(it) },
                            onToggleService = { toggleMonitorService(it) },
                            onToggleOverlay = { toggleOverlay(it) },
                            onToggleTheme = { controller.toggleTheme() }
                        )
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
