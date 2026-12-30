package com.meizu.perfcontrol.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import com.meizu.perfcontrol.engine.SysfsParser
import com.meizu.perfcontrol.model.MonitorSnapshot
import com.meizu.perfcontrol.model.ThermalStatusLevel
import java.util.Locale

@Composable
fun DashboardScreen(
    snapshot: MonitorSnapshot?,
    tempHistory: List<Pair<Float, Float>>,
    pollIntervalMs: Long,
    serviceRunning: Boolean,
    overlayVisible: Boolean,
    isDarkTheme: Boolean,
    onChangePollInterval: (Long) -> Unit,
    onToggleService: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onToggleTheme: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // 1. Top Row: 2 Square Cards (CPU & GPU)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val cpuMain = snapshot?.cpuTempC?.let {
                    String.format(Locale.US, "%.1f°C", it)
                } ?: snapshot?.thermalHeadroom?.let {
                    String.format(Locale.US, "余裕 %.0f%%", it * 100f)
                } ?: snapshot?.thermalStatus?.label ?: "--"

                val cpuUsageStr = snapshot?.cpuUsagePct?.let { "${it}%" } ?: "--%"
                val cpuFreqStr = snapshot?.cpuFreqMhz?.let {
                    if (it >= 1000) String.format(Locale.US, "%.2f GHz", it / 1000f) else "$it MHz"
                } ?: "-- MHz"

                val cpuColor = when {
                    snapshot?.cpuTempC != null -> tempColor(snapshot.cpuTempC, 80f, 92f)
                    else -> statusColor(snapshot?.thermalStatus)
                }

                SquareProcessorTile(
                    title = "CPU",
                    mainValue = cpuMain,
                    usageText = "使用率 $cpuUsageStr",
                    freqText = "周波数 $cpuFreqStr",
                    usageRatio = (snapshot?.cpuUsagePct ?: 0) / 100f,
                    accent = cpuColor,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                )

                val gpuMain = snapshot?.gpuTempC?.let {
                    String.format(Locale.US, "%.1f°C", it)
                } ?: when (snapshot?.thermalStatus) {
                    ThermalStatusLevel.NONE -> "良好"
                    ThermalStatusLevel.LIGHT -> "軽負荷"
                    ThermalStatusLevel.MODERATE -> "中負荷"
                    ThermalStatusLevel.SEVERE,
                    ThermalStatusLevel.CRITICAL,
                    ThermalStatusLevel.EMERGENCY,
                    ThermalStatusLevel.SHUTDOWN -> "制限中"
                    null -> "--"
                }

                val gpuUsageStr = snapshot?.gpuUsagePct?.let { "${it}%" } ?: "--%"
                val gpuFreqStr = snapshot?.gpuFreqMhz?.let { "$it MHz" } ?: "-- MHz"

                val gpuColor = if (snapshot?.gpuTempC != null) {
                    tempColor(snapshot.gpuTempC, 75f, 88f)
                } else {
                    statusColor(snapshot?.thermalStatus)
                }

                SquareProcessorTile(
                    title = "GPU",
                    mainValue = gpuMain,
                    usageText = "使用率 $gpuUsageStr",
                    freqText = "周波数 $gpuFreqStr",
                    usageRatio = (snapshot?.gpuUsagePct ?: 0) / 100f,
                    accent = gpuColor,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                )
            }
        }

        // 2. Battery Rectangle Card (Temp | thin divider | Voltage)
        item {
            val surfaceColor = MaterialTheme.colorScheme.surface
            val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            val batColor = snapshot?.let { tempColor(it.batteryTempC, 40f, 44f) } ?: AccentBlue

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(surfaceColor)
                    .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Battery Temperature
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "バッテリー温度",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = snapshot?.let { String.format(Locale.US, "%.1f°C", it.batteryTempC) } ?: "--",
                        style = MaterialTheme.typography.headlineSmall,
                        color = batColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = snapshot?.batteryCurrentMa?.let { ma ->
                            val sign = if (ma > 0) "+" else ""
                            "電流 $sign${ma} mA"
                        } ?: "温度センサー",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Thin subtle divider
                VerticalDivider(
                    modifier = Modifier
                        .height(56.dp)
                        .padding(horizontal = 12.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // Right: Battery Voltage
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "電圧",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = snapshot?.let { String.format(Locale.US, "%.3f V", it.batteryVoltageV) } ?: "--",
                        style = MaterialTheme.typography.headlineSmall,
                        color = AccentBlue,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = snapshot?.let { "${it.batteryVoltageMv} mV · 残量 ${it.batteryLevelPct}%" } ?: "-- mV",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 3. Storage & Memory (RAM / ROM)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "メモリ / ストレージ使用量",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    val ramUsed = snapshot?.ramUsedBytes ?: 0L
                    val ramTotal = snapshot?.ramTotalBytes ?: 0L
                    val ramPct = SysfsParser.formatPercent(ramUsed, ramTotal)
                    UsageProgressRow(
                        label = "RAM (メモリ)",
                        detail = "${SysfsParser.formatGb(ramUsed)} / ${SysfsParser.formatGb(ramTotal)} ($ramPct%)",
                        ratio = snapshot?.ramUsedRatio ?: 0f,
                        color = AccentBlue
                    )

                    val romUsed = snapshot?.romUsedBytes ?: 0L
                    val romTotal = snapshot?.romTotalBytes ?: 0L
                    val romPct = SysfsParser.formatPercent(romUsed, romTotal)
                    UsageProgressRow(
                        label = "ROM (ストレージ)",
                        detail = "${SysfsParser.formatGb(romUsed)} / ${SysfsParser.formatGb(romTotal)} ($romPct%)",
                        ratio = snapshot?.romUsedRatio ?: 0f,
                        color = AccentOrange
                    )
                }
            }
        }

        // 4. Temperature History Sparkline
        if (tempHistory.size >= 2) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("温度推移グラフ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("橙: CPU/SoC  青: Battery", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TempSparkline(
                            history = tempHistory,
                            gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        // 5. Settings & Theme
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("テーマ (黒 / 白 切替)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isDarkTheme, onCheckedChange = { onToggleTheme() })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("フローティング温度計", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = overlayVisible, onCheckedChange = onToggleOverlay)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("バックグラウンド監視通知", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = serviceRunning, onCheckedChange = onToggleService)
                    }

                    Text("更新間隔", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(500L to "0.5秒", 1000L to "1秒", 2000L to "2秒", 5000L to "5秒").forEach { (ms, label) ->
                            FilterChip(
                                selected = pollIntervalMs == ms,
                                onClick = { onChangePollInterval(ms) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SquareProcessorTile(
    title: String,
    mainValue: String,
    usageText: String,
    freqText: String,
    usageRatio: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = usageText,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
        }

        Text(
            text = mainValue,
            style = MaterialTheme.typography.headlineMedium,
            color = accent,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LinearProgressIndicator(
                progress = { usageRatio.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                text = freqText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UsageProgressRow(
    label: String,
    detail: String,
    ratio: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = color, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun TempSparkline(
    history: List<Pair<Float, Float>>,
    gridColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (history.size < 2) return@Canvas
        val minT = 20f
        val maxT = 100f
        val stepX = size.width / (history.size - 1).coerceAtLeast(1)

        val primaryPath = Path()
        val batPath = Path()

        history.forEachIndexed { idx, (primary, bat) ->
            val x = idx * stepX
            val yPrimary = size.height * (1f - ((primary - minT) / (maxT - minT)).coerceIn(0f, 1f))
            val yBat = size.height * (1f - ((bat - minT) / (maxT - minT)).coerceIn(0f, 1f))
            if (idx == 0) {
                primaryPath.moveTo(x, yPrimary)
                batPath.moveTo(x, yBat)
            } else {
                primaryPath.lineTo(x, yPrimary)
                batPath.lineTo(x, yBat)
            }
        }

        drawLine(
            color = gridColor,
            start = Offset(0f, size.height * 0.5f),
            end = Offset(size.width, size.height * 0.5f),
            strokeWidth = 1f
        )
        drawPath(primaryPath, color = AccentOrange, style = Stroke(width = 3f))
        drawPath(batPath, color = AccentBlue, style = Stroke(width = 3f))
    }
}

private fun tempColor(tempC: Float, warnC: Float, critC: Float): Color {
    return when {
        tempC >= critC -> AccentRed
        tempC >= warnC -> AccentOrange
        else -> AccentGreen
    }
}

private fun statusColor(status: ThermalStatusLevel?): Color {
    return when (status) {
        ThermalStatusLevel.NONE, null -> AccentGreen
        ThermalStatusLevel.LIGHT, ThermalStatusLevel.MODERATE -> AccentOrange
        ThermalStatusLevel.SEVERE,
        ThermalStatusLevel.CRITICAL,
        ThermalStatusLevel.EMERGENCY,
        ThermalStatusLevel.SHUTDOWN -> AccentRed
    }
}
