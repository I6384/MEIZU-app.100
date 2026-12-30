package com.meizu.perfcontrol.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meizu.perfcontrol.model.CommandLogEntry
import com.meizu.perfcontrol.model.CustomCommand
import com.meizu.perfcontrol.model.PerfProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun CommandsScreen(
    customCommands: List<CustomCommand>,
    logs: List<CommandLogEntry>,
    onRunCommand: (String) -> Unit,
    onSaveCustomCommand: (CustomCommand) -> Unit,
    onDeleteCustomCommand: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    var quickCmd by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // Quick su Command Runner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("クイック Root コマンド実行", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = quickCmd,
                            onValueChange = { quickCmd = it },
                            placeholder = { Text("例: dumpsys thermalservice") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (quickCmd.isNotBlank()) {
                                    onRunCommand(quickCmd.trim())
                                }
                            }
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "実行")
                        }
                    }
                }
            }
        }

        // Custom Commands List
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("登録済みコマンド (${customCommands.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("新規追加")
                }
            }
        }

        items(customCommands, key = { it.id }) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            item.command,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.attachedProfile != null) {
                            Text(
                                "連動プロファイル: ${item.attachedProfile.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentBlue
                            )
                        }
                    }
                    IconButton(onClick = { onRunCommand(item.command) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "実行", tint = AccentGreen)
                    }
                    IconButton(onClick = { onDeleteCustomCommand(item.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "削除", tint = AccentRed)
                    }
                }
            }
        }

        // Execution Logs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("実行ログ (${logs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClearLogs) {
                    Text("クリア")
                }
            }
        }

        items(logs) { log ->
            val timeStr = remember(log.timestampMs) {
                SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestampMs))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceVariantDark)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$timeStr ${if (log.isDryRun) "[DRY-RUN]" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "exit=${log.exitCode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (log.exitCode == 0) AccentGreen else AccentRed
                    )
                }
                Text(
                    text = log.command,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = AccentBlue
                )
                if (log.output.isNotBlank()) {
                    Text(
                        text = log.output,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showAddDialog) {
        AddCustomCommandDialog(
            onDismiss = { showAddDialog = false },
            onSave = { cmd ->
                onSaveCustomCommand(cmd)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddCustomCommandDialog(
    onDismiss: () -> Unit,
    onSave: (CustomCommand) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("") }
    var attachedProfile by remember { mutableStateOf<PerfProfile?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("カスタムコマンド追加") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text("シェルコマンド (root実行)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("プロファイル切替時に自動実行:", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = attachedProfile == null,
                        onClick = { attachedProfile = null },
                        label = { Text("手動のみ") }
                    )
                    FilterChip(
                        selected = attachedProfile == PerfProfile.EXTREME,
                        onClick = { attachedProfile = PerfProfile.EXTREME },
                        label = { Text("極限") }
                    )
                    FilterChip(
                        selected = attachedProfile == PerfProfile.STOCK,
                        onClick = { attachedProfile = PerfProfile.STOCK },
                        label = { Text("通常") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && command.isNotBlank()) {
                        onSave(
                            CustomCommand(
                                id = UUID.randomUUID().toString(),
                                name = name.trim(),
                                command = command.trim(),
                                attachedProfile = attachedProfile
                            )
                        )
                    }
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("キャンセル") }
        }
    )
}
