package com.healthbridge.sync

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.healthbridge.sync.data.AppConstants
import com.healthbridge.sync.data.SyncStore
import com.healthbridge.sync.worker.SyncCheckWorker

class HealthBridgeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        // Keep hourly background sync monitoring active across app restarts & phone reboots
        val settings = SyncStore(this).loadSettings()
        if (settings.monitorEnabled) {
            SyncCheckWorker.ensureScheduled(this, settings.monitorIntervalHours)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            AppConstants.SYNC_ALERT_CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.notification_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }
}
