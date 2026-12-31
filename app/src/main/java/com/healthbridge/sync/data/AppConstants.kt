package com.healthbridge.sync.data

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord

object AppConstants {
    const val SAMSUNG_HEALTH_PACKAGE = "com.sec.android.app.shealth"
    const val GOOGLE_FIT_PACKAGE = "com.google.android.apps.fitness"
    const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

    const val SYNC_ALERT_CHANNEL_ID = "sync_health_alerts"
    const val SYNC_ALERT_NOTIFICATION_ID = 4102
    const val SYNC_WORK_NAME = "healthbridge_periodic_sync_check"
    const val SYNC_RUN_NOW_WORK_NAME = "healthbridge_sync_check_now"
    const val ALERT_COOLDOWN_MS = 4 * 60 * 60 * 1000L

    val MONITOR_INTERVAL_OPTIONS = listOf(1L, 3L, 6L, 12L, 24L)
    val STALE_THRESHOLD_OPTIONS = listOf(6L, 12L, 24L)

    const val MAX_BATCH_SIZE = 250
    const val STEP_OVERLAP_THRESHOLD_PCT = 15

    /** Core permissions needed for monitoring & importing Samsung Health <-> Google Fit data. */
    val CORE_PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getWritePermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(HydrationRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
    )

    val HISTORY_PERMISSION: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY
    val BACKGROUND_READ_PERMISSION: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    val READ_ONLY_CHECK_PERMISSIONS: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
    )
}
