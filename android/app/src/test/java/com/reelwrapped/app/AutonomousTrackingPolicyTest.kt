package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.PersistedTrackingPrefs
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.ReelsAccessibilityService
import com.reelwrapped.app.tracking.TrackingState
import org.junit.Test

class AutonomousTrackingPolicyTest {

    @Test
    fun `floating counter is off by default while tracking and appears only when enabled in Reels`() {
        val defaults = PersistedTrackingPrefs()
        assertThat(defaults.floatingCounterEnabled).isFalse()
        assertThat(defaults.userStoppedTracking).isFalse()

        val backgroundActiveInReels = LiveTrackingStatus(
            trackingEnabled = true,
            floatingCounterEnabled = false,
            isPaused = false,
            counterMode = CounterMode.FLOATING_PILL,
            detectedScreen = InstagramScreen.INSTAGRAM_REELS,
            trackingState = TrackingState.REEL_ACTIVE
        )
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(backgroundActiveInReels)).isFalse()

        val counterTurnedOnInReels = backgroundActiveInReels.copy(floatingCounterEnabled = true)
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(counterTurnedOnInReels)).isTrue()

        val counterTurnedOnOutsideReels = counterTurnedOnInReels.copy(
            detectedScreen = InstagramScreen.INSTAGRAM_HOME_FEED,
            trackingState = TrackingState.INSTAGRAM_NON_REELS
        )
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(counterTurnedOnOutsideReels)).isFalse()

        val pausedInReels = counterTurnedOnInReels.copy(isPaused = true)
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(pausedInReels)).isFalse()
    }
}
