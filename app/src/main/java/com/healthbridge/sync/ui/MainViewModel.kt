package com.healthbridge.sync.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.healthbridge.sync.data.AppConstants
import com.healthbridge.sync.data.ExportManager
import com.healthbridge.sync.data.HealthConnectManager
import com.healthbridge.sync.data.SamsungHealthParser
import com.healthbridge.sync.data.SyncStore
import com.healthbridge.sync.model.AppSettings
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.ImportResult
import com.healthbridge.sync.model.LogLevel
import com.healthbridge.sync.model.MetricCategory
import com.healthbridge.sync.model.ParsedExportData
import com.healthbridge.sync.model.SyncLogEntry
import com.healthbridge.sync.model.SyncSnapshot
import com.healthbridge.sync.model.TimeRange
import com.healthbridge.sync.worker.SyncCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

data class MainUiState(
    val hcStatus: HealthConnectStatus = HealthConnectStatus.UNAVAILABLE,
    val samsungInstalled: Boolean = false,
    val googleFitInstalled: Boolean = false,
    val installedAppPackages: Set<String> = emptySet(),
    val grantedPermissions: Set<String> = emptySet(),
    val historyFeatureAvailable: Boolean = false,
    val backgroundReadFeatureAvailable: Boolean = false,
    val ignoringBatteryOptimizations: Boolean = false,
    val selectedRange: TimeRange = TimeRange.TODAY,
    val snapshot: SyncSnapshot? = null,
    val isRefreshing: Boolean = false,
    val parsedExport: ParsedExportData? = null,
    val enabledCategories: Set<MetricCategory> = MetricCategory.entries.toSet(),
    val isParsingFile: Boolean = false,
    val isImporting: Boolean = false,
    val importProgress: Float = 0f,
    val importStatusText: String = "",
    val importResult: ImportResult? = null,
    val errorBanner: String? = null,
    val infoBanner: String? = null,
    val settings: AppSettings = AppSettings(),
    val logs: List<SyncLogEntry> = emptyList()
) {
    val allCorePermissionsGranted: Boolean
        get() = AppConstants.CORE_PERMISSIONS.all { it in grantedPermissions }

    val hasAnyReadPermission: Boolean
        get() = grantedPermissions.any { it in AppConstants.READ_ONLY_CHECK_PERMISSIONS }

    val hasHistoryPermission: Boolean
        get() = AppConstants.HISTORY_PERMISSION in grantedPermissions

    val hasBackgroundReadPermission: Boolean
        get() = AppConstants.BACKGROUND_READ_PERMISSION in grantedPermissions
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val healthConnect = HealthConnectManager(application)
    private val store = SyncStore(application)
    private var lastRefreshStartedMs = 0L

    private val _state = MutableStateFlow(
        MainUiState(
            settings = store.loadSettings(),
            logs = store.loadLogs()
        )
    )
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshIfIdle() {
        val elapsed = System.currentTimeMillis() - lastRefreshStartedMs
        if (!_state.value.isRefreshing && elapsed >= 1500L) {
            refreshAll()
        }
    }

    fun refreshAll() {
        lastRefreshStartedMs = System.currentTimeMillis()
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, errorBanner = null) }
            val status = healthConnect.getStatus()
            val installedCatalog = withContext(Dispatchers.IO) {
                healthConnect.getInstalledCatalogPackages()
            }
            val granted = if (status == HealthConnectStatus.AVAILABLE) {
                withContext(Dispatchers.IO) { healthConnect.getGrantedPermissions() }
            } else {
                emptySet()
            }
            val historyAvailable = if (status == HealthConnectStatus.AVAILABLE) {
                healthConnect.isHistoryFeatureAvailable()
            } else {
                false
            }
            val backgroundAvailable = if (status == HealthConnectStatus.AVAILABLE) {
                healthConnect.isBackgroundReadFeatureAvailable()
            } else {
                false
            }
            val ignoringBattery = healthConnect.isIgnoringBatteryOptimizations()

            _state.update {
                it.copy(
                    hcStatus = status,
                    samsungInstalled = AppConstants.SAMSUNG_HEALTH_PACKAGE in installedCatalog,
                    googleFitInstalled = AppConstants.GOOGLE_FIT_PACKAGE in installedCatalog,
                    installedAppPackages = installedCatalog,
                    grantedPermissions = granted,
                    historyFeatureAvailable = historyAvailable,
                    backgroundReadFeatureAvailable = backgroundAvailable,
                    ignoringBatteryOptimizations = ignoringBattery
                )
            }

            if (status == HealthConnectStatus.AVAILABLE && granted.any { it in AppConstants.READ_ONLY_CHECK_PERMISSIONS }) {
                val range = _state.value.selectedRange
                val result = runCatching {
                    withContext(Dispatchers.IO) { healthConnect.loadSnapshot(range) }
                }
                result.onSuccess { snap ->
                    val updatedLogs = store.appendLog(
                        title = "Checked ${range.label}",
                        detail = "${snap.totalStepsDeduplicated} steps across ${snap.sources.size} source(s).",
                        level = if (snap.warnings.isEmpty()) LogLevel.SUCCESS else LogLevel.WARNING
                    )
                    _state.update {
                        it.copy(
                            snapshot = snap,
                            isRefreshing = false,
                            logs = updatedLogs
                        )
                    }
                }.onFailure { err ->
                    val msg = friendlyError(err, "Could not read Health Connect right now.")
                    val updatedLogs = store.appendLog("Read failed", msg, LogLevel.ERROR)
                    _state.update {
                        it.copy(isRefreshing = false, errorBanner = msg, logs = updatedLogs)
                    }
                }
            } else {
                _state.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun selectRange(range: TimeRange) {
        if (_state.value.selectedRange == range) return
        _state.update { it.copy(selectedRange = range) }
        refreshAll()
    }

    fun onPermissionsResult(granted: Set<String>) {
        val logs = store.appendLog(
            title = "Permissions updated",
            detail = "${granted.size} Health Connect permission(s) allowed.",
            level = if (granted.isNotEmpty()) LogLevel.SUCCESS else LogLevel.WARNING
        )
        _state.update { it.copy(logs = logs, infoBanner = "Health Connect permissions updated.") }
        refreshAll()
    }

    fun loadExportUri(uri: Uri) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isParsingFile = true,
                    importResult = null,
                    errorBanner = null,
                    infoBanner = null
                )
            }
            val resolver = getApplication<Application>().contentResolver
            val fileName = resolveDisplayName(uri) ?: "samsung_health_export"

            val parsedResult = runCatching {
                withContext(Dispatchers.IO) {
                    val isZip = fileName.endsWith(".zip", ignoreCase = true) ||
                        resolver.getType(uri)?.contains("zip", ignoreCase = true) == true
                    resolver.openInputStream(uri)?.use { stream ->
                        if (isZip) {
                            SamsungHealthParser.parseZip(stream, fileName)
                        } else {
                            val text = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
                            SamsungHealthParser.parseSingleCsv(fileName, text)
                        }
                    } ?: error("Could not open the selected file.")
                }
            }

            parsedResult.onSuccess { parsed ->
                val activeCats = MetricCategory.entries
                    .filter { parsed.countFor(it) > 0 }
                    .toSet()
                val logs = store.appendLog(
                    title = "Read export file",
                    detail = "$fileName: ${parsed.totalRecords} record(s) found.",
                    level = if (parsed.totalRecords > 0) LogLevel.INFO else LogLevel.WARNING
                )
                _state.update {
                    it.copy(
                        isParsingFile = false,
                        parsedExport = parsed,
                        enabledCategories = activeCats,
                        logs = logs
                    )
                }
            }.onFailure { err ->
                val msg = friendlyError(err, "Could not read that export file.")
                val logs = store.appendLog("Read failed", "$fileName: $msg", LogLevel.ERROR)
                _state.update {
                    it.copy(isParsingFile = false, errorBanner = msg, logs = logs)
                }
            }
        }
    }

    fun toggleCategory(category: MetricCategory) {
        _state.update { current ->
            val next = current.enabledCategories.toMutableSet()
            if (category in next) next.remove(category) else next.add(category)
            current.copy(enabledCategories = next)
        }
    }

    fun setSkipExistingOverlap(enabled: Boolean) {
        val nextSettings = _state.value.settings.copy(skipExistingOverlap = enabled)
        store.saveSettings(nextSettings)
        _state.update { it.copy(settings = nextSettings) }
    }

    fun startImport() {
        val parsed = _state.value.parsedExport ?: return
        val categories = _state.value.enabledCategories
        if (categories.isEmpty()) {
            _state.update { it.copy(errorBanner = "Pick at least one type of data to import.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isImporting = true,
                    importProgress = 0.02f,
                    importStatusText = "Getting ready...",
                    importResult = null,
                    errorBanner = null
                )
            }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    healthConnect.importParsedExport(
                        parsed = parsed,
                        enabledCategories = categories,
                        skipExistingOverlap = _state.value.settings.skipExistingOverlap
                    ) { progress, statusText ->
                        _state.update {
                            it.copy(importProgress = progress, importStatusText = statusText)
                        }
                    }
                }
            }
            result.onSuccess { res ->
                val level = if (res.failedBatches == 0) LogLevel.SUCCESS else LogLevel.WARNING
                val detail = "Added ${res.insertedCount} item(s), skipped ${res.skippedExistingCount} day(s) already synced."
                val logs = store.appendLog("Import finished", detail, level)
                _state.update {
                    it.copy(
                        isImporting = false,
                        importProgress = 1f,
                        importResult = res,
                        infoBanner = detail,
                        logs = logs
                    )
                }
                refreshAll()
            }.onFailure { err ->
                val msg = friendlyError(err, "Import failed. Please try again.")
                val logs = store.appendLog("Import error", msg, LogLevel.ERROR)
                _state.update {
                    it.copy(isImporting = false, errorBanner = msg, logs = logs)
                }
            }
        }
    }

    fun clearParsedExport() {
        _state.update { it.copy(parsedExport = null, importResult = null, importProgress = 0f, importStatusText = "") }
    }

    fun setBackgroundMonitoring(enabled: Boolean) {
        val next = _state.value.settings.copy(monitorEnabled = enabled)
        store.saveSettings(next)
        val app = getApplication<Application>()
        if (enabled) {
            SyncCheckWorker.schedule(app, next.monitorIntervalHours)
        } else {
            SyncCheckWorker.cancel(app)
        }
        val logs = store.appendLog(
            title = if (enabled) "Alerts turned on" else "Alerts turned off",
            detail = if (enabled) "Checks every ${next.monitorIntervalHours}h if syncing stops." else "Automatic checks paused.",
            level = LogLevel.INFO
        )
        _state.update { it.copy(settings = next, logs = logs) }
    }

    fun setMonitorInterval(hours: Long) {
        val next = _state.value.settings.copy(monitorIntervalHours = hours)
        store.saveSettings(next)
        if (next.monitorEnabled) {
            SyncCheckWorker.schedule(getApplication(), hours)
        }
        val logs = store.appendLog(
            title = "Check interval updated",
            detail = "Sync alerts now check every ${hours}h in the background.",
            level = LogLevel.INFO
        )
        _state.update { it.copy(settings = next, logs = logs) }
    }

    fun setStaleThreshold(hours: Long) {
        val next = _state.value.settings.copy(staleThresholdHours = hours)
        store.saveSettings(next)
        _state.update { it.copy(settings = next) }
    }

    fun runCheckNow() {
        SyncCheckWorker.runNow(getApplication())
        val logs = store.appendLog(
            title = "Test check started",
            detail = "Running background sync check now...",
            level = LogLevel.INFO
        )
        _state.update { it.copy(logs = logs, infoBanner = "Running sync check — check notifications in a few seconds.") }
    }

    fun writeExportSnapshot(uri: Uri, asJson: Boolean) {
        val snap = _state.value.snapshot
        if (snap == null) {
            _state.update { it.copy(errorBanner = "Tap Refresh on Home first to load your data.") }
            return
        }
        viewModelScope.launch {
            val writeResult = runCatching {
                withContext(Dispatchers.IO) {
                    val content = if (asJson) ExportManager.snapshotToJson(snap) else ExportManager.snapshotToCsv(snap)
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(StandardCharsets.UTF_8))
                    } ?: error("Could not save the file.")
                }
            }
            writeResult.onSuccess {
                val logs = store.appendLog(
                    title = "Backup saved",
                    detail = "Saved ${snap.range.label} summary as ${if (asJson) "JSON" else "CSV"}.",
                    level = LogLevel.SUCCESS
                )
                _state.update { it.copy(logs = logs, infoBanner = "Backup saved!") }
            }.onFailure { err ->
                _state.update { it.copy(errorBanner = friendlyError(err, "Could not save backup.")) }
            }
        }
    }

    fun clearLogs() {
        store.clearLogs()
        _state.update { it.copy(logs = emptyList(), infoBanner = "Activity cleared.") }
    }

    fun dismissBanners() {
        _state.update { it.copy(errorBanner = null, infoBanner = null) }
    }

    private fun friendlyError(err: Throwable, fallback: String): String = when (err) {
        is SecurityException -> "Please allow Health Connect permissions first."
        is IllegalArgumentException -> err.message?.takeIf { it.length <= 120 && !it.contains('.') } ?: fallback
        else -> fallback
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}
