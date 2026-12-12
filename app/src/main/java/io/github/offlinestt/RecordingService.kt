package io.github.offlinestt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/** Foreground service of type microphone so recording is allowed while another app is in front. */
class RecordingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Dictation", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Listening")
            .setContentText("Tap the mic button again to finish")
            .setOngoing(true)
            .build()
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                startForeground(11 + 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else startForeground(11 + 1, n)
            DictationController.onServiceReady()
        } catch (t: Throwable) {
            DictationController.onServiceFailed()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "dictation"
        const val ACTION_STOP = "stop"

        fun start(c: Context) =
            ContextCompat.startForegroundService(c, Intent(c, RecordingService::class.java))

        fun stop(c: Context) {
            c.stopService(Intent(c, RecordingService::class.java))
        }
    }
}
