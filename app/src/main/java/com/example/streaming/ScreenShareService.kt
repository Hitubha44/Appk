package com.example.streaming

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
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mandatory Foreground Service for Android MediaProjection screen capture.
 * Displays an ongoing, non-dismissible notification with a one-tap Stop Sharing button.
 * Never starts silently: only launched after explicit user consent via Android's official dialog.
 */
class ScreenShareService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SHARING -> {
                val stoppedSession = _activeSessionId.value
                _isRunning.value = false
                _activeSessionId.value = null
                stopForegroundCompat()
                stopSelf()
                onStopRequestedCallback?.invoke(stoppedSession)
                return START_NOT_STICKY
            }

            ACTION_START_SHARING -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty()
                val viewerName = intent.getStringExtra(EXTRA_VIEWER_NAME).orEmpty()
                    .ifBlank { "Paired Device" }
                val notification = buildOngoingNotification(viewerName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                _activeSessionId.value = sessionId.ifBlank { null }
                _isRunning.value = true
                return START_NOT_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        _activeSessionId.value = null
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Live Screen Sharing",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Shows persistent notice while your screen is being shared with an authorized device."
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildOngoingNotification(viewerName: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenShareService::class.java).apply {
            action = ACTION_STOP_SHARING
        }
        val stopPending = PendingIntent.getService(
            this,
            1002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Screen sharing active")
            .setContentText("Sharing live screen with $viewerName")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Stop Sharing", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "ai_remote_monitor_screen_share"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START_SHARING = "com.example.streaming.ACTION_START_SHARING"
        const val ACTION_STOP_SHARING = "com.example.streaming.ACTION_STOP_SHARING"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_VIEWER_NAME = "extra_viewer_name"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeSessionId = MutableStateFlow<String?>(null)
        val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

        @Volatile
        var onStopRequestedCallback: ((String?) -> Unit)? = null

        fun start(context: Context, sessionId: String, viewerName: String) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_START_SHARING
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_VIEWER_NAME, viewerName)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenShareService::class.java).apply {
                action = ACTION_STOP_SHARING
            }
            try {
                context.stopService(intent)
            } catch (_: Exception) {
                // Service may already be stopped
            }
            _isRunning.value = false
            _activeSessionId.value = null
        }
    }
}
