package com.reelwrapped.app.widget

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.tracking.TrackingCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Trampoline Activity launched directly from a home-screen widget PendingIntent.getActivity
 * when the user taps "Turn On" on a stopped/disabled widget. Android prevents third-party apps
 * from silently toggling AccessibilityService back ON, so this opens Android Accessibility Settings
 * cleanly inside a foreground Activity token (avoiding Android 14+ BAL blocks) and arms WrappiZ.
 */
class WidgetEnableAccessibilityActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        TrackingCoordinator.armFromWidget()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val prefs = TrackingPreferences(applicationContext)
                prefs.setUserStoppedTracking(false)
                prefs.setTrackingEnabled(true)
            }
            WidgetRefreshCoordinator.refreshNow(applicationContext)
        }

        Toast.makeText(
            this,
            "Turn on \"WrappiZ Reels Tracker\" to resume counting Reels",
            Toast.LENGTH_LONG
        ).show()

        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        finish()
    }
}
