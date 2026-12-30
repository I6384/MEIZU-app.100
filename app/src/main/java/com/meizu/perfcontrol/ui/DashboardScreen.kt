package com.meizu.perfcontrol.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meizu.perfcontrol.model.PerfProfile
import com.meizu.perfcontrol.model.TelemetrySnapshot
import com.meizu.perfcontrol.model.ThermalGuardState

@Composable
fun DashboardScreen(
    telemetry: TelemetrySnapshot?,
    tempHistory: List<Pair<Float, Float>>,
    activeProfile: PerfProfile,
    guardState: ThermalGuardState,
    rootAvailable: Boolean,
    dryRun: Boolean,
    serviceRunning: Boolean,
    overlayVisible: Boolean,
    onSelectProfile: (PerfProfile) -> Unit,
    onToggleDryRun: (Boolean) -> Unit,
    onToggleService: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // Status & Service Controls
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
                        val (statusText, statusColor) = when {
                            dryRun -> "Dry-Run モード (シミュレーション)" to AccentOrange
                            rootAvailable -> "Root 権限取得済み (su OK)" to AccentGreen
                            else -> "Root 未取得 / su 待機中" to AccentRed
                        }
                        Column {
                            Text("MEIZU 21 Pro (SD8 Gen 3)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(statusText, style = MaterialTheme.typography.bodySmall, color = statusColor)
                        }
                        GuardBadge(guardState)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("バックグラウンド監視", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = serviceRunning, onCheckedChange = onToggleService)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("フローティング温度オーバーレイ", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = overlayVisible, onCheckedChange = onToggleOverlay)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dry-Run (コマンドを実行せずテスト)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = dryRun, onCheckedChange = onToggleDryRun)
                    }
                }
            }
        }

        // Temperature Cards & Sparkline
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("リアルタイム温度モニター", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TempStatBox(
                            label = "SoC Peak",
                            tempC = telemetry?.socPeakTempC,
                            warnC = 85f,
                            critC = 95f,
                            modifier = Modifier.weight(1f)
                        )
                        TempStatBox(
                            label = "Battery",
                            tempC = telemetry?.batteryTempC,
                            warnC = 42f,
                            critC = 45f,
                            modifier = Modifier.weight(1f)
                        )
                        TempStatBox(
                            label = "GPU",
                            tempC = telemetry?.gpuTempC,
                            warnC = 80f,
                            critC = 90f,
                            modifier = Modifier.weight(1f)
                        )
                        TempStatBox(
                            label = "外装/Skin",
                            tempC = telemetry?.skinTempC,
                            warnC = 43f,
                            critC = 47f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (tempHistory.size >= 2) {
                        TempSparkline(
                            history = tempHistory,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceVariantDark)
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        // Profile Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("パフォーマンスプロファイル (ワンタップ切替)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val profiles = PerfProfile.entries
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        profiles.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { profile ->
                                    val selected = profile == activeProfile
                                    val accent = when (profile) {
                                        PerfProfile.STOCK -> AccentBlue
                                        PerfProfile.PERFORMANCE -> AccentOrange
                                        PerfProfile.EXTREME -> AccentRed
                                        PerfProfile.COOLDOWN -> AccentGreen
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) accent.copy(alpha = 0.22f) else SurfaceVariantDark)
                                            .border(
                                                width = if (selected) 1.5.dp else 0.dp,
                                                color = if (selected) accent else Color.Transparent,
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable { onSelectProfile(profile) }
                                            .padding(12.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = profile.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = profile.description,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // CPU & GPU Live Clocks
        if (telemetry != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("CPU / GPU 稼働状況", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        telemetry.cpuClusters.forEach { c ->
                            val ratio = if (c.hardwareMaxKhz > 0) {
                                (c.curFreqKhz.toFloat() / c.hardwareMaxKhz.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(c.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${c.curFreqKhz / 1000} MHz [${c.governor}]",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AccentBlue
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = AccentBlue,
                                    trackColor = SurfaceVariantDark
                                )
                            }
                        }
                        telemetry.gpu?.let { g ->
                            val ratio = if (g.hardwareMaxHz > 0) {
                                (g.curFreqHz.toFloat() / g.hardwareMaxHz.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Adreno GPU", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${g.curFreqHz / 1_000_000} MHz [${g.governor}]",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AccentOrange
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = AccentOrange,
                                    trackColor = SurfaceVariantDark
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

@Composable
private fun GuardBadge(state: ThermalGuardState) {
    val (text, color) = when (state) {
        ThermalGuardState.NORMAL -> "保護: 正常" to AccentGreen
        ThermalGuardState.WARNING -> "保護: 高温注意" to AccentOrange
        ThermalGuardState.CRITICAL_TRIGGERED -> "保護: 緊急制限中" to AccentRed
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TempStatBox(
    label: String,
    tempC: Float?,
    warnC: Float,
    critC: Float,
    modifier: Modifier = Modifier
) {
    val color = when {
        tempC == null -> MaterialTheme.colorScheme.onSurfaceVariant
        tempC >= critC -> AccentRed
        tempC >= warnC -> AccentOrange
        else -> AccentGreen
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceVariantDark)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (tempC != null) "${String.format("%.1f", tempC)}°" else "--",
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TempSparkline(
    history: List<Pair<Float, Float>>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (history.size < 2) return@Canvas
        val minT = 25f
        val maxT = 105f
        val stepX = size.width / (history.size - 1).coerceAtLeast(1)

        val socPath = Path()
        val batPath = Path()

        history.forEachIndexed { idx, (soc, bat) ->
            val x = idx * stepX
            val ySoc = size.height * (1f - ((soc - minT) / (maxT - minT)).coerceIn(0f, 1f))
            val yBat = size.height * (1f - ((bat - minT) / (maxT - minT)).coerceIn(0f, 1f))
            if (idx == 0) {
                socPath.moveTo(x, ySoc)
                batPath.moveTo(x, yBat)
            } else {
                socPath.lineTo(x, ySoc)
                batPath.lineTo(x, yBat)
            }
        }

        drawLine(
            color = Color.White.copy(alpha = 0.08f),
            start = Offset(0f, size.height * 0.5f),
            end = Offset(size.width, size.height * 0.5f),
            strokeWidth = 1f
        )
        drawPath(socPath, color = AccentOrange, style = Stroke(width = 3f))
        drawPath(batPath, color = AccentBlue, style = Stroke(width = 3f))
    }
}
