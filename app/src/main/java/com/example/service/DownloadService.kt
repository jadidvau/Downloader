package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.QuantumApp
import com.example.R
import com.example.data.FormatUtils
import com.example.engine.DownloadRequestHeaders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DownloadService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    private val app: QuantumApp
        get() = application as QuantumApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_URL
        val downloadId = intent?.getLongExtra(EXTRA_DOWNLOAD_ID, -1L) ?: -1L

        when (action) {
            ACTION_START_URL -> {
                val url = intent?.getStringExtra(EXTRA_URL)
                val fileName = intent?.getStringExtra(EXTRA_FILE_NAME)
                val headers = DownloadRequestHeaders(
                    cookie = intent?.getStringExtra(EXTRA_COOKIE),
                    userAgent = intent?.getStringExtra(EXTRA_USER_AGENT),
                    referer = intent?.getStringExtra(EXTRA_REFERER),
                    origin = intent?.getStringExtra(EXTRA_ORIGIN),
                    contentDisposition = intent?.getStringExtra(EXTRA_CONTENT_DISPOSITION),
                    mimeType = intent?.getStringExtra(EXTRA_MIME_TYPE),
                    contentLength = intent?.getLongExtra(EXTRA_CONTENT_LENGTH, -1L) ?: -1L
                )
                if (!url.isNullOrBlank()) {
                    promoteToForeground(buildNotification(1, 0, 0L, 0L, 0L, isPaused = false))
                    serviceScope.launch(Dispatchers.IO) {
                        app.downloadEngine.enqueueDownload(url, fileName, headers)
                    }
                    startNotificationMonitor()
                }
            }
            ACTION_RESUME_DOWNLOAD -> {
                if (downloadId > 0L) {
                    promoteToForeground(buildNotification(1, 0, 0L, 0L, 0L, isPaused = false))
                    app.downloadEngine.startOrResume(downloadId)
                    startNotificationMonitor()
                }
            }
            ACTION_PAUSE_DOWNLOAD -> {
                if (downloadId > 0L) {
                    app.downloadEngine.pauseDownload(downloadId)
                }
            }
            ACTION_CANCEL_DOWNLOAD -> {
                if (downloadId > 0L) {
                    app.downloadEngine.cancelDownload(downloadId)
                }
            }
            ACTION_PAUSE_ALL -> {
                app.downloadEngine.pauseAll()
                updateNotificationOnce(isPaused = true)
            }
            ACTION_RESUME_ALL -> {
                promoteToForeground(buildNotification(1, 0, 0L, 0L, 0L, isPaused = false))
                app.downloadEngine.resumeAll()
                startNotificationMonitor()
            }
            ACTION_CANCEL_ALL -> {
                app.downloadEngine.pauseAll()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        return START_STICKY
    }

    private fun startNotificationMonitor() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            var idleTicks = 0
            while (isActive) {
                val activeCount = app.downloadEngine.activeDownloadCount.value
                val threads = app.downloadEngine.totalActiveThreads.value
                val telemetry = app.networkManager.telemetry.value

                if (activeCount > 0) {
                    idleTicks = 0
                    val nm = getSystemService(NotificationManager::class.java)
                    nm?.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            activeCount = activeCount,
                            threads = threads,
                            totalSpeedBps = telemetry.totalSpeedBytesPerSec,
                            wifiSpeedBps = telemetry.wifiSpeedBytesPerSec,
                            mobileSpeedBps = telemetry.mobileSpeedBytesPerSec,
                            isPaused = false
                        )
                    )
                } else {
                    idleTicks++
                    if (idleTicks >= 3) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                }
                delay(700L)
            }
        }
    }

    private fun updateNotificationOnce(isPaused: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(
            NOTIFICATION_ID,
            buildNotification(0, 0, 0L, 0L, 0L, isPaused = isPaused)
        )
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        activeCount: Int,
        threads: Int,
        totalSpeedBps: Long,
        wifiSpeedBps: Long,
        mobileSpeedBps: Long,
        isPaused: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeAction = if (isPaused) {
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_play,
                getString(R.string.action_resume_all),
                serviceActionIntent(ACTION_RESUME_ALL, 1)
            ).build()
        } else {
            NotificationCompat.Action.Builder(
                android.R.drawable.ic_media_pause,
                getString(R.string.action_pause_all),
                serviceActionIntent(ACTION_PAUSE_ALL, 2)
            ).build()
        }

        val cancelAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel,
            getString(R.string.action_cancel),
            serviceActionIntent(ACTION_CANCEL_ALL, 3)
        ).build()

        val title = when {
            isPaused -> "Quantum Downloads Paused"
            activeCount == 1 -> "Downloading • ${FormatUtils.formatSpeedLabel(totalSpeedBps)}"
            activeCount > 1 -> "$activeCount Downloads • ${FormatUtils.formatSpeedLabel(totalSpeedBps)}"
            else -> "Quantum Downloader Active"
        }

        val content = if (isPaused) {
            "Tap Resume to continue segmented downloads"
        } else {
            "Wi-Fi ${FormatUtils.formatSpeedLabel(wifiSpeedBps)} • Mobile ${FormatUtils.formatSpeedLabel(mobileSpeedBps)} • $threads threads"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setOngoing(!isPaused)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openAppIntent)
            .addAction(pauseOrResumeAction)
            .addAction(cancelAction)
            .build()
    }

    private fun serviceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, DownloadService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "quantum_downloads_channel"
        const val NOTIFICATION_ID = 4201

        const val ACTION_START_URL = "com.example.quantum.action.START_URL"
        const val ACTION_PAUSE_DOWNLOAD = "com.example.quantum.action.PAUSE"
        const val ACTION_RESUME_DOWNLOAD = "com.example.quantum.action.RESUME"
        const val ACTION_CANCEL_DOWNLOAD = "com.example.quantum.action.CANCEL"
        const val ACTION_PAUSE_ALL = "com.example.quantum.action.PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.example.quantum.action.RESUME_ALL"
        const val ACTION_CANCEL_ALL = "com.example.quantum.action.CANCEL_ALL"

        const val EXTRA_URL = "extra_url"
        const val EXTRA_FILE_NAME = "extra_file_name"
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"
        const val EXTRA_COOKIE = "extra_cookie"
        const val EXTRA_USER_AGENT = "extra_user_agent"
        const val EXTRA_REFERER = "extra_referer"
        const val EXTRA_ORIGIN = "extra_origin"
        const val EXTRA_CONTENT_DISPOSITION = "extra_content_disposition"
        const val EXTRA_MIME_TYPE = "extra_mime_type"
        const val EXTRA_CONTENT_LENGTH = "extra_content_length"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notification_channel_description)
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun startDownload(
            context: Context,
            url: String,
            fileName: String? = null,
            headers: DownloadRequestHeaders = DownloadRequestHeaders()
        ) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START_URL
                putExtra(EXTRA_URL, url)
                if (!fileName.isNullOrBlank()) putExtra(EXTRA_FILE_NAME, fileName)
                headers.cookie?.let { putExtra(EXTRA_COOKIE, it) }
                headers.userAgent?.let { putExtra(EXTRA_USER_AGENT, it) }
                headers.referer?.let { putExtra(EXTRA_REFERER, it) }
                headers.origin?.let { putExtra(EXTRA_ORIGIN, it) }
                headers.contentDisposition?.let { putExtra(EXTRA_CONTENT_DISPOSITION, it) }
                headers.mimeType?.let { putExtra(EXTRA_MIME_TYPE, it) }
                if (headers.contentLength > 0L) putExtra(EXTRA_CONTENT_LENGTH, headers.contentLength)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun resumeDownload(context: Context, downloadId: Long) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_RESUME_DOWNLOAD
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pauseDownload(context: Context, downloadId: Long) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_PAUSE_DOWNLOAD
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            context.startService(intent)
        }

        fun cancelDownload(context: Context, downloadId: Long) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            context.startService(intent)
        }

        fun pauseAll(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_PAUSE_ALL
            }
            context.startService(intent)
        }

        fun resumeAll(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_RESUME_ALL
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
