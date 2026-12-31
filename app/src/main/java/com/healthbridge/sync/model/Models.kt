package com.healthbridge.sync.model

import java.time.Instant

enum class HealthAppCategory(val label: String) {
    CORE("Core Hubs"),
    WATCHES("Watches & Bands"),
    WORKOUTS("Running & Workouts"),
    NUTRITION("Nutrition & Wellness")
}

enum class HealthConnectSupport(val badge: String) {
    DIRECT("Health Connect"),
    LIMITED("Partial / via Fit")
}

data class HealthAppSpec(
    val packageName: String,
    val displayName: String,
    val shortName: String,
    val category: HealthAppCategory,
    val support: HealthConnectSupport,
    val brandColorHex: Long,
    val syncHint: String,
    val supportsHistoricalZip: Boolean = false
)

data class ConnectedAppStatus(
    val packageName: String,
    val displayName: String,
    val shortName: String,
    val brandColorHex: Long,
    val installed: Boolean,
    val activeLast7Days: Boolean,
    val activeLast30Days: Boolean,
    val latestRecordTime: Instant?,
    val category: HealthAppCategory?,
    val support: HealthConnectSupport?,
    val syncHint: String?,
    val isSystemSensor: Boolean = false
)

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

enum class TimeRange(val label: String, val days: Long) {
    TODAY("Today", 1),
    WEEK("7 Days", 7),
    MONTH("30 Days", 30)
}

enum class MetricCategory(val label: String, val description: String) {
    STEPS("Steps", "Daily & interval step counts, distance, active calories"),
    HEART_RATE("Heart Rate", "Recorded BPM samples and windows"),
    SLEEP("Sleep", "Sleep sessions & stages (awake, light, deep, REM)"),
    EXERCISE("Workouts", "Exercise sessions with duration, distance & calories"),
    WEIGHT("Weight", "Body weight logs from scale or manual entry"),
    SPO2("Blood Oxygen", "SpO2 saturation percentage readings"),
    HYDRATION("Water Intake", "Logged hydration volume in ml")
}

data class SourceMetricBreakdown(
    val packageName: String,
    val displayName: String,
    val steps: Long = 0L,
    val distanceMeters: Double = 0.0,
    val activeCaloriesKcal: Double = 0.0,
    val heartRateAvgBpm: Double? = null,
    val heartRateSamples: Int = 0,
    val sleepMinutes: Long = 0L,
    val exerciseCount: Int = 0,
    val latestWeightKg: Double? = null,
    val latestSpo2Pct: Double? = null,
    val hydrationMl: Double = 0.0,
    val latestRecordTime: Instant? = null
)

data class DuplicateWarning(
    val metric: String,
    val message: String,
    val overlapPercent: Int
)

data class SyncSnapshot(
    val range: TimeRange,
    val totalStepsDeduplicated: Long,
    val totalStepsRawSum: Long,
    val totalDistanceMeters: Double,
    val totalActiveCaloriesKcal: Double,
    val totalSleepMinutes: Long,
    val totalExercises: Int,
    val avgHeartRateBpm: Double?,
    val minHeartRateBpm: Long?,
    val maxHeartRateBpm: Long?,
    val latestWeightKg: Double?,
    val latestSpo2Pct: Double?,
    val totalHydrationMl: Double,
    val sources: List<SourceMetricBreakdown>,
    val samsungActiveLast7Days: Boolean,
    val googleFitActiveLast7Days: Boolean,
    val samsungLastSeen: Instant?,
    val googleFitLastSeen: Instant?,
    val warnings: List<DuplicateWarning>,
    val detectedApps: List<ConnectedAppStatus> = emptyList(),
    val checkedAt: Instant = Instant.now()
)

data class SyncLogEntry(
    val timestampEpochMs: Long,
    val title: String,
    val detail: String,
    val level: LogLevel = LogLevel.INFO
)

enum class LogLevel { INFO, SUCCESS, WARNING, ERROR }

data class AppSettings(
    val monitorEnabled: Boolean = true,
    val monitorIntervalHours: Long = 1L,
    val staleThresholdHours: Long = 12L,
    val skipExistingOverlap: Boolean = true,
    val lastBackgroundCheckMs: Long = 0L,
    val lastAlertNotificationMs: Long = 0L
)

// Pure-Kotlin parsed DTOs (no Android/Health Connect dependencies so unit tests run directly on JVM)

data class ParsedStepDay(
    val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val offsetSeconds: Int,
    val count: Long,
    val distanceMeters: Double,
    val caloriesKcal: Double
)

data class ParsedHeartRate(
    val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val offsetSeconds: Int,
    val bpm: Long,
    val minBpm: Long?,
    val maxBpm: Long?
)

data class ParsedSleepStage(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val stageCode: Int
)

data class ParsedSleepSession(
    val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val offsetSeconds: Int,
    val stages: List<ParsedSleepStage>
)

data class ParsedExercise(
    val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val offsetSeconds: Int,
    val samsungExerciseType: Int,
    val distanceMeters: Double,
    val caloriesKcal: Double,
    val comment: String?
)

data class ParsedWeight(
    val id: String,
    val timeEpochMs: Long,
    val offsetSeconds: Int,
    val weightKg: Double
)

data class ParsedSpo2(
    val id: String,
    val timeEpochMs: Long,
    val offsetSeconds: Int,
    val percentage: Double
)

data class ParsedHydration(
    val id: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val offsetSeconds: Int,
    val volumeMl: Double
)

data class ParsedExportData(
    val sourceLabel: String,
    val steps: List<ParsedStepDay> = emptyList(),
    val heartRates: List<ParsedHeartRate> = emptyList(),
    val sleepSessions: List<ParsedSleepSession> = emptyList(),
    val exercises: List<ParsedExercise> = emptyList(),
    val weights: List<ParsedWeight> = emptyList(),
    val spo2Readings: List<ParsedSpo2> = emptyList(),
    val hydrationLogs: List<ParsedHydration> = emptyList(),
    val matchedFiles: List<String> = emptyList(),
    val skippedRows: Int = 0,
    val notes: List<String> = emptyList()
) {
    val totalRecords: Int
        get() = steps.size + heartRates.size + sleepSessions.size +
            exercises.size + weights.size + spo2Readings.size + hydrationLogs.size

    fun countFor(category: MetricCategory): Int = when (category) {
        MetricCategory.STEPS -> steps.size
        MetricCategory.HEART_RATE -> heartRates.size
        MetricCategory.SLEEP -> sleepSessions.size
        MetricCategory.EXERCISE -> exercises.size
        MetricCategory.WEIGHT -> weights.size
        MetricCategory.SPO2 -> spo2Readings.size
        MetricCategory.HYDRATION -> hydrationLogs.size
    }

    fun dateRangeEpochMs(): Pair<Long, Long>? {
        val all = buildList {
            steps.forEach { add(it.startEpochMs); add(it.endEpochMs) }
            heartRates.forEach { add(it.startEpochMs); add(it.endEpochMs) }
            sleepSessions.forEach { add(it.startEpochMs); add(it.endEpochMs) }
            exercises.forEach { add(it.startEpochMs); add(it.endEpochMs) }
            weights.forEach { add(it.timeEpochMs) }
            spo2Readings.forEach { add(it.timeEpochMs) }
            hydrationLogs.forEach { add(it.startEpochMs) }
        }
        if (all.isEmpty()) return null
        return all.min() to all.max()
    }
}

data class ImportResult(
    val insertedCount: Int,
    val skippedExistingCount: Int,
    val failedBatches: Int,
    val details: List<String>
)
