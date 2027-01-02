package com.meizu.perfcontrol.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meizu.perfcontrol.engine.SysfsParser
import com.meizu.perfcontrol.model.MonitorSnapshot
import com.meizu.perfcontrol.model.ThermalStatusLevel
import java.util.Locale

@Composable
fun DashboardScreen(
    snapshot: MonitorSnapshot?,
    showMetricLabels: Boolean
) {
    val islandBg = MaterialTheme.colorScheme.surface
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val squareSize = ((maxWidth - 32.dp - 12.dp) / 2f).coerceAtLeast(140.dp)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            // 1. Top Row: 2 Square White Islands (CPU & GPU)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val cpuMain = snapshot?.cpuTempC?.let {
                        String.format(Locale.US, "%.1f°C", it)
                    } ?: snapshot?.thermalHeadroom?.let {
                        String.format(Locale.US, "余裕 %.0f%%", it * 100f)
                    } ?: snapshot?.thermalStatus?.label ?: "--"

                    val cpuUsageVal = snapshot?.cpuUsagePct?.let { "${it}%" } ?: "--%"
                    val cpuFreqVal = snapshot?.cpuFreqMhz?.let {
                        if (it >= 1000) String.format(Locale.US, "%.2f GHz", it / 1000f) else "$it MHz"
                    } ?: "-- MHz"

                    val cpuUsageText = if (showMetricLabels) "使用率 $cpuUsageVal" else cpuUsageVal
                    val cpuFreqText = if (showMetricLabels) "周波数 $cpuFreqVal" else cpuFreqVal

                    val cpuAccent = when {
                        snapshot?.cpuTempC != null -> tempColor(snapshot.cpuTempC, 80f, 92f)
                        else -> statusColor(snapshot?.thermalStatus)
                    }

                    SquareProcessorIsland(
                        title = "CPU",
                        mainValue = cpuMain,
                        usageText = cpuUsageText,
                        freqText = cpuFreqText,
                        usageRatio = (snapshot?.cpuUsagePct ?: 0) / 100f,
                        valueColor = cpuAccent,
                        modifier = Modifier
                            .weight(1f)
                            .height(squareSize)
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

                    val gpuUsageVal = snapshot?.gpuUsagePct?.let { "${it}%" } ?: "--%"
                    val gpuFreqVal = snapshot?.gpuFreqMhz?.let { "$it MHz" } ?: "-- MHz"

                    val gpuUsageText = if (showMetricLabels) "使用率 $gpuUsageVal" else gpuUsageVal
                    val gpuFreqText = if (showMetricLabels) "周波数 $gpuFreqVal" else gpuFreqVal

                    val gpuAccent = if (snapshot?.gpuTempC != null) {
                        tempColor(snapshot.gpuTempC, 75f, 88f)
                    } else {
                        statusColor(snapshot?.thermalStatus)
                    }

                    SquareProcessorIsland(
                        title = "GPU",
                        mainValue = gpuMain,
                        usageText = gpuUsageText,
                        freqText = gpuFreqText,
                        usageRatio = (snapshot?.gpuUsagePct ?: 0) / 100f,
                        valueColor = gpuAccent,
                        modifier = Modifier
                            .weight(1f)
                            .height(squareSize)
                    )
                }
            }

            // 2. Battery Rectangle Island (same height as CPU/GPU squares, Temp | divider | Voltage + Level & Battery/Charging)
            item {
                val batColor = snapshot?.let { tempColor(it.batteryTempC, 40f, 44f) }
                    ?: MaterialTheme.colorScheme.onSurface
                val statusBadgeColor = if (snapshot?.isCharging == true) AccentGreen else AccentBlue

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(squareSize)
                        .clip(RoundedCornerShape(22.dp))
                        .background(islandBg)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    // Header: Battery Level % & Max Capacity & Battery/Charging badge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "バッテリー残量 ${snapshot?.batteryLevelPct ?: "--"}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            snapshot?.batteryMaxCapacityMah?.let { cap ->
                                Text(
                                    text = "最大容量 ${cap} mAh",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusBadgeColor.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = snapshot?.chargingStatusText ?: "Battery",
                                style = MaterialTheme.typography.labelSmall,
                                color = statusBadgeColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Body: Temp | thin divider | Voltage
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                "バッテリー温度",
                                style = MaterialTheme.typography.labelSmall,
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

                        VerticalDivider(
                            modifier = Modifier
                                .height(56.dp)
                                .padding(horizontal = 14.dp),
                            thickness = 1.dp,
                            color = dividerColor
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                "電圧",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = snapshot?.let { String.format(Locale.US, "%.3f V", it.batteryVoltageV) } ?: "--",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = snapshot?.let { "${it.batteryVoltageMv} mV" } ?: "-- mV",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Subtle battery level bar at bottom
                    LinearProgressIndicator(
                        progress = { ((snapshot?.batteryLevelPct ?: 0) / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = statusBadgeColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            // 3. Storage & Memory Island (RAM / ROM)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(islandBg)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "メモリ / ストレージ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    val ramUsed = snapshot?.ramUsedBytes ?: 0L
                    val ramTotal = snapshot?.ramTotalBytes ?: 0L
                    val ramPct = SysfsParser.formatPercent(ramUsed, ramTotal)
                    UsageProgressRow(
                        label = "RAM (メモリ)",
                        badgeText = "LPDDR5X",
                        detail = "${SysfsParser.formatGb(ramUsed)} / ${SysfsParser.formatGb(ramTotal)} ($ramPct%)",
                        ratio = snapshot?.ramUsedRatio ?: 0f,
                        color = AccentBlue
                    )

                    val romUsed = snapshot?.romUsedBytes ?: 0L
                    val romTotal = snapshot?.romTotalBytes ?: 0L
                    val romPct = SysfsParser.formatPercent(romUsed, romTotal)
                    UsageProgressRow(
                        label = "ROM (ストレージ)",
                        badgeText = null,
                        detail = "${SysfsParser.formatGb(romUsed)} / ${SysfsParser.formatGb(romTotal)} ($romPct%)",
                        ratio = snapshot?.romUsedRatio ?: 0f,
                        color = AccentOrange
                    )
                }
            }

            // 4. Network Island (PING / Download / Upload)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(islandBg)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "ネットワーク通信",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NetworkStatCol(
                            label = "PING",
                            value = snapshot?.pingMs?.let { "${it} ms" } ?: "-- ms",
                            modifier = Modifier.weight(1f)
                        )
                        VerticalDivider(
                            modifier = Modifier.height(36.dp),
                            thickness = 1.dp,
                            color = dividerColor
                        )
                        NetworkStatCol(
                            label = "ダウンロード",
                            value = snapshot?.let { SysfsParser.formatSpeed(it.downloadBytesPerSec) } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                        VerticalDivider(
                            modifier = Modifier.height(36.dp),
                            thickness = 1.dp,
                            color = dividerColor
                        )
                        NetworkStatCol(
                            label = "アップロード",
                            value = snapshot?.let { SysfsParser.formatSpeed(it.uploadBytesPerSec) } ?: "--",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SquareProcessorIsland(
    title: String,
    mainValue: String,
    usageText: String,
    freqText: String,
    usageRatio: Float,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = usageText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        Text(
            text = mainValue,
            style = MaterialTheme.typography.headlineMedium,
            color = valueColor,
            fontWeight = FontWeight.Bold
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            LinearProgressIndicator(
                progress = { usageRatio.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = AccentBlue,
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
    badgeText: String?,
    detail: String,
    ratio: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (badgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(color.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = color,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun NetworkStatCol(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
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
