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
    val grantedPermissions: Set<String> = emptySet(),
    val historyFeatureAvailable: Boolean = false,
    val selectedRange: TimeRange = TimeRange.WEEK,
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
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val healthConnect = HealthConnectManager(application)
    private val store = SyncStore(application)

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

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, errorBanner = null) }
            val status = healthConnect.getStatus()
            val samsungInstalled = healthConnect.isAppInstalled(AppConstants.SAMSUNG_HEALTH_PACKAGE)
            val googleFitInstalled = healthConnect.isAppInstalled(AppConstants.GOOGLE_FIT_PACKAGE)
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

            _state.update {
                it.copy(
                    hcStatus = status,
                    samsungInstalled = samsungInstalled,
                    googleFitInstalled = googleFitInstalled,
                    grantedPermissions = granted,
                    historyFeatureAvailable = historyAvailable
                )
            }

            if (status == HealthConnectStatus.AVAILABLE && granted.any { it in AppConstants.READ_ONLY_CHECK_PERMISSIONS }) {
                val range = _state.value.selectedRange
                val result = runCatching {
                    withContext(Dispatchers.IO) { healthConnect.loadSnapshot(range) }
                }
                result.onSuccess { snap ->
                    val updatedLogs = store.appendLog(
                        title = "Sync snapshot refreshed",
                        detail = "${range.label}: ${snap.totalStepsDeduplicated} steps across ${snap.sources.size} source(s).",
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
                    val msg = err.message ?: "Failed to read Health Connect data."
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
        val addedCount = granted.size
        val logs = store.appendLog(
            title = "Permissions updated",
            detail = "$addedCount Health Connect permission(s) granted.",
            level = if (addedCount > 0) LogLevel.SUCCESS else LogLevel.WARNING
        )
        _state.update { it.copy(logs = logs, infoBanner = "Updated Health Connect permissions.") }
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
                    } ?: error("Unable to open the selected file.")
                }
            }

            parsedResult.onSuccess { parsed ->
                val activeCats = MetricCategory.entries
                    .filter { parsed.countFor(it) > 0 }
                    .toSet()
                val logs = store.appendLog(
                    title = "Parsed export file",
                    detail = "$fileName: ${parsed.totalRecords} records across ${parsed.matchedFiles.size} file(s), ${parsed.skippedRows} skipped row(s).",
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
                val msg = err.message ?: "Failed to parse export file."
                val logs = store.appendLog("Parse failed", "$fileName: $msg", LogLevel.ERROR)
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
            _state.update { it.copy(errorBanner = "Select at least one metric category to import.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isImporting = true,
                    importProgress = 0.02f,
                    importStatusText = "Preparing records...",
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
                val detail = "Inserted ${res.insertedCount} record(s), skipped ${res.skippedExistingCount} existing day(s), failed batches: ${res.failedBatches}."
                val logs = store.appendLog("Historical import finished", detail, level)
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
                val msg = err.message ?: "Import failed."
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
            title = if (enabled) "Background monitor enabled" else "Background monitor disabled",
            detail = if (enabled) "Checks every ${next.monitorIntervalHours}h for stale Samsung Health / Google Fit data." else "Periodic sync checks stopped.",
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
        _state.update { it.copy(settings = next) }
    }

    fun writeExportSnapshot(uri: Uri, asJson: Boolean) {
        val snap = _state.value.snapshot
        if (snap == null) {
            _state.update { it.copy(errorBanner = "Refresh the dashboard first to load data for export.") }
            return
        }
        viewModelScope.launch {
            val writeResult = runCatching {
                withContext(Dispatchers.IO) {
                    val content = if (asJson) ExportManager.snapshotToJson(snap) else ExportManager.snapshotToCsv(snap)
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(StandardCharsets.UTF_8))
                    } ?: error("Unable to write to the selected file.")
                }
            }
            writeResult.onSuccess {
                val logs = store.appendLog(
                    title = "Export saved",
                    detail = "Saved ${snap.range.label} Health Connect summary as ${if (asJson) "JSON" else "CSV"}.",
                    level = LogLevel.SUCCESS
                )
                _state.update { it.copy(logs = logs, infoBanner = "Backup exported successfully.") }
            }.onFailure { err ->
                _state.update { it.copy(errorBanner = err.message ?: "Export failed.") }
            }
        }
    }

    fun clearLogs() {
        store.clearLogs()
        _state.update { it.copy(logs = emptyList(), infoBanner = "Activity log cleared.") }
    }

    fun dismissBanners() {
        _state.update { it.copy(errorBanner = null, infoBanner = null) }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}
