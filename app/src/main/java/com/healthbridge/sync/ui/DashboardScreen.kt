package com.healthbridge.sync.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.data.AppConstants
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.SourceMetricBreakdown
import com.healthbridge.sync.model.TimeRange
import com.healthbridge.sync.ui.theme.GoogleFitGreen
import com.healthbridge.sync.ui.theme.SamsungBlue
import com.healthbridge.sync.ui.theme.WarningAmber
import com.healthbridge.sync.ui.theme.WarningAmberBg
import java.text.NumberFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    state: MainUiState,
    onSelectRange: (TimeRange) -> Unit,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onGoToSetup: () -> Unit,
    onGoToImport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Bridge Health Status Card
        item {
            BridgeStatusCard(
                state = state,
                onRequestPermissions = onRequestPermissions,
                onOpenHealthConnectSettings = onOpenHealthConnectSettings,
                onOpenHealthConnectStore = onOpenHealthConnectStore,
                onGoToSetup = onGoToSetup
            )
        }

        if (state.isRefreshing) {
            item {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // Range Selector
        if (state.hcStatus == HealthConnectStatus.AVAILABLE && state.hasAnyReadPermission) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeRange.entries.forEach { range ->
                        FilterChip(
                            selected = state.selectedRange == range,
                            onClick = { onSelectRange(range) },
                            label = { Text(range.label) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        val snapshot = state.snapshot
        if (snapshot != null) {
            // Overlap / duplicate warnings
            if (snapshot.warnings.isNotEmpty()) {
                item {
                    snapshot.warnings.forEach { warning ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = WarningAmberBg),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = WarningAmber
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${warning.metric} overlap detected (${warning.overlapPercent}%)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color(0xFF78350F)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = warning.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF92400E)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Metrics Grid
            item {
                val numberFmt = NumberFormat.getIntegerInstance()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            label = "Steps (Merged)",
                            value = numberFmt.format(snapshot.totalStepsDeduplicated),
                            subtitle = if (snapshot.totalStepsRawSum > snapshot.totalStepsDeduplicated) {
                                "Raw sum: ${numberFmt.format(snapshot.totalStepsRawSum)}"
                            } else {
                                "Deduplicated"
                            },
                            icon = Icons.Rounded.DirectionsWalk,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Distance",
                            value = String.format(Locale.US, "%.2f km", snapshot.totalDistanceMeters / 1000.0),
                            subtitle = state.selectedRange.label,
                            icon = Icons.Rounded.Route,
                            accent = SamsungBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            label = "Active Calories",
                            value = "${numberFmt.format(snapshot.totalActiveCaloriesKcal.toLong())} kcal",
                            subtitle = state.selectedRange.label,
                            icon = Icons.Rounded.LocalFireDepartment,
                            accent = Color(0xFFEA580C),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Sleep",
                            value = formatDurationMinutes(snapshot.totalSleepMinutes),
                            subtitle = "Total logged",
                            icon = Icons.Rounded.Bedtime,
                            accent = Color(0xFF4F46E5),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            label = "Heart Rate",
                            value = snapshot.avgHeartRateBpm?.let { "${it.toInt()} bpm" } ?: "—",
                            subtitle = if (snapshot.minHeartRateBpm != null && snapshot.maxHeartRateBpm != null) {
                                "${snapshot.minHeartRateBpm}–${snapshot.maxHeartRateBpm} bpm"
                            } else {
                                "No samples"
                            },
                            icon = Icons.Rounded.Favorite,
                            accent = Color(0xFFE11D48),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Workouts",
                            value = snapshot.totalExercises.toString(),
                            subtitle = "Exercise sessions",
                            icon = Icons.Rounded.FitnessCenter,
                            accent = GoogleFitGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Secondary Vitals Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactVitalChip(
                        label = "Weight",
                        value = snapshot.latestWeightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "—",
                        icon = Icons.Rounded.MonitorWeight,
                        modifier = Modifier.weight(1f)
                    )
                    CompactVitalChip(
                        label = "SpO2",
                        value = snapshot.latestSpo2Pct?.let { String.format(Locale.US, "%.0f%%", it) } ?: "—",
                        icon = Icons.Rounded.Bloodtype,
                        modifier = Modifier.weight(1f)
                    )
                    CompactVitalChip(
                        label = "Water",
                        value = if (snapshot.totalHydrationMl > 0) {
                            String.format(Locale.US, "%.1f L", snapshot.totalHydrationMl / 1000.0)
                        } else {
                            "—"
                        },
                        icon = Icons.Rounded.WaterDrop,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Source Breakdown Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Data by Source App",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Verifies which apps are actively writing into Health Connect.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))

                        if (snapshot.sources.isEmpty()) {
                            Text(
                                text = "No records found for ${state.selectedRange.label}. Turn on Health Connect sync inside Samsung Health and Google Fit, or import an export file.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onGoToImport) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import Samsung Export")
                            }
                        } else {
                            val maxSteps = snapshot.sources.maxOf { it.steps }.coerceAtLeast(1L)
                            snapshot.sources.forEachIndexed { idx, src ->
                                if (idx > 0) Spacer(Modifier.height(14.dp))
                                SourceRow(source = src, maxSteps = maxSteps)
                            }
                        }
                    }
                }
            }
        } else if (state.hcStatus == HealthConnectStatus.AVAILABLE && state.hasAnyReadPermission && !state.isRefreshing) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Ready to check sync", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap Refresh to inspect records shared between Samsung Health and Google Fit.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRefresh) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check Now")
                        }
                    }
                }
            }
        }

        // Quick Action Footer Card for Historical Import
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Need older Samsung Health history?",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Live sync only sends new data. Import a Samsung Health .zip export to push past steps, sleep, heart rate & workouts to Google Fit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = onGoToImport) {
                        Text("Import")
                    }
                }
            }
        }
    }
}

