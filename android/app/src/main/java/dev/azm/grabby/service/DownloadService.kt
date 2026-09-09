package dev.azm.grabby.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import dev.azm.grabby.R

/**
 * Keeps the process alive while downloads run. Without a foreground service
 * Android is free to kill the app the moment it leaves the screen, which would
 * silently abandon a half-finished download.
 */
class DownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val count = intent?.getIntExtra(EXTRA_COUNT, 1) ?: 1
        startForeground(NOTIFICATION_ID, buildNotification(count))
        return START_STICKY
    }

    private fun buildNotification(count: Int): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val text = if (count == 1) "1 download in progress" else "$count downloads in progress"
        return Notification.Builder(this, CHANNEL)
            .setContentTitle("Grabby")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "grabby.downloads"
        private const val NOTIFICATION_ID = 1
        private const val EXTRA_COUNT = "count"

        fun sync(context: Context, activeCount: Int) {
            val intent = Intent(context, DownloadService::class.java)
            if (activeCount > 0) {
                intent.putExtra(EXTRA_COUNT, activeCount)
                runCatching { context.startForegroundService(intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }
}
