package com.healthbridge.sync.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.healthbridge.sync.model.MetricCategory
import com.healthbridge.sync.model.TimeRange

private enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    APPS("Apps", Icons.Rounded.Apps),
    IMPORT("Import", Icons.Rounded.UploadFile),
    MORE("More", Icons.Rounded.Tune)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthBridgeRoot(
    state: MainUiState,
    onRefresh: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestHistoryPermission: () -> Unit,
    onRequestBackgroundPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onTestCheckNow: () -> Unit,
    onOpenHealthConnectSettings: () -> Unit,
    onOpenHealthConnectStore: () -> Unit,
    onOpenApp: (String) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onSelectRange: (TimeRange) -> Unit,
    onPickExportFile: () -> Unit,
    onToggleCategory: (MetricCategory) -> Unit,
    onToggleSkipOverlap: (Boolean) -> Unit,
    onStartImport: () -> Unit,
    onClearImport: () -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
    onSelectMonitorInterval: (Long) -> Unit,
    onSelectStaleThreshold: (Long) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onClearLogs: () -> Unit,
    onDismissBanners: () -> Unit
) {
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val currentTab = AppTab.entries[selectedIndex]

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                title = {
                    val activeCount = state.snapshot?.detectedApps?.count { it.activeLast7Days } ?: 0
                    Column {
                        Text(
                            text = "HealthBridge",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (activeCount > 0) {
                                "$activeCount app(s) syncing via Health Connect"
                            } else {
                                "Connect all your health apps in one place"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh"
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                AppTab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = index == selectedIndex,
                        onClick = { selectedIndex = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AnimatedVisibility(visible = state.errorBanner != null || state.infoBanner != null) {
                val isError = state.errorBanner != null
                val message = state.errorBanner ?: state.infoBanner.orEmpty()
                Surface(
                    color = if (isError) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = onDismissBanners) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when (currentTab) {
                    AppTab.HOME -> DashboardScreen(
                        state = state,
                        onSelectRange = onSelectRange,
                        onRefresh = onRefresh,
                        onRequestPermissions = onRequestPermissions,
                        onOpenHealthConnectSettings = onOpenHealthConnectSettings,
                        onOpenHealthConnectStore = onOpenHealthConnectStore,
                        onOpenApp = onOpenApp,
                        onOpenAppInfo = onOpenAppInfo,
                        onGoToApps = { selectedIndex = AppTab.APPS.ordinal },
                        onGoToImport = { selectedIndex = AppTab.IMPORT.ordinal }
                    )

                    AppTab.APPS -> SetupScreen(
                        state = state,
                        onRequestPermissions = onRequestPermissions,
                        onRequestHistoryPermission = onRequestHistoryPermission,
                        onOpenHealthConnectSettings = onOpenHealthConnectSettings,
                        onOpenHealthConnectStore = onOpenHealthConnectStore,
                        onOpenApp = onOpenApp,
                        onOpenAppInfo = onOpenAppInfo
                    )

                    AppTab.IMPORT -> ImportScreen(
                        state = state,
                        onPickFile = onPickExportFile,
                        onToggleCategory = onToggleCategory,
                        onToggleSkipOverlap = onToggleSkipOverlap,
                        onStartImport = onStartImport,
                        onClearImport = onClearImport,
                        onRequestPermissions = onRequestPermissions
                    )

                    AppTab.MORE -> LogsScreen(
                        state = state,
                        onToggleMonitoring = onToggleMonitoring,
                        onSelectMonitorInterval = onSelectMonitorInterval,
                        onSelectStaleThreshold = onSelectStaleThreshold,
                        onRequestBackgroundPermission = onRequestBackgroundPermission,
                        onOpenBatterySettings = onOpenBatterySettings,
                        onTestCheckNow = onTestCheckNow,
                        onExportCsv = onExportCsv,
                        onExportJson = onExportJson,
                        onClearLogs = onClearLogs
                    )
                }
            }
        }
    }
}
