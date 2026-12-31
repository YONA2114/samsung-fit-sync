package com.healthbridge.sync.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.data.AppConstants
import com.healthbridge.sync.model.LogLevel
import com.healthbridge.sync.model.SyncLogEntry
import com.healthbridge.sync.ui.theme.GoogleFitGreen
import com.healthbridge.sync.ui.theme.WarningAmber
import java.time.Instant

@Composable
fun LogsScreen(
    state: MainUiState,
    onToggleMonitoring: (Boolean) -> Unit,
    onSelectMonitorInterval: (Long) -> Unit,
    onSelectStaleThreshold: (Long) -> Unit,
    onRequestBackgroundPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onTestCheckNow: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onClearLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hourly Background Sync Alerts
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background Sync Alerts", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (state.settings.monitorEnabled) {
                                    "Active • checks every ${state.settings.monitorIntervalHours}h in the background"
                                } else {
                                    "Paused — turn on to get notified if syncing stops."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.settings.monitorEnabled) GoogleFitGreen else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = state.settings.monitorEnabled,
                            onCheckedChange = onToggleMonitoring
                        )
                    }

                    if (state.settings.monitorEnabled) {
                        Spacer(Modifier.height(12.dp))
                        Text("Check frequency", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AppConstants.MONITOR_INTERVAL_OPTIONS) { hours ->
                                FilterChip(
                                    selected = state.settings.monitorIntervalHours == hours,
                                    onClick = { onSelectMonitorInterval(hours) },
                                    label = { Text("Every ${hours}h") }
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text("Alert if no new data for", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppConstants.STALE_THRESHOLD_OPTIONS.forEach { hours ->
                                FilterChip(
                                    selected = state.settings.staleThresholdHours == hours,
                                    onClick = { onSelectStaleThreshold(hours) },
                                    label = { Text("${hours}h") }
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(10.dp))

                        // Background Read permission status
                        if (state.backgroundReadFeatureAvailable && !state.hasBackgroundReadPermission) {
                            Text(
                                "Required on Android 14+: allow background reading so hourly checks run even when HealthBridge is closed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = onRequestBackgroundPermission, modifier = Modifier.fillMaxWidth()) {
                                Text("Allow Background Reading")
                            }
                            Spacer(Modifier.height(8.dp))
                        } else if (state.hasBackgroundReadPermission) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GoogleFitGreen, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Background reading allowed", style = MaterialTheme.typography.bodySmall, color = GoogleFitGreen)
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onTestCheckNow) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Test Now")
                            }
                            if (!state.ignoringBatteryOptimizations) {
                                OutlinedButton(onClick = onOpenBatterySettings) {
                                    Icon(Icons.Rounded.BatterySaver, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Unrestricted Battery")
                                }
                            }
                        }

                        if (state.settings.lastBackgroundCheckMs > 0L) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Last background check: ${relativeTimeShort(Instant.ofEpochMilli(state.settings.lastBackgroundCheckMs))} ago",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Save Backup
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Save a Backup", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Export your ${state.selectedRange.label} summary to share or keep in spreadsheets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onExportCsv, enabled = state.snapshot != null) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save CSV")
                        }
                        OutlinedButton(onClick = onExportJson, enabled = state.snapshot != null) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save JSON")
                        }
                    }
                }
            }
        }

        // Recent Activity
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Activity", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (state.logs.isNotEmpty()) {
                    IconButton(onClick = onClearLogs) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear activity")
                    }
                }
            }
        }

        if (state.logs.isEmpty()) {
            item {
                Text(
                    "Nothing logged yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(state.logs) { log ->
                LogRowCard(log)
            }
        }
    }
}

@Composable
private fun LogRowCard(entry: SyncLogEntry) {
    val (icon, tint) = when (entry.level) {
        LogLevel.SUCCESS -> Icons.Rounded.CheckCircle to GoogleFitGreen
        LogLevel.WARNING -> Icons.Rounded.WarningAmber to WarningAmber
        LogLevel.ERROR -> Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.error
        LogLevel.INFO -> Icons.Rounded.Info to MaterialTheme.colorScheme.primary
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(entry.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        text = relativeTimeShort(Instant.ofEpochMilli(entry.timestampEpochMs)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
