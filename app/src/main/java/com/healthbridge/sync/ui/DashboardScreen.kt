package com.healthbridge.sync.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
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
import com.healthbridge.sync.data.HealthAppsCatalog
import com.healthbridge.sync.model.ConnectedAppStatus
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.SourceMetricBreakdown
import com.healthbridge.sync.model.TimeRange
import com.healthbridge.sync.ui.theme.GoogleFitGreen
import com.healthbridge.sync.ui.theme.SamsungBlue
import com.healthbridge.sync.ui.theme.WarningAmber
import com.healthbridge.sync.ui.theme.WarningAmberBg
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Locale

@Composable
fun DashboardScreen(
    state: MainUiState,
    onSelectRange: (TimeRange) -> Unit,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onGoToApps: () -> Unit,
    onGoToImport: () -> Unit
) {
    val snapshot = state.snapshot

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Simple Hero Status Card
        item {
            HeroStatusCard(
                state = state,
                onRequestPermissions = onRequestPermissions,
                onOpenHealthConnectSettings = onOpenHealthConnectSettings,
                onOpenHealthConnectStore = onOpenHealthConnectStore,
                onOpenApp = onOpenApp,
                onOpenAppInfo = onOpenAppInfo,
                onGoToApps = onGoToApps
            )
        }

        if (state.isRefreshing) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        // 2. Horizontal Quick App Strip (shows EVERY installed / active health app!)
        val quickApps = snapshot?.detectedApps.orEmpty()
        if (quickApps.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Your Apps", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Add / manage →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onGoToApps() }
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickApps, key = { it.packageName }) { app ->
                            QuickAppChip(
                                app = app,
                                onClick = {
                                    if (app.isSystemSensor) {
                                        onOpenHealthConnectSettings()
                                    } else {
                                        onOpenApp(app.packageName)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 3. Date range chips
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
                }
            }
        }

        if (snapshot != null) {
            // 4. Friendly Step Overlap Tip (with 1-tap fix button!)
            if (snapshot.warnings.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = WarningAmberBg),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Two apps counted the same steps",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFF78350F)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Health Connect already merged them into ${NumberFormat.getIntegerInstance().format(snapshot.totalStepsDeduplicated)} steps so your total is accurate. For cleaner tracking, turn off \"Track your activities\" inside Google Fit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E)
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = { onOpenApp(AppConstants.GOOGLE_FIT_PACKAGE) }) {
                                Text("Open Google Fit", color = Color(0xFF78350F))
                            }
                        }
                    }
                }
            }

            // 5. Big Scannable Today / Range Numbers
            item {
                val nf = NumberFormat.getIntegerInstance()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            label = "Steps",
                            value = nf.format(snapshot.totalStepsDeduplicated),
                            subtitle = if (snapshot.totalStepsRawSum > snapshot.totalStepsDeduplicated) {
                                "Merged cleanly"
                            } else {
                                state.selectedRange.label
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
                            label = "Calories",
                            value = if (snapshot.totalActiveCaloriesKcal > 0) {
                                "${nf.format(snapshot.totalActiveCaloriesKcal.toLong())} kcal"
                            } else {
                                "—"
                            },
                            subtitle = "Active burn",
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
                                "No readings yet"
                            },
                            icon = Icons.Rounded.Favorite,
                            accent = Color(0xFFE11D48),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Workouts",
                            value = snapshot.totalExercises.toString(),
                            subtitle = "Sessions logged",
                            icon = Icons.Rounded.FitnessCenter,
                            accent = GoogleFitGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 6. Vitals Strip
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

            // 7. Clean "Who Sent Data?" Card (fixed wrapping + real app names!)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Who sent data?", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Live breakdown for ${state.selectedRange.label.lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))

                        if (snapshot.sources.isEmpty()) {
                            Text(
                                "Nothing synced for this range yet. Open your watch or fitness app to trigger a sync.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onGoToApps) {
                                Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Connect Apps")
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
                        Text("Ready to check your apps", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap Check Now to see which health apps are actively syncing.",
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

        // 8. Simple Historical Import Prompt
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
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
                        Text("Bring over old Samsung data", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Optional one-time .zip import for history from before you connected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(onClick = onGoToImport) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import")
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    state: MainUiState,
    onRequestPermissions: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onGoToApps: () -> Unit
) {
    val activeApps = state.snapshot?.detectedApps?.count { it.activeLast7Days } ?: 0
    val samsungActive = state.snapshot?.samsungActiveLast7Days == true
    val fitActive = state.snapshot?.googleFitActiveLast7Days == true

    val (icon, tint, title, subtitle) = when {
        state.hcStatus == HealthConnectStatus.UNAVAILABLE -> StatusMeta(
            Icons.Rounded.ErrorOutline,
            MaterialTheme.colorScheme.error,
            "Health Connect needed",
            "Install Health Connect so all your fitness apps can talk to each other."
        )
        state.hcStatus == HealthConnectStatus.UPDATE_REQUIRED -> StatusMeta(
            Icons.Rounded.WarningAmber,
            WarningAmber,
            "Update Health Connect",
            "A quick Play Store update unlocks syncing between your apps."
        )
        !state.hasAnyReadPermission -> StatusMeta(
            Icons.Rounded.WarningAmber,
            WarningAmber,
            "One tap to allow access",
            "Let HealthBridge read Health Connect so it can show and check all your apps."
        )
        activeApps >= 2 && samsungActive && fitActive -> StatusMeta(
            Icons.Rounded.CheckCircle,
            GoogleFitGreen,
            "Everything is syncing",
            "$activeApps apps shared data in the last 7 days — including Samsung Health & Google Fit."
        )
        state.samsungInstalled && !samsungActive -> StatusMeta(
            Icons.Rounded.Sync,
            MaterialTheme.colorScheme.primary,
            "Waiting on Samsung Health",
            "If it hasn't synced yet, tap Restart App (Force stop → reopen) to wake it up."
        )
        else -> StatusMeta(
            Icons.Rounded.Sync,
            MaterialTheme.colorScheme.primary,
            "Add your fitness apps",
            "Connect Strava, NoiseFit, realme Link, Garmin, Fitbit and more."
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.hcStatus != HealthConnectStatus.AVAILABLE -> {
                        Button(onClick = onOpenHealthConnectStore) {
                            Text(if (state.hcStatus == HealthConnectStatus.UPDATE_REQUIRED) "Update Now" else "Install")
                        }
                    }
                    !state.allCorePermissionsGranted -> {
                        Button(onClick = onRequestPermissions) {
                            Text("Allow Access")
                        }
                        OutlinedButton(onClick = onGoToApps) {
                            Text("Browse Apps")
                        }
                    }
                    state.samsungInstalled && !samsungActive -> {
                        Button(onClick = { onOpenApp(AppConstants.SAMSUNG_HEALTH_PACKAGE) }) {
                            Text("Open Samsung")
                        }
                        OutlinedButton(onClick = { onOpenAppInfo(AppConstants.SAMSUNG_HEALTH_PACKAGE) }) {
                            Text("Restart App")
                        }
                    }
                    else -> {
                        Button(onClick = onGoToApps) {
                            Text("Add More Apps")
                        }
                        OutlinedButton(onClick = onOpenHealthConnectSettings) {
                            Text("Health Connect")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAppChip(app: ConnectedAppStatus, onClick: () -> Unit) {
    val dotColor = if (app.activeLast7Days) Color(app.brandColorHex) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    Surface(
        color = if (app.activeLast7Days) Color(app.brandColorHex).copy(alpha = 0.1f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (app.activeLast7Days) Color(app.brandColorHex).copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline
        ),
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = app.shortName,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
            if (app.activeLast7Days) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = relativeTimeShort(app.latestRecordTime),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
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
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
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
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }
}

@Composable
private fun SourceRow(source: SourceMetricBreakdown, maxSteps: Long) {
    val barColor = if (HealthAppsCatalog.isAnonymizedSystemOrigin(source.packageName)) {
        Color(0xFF0D9488)
    } else {
        Color(HealthAppsCatalog.brandColorFor(source.packageName))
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
            text = extras.ifEmpty { listOf("Connected") }.joinToString("  •  "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatDurationMinutes(minutes: Long): String {
    if (minutes <= 0L) return "0m"
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

internal fun relativeTimeShort(instant: Instant?): String {
    if (instant == null) return ""
    val mins = Duration.between(instant, Instant.now()).toMinutes().coerceAtLeast(0L)
    return when {
        mins < 2L -> "now"
        mins < 60L -> "${mins}m"
        mins < 1440L -> "${mins / 60}h"
        else -> "${mins / 1440}d"
    }
}
