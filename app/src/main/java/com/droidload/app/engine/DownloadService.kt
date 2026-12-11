package com.droidload.app.engine

import android.app.Service
import android.content.Intent
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.droidload.app.DroidLoadApp
import com.droidload.app.model.QualityOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DownloadService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra("url") ?: return START_NOT_STICKY
        val qualityName = intent.getStringExtra("quality") ?: QualityOption.MP4_1080.name
        val connections = intent.getIntExtra("connections", 16)
        val quality = QualityOption.valueOf(qualityName)

        val notification = NotificationCompat.Builder(this, DroidLoadApp.CHANNEL_ID)
            .setContentTitle("DroidLoad")
            .setContentText("جاري التحميل ($connections اتصالات)...")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .build()

        startForeground(101, notification)

        val outputDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val row = DownloadRepository.addAndStartTask(url, quality, connections, outputDir) { _, _, _ -> }

        serviceScope.launch {
            try {
                DownloadRepository.runDownload(row, quality, connections, outputDir)
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
