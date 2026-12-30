package com.meizu.perfcontrol.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalGuardConfig
import kotlin.math.roundToInt

@Composable
fun TuningScreen(
    telemetry: TelemetrySnapshot?,
    guardConfig: ThermalGuardConfig,
    onUpdateGuardConfig: (ThermalGuardConfig) -> Unit,
    onSetCpuCluster: (policyName: String, governor: String?, minFreqKhz: Long?, maxFreqKhz: Long?) -> Unit,
    onSetGpu: (governor: String?, minFreqHz: Long?, maxFreqHz: Long?, throttling: Boolean?) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // Thermal Guard Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("サーマルガード (自動安全装置)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("設定温度を超えると自動で制限を戻します", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = guardConfig.enabled,
                            onCheckedChange = { onUpdateGuardConfig(guardConfig.copy(enabled = it)) }
                        )
                    }

                    Text("バッテリー危険閾値: ${guardConfig.batteryCriticalC.roundToInt()}°C (警告: ${guardConfig.batteryWarnC.roundToInt()}°C)", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = guardConfig.batteryCriticalC,
                        onValueChange = {
                            val crit = it.roundToInt().toFloat()
                            val warn = (crit - 3f).coerceAtLeast(35f)
                            onUpdateGuardConfig(guardConfig.copy(batteryCriticalC = crit, batteryWarnC = warn))
                        },
                        valueRange = 38f..52f,
                        steps = 13
                    )

                    Text("SoC 危険閾値: ${guardConfig.socCriticalC.roundToInt()}°C (警告: ${guardConfig.socWarnC.roundToInt()}°C)", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = guardConfig.socCriticalC,
                        onValueChange = {
                            val crit = it.roundToInt().toFloat()
                            val warn = (crit - 10f).coerceAtLeast(65f)
                            onUpdateGuardConfig(guardConfig.copy(socCriticalC = crit, socWarnC = warn))
                        },
                        valueRange = 75f..105f,
                        steps = 29
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("冷却後に元のプロファイルへ自動復帰", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = guardConfig.autoRestoreAfterCooldown,
                            onCheckedChange = { onUpdateGuardConfig(guardConfig.copy(autoRestoreAfterCooldown = it)) }
                        )
                    }

                    Text("監視間隔", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1000L to "1秒", 2000L to "2秒", 5000L to "5秒").forEach { (ms, label) ->
                            FilterChip(
                                selected = guardConfig.pollIntervalMs == ms,
                                onClick = { onUpdateGuardConfig(guardConfig.copy(pollIntervalMs = ms)) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // CPU Clusters Manual Tuning
        telemetry?.cpuClusters?.forEach { cluster ->
            item(key = cluster.policyName) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(cluster.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "現在: ${cluster.curFreqKhz / 1000} MHz | 範囲: ${cluster.minFreqKhz / 1000} - ${cluster.maxFreqKhz / 1000} MHz",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentBlue
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            cluster.availableGovernors.forEach { gov ->
                                FilterChip(
                                    selected = cluster.governor == gov,
                                    onClick = { onSetCpuCluster(cluster.policyName, gov, null, null) },
                                    label = { Text(gov) }
                                )
                            }
                        }
                        if (cluster.availableFreqsKhz.size >= 2) {
                            Text("Min / Max クイック設定", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val mid = cluster.availableFreqsKhz[cluster.availableFreqsKhz.size / 2]
                                FilterChip(
                                    selected = false,
                                    onClick = { onSetCpuCluster(cluster.policyName, null, cluster.hardwareMinKhz, cluster.hardwareMaxKhz) },
                                    label = { Text("標準レンジ") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onSetCpuCluster(cluster.policyName, null, mid, cluster.hardwareMaxKhz) },
                                    label = { Text("下限 ${mid / 1000}MHz") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { onSetCpuCluster(cluster.policyName, null, cluster.hardwareMaxKhz, cluster.hardwareMaxKhz) },
                                    label = { Text("最大固定") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // GPU Manual Tuning
        telemetry?.gpu?.let { gpu ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Adreno GPU 手動制御", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "現在: ${gpu.curFreqHz / 1_000_000} MHz | 範囲: ${gpu.minFreqHz / 1_000_000} - ${gpu.maxFreqHz / 1_000_000} MHz",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentOrange
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            gpu.availableGovernors.forEach { gov ->
                                FilterChip(
                                    selected = gpu.governor == gov,
                                    onClick = { onSetGpu(gov, null, null, null) },
                                    label = { Text(gov) }
                                )
                            }
                        }
                        if (gpu.throttlingEnabled != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("GPU ハードウェアスロットリング", style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = gpu.throttlingEnabled,
                                    onCheckedChange = { onSetGpu(null, null, null, it) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
