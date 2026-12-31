package com.healthbridge.sync.worker

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.healthbridge.sync.MainActivity
import com.healthbridge.sync.R
import com.healthbridge.sync.data.AppConstants
import com.healthbridge.sync.data.HealthConnectManager
import com.healthbridge.sync.data.SyncStore
import com.healthbridge.sync.model.HealthConnectStatus
import com.healthbridge.sync.model.LogLevel
import com.healthbridge.sync.model.TimeRange
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

class SyncCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val isManual = inputData.getBoolean(KEY_MANUAL, false)
        val manager = HealthConnectManager(applicationContext)
        val store = SyncStore(applicationContext)
        val settings = store.loadSettings()

        if (manager.getStatus() != HealthConnectStatus.AVAILABLE) {
            store.appendLog(
                title = "Background check skipped",
                detail = "Health Connect is unavailable or needs an update.",
                level = LogLevel.WARNING
            )
            return Result.success()
        }

        val granted = manager.getGrantedPermissions()
        val hasReadAccess = granted.any { it in AppConstants.READ_ONLY_CHECK_PERMISSIONS }
        if (!hasReadAccess) {
            store.appendLog(
                title = "Background check paused",
                detail = "Allow Health Connect access on Home to turn on alerts.",
                level = LogLevel.WARNING
            )
            return Result.success()
        }

        // Android 14+ requires READ_HEALTH_DATA_IN_BACKGROUND when running outside foreground
        val hasBackgroundAccess = AppConstants.BACKGROUND_READ_PERMISSION in granted
        if (!isManual && manager.isBackgroundReadFeatureAvailable() && !hasBackgroundAccess) {
            store.appendLog(
                title = "Background read needed",
                detail = "Open More → Sync Alerts → Allow Background Read so hourly checks run silently.",
                level = LogLevel.WARNING
            )
            return Result.success()
        }

        val snapshot = runCatching { manager.loadSnapshot(TimeRange.WEEK) }
            .onFailure { err ->
                if (err is SecurityException) {
                    store.appendLog(
                        title = "Background read blocked",
                        detail = "Tap Allow Background Read in More → Sync Alerts.",
                        level = LogLevel.WARNING
                    )
                }
            }
            .getOrNull() ?: return Result.success()

        val now = Instant.now()
        val threshold = Duration.ofHours(settings.staleThresholdHours.coerceAtLeast(1L))
        store.updateLastBackgroundCheck(now.toEpochMilli())

        val staleApps = buildList {
            if (manager.isAppInstalled(AppConstants.SAMSUNG_HEALTH_PACKAGE)) {
                val age = snapshot.samsungLastSeen?.let { Duration.between(it, now) }
                if (age == null || age > threshold) add("Samsung Health")
            }
            if (manager.isAppInstalled(AppConstants.GOOGLE_FIT_PACKAGE)) {
                val age = snapshot.googleFitLastSeen?.let { Duration.between(it, now) }
                if (age == null || age > threshold) add("Google Fit")
            }
        }

        val cooldownElapsed = (now.toEpochMilli() - settings.lastAlertNotificationMs) >= AppConstants.ALERT_COOLDOWN_MS

        if (staleApps.isNotEmpty()) {
            val detail = "No new data in ${settings.staleThresholdHours}h from: ${staleApps.joinToString(", ")}. Tap to open HealthBridge."
            store.appendLog("Sync alert", detail, LogLevel.WARNING)
            if (isManual || cooldownElapsed) {
                sendNotification("Sync needs attention", detail)
                store.updateLastAlertNotification(now.toEpochMilli())
            }
        } else {
            val okDetail = "7-day steps: ${snapshot.totalStepsDeduplicated}. Samsung Health & Google Fit are both active."
            store.appendLog(
                title = if (isManual) "Test check OK" else "Hourly check OK",
                detail = okDetail,
                level = LogLevel.SUCCESS
            )
            if (isManual) {
                sendNotification("HealthBridge sync is healthy", okDetail)
            }
        }
        return Result.success()
    }

    private fun sendNotification(title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, AppConstants.SYNC_ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(AppConstants.SYNC_ALERT_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val KEY_MANUAL = "manual_test"

        fun schedule(context: Context, intervalHours: Long) {
            val safeHours = intervalHours.coerceIn(1L, 48L)
            val request = PeriodicWorkRequestBuilder<SyncCheckWorker>(safeHours, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                AppConstants.SYNC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun ensureScheduled(context: Context, intervalHours: Long) {
            val safeHours = intervalHours.coerceIn(1L, 48L)
            val request = PeriodicWorkRequestBuilder<SyncCheckWorker>(safeHours, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                AppConstants.SYNC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncCheckWorker>()
                .setInputData(workDataOf(KEY_MANUAL to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                AppConstants.SYNC_RUN_NOW_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(AppConstants.SYNC_WORK_NAME)
        }
    }
}
