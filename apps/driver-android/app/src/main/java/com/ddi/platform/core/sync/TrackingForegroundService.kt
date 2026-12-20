package com.ddi.platform.core.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/**
 * Active-trip tracking foreground service shell (§31.7).
 *
 * Design intent: tracking runs ONLY during an authorized operational window
 * (online + active assignment), with a persistent notification, and stops on
 * job completion or going offline. Using a foreground service is what lets
 * the app avoid ACCESS_BACKGROUND_LOCATION (§34.3).
 *
 * NOT wired in this scaffold: fused-location sampling, `tracking_buffer`
 * writes, and batch upload to POST /api/v1/tracking/events. The service is
 * declared in the manifest so the permission/foreground-service-type contract
 * is reviewable now; it must not be started until sampling + disclosure UX
 * (§31.7 prominent disclosure before the OS prompt) land together.
 */
class TrackingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        // TODO(§31.7): start fused-location sampling into tracking_buffer.
        return START_STICKY
    }

    override fun onDestroy() {
        // TODO(§31.7): stop sampling immediately; flush buffer via SyncScheduler.
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Active trip tracking",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("DDI trip in progress")
            .setContentText("Location is shared with dispatch during this trip only.")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "ddi_active_trip"
        private const val NOTIFICATION_ID = 1001
    }
}
