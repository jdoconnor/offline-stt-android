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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class ModelDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val modelId = intent?.getStringExtra(EXTRA_MODEL)
        if (intent?.action == ACTION_CANCEL || modelId == null) {
            ModelManager.cancel()
            return START_NOT_STICKY
        }
        if (job?.isActive == true) return START_NOT_STICKY
        val model = ModelCatalog.byId(modelId)
        startFg(notification(model.title, 0, true))
        job = scope.launch {
            val watcher = launch {
                ModelManager.state.collect { s ->
                    if (s is DownloadState.Running) {
                        val pct = if (s.total > 0) (s.bytes * 100 / s.total).toInt().coerceIn(0, 100) else 0
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIF_ID, notification(model.title, pct, false))
                    }
                }
            }
            ModelManager.download(applicationContext, model)
            watcher.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startFg(n: Notification) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else startForeground(NOTIF_ID, n)
    }

    private fun notification(title: String, pct: Int, indeterminate: Boolean): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Model download", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val cancel = android.app.PendingIntent.getService(
            this, 1, Intent(this, ModelDownloadService::class.java).setAction(ACTION_CANCEL),
            android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Downloading $title")
            .setContentText("$pct%")
            .setProgress(100, pct, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Cancel", cancel)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "download"
        private const val NOTIF_ID = 11
        const val EXTRA_MODEL = "model"
        const val ACTION_CANCEL = "cancel"

        fun start(c: Context, model: ModelInfo) {
            ContextCompat.startForegroundService(
                c, Intent(c, ModelDownloadService::class.java).putExtra(EXTRA_MODEL, model.id)
            )
        }

        fun cancel(c: Context) {
            ModelManager.cancel()
        }
    }
}
