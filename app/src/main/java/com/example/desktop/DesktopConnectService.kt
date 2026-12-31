package com.example.desktop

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service keeping the local Desktop Connect server active when
 * WeAnimate moves to the background or the screen dims. Shows a persistent
 * notification with the active local URL, connected count, and a Stop action.
 */
class DesktopConnectService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            DesktopConnectManager.stopServer()
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val initialStatus = DesktopConnectManager.status.value
        val notification = buildNotification(initialStatus)
        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
        } catch (_: Throwable) {
            // Android 12+ background start restrictions or missing type permission
            stopSelf()
            return START_NOT_STICKY
        }

        if (statusJob == null) {
            statusJob = scope.launch {
                DesktopConnectManager.status.collect { st ->
                    if (st.state == DesktopServerState.STOPPED || st.state == DesktopServerState.ERROR) {
                        stopSelfCleanly()
                    } else {
                        val nm = getSystemService(NotificationManager::class.java)
                        nm?.notify(NOTIFICATION_ID, buildNotification(st))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        statusJob?.cancel()
        statusJob = null
        scope.cancel()
        super.onDestroy()
    }

    private fun stopSelfCleanly() {
        statusJob?.cancel()
        statusJob = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Desktop Connect Hosting",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows when WeAnimate Desktop Connect is hosting for browser connections."
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(status: DesktopServerStatus): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, DesktopConnectService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            REQ_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val modeTag = if (status.tlsEnabled) "HTTPS" else "HTTP"
        val title = when (status.state) {
            DesktopServerState.RUNNING -> "Desktop Connect active ($modeTag)"
            DesktopServerState.STARTING -> "Starting Desktop Connect…"
            else -> "Desktop Connect"
        }
        val text = if (status.state == DesktopServerState.RUNNING && !status.url.isNullOrBlank()) {
            val clients = status.activeSocketCount
            val clientLabel = if (clients == 1) "1 desktop connected" else "$clients desktops connected"
            "${status.url} · $clientLabel"
        } else {
            "Preparing workspace host…"
        }
        val subText = when {
            !status.publicBaseUrl.isNullOrBlank() -> "Public / Tunnel"
            status.bindAllInterfaces -> "All interfaces"
            else -> "Local Network"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(subText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "weanimate_desktop_connect"
        private const val NOTIFICATION_ID = 4108
        private const val REQ_OPEN = 4101
        private const val REQ_STOP = 4102
        const val ACTION_STOP = "com.example.desktop.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, DesktopConnectService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DesktopConnectService::class.java)
            runCatching { context.stopService(intent) }
        }
    }
}
