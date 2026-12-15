package com.reelwrapped.app.analytics

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.reelwrapped.app.MainActivity
import com.reelwrapped.app.R
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.widget.WrappizWidgetRenderer

/**
 * Lightweight recap-availability notifier (Weekly, Monthly, Yearly only — never Daily).
 * Never renders videos or touches heavy assets in the background.
 */
object RecapNotificationHelper {

    private const val CHANNEL_ID = "wrappiz_recaps"
    private const val PREFS_NAME = "wrappiz_recap_notif_state"

    fun findPendingCompletedNotification(
        dailyStats: List<DailyStatEntity>,
        notifiedKeys: Set<String>
    ): WrappedPeriodWindow? {
        for (period in listOf(WrappedPeriod.YEARLY, WrappedPeriod.MONTHLY, WrappedPeriod.WEEKLY)) {
            val latestCompleted = WrappedStoryTimeline.availablePeriodWindows(period, dailyStats)
                .firstOrNull { !it.isInProgress && it.hasData && it.reelsCount > 0 }
                ?: continue
            if (latestCompleted.periodKey !in notifiedKeys) {
                return latestCompleted
            }
        }
        return null
    }

    fun checkAndNotifyIfDue(context: Context, dailyStats: List<DailyStatEntity>) {
        if (dailyStats.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val notifiedKeys = prefs.getStringSet("notified_keys", emptySet()).orEmpty()
        val candidate = findPendingCompletedNotification(dailyStats, notifiedKeys) ?: return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val title = when (candidate.period) {
            WrappedPeriod.WEEKLY -> "Your week in Reels is ready"
            WrappedPeriod.MONTHLY -> "Your month in moments is ready"
            WrappedPeriod.YEARLY -> "Your year in scrolling is ready"
        }
        val body = "${candidate.reelsCount} organic Reels (${candidate.rangeLabel}) · Tap to watch."
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(WrappizWidgetRenderer.EXTRA_WIDGET_DESTINATION, WrappizWidgetRenderer.DEST_WRAPPED)
        }
        val pi = PendingIntent.getActivity(
            context,
            candidate.period.ordinal + 500,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(candidate.period.ordinal + 4000, notification)
        prefs.edit().putStringSet("notified_keys", notifiedKeys + candidate.periodKey).apply()
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Wrapped Recaps",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies when your Weekly, Monthly, or Yearly Wrapped recap is ready."
                }
            )
        }
    }
}
