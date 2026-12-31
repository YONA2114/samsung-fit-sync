package com.healthbridge.sync

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.healthbridge.sync.data.AppConstants

class HealthBridgeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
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
