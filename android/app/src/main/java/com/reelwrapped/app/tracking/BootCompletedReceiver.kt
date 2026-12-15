package com.reelwrapped.app.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.overlay.FloatingCounterService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * Handles device restart: records a tracking gap for honesty and restarts
 * the optional live counter foreground service if tracking was previously enabled.
 */
@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {

    @Inject
    lateinit var preferences: TrackingPreferences

    @Inject
    lateinit var dailyStatDao: DailyStatDao

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = preferences.prefsFlow.first()
                if (prefs.trackingEnabled) {
                    val today = LocalDate.now().toString()
                    val profileId = prefs.activeProfileId
                    val scopeKey = DailyStatEntity.scopeKey(profileId, today)
                    val existing = dailyStatDao.getByScopeKey(scopeKey)
                        ?: DailyStatEntity(scopeKey = scopeKey, profileId = profileId, dateIso = today)
                    dailyStatDao.upsert(existing.copy(trackingGapsCount = existing.trackingGapsCount + 1))
                    if (prefs.counterMode == com.reelwrapped.app.domain.model.CounterMode.NOTIFICATION_ONLY) {
                        ContextCompat.startForegroundService(
                            context,
                            Intent(context, FloatingCounterService::class.java)
                        )
                    }
                }
                com.reelwrapped.app.widget.WidgetRefreshCoordinator.refreshNowAsync(context)
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
