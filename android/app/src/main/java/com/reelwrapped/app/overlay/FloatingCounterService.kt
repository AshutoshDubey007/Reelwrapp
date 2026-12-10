package com.reelwrapped.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.IBinder
import android.content.res.Configuration
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import com.reelwrapped.app.MainActivity
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.TrackingCoordinator
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.toHexRgb
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground service maintaining the live Reels counter notification,
 * Pause/Resume notification actions, and screen-lock session closure.
 * (The visual floating pill over Instagram is rendered directly by ReelsAccessibilityService
 * via TYPE_ACCESSIBILITY_OVERLAY so it requires no extra SYSTEM_ALERT_WINDOW permission.)
 */
@AndroidEntryPoint
class FloatingCounterService : Service() {

    @Inject
    lateinit var coordinator: TrackingCoordinator

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                coordinator.onScreenLocked()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PAUSE -> coordinator.togglePause()
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        startForeground(NOTIFICATION_ID, buildNotification(0, 0L, paused = false))
        observeStatus()
        return START_STICKY
    }

    private fun observeStatus() {
        collectorJob?.cancel()
        collectorJob = scope.launch {
            coordinator.liveStatus.collectLatest { status ->
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (status.counterMode != CounterMode.HIDDEN) {
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(status.todayReelsCount, status.todayDurationMs, status.isPaused)
                    )
                }
            }
        }
    }

    private fun buildNotification(reelsToday: Int, durationMs: Long, paused: Boolean): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "WrappiZ Live Counter",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)

        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, FloatingCounterService::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_IMMUTABLE
        )

        val status = coordinator.liveStatus.value
        val def = ThemeRegistry.get(status.appThemeId)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val accentInt = def.resolveColors(def.resolveIsDark(ThemeVariant.fromKey(status.themeVariant), systemDark))
            .primary.toHexRgb().toColorInt()

        val mins = durationMs / 60000L
        val statusLine = if (paused) "Tracking paused" else "Tracking active"
        val toggleLabel = if (paused) "Resume" else "Pause"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("WrappiZ · $reelsToday Reels detected today")
            .setContentText("$mins minutes in Reels · $statusLine")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setColor(accentInt)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, toggleLabel, toggleIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Throwable) {
        }
        collectorJob?.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "reelwrapped_counter"
        const val NOTIFICATION_ID = 2002
        const val ACTION_TOGGLE_PAUSE = "com.reelwrapped.ACTION_TOGGLE_PAUSE"
        const val ACTION_STOP = "com.reelwrapped.ACTION_STOP_COUNTER"
    }
}
