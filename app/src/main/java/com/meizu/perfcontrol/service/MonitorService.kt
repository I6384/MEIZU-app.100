package com.meizu.perfcontrol.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.meizu.perfcontrol.MainActivity
import com.meizu.perfcontrol.PerfControlApp
import com.meizu.perfcontrol.PerfController
import com.meizu.perfcontrol.model.PerfProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: PerfController
    private lateinit var overlayManager: OverlayManager
    private var pollingJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        controller = (application as PerfControlApp).controller
        overlayManager = OverlayManager(this) {
            scope.launch {
                val values = PerfProfile.entries
                val next = values[(controller.activeProfile.value.ordinal + 1) % values.size]
                controller.applyProfile(next)
            }
        }
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_OVERLAY -> {
                overlayManager.show()
                controller.setOverlayVisible(overlayManager.isShowing)
            }
            ACTION_HIDE_OVERLAY -> {
                overlayManager.hide()
                controller.setOverlayVisible(false)
            }
            ACTION_APPLY_PROFILE -> {
                val name = intent.getStringExtra(EXTRA_PROFILE)
                val profile = runCatching { PerfProfile.valueOf(name ?: "") }.getOrNull()
                if (profile != null) {
                    scope.launch { controller.applyProfile(profile) }
                }
            }
        }

        startForeground(NOTIFICATION_ID, buildNotification())
        controller.setServiceRunning(true)
        startPollingIfNeeded()
        return START_STICKY
    }

    private fun startPollingIfNeeded() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                controller.pollOnce()
                val snap = controller.telemetry.value
                val profile = controller.activeProfile.value
                val guard = controller.guardState.value
                overlayManager.update(snap, profile, guard)
                updateNotification()
                val interval = controller.guardConfig.value.pollIntervalMs.coerceIn(500L, 15000L)
                delay(interval)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                CHANNEL_ID,
                "温度・パフォーマンス監視",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "MEIZU 21 Pro 温度監視とサーマルガードを実行します"
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val snap = controller.telemetry.value
        val profile = controller.activeProfile.value
        val title = "PerfControl: ${profile.displayName}"
        val body = if (snap != null) {
            "SoC ${String.format("%.1f", snap.socPeakTempC)}°C | Bat ${String.format("%.1f", snap.batteryTempC)}°C"
        } else {
            "温度監視中..."
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stockIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MonitorService::class.java).apply {
                action = ACTION_APPLY_PROFILE
                putExtra(EXTRA_PROFILE, PerfProfile.STOCK.name)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val extremeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, MonitorService::class.java).apply {
                action = ACTION_APPLY_PROFILE
                putExtra(EXTRA_PROFILE, PerfProfile.EXTREME.name)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, MonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "通常", stockIntent)
            .addAction(0, "極限解除", extremeIntent)
            .addAction(0, "停止", stopIntent)
            .build()
    }

    override fun onDestroy() {
        overlayManager.hide()
        controller.setOverlayVisible(false)
        controller.setServiceRunning(false)
        pollingJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "meizu_perf_monitor"
        const val NOTIFICATION_ID = 2101
        const val ACTION_START = "com.meizu.perfcontrol.START"
        const val ACTION_STOP = "com.meizu.perfcontrol.STOP"
        const val ACTION_SHOW_OVERLAY = "com.meizu.perfcontrol.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.meizu.perfcontrol.HIDE_OVERLAY"
        const val ACTION_APPLY_PROFILE = "com.meizu.perfcontrol.APPLY_PROFILE"
        const val EXTRA_PROFILE = "extra_profile"
    }
}
