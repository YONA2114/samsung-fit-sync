package com.healthbridge.sync.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.data.HealthAppsCatalog
import com.healthbridge.sync.model.ConnectedAppStatus
import com.healthbridge.sync.model.HealthAppCategory
import com.healthbridge.sync.model.HealthAppSpec
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.HealthConnectSupport
import com.healthbridge.sync.ui.theme.GoogleFitGreen
import com.healthbridge.sync.ui.theme.WarningAmber

@Composable
fun SetupScreen(
    state: MainUiState,
    onRequestPermissions: () -> Unit,
    onRequestHistoryPermission: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, INSTALLED, or HealthAppCategory.name
    var guideExpanded by rememberSaveable {
        mutableStateOf(!state.allCorePermissionsGranted || state.hcStatus != HealthConnectStatus.AVAILABLE)
    }

    val statusByPkg = state.snapshot?.detectedApps.orEmpty().associateBy { it.packageName }
    val installedPkgs = state.installedAppPackages

    val filterCategory = HealthAppCategory.entries.firstOrNull { it.name == selectedFilter }
    val installedOnly = selectedFilter == "INSTALLED"

    val filteredApps = HealthAppsCatalog.filterApps(
        apps = HealthAppsCatalog.ALL_APPS,
        installedPackages = installedPkgs,
        query = searchQuery,
        filterCategory = filterCategory,
        installedOnly = installedOnly
    ).sortedWith(
        compareByDescending<HealthAppSpec> { statusByPkg[it.packageName]?.activeLast7Days == true }
            .thenByDescending { it.packageName in installedPkgs }
            .thenBy { it.category.ordinal }
    )

    val otherDetected = state.snapshot?.detectedApps.orEmpty()
        .filter { HealthAppsCatalog.findByPackage(it.packageName) == null }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Collapsible Quick Setup Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { guideExpanded = !guideExpanded },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Quick Setup (3 steps)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (state.allCorePermissionsGranted && state.hcStatus == HealthConnectStatus.AVAILABLE) {
                                    "Health Connect is ready — tap any app below to connect."
                                } else {
                                    "Tap to finish connecting HealthBridge"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (guideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle guide"
                        )
                    }

                    AnimatedVisibility(visible = guideExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickStepLine(
                                num = "1",
                                text = "Keep Health Connect turned on.",
                                done = state.hcStatus == HealthConnectStatus.AVAILABLE
                            )
                            QuickStepLine(
                                num = "2",
                                text = "Allow HealthBridge to read & write.",
                                done = state.allCorePermissionsGranted
                            )
                            QuickStepLine(
                                num = "3",
                                text = "Open each fitness app below & turn on Health Connect.",
                                done = (state.snapshot?.detectedApps?.count { it.activeLast7Days } ?: 0) >= 2
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                when {
                                    state.hcStatus != HealthConnectStatus.AVAILABLE -> {
                                        Button(onClick = onOpenHealthConnectStore) {
                                            Text("Get Health Connect")
                                        }
                                    }
                                    !state.allCorePermissionsGranted -> {
                                        Button(onClick = onRequestPermissions) {
                                            Text("Allow Access")
                                        }
                                    }
                                    else -> {
                                        OutlinedButton(onClick = onOpenHealthConnectSettings) {
                                            Text("Health Connect")
                                        }
                                    }
                                }
                                if (state.historyFeatureAvailable && !state.hasHistoryPermission) {
                                    OutlinedButton(onClick = onRequestHistoryPermission) {
                                        Text("Allow >30d History")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Strava, Noise, realme, Garmin...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Category Filter Pills
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("All (${HealthAppsCatalog.ALL_APPS.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "INSTALLED",
                        onClick = { selectedFilter = "INSTALLED" },
                        label = { Text("On Phone (${installedPkgs.size})") }
                    )
                }
                items(HealthAppCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedFilter == cat.name,
                        onClick = { selectedFilter = cat.name },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        // Supported Apps List
        if (filteredApps.isEmpty()) {
            item {
                Text(
                    "No matching apps found. Try clearing the search or filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            items(filteredApps, key = { it.packageName }) { spec ->
                AppCatalogCard(
                    spec = spec,
                    installed = spec.packageName in installedPkgs,
                    status = statusByPkg[spec.packageName],
                    onOpenApp = { onOpenApp(spec.packageName) },
                    onOpenAppInfo = { onOpenAppInfo(spec.packageName) }
                )
            }
        }

        // Auto-detected extra Health Connect apps (covers literally every other app on the phone!)
        if (otherDetected.isNotEmpty() && selectedFilter == "ALL" && searchQuery.isBlank()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Other apps syncing on this phone", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Automatically detected from Health Connect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(otherDetected, key = { it.packageName }) { app ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(app.brandColorHex).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = app.shortName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(app.brandColorHex)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.displayName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (app.activeLast7Days) "Synced ${relativeTimeShort(app.latestRecordTime)} ago" else "Synced in last 30 days",
                                style = MaterialTheme.typography.bodySmall,
                                color = GoogleFitGreen
                            )
                        }
                        if (!app.isSystemSensor) {
                            TextButton(onClick = { onOpenApp(app.packageName) }) {
                                Text("Open")
                            }
                        } else {
                            TextButton(onClick = onOpenHealthConnectSettings) {
                                Text("Manage")
                            }
                        }
                    }
                }
            }
        }

        // Privacy Footer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "100% private & on-device. HealthBridge has no internet permission, no ads, and no cloud servers. Any app that supports Android Health Connect works automatically here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickStepLine(num: String, text: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (done) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = GoogleFitGreen, modifier = Modifier.size(18.dp))
        } else {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(num, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AppCatalogCard(
    spec: HealthAppSpec,
    installed: Boolean,
    status: ConnectedAppStatus?,
    onOpenApp: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    var expanded by rememberSaveable(spec.packageName) { mutableStateOf(false) }
    val brandColor = Color(spec.brandColorHex)
    val isSyncing = status?.activeLast7Days == true

    val (badgeText, badgeColor) = when {
        isSyncing -> "Syncing • ${relativeTimeShort(status?.latestRecordTime)}" to GoogleFitGreen
        installed -> "Installed — tap Open to link" to WarningAmber
        else -> spec.support.badge to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isSyncing) GoogleFitGreen.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(brandColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = spec.shortName.take(2).uppercase(),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = brandColor
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (installed) {
                    Button(
                        onClick = onOpenApp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Open", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenApp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Get", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }

            AnimatedVisibility(visible = expanded || (installed && !isSyncing)) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "How to connect:",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = spec.syncHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (spec.support == HealthConnectSupport.LIMITED) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Note: Depending on your watch model, some data only syncs via Google Fit or Health Sync.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WarningAmber
                                )
                            }
                        }
                    }
                    if (installed) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onOpenAppInfo,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync stuck? Open App Info → Force stop")
                        }
                    }
                }
            }
        }
    }
}
