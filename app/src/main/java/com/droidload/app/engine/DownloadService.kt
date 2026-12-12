package com.droidload.app.engine

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.droidload.app.DroidLoadApp
import com.droidload.app.model.QualityOption
import kotlinx.coroutines.*

class DownloadService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resumeId = intent?.getStringExtra("resumeId")
        val connections = intent?.getIntExtra("connections", 16) ?: 16

        val row = if (resumeId != null) {
            DownloadRepository.getTaskById(resumeId) ?: return START_NOT_STICKY
        } else {
            val url = intent?.getStringExtra("url") ?: return START_NOT_STICKY
            val qualityName = intent.getStringExtra("quality") ?: QualityOption.MP4_1080.name
            val customFileName = intent.getStringExtra("customFileName") ?: ""
            val saveTreeUri = intent.getStringExtra("saveTreeUri")
            val quality = runCatching { QualityOption.valueOf(qualityName) }.getOrDefault(QualityOption.MP4_1080)
            DownloadRepository.addTask(url, quality, customFileName, saveTreeUri)
        }

        val notificationManager = getSystemService(NotificationManager::class.java)
        val initialNotification = NotificationCompat.Builder(this, DroidLoadApp.CHANNEL_ID)
            .setContentTitle("MA Downloader")
            .setContentText("جاري بدء التحميل...")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setProgress(100, 0, true)
            .build()

        startForegroundWithType(initialNotification)

        val observerJob = serviceScope.launch {
            DownloadRepository.tasks.collect { list ->
                val current = list.find { it.id == row.id } ?: return@collect
                if (current.isDownloading) {
                    val percent = (current.progress * 100).toInt().coerceIn(0, 100)
                    val progressNotif = NotificationCompat.Builder(this@DownloadService, DroidLoadApp.CHANNEL_ID)
                        .setContentTitle(current.fileName)
                        .setContentText("$percent% • ${current.speed}")
                        .setSmallIcon(android.R.drawable.stat_sys_download)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .setProgress(100, percent, percent == 0)
                        .build()
                    notificationManager.notify(101, progressNotif)
                }
            }
        }

        serviceScope.launch {
            try {
                DownloadRepository.runDownload(applicationContext, row, connections)
                val finishedTask = DownloadRepository.getTaskById(row.id)
                if (finishedTask?.progress == 1f && !finishedTask.isPaused) {
                    showCompletionNotification(notificationManager, finishedTask.fileName)
                }
            } catch (e: Exception) {
                Log.e("DownloadService", "Service download error for ${row.id}", e)
            } finally {
                observerJob.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(101, notification)
        }
    }

    private fun showCompletionNotification(manager: NotificationManager, fileName: String) {
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        runCatching { RingtoneManager.getRingtone(applicationContext, soundUri)?.play() }

        val completeNotif = NotificationCompat.Builder(this, DroidLoadApp.CHANNEL_COMPLETE_ID)
            .setContentTitle("اكتمل التحميل")
            .setContentText(fileName)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(soundUri)
            .setAutoCancel(true)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), completeNotif)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
