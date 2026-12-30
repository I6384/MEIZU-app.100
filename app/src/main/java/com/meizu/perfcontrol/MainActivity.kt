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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.meizu.perfcontrol.service.MonitorService
import com.meizu.perfcontrol.ui.CommandsScreen
import com.meizu.perfcontrol.ui.DashboardScreen
import com.meizu.perfcontrol.ui.MeizuPerfTheme
import com.meizu.perfcontrol.ui.SurfaceDark
import com.meizu.perfcontrol.ui.TuningScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val controller = (application as PerfControlApp).controller

        setContent {
            MeizuPerfTheme {
                var selectedTab by remember { mutableIntStateOf(0) }
                val scope = rememberCoroutineScope()

                val telemetry by controller.telemetry.collectAsState()
                val tempHistory by controller.tempHistory.collectAsState()
                val activeProfile by controller.activeProfile.collectAsState()
                val guardConfig by controller.guardConfig.collectAsState()
                val guardState by controller.guardState.collectAsState()
                val rootAvailable by controller.rootAvailable.collectAsState()
                val dryRun by controller.dryRun.collectAsState()
                val serviceRunning by controller.serviceRunning.collectAsState()
                val overlayVisible by controller.overlayVisible.collectAsState()
                val customCommands by controller.customCommands.collectAsState()
                val logs by controller.logs.collectAsState()

                // Foreground UI polling when MonitorService is not running
                LaunchedEffect(serviceRunning, guardConfig.pollIntervalMs) {
                    if (!serviceRunning) {
                        while (isActive) {
                            controller.pollOnce()
                            delay(guardConfig.pollIntervalMs.coerceIn(500L, 10000L))
                        }
                    }
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Meizu PerfControl") },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = SurfaceDark)
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = SurfaceDark) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.Speed, contentDescription = "ダッシュボード") },
                                label = { Text("ダッシュボード") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.Build, contentDescription = "チューニング") },
                                label = { Text("チューニング") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = { Icon(Icons.Default.Terminal, contentDescription = "コマンド") },
                                label = { Text("コマンド・ログ") }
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
                                telemetry = telemetry,
                                tempHistory = tempHistory,
                                activeProfile = activeProfile,
                                guardState = guardState,
                                rootAvailable = rootAvailable,
                                dryRun = dryRun,
                                serviceRunning = serviceRunning,
                                overlayVisible = overlayVisible,
                                onSelectProfile = { profile ->
                                    scope.launch { controller.applyProfile(profile) }
                                },
                                onToggleDryRun = { controller.setDryRun(it) },
                                onToggleService = { enable -> toggleMonitorService(enable) },
                                onToggleOverlay = { enable -> toggleOverlay(enable) }
                            )
                            1 -> TuningScreen(
                                telemetry = telemetry,
                                guardConfig = guardConfig,
                                onUpdateGuardConfig = { controller.updateGuardConfig(it) },
                                onSetCpuCluster = { policy, gov, minF, maxF ->
                                    scope.launch { controller.setCpuCluster(policy, gov, minF, maxF) }
                                },
                                onSetGpu = { gov, minF, maxF, throt ->
                                    scope.launch { controller.setGpu(gov, minF, maxF, throt) }
                                }
                            )
                            2 -> CommandsScreen(
                                customCommands = customCommands,
                                logs = logs,
                                onRunCommand = { cmd ->
                                    scope.launch { controller.runCustomCommand(cmd) }
                                },
                                onSaveCustomCommand = { controller.saveCustomCommand(it) },
                                onDeleteCustomCommand = { controller.deleteCustomCommand(it) },
                                onClearLogs = { controller.clearLogs() }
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
