package com.healthbridge.sync

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.healthbridge.sync.data.AppConstants
import com.healthbridge.sync.ui.HealthBridgeRoot
import com.healthbridge.sync.ui.MainViewModel
import com.healthbridge.sync.ui.theme.HealthBridgeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            HealthBridgeTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = PermissionController.createRequestPermissionResultContract()
                ) { granted ->
                    viewModel.onPermissionsResult(granted)
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                val openExportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) viewModel.loadExportUri(uri)
                }

                val saveCsvLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/csv")
                ) { uri ->
                    if (uri != null) viewModel.writeExportSnapshot(uri, asJson = false)
                }

                val saveJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) viewModel.writeExportSnapshot(uri, asJson = true)
                }

                HealthBridgeRoot(
                    state = state,
                    onRefresh = { viewModel.refreshAll() },
                    onRequestPermissions = {
                        permissionLauncher.launch(AppConstants.CORE_PERMISSIONS)
                    },
                    onRequestHistoryPermission = {
                        permissionLauncher.launch(setOf(AppConstants.HISTORY_PERMISSION))
                    },
                    onRequestBackgroundPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        permissionLauncher.launch(setOf(AppConstants.BACKGROUND_READ_PERMISSION))
                    },
                    onOpenBatterySettings = { viewModel.healthConnect.openBatteryOptimizationSettings() },
                    onTestCheckNow = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.runCheckNow()
                    },
                    onOpenHealthConnectSettings = { viewModel.healthConnect.openHealthConnectSettings() },
                    onOpenHealthConnectStore = { viewModel.healthConnect.openPlayStoreForHealthConnect() },
                    onOpenApp = { pkg -> viewModel.healthConnect.openAppOrStore(pkg) },
                    onOpenAppInfo = { pkg -> viewModel.healthConnect.openAppInfo(pkg) },
                    onSelectRange = { viewModel.selectRange(it) },
                    onPickExportFile = {
                        openExportLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "text/csv",
                                "text/comma-separated-values",
                                "text/plain",
                                "*/*"
                            )
                        )
                    },
                    onToggleCategory = { viewModel.toggleCategory(it) },
                    onToggleSkipOverlap = { viewModel.setSkipExistingOverlap(it) },
                    onStartImport = { viewModel.startImport() },
                    onClearImport = { viewModel.clearParsedExport() },
                    onToggleMonitoring = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.setBackgroundMonitoring(enabled)
                    },
                    onSelectMonitorInterval = { viewModel.setMonitorInterval(it) },
                    onSelectStaleThreshold = { viewModel.setStaleThreshold(it) },
                    onExportCsv = { saveCsvLauncher.launch("healthbridge_${state.selectedRange.name.lowercase()}.csv") },
                    onExportJson = { saveJsonLauncher.launch("healthbridge_${state.selectedRange.name.lowercase()}.json") },
                    onClearLogs = { viewModel.clearLogs() },
                    onDismissBanners = { viewModel.dismissBanners() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshIfIdle()
    }
}
