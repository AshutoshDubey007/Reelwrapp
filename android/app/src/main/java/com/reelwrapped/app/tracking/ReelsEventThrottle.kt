package com.reelwrapped.app.tracking

import android.view.accessibility.AccessibilityEvent

/**
 * Lightweight, allocation-free accessibility burst filter.
 *
 * Prevents high-frequency 60-120Hz ViewPager2 fling/scroll animation events and continuous video
 * player [AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED] ticks from saturating Android's
 * synchronous Accessibility binder IPC (`AccessibilityInteractionClient`) against Instagram's UI
 * thread, which otherwise causes visible scroll stuttering/freezes.
 */
internal object ReelsEventThrottle {
    @Volatile
    private var lastScrollAtMs: Long = 0L

    @Volatile
    private var lastScrollToIndex: Int = -1

    @Volatile
    private var lastContentAtMs: Long = 0L

    fun shouldSkipHotEvent(
        trackingState: TrackingState,
        isPaused: Boolean,
        uiInspectorEnabled: Boolean,
        eventType: Int,
        fromIndex: Int,
        toIndex: Int,
        nowMs: Long
    ): Boolean {
        if (uiInspectorEnabled) return false

        if (isPaused && eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if ((nowMs - lastContentAtMs) < 500L) return true
            lastContentAtMs = nowMs
            return false
        }

        if (trackingState != TrackingState.REEL_ACTIVE) {
            lastScrollToIndex = -1
            if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                if ((nowMs - lastContentAtMs) < 90L) return true
                lastContentAtMs = nowMs
            }
            return false
        }

        return when (eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (toIndex >= 0 && toIndex != lastScrollToIndex) {
                    lastScrollToIndex = toIndex
                    lastScrollAtMs = nowMs
                    false
                } else if (toIndex >= 0 && (nowMs - lastScrollAtMs) < 260L) {
                    true
                } else if (toIndex < 0 && fromIndex == toIndex && (nowMs - lastScrollAtMs) < 150L) {
                    true
                } else if (toIndex < 0 && (nowMs - lastScrollAtMs) < 120L) {
                    true
                } else {
                    lastScrollAtMs = nowMs
                    false
                }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if ((nowMs - lastScrollAtMs) < 85L || (nowMs - lastContentAtMs) < 180L) {
                    true
                } else {
                    lastContentAtMs = nowMs
                    false
                }
            }
            else -> false
        }
    }

    fun reset() {
        lastScrollAtMs = 0L
        lastScrollToIndex = -1
        lastContentAtMs = 0L
    }
}
