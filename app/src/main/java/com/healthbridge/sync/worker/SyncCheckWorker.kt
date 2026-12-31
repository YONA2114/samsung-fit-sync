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
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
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
                detail = "Health Connect read permissions are missing.",
                level = LogLevel.WARNING
            )
            return Result.success()
        }

        val snapshot = runCatching { manager.loadSnapshot(TimeRange.WEEK) }.getOrNull()
            ?: return Result.retry()

        val now = Instant.now()
        val threshold = Duration.ofHours(settings.staleThresholdHours.coerceAtLeast(6L))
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

        if (staleApps.isNotEmpty()) {
            val detail = "No Health Connect records seen in ${settings.staleThresholdHours}h from: ${staleApps.joinToString(", ")}."
            store.appendLog("Sync check alert", detail, LogLevel.WARNING)
            sendAlertNotification(detail)
        } else {
            store.appendLog(
                title = "Background check OK",
                detail = "7-day deduplicated steps: ${snapshot.totalStepsDeduplicated}. Both apps active.",
                level = LogLevel.SUCCESS
            )
        }
        return Result.success()
    }

    private fun sendAlertNotification(message: String) {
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
            .setContentTitle("HealthBridge sync needs attention")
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
        fun schedule(context: Context, intervalHours: Long) {
            val safeHours = intervalHours.coerceIn(6L, 48L)
            val request = PeriodicWorkRequestBuilder<SyncCheckWorker>(safeHours, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                AppConstants.SYNC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(AppConstants.SYNC_WORK_NAME)
        }
    }
}
