package com.healthbridge.sync.data

import android.content.Context
import com.healthbridge.sync.model.AppSettings
import com.healthbridge.sync.model.LogLevel
import com.healthbridge.sync.model.SyncLogEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SyncStore(context: Context) {
    private val prefs = context.getSharedPreferences("healthbridge_settings", Context.MODE_PRIVATE)
    private val logsFile = File(context.filesDir, "sync_logs.json")
    private val lock = Any()

    fun loadSettings(): AppSettings = AppSettings(
        monitorEnabled = prefs.getBoolean("monitor_enabled", true),
        monitorIntervalHours = prefs.getLong("monitor_interval_hours", 1L),
        staleThresholdHours = prefs.getLong("stale_threshold_hours", 12L),
        skipExistingOverlap = prefs.getBoolean("skip_existing_overlap", true),
        lastBackgroundCheckMs = prefs.getLong("last_background_check_ms", 0L),
        lastAlertNotificationMs = prefs.getLong("last_alert_notification_ms", 0L)
    )

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putBoolean("monitor_enabled", settings.monitorEnabled)
            .putLong("monitor_interval_hours", settings.monitorIntervalHours)
            .putLong("stale_threshold_hours", settings.staleThresholdHours)
            .putBoolean("skip_existing_overlap", settings.skipExistingOverlap)
            .putLong("last_background_check_ms", settings.lastBackgroundCheckMs)
            .putLong("last_alert_notification_ms", settings.lastAlertNotificationMs)
            .apply()
    }

    fun updateLastBackgroundCheck(epochMs: Long) {
        prefs.edit().putLong("last_background_check_ms", epochMs).apply()
    }

    fun updateLastAlertNotification(epochMs: Long) {
        prefs.edit().putLong("last_alert_notification_ms", epochMs).apply()
    }

    fun loadLogs(): List<SyncLogEntry> = synchronized(lock) {
        if (!logsFile.exists()) return emptyList()
        runCatching {
            val array = JSONArray(logsFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val level = runCatching {
                        LogLevel.valueOf(obj.optString("level", "INFO"))
                    }.getOrDefault(LogLevel.INFO)
                    add(
                        SyncLogEntry(
                            timestampEpochMs = obj.optLong("timestamp", 0L),
                            title = obj.optString("title", ""),
                            detail = obj.optString("detail", ""),
                            level = level
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun appendLog(title: String, detail: String, level: LogLevel = LogLevel.INFO): List<SyncLogEntry> =
        synchronized(lock) {
            val entry = SyncLogEntry(
                timestampEpochMs = System.currentTimeMillis(),
                title = title,
                detail = detail,
                level = level
            )
            val updated = (listOf(entry) + loadLogs()).take(MAX_LOGS)
            writeLogsLocked(updated)
            updated
        }

    fun clearLogs() = synchronized(lock) {
        if (logsFile.exists()) logsFile.delete()
    }

    private fun writeLogsLocked(logs: List<SyncLogEntry>) {
        val array = JSONArray()
        for (log in logs) {
            array.put(
                JSONObject().apply {
                    put("timestamp", log.timestampEpochMs)
                    put("title", log.title)
                    put("detail", log.detail)
                    put("level", log.level.name)
                }
            )
        }
        logsFile.writeText(array.toString())
    }

    companion object {
        private const val MAX_LOGS = 200
    }
}
