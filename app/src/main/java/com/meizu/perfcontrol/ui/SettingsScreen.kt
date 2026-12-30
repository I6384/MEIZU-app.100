package com.meizu.perfcontrol.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meizu.perfcontrol.model.MonitorSnapshot

@Composable
fun SettingsScreen(
    snapshot: MonitorSnapshot?,
    isDarkTheme: Boolean,
    showMetricLabels: Boolean,
    pollIntervalMs: Long,
    serviceRunning: Boolean,
    overlayVisible: Boolean,
    onToggleTheme: () -> Unit,
    onToggleMetricLabels: (Boolean) -> Unit,
    onChangePollInterval: (Long) -> Unit,
    onToggleService: (Boolean) -> Unit,
    onToggleOverlay: (Boolean) -> Unit
) {
    val cardBg = MaterialTheme.colorScheme.surface
    val cardBorder = MaterialTheme.colorScheme.outlineVariant

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // Display & Theme Settings
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("表示設定", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                SettingSwitchRow(
                    title = "ダークモード (黒 / 白 切替)",
                    subtitle = if (isDarkTheme) "現在: 黒 (ダーク)" else "現在: 白 (ライト)",
                    checked = isDarkTheme,
                    onCheckedChange = { onToggleTheme() }
                )

                HorizontalDivider(color = cardBorder.copy(alpha = 0.6f))

                SettingSwitchRow(
                    title = "「使用率」「周波数」の文字を表示",
                    subtitle = if (showMetricLabels) "ラベルあり (例: 使用率 45%)" else "数値のみ (例: 45%)",
                    checked = showMetricLabels,
                    onCheckedChange = onToggleMetricLabels
                )
            }
        }

        // Monitor & Overlay Settings
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("監視・オーバーレイ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                SettingSwitchRow(
                    title = "フローティング温度計",
                    subtitle = "他アプリの上に温度・電圧を浮かべて表示",
                    checked = overlayVisible,
                    onCheckedChange = onToggleOverlay
                )

                HorizontalDivider(color = cardBorder.copy(alpha = 0.6f))

                SettingSwitchRow(
                    title = "バックグラウンド監視通知",
                    subtitle = "ステータスバーに常駐表示",
                    checked = serviceRunning,
                    onCheckedChange = onToggleService
                )

                HorizontalDivider(color = cardBorder.copy(alpha = 0.6f))

                Text("更新間隔", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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

        // Device Info (Flyme About-style clean list)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("端末情報", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                InfoRow("機種名", Build.MODEL)
                InfoRow("Android バージョン", Build.VERSION.RELEASE)
                InfoRow("OS サーマル状態", snapshot?.thermalStatus?.label ?: "--")
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}
