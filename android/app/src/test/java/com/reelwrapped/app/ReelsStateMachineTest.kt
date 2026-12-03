package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.tracking.TrackingState
import org.junit.Test

class ReelsStateMachineTest {

    private fun reelsNode(creator: String, caption: String): AccessibilityNodeSnapshot {
        return AccessibilityNodeSnapshot(
            className = "androidx.viewpager.widget.ViewPager",
            isScrollable = true,
            isFullScreenBounds = true,
            children = listOf(
                AccessibilityNodeSnapshot(text = creator),
                AccessibilityNodeSnapshot(text = caption),
                AccessibilityNodeSnapshot(contentDescription = "Like"),
                AccessibilityNodeSnapshot(contentDescription = "123 comments"),
                AccessibilityNodeSnapshot(contentDescription = "Share")
            )
        )
    }

    @Test
    fun `detects reel entry, scroll transition with pager index, and filters comment sheet`() {
        val sm = ReelsStateMachine()

        // Must NOT be blocked by "123 comments" button description!
        val enter = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 1000L,
                toIndex = 0,
                rootNode = reelsNode("@creator1", "First reel caption here!")
            )
        )
        assertThat(enter.state).isEqualTo(TrackingState.REELS_ACTIVE)
        assertThat(enter.isNewReelTransition).isTrue()
        assertThat(enter.sessionStarted).isTrue()

        // Duplicate event within debounce should NOT count
        val dup = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                timestampMs = 1400L,
                rootNode = reelsNode("@creator1", "First reel caption here!")
            )
        )
        assertThat(dup.isNewReelTransition).isFalse()

        // Opening comments sheet (with editable input) should NOT count as a new Reel
        val comments = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 3000L,
                rootNode = AccessibilityNodeSnapshot(
                    children = listOf(
                        AccessibilityNodeSnapshot(text = "Comments"),
                        AccessibilityNodeSnapshot(text = "Add a comment...", isEditable = true)
                    )
                )
            )
        )
        assertThat(comments.state).isEqualTo(TrackingState.OVERLAY_COMMENTS)
        assertThat(comments.isNewReelTransition).isFalse()

        // Returning to same Reel should NOT count as a new Reel
        val backToSame = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 5000L,
                toIndex = 0,
                rootNode = reelsNode("@creator1", "First reel caption here!")
            )
        )
        assertThat(backToSame.state).isEqualTo(TrackingState.REELS_ACTIVE)
        assertThat(backToSame.isNewReelTransition).isFalse()

        // Scrolling pager to index 1 even with minimal metadata SHOULD count
        val nextReel = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 7000L,
                toIndex = 1,
                rootNode = reelsNode("creator2", "")
            )
        )
        assertThat(nextReel.isNewReelTransition).isTrue()
        assertThat(nextReel.previousReelDurationMs).isEqualTo(6000L)

        // Leaving Instagram ends session
        val leave = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.android.launcher",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 10000L,
                rootNode = null
            )
        )
        assertThat(leave.state).isEqualTo(TrackingState.IDLE)
        assertThat(leave.sessionEnded).isTrue()
    }
}
