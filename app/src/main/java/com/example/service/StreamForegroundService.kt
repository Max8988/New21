package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppDatabase
import com.example.data.repository.StreamRepository
import com.example.rtmp.MediaLoopStreamer
import com.example.rtmp.StreamStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class StreamForegroundService : Service() {

    companion object {
        private const val TAG = "StreamForegroundService"
        private const val CHANNEL_ID = "kick_247_stream_channel"
        private const val NOTIFICATION_ID = 2470

        const val ACTION_START_STREAM = "ACTION_START_STREAM"
        const val ACTION_STOP_STREAM = "ACTION_STOP_STREAM"
        const val ACTION_SKIP_VIDEO = "ACTION_SKIP_VIDEO"
        const val ACTION_JUMP_TRACK = "ACTION_JUMP_TRACK"
        const val EXTRA_TRACK_INDEX = "EXTRA_TRACK_INDEX"

        @Volatile
        var isServiceRunning = false
            private set
    }

    inner class StreamBinder : Binder() {
        fun getService(): StreamForegroundService = this@StreamForegroundService
    }

    private val binder = StreamBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    private lateinit var repository: StreamRepository
    private lateinit var streamer: MediaLoopStreamer
    private var wakeLock: PowerManager.WakeLock? = null
    private var statsCollectorJob: Job? = null

    val statsFlow: StateFlow<StreamStats>
        get() = streamer.stats

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "StreamForegroundService onCreate")
        val db = AppDatabase.getInstance(this)
        repository = StreamRepository(this, db)
        streamer = MediaLoopStreamer(this)

        createNotificationChannel()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "KickStream247::StreamServiceWakeLock"
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_STREAM
        Log.i(TAG, "StreamForegroundService onStartCommand action=$action")

        when (action) {
            ACTION_START_STREAM -> {
                startForegroundServiceInternal()
            }
            ACTION_STOP_STREAM -> {
                stopForegroundServiceInternal()
            }
            ACTION_SKIP_VIDEO -> {
                streamer.skipCurrentVideo()
            }
            ACTION_JUMP_TRACK -> {
                val index = intent?.getIntExtra(EXTRA_TRACK_INDEX, 0) ?: 0
                streamer.jumpToTrackIndex(index)
            }
        }

        return START_STICKY
    }

    private fun startForegroundServiceInternal() {
        if (isServiceRunning) return
        isServiceRunning = true

        wakeLock?.acquire(24 * 60 * 60 * 1000L) // Acquire wakelock up to 24h

        val notification = buildNotification("Initializing 24/7 Kick Stream...", "Connecting...")
        startForeground(NOTIFICATION_ID, notification)

        statsCollectorJob?.cancel()
        statsCollectorJob = serviceScope.launch {
            launch {
                streamer.stats.collectLatest { stats ->
                    if (stats.isStreaming) {
                        val title = "LIVE on Kick • ${stats.currentVideoTitle}"
                        val content = "Uptime: ${stats.uptimeSeconds}s | Bitrate: ${stats.bitrateKbps} kbps"
                        updateNotification(title, content)
                    }
                }
            }

            // Execute streaming loop
            val settings = repository.getSettings()
            val playlist = repository.getEnabledVideos()

            streamer.startStreaming(
                scope = serviceScope,
                settings = settings,
                playlist = playlist,
                onLogMessage = { level, msg, cat ->
                    serviceScope.launch {
                        repository.insertLog(level, msg, cat)
                    }
                }
            )
        }
    }

    private fun stopForegroundServiceInternal() {
        isServiceRunning = false
        streamer.stopStreaming { level, msg, cat ->
            serviceScope.launch { repository.insertLog(level, msg, cat) }
        }

        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Kick 24/7 Stream Engine",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing notification for 24/7 background live stream broadcasting"
                setShowBadge(true)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, content: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle(title)
        .setContentText(content)
        .setSmallIcon(android.R.drawable.stat_sys_upload)
        .setOngoing(true)
        .setContentIntent(createOpenAppPendingIntent())
        .addAction(
            android.R.drawable.ic_media_next,
            "Skip Track",
            createPendingIntent(ACTION_SKIP_VIDEO)
        )
        .addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop Stream",
            createPendingIntent(ACTION_STOP_STREAM)
        )
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()

    private fun updateNotification(title: String, content: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(title, content))
    }

    private fun createOpenAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createPendingIntent(action: String): PendingIntent {
        val intent = Intent(this, StreamForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        super.onDestroy()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        isServiceRunning = false
    }
}