@Composable
private fun BridgeStatusCard(
    state: MainUiState,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onGoToSetup: () -> Unit
) {
    val formatter = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (icon, tint, title, subtitle) = when {
                    state.hcStatus == HealthConnectStatus.UNAVAILABLE -> StatusMeta(
                        Icons.Rounded.ErrorOutline,
                        MaterialTheme.colorScheme.error,
                        "Health Connect not installed",
                        "Install Health Connect to link Samsung Health and Google Fit."
                    )
                    state.hcStatus == HealthConnectStatus.UPDATE_REQUIRED -> StatusMeta(
                        Icons.Rounded.WarningAmber,
                        WarningAmber,
                        "Health Connect update required",
                        "Update Health Connect from Google Play to enable sync."
                    )
                    !state.hasAnyReadPermission -> StatusMeta(
                        Icons.Rounded.WarningAmber,
                        WarningAmber,
                        "Permissions needed",
                        "Grant Health Connect access to monitor and import records."
                    )
                    state.snapshot?.samsungActiveLast7Days == true && state.snapshot.googleFitActiveLast7Days -> StatusMeta(
                        Icons.Rounded.CheckCircle,
                        GoogleFitGreen,
                        "Bridge active",
                        "Both Samsung Health and Google Fit wrote data in the last 7 days."
                    )
                    else -> StatusMeta(
                        Icons.Rounded.Sync,
                        MaterialTheme.colorScheme.primary,
                        "Finish linking apps",
                        "Enable Health Connect sync inside both apps to keep metrics flowing."
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tint)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    label = "Samsung Health",
                    active = state.snapshot?.samsungActiveLast7Days == true,
                    detail = state.snapshot?.samsungLastSeen?.let { formatter.format(it) }
                        ?: if (state.samsungInstalled) "No data (7d)" else "Not installed",
                    color = SamsungBlue,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(
                    label = "Google Fit",
                    active = state.snapshot?.googleFitActiveLast7Days == true,
                    detail = state.snapshot?.googleFitLastSeen?.let { formatter.format(it) }
                        ?: if (state.googleFitInstalled) "No data (7d)" else "Not installed",
                    color = GoogleFitGreen,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.hcStatus != HealthConnectStatus.AVAILABLE -> {
                        Button(onClick = onOpenHealthConnectStore) {
                            Text(if (state.hcStatus == HealthConnectStatus.UPDATE_REQUIRED) "Update Health Connect" else "Install Health Connect")
                        }
                    }
                    !state.allCorePermissionsGranted -> {
                        Button(onClick = onRequestPermissions) {
                            Text("Grant Permissions")
                        }
                        OutlinedButton(onClick = onGoToSetup) {
                            Text("Setup Guide")
                        }
                    }
                    else -> {
                        OutlinedButton(onClick = onOpenHealthConnectSettings) {
                            Text("Health Connect")
                        }
                        OutlinedButton(onClick = onGoToSetup) {
                            Text("Setup Checklist")
                        }
                    }
                }
            }
        }
    }
}

private data class StatusMeta(
    val icon: ImageVector,
    val tint: Color,
    val title: String,
    val subtitle: String
)

@Composable
private fun StatusPill(
    label: String,
    active: Boolean,
    detail: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) color.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (active) color.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (active) color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CompactVitalChip(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SourceRow(source: SourceMetricBreakdown, maxSteps: Long) {
    val barColor = when (source.packageName) {
        AppConstants.SAMSUNG_HEALTH_PACKAGE -> SamsungBlue
        AppConstants.GOOGLE_FIT_PACKAGE -> GoogleFitGreen
        else -> MaterialTheme.colorScheme.primary
    }
    val fraction = (source.steps.toFloat() / maxSteps.toFloat()).coerceIn(0f, 1f)
    val nf = NumberFormat.getIntegerInstance()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = source.displayName,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${nf.format(source.steps)} steps",
                style = MaterialTheme.typography.labelLarge,
                color = barColor,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = barColor.copy(alpha = 0.14f)
        )
        Spacer(Modifier.height(4.dp))
        val extras = buildList {
            if (source.distanceMeters > 0) add(String.format(Locale.US, "%.1f km", source.distanceMeters / 1000.0))
            if (source.activeCaloriesKcal > 0) add("${source.activeCaloriesKcal.toInt()} kcal")
            if (source.sleepMinutes > 0) add("Sleep ${formatDurationMinutes(source.sleepMinutes)}")
            if (source.exerciseCount > 0) add("${source.exerciseCount} workout(s)")
            source.heartRateAvgBpm?.let { add("HR ${it.toInt()} bpm") }
        }
        Text(
            text = extras.ifEmpty { listOf(source.packageName) }.joinToString("  •  "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatDurationMinutes(minutes: Long): String {
    if (minutes <= 0L) return "0m"
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
