package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.tracking.TrackingState
import org.junit.Test

class ReelsStateMachineTest {

    private fun reelsNode(creator: String, caption: String, likesText: String = "Like number is 100. View likes"): AccessibilityNodeSnapshot {
        return AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            className = "androidx.viewpager.widget.ViewPager",
            isScrollable = true,
            isFullScreenBounds = true,
            children = listOf(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_author_username",
                    text = "$creator\u00A0\u00A0"
                ),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                    children = listOf(AccessibilityNodeSnapshot(text = caption))
                ),
                AccessibilityNodeSnapshot(contentDescription = "Like"),
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/like_count", text = likesText),
                AccessibilityNodeSnapshot(contentDescription = "Comment number is 91. View comments"),
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/direct_share_button", contentDescription = "Share")
            )
        )
    }

    private fun homeFeedNode(postIdx: Int): AccessibilityNodeSnapshot {
        return AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/feed_tab", isSelected = true),
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/row_feed_photo", contentDescription = "Photo $postIdx"),
                AccessibilityNodeSnapshot(contentDescription = "Like"),
                AccessibilityNodeSnapshot(contentDescription = "Comment"),
                AccessibilityNodeSnapshot(contentDescription = "Share"),
                AccessibilityNodeSnapshot(contentDescription = "Audio")
            )
        )
    }

    private fun messagesNode(inConversation: Boolean): AccessibilityNodeSnapshot {
        return AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/direct_tab", isSelected = true),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = if (inConversation) "com.instagram.android:id/row_thread_composer_edittext" else "com.instagram.android:id/direct_inbox_list",
                    text = if (inConversation) "Message..." else "Ask Meta AI or Search",
                    isEditable = inConversation
                )
            )
        )
    }

    @Test
    fun `zero false positives on home feed posts, DMs, conversations, likes, comments, and video loops`() {
        val sm = ReelsStateMachine()
        var acceptedCount = 0

        // 1. Scroll through 20 normal Instagram Home Feed posts -> MUST be 0
        for (i in 1..20) {
            val res = sm.onSignal(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                    timestampMs = i * 1000L,
                    toIndex = i,
                    rootNode = homeFeedNode(i)
                )
            )
            assertThat(res.screen).isEqualTo(InstagramScreen.INSTAGRAM_HOME_FEED)
            if (res.isNewReelTransition) acceptedCount++
        }
        assertThat(acceptedCount).isEqualTo(0)

        // 2. Open Instagram messages 10 times & scroll conversations -> MUST be 0
        for (i in 1..10) {
            val dmRes = sm.onSignal(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                    timestampMs = 30_000L + i * 500L,
                    rootNode = messagesNode(inConversation = i % 2 == 0)
                )
            )
            assertThat(dmRes.screen).isAnyOf(
                InstagramScreen.INSTAGRAM_DIRECT_MESSAGES,
                InstagramScreen.INSTAGRAM_CONVERSATION
            )
            if (dmRes.isNewReelTransition) acceptedCount++
        }
        assertThat(acceptedCount).isEqualTo(0)

        // 3. Enter Reels (1st Reel) -> +1
        val enter = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 50_000L,
                toIndex = 0,
                rootNode = reelsNode("creator0", "First reel")
            )
        )
        assertThat(enter.isNewReelTransition).isTrue()
        acceptedCount++

        // 4. Like/unlike, UFI number animation, video loop, duplicate events -> MUST be 0 extra
        for (tick in 1..5) {
            val loop = sm.onSignal(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                    timestampMs = 50_000L + tick * 1500L,
                    rootNode = reelsNode("creator0", "First reel", likesText = "Like number is ${100 + tick}. View likes")
                )
            )
            assertThat(loop.isNewReelTransition).isFalse()
        }

        // 5. Open and close comments, return to same Reel -> MUST be 0 extra
        val comments = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 60_000L,
                rootNode = AccessibilityNodeSnapshot(
                    children = listOf(AccessibilityNodeSnapshot(text = "Add a comment...", isEditable = true))
                )
            )
        )
        assertThat(comments.state).isEqualTo(TrackingState.REELS_INTERRUPTED)
        assertThat(comments.isNewReelTransition).isFalse()

        val backToSame = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 62_000L,
                toIndex = 0,
                rootNode = reelsNode("creator0", "First reel")
            )
        )
        assertThat(backToSame.isNewReelTransition).isFalse()

        // 6. Rapidly swipe through 20 individual Reels (every 350ms) -> MUST count exactly 20
        for (idx in 1..20) {
            val swipe = sm.onSignal(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                    timestampMs = 70_000L + idx * 350L,
                    sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                    toIndex = idx,
                    rootNode = reelsNode("creator$idx", "Caption $idx")
                )
            )
            assertThat(swipe.isNewReelTransition).isTrue()
            acceptedCount++
        }
        assertThat(acceptedCount).isEqualTo(21) // 1 initial + 20 swipes

        // 7. Navigate from Reels to Messages -> MUST NOT count
        val toDm = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 80_000L,
                rootNode = messagesNode(inConversation = false)
            )
        )
        assertThat(toDm.screen).isEqualTo(InstagramScreen.INSTAGRAM_DIRECT_MESSAGES)
        assertThat(toDm.isNewReelTransition).isFalse()

        // 8. Metadata-independent counting & recycled ViewPager (from=2 to=2)
        val noMetaEnter = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 90_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                toIndex = 2,
                rootNode = AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager")
            )
        )
        assertThat(noMetaEnter.isNewReelTransition).isTrue()

        val recycledSwipe = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 91_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 2,
                toIndex = 2,
                rootNode = AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager")
            )
        )
        assertThat(recycledSwipe.isNewReelTransition).isTrue()

        // 9. Delayed creator/caption load (2048) after swipe MUST NOT double-count!
        val delayedMetadata = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                timestampMs = 93_000L,
                rootNode = reelsNode("brand_new_creator", "Loaded 2s later")
            )
        )
        assertThat(delayedMetadata.isNewReelTransition).isFalse()

        // 10. Transient unknown frame (<5s) holds REEL_ACTIVE without flicker or re-entry count
        val transientUnknown = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                timestampMs = 94_000L,
                rootNode = AccessibilityNodeSnapshot(text = "Loading")
            )
        )
        assertThat(transientUnknown.state).isEqualTo(TrackingState.REEL_ACTIVE)
        assertThat(transientUnknown.isNewReelTransition).isFalse()

        // 11. Scroll during transient null root inside REEL_ACTIVE MUST still count (+1)
        val scrollNullRoot = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 95_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                rootNode = null
            )
        )
        assertThat(scrollNullRoot.isNewReelTransition).isTrue()
        assertThat(scrollNullRoot.previousReelDurationMs).isEqualTo(4_000L)

        // 12. Scroll across transient unknown frame with ViewPager class MUST still count (+1)
        val scrollUnknownFrame = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 96_000L,
                sourceClassName = "androidx.viewpager2.widget.ViewPager2",
                toIndex = 3,
                rootNode = AccessibilityNodeSnapshot(text = "Buffering")
            )
        )
        assertThat(scrollUnknownFrame.isNewReelTransition).isTrue()

        // 13. Cancelled swipe on recycled ViewPager (from=3 to=3 with identical metadata) MUST NOT double-count
        val establishMeta = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                timestampMs = 97_000L,
                rootNode = reelsNode("creator_same", "Same caption")
            )
        )
        assertThat(establishMeta.isNewReelTransition).isFalse()

        val cancelledSwipe = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 98_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 3,
                toIndex = 3,
                rootNode = reelsNode("creator_same", "Same caption")
            )
        )
        assertThat(cancelledSwipe.isNewReelTransition).isFalse()

        // Same metadata 1s later confirms it snapped back -> still 0
        val snapBack = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                timestampMs = 99_000L,
                rootNode = reelsNode("creator_same", "Same caption")
            )
        )
        assertThat(snapBack.isNewReelTransition).isFalse()

        // Real recycled swipe (from=3 to=3) followed by delayed metadata swap -> confirms +1
        val realRecycledStart = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 102_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 3,
                toIndex = 3,
                rootNode = reelsNode("creator_same", "Same caption")
            )
        )
        assertThat(realRecycledStart.isNewReelTransition).isFalse()
        val delayedSwap = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                timestampMs = 102_400L,
                rootNode = reelsNode("creator_next", "Next reel caption")
            )
        )
        assertThat(delayedSwap.isNewReelTransition).isTrue()

        // 14. Horizontal swipe (e.g. carousel or profile swipe) MUST NOT count
        val horizSwipe = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 105_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                scrollDeltaX = 480,
                scrollDeltaY = 12,
                rootNode = reelsNode("creator_next", "Next reel caption")
            )
        )
        assertThat(horizSwipe.isNewReelTransition).isFalse()

        // 15. Opening creator profile from Reels tab (clips_tab still selected!) MUST classify as INSTAGRAM_PROFILE
        val creatorProfileFromReelsTab = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_tab", isSelected = true),
                AccessibilityNodeSnapshot(text = "creator_next"),
                AccessibilityNodeSnapshot(text = "Follow"),
                AccessibilityNodeSnapshot(text = "Followers"),
                AccessibilityNodeSnapshot(text = "Following"),
                AccessibilityNodeSnapshot(text = "Posts")
            )
        )
        val profileOpen = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 108_000L,
                rootNode = creatorProfileFromReelsTab
            )
        )
        assertThat(profileOpen.screen).isEqualTo(InstagramScreen.INSTAGRAM_PROFILE)
        assertThat(profileOpen.state).isEqualTo(TrackingState.INSTAGRAM_NON_REELS)
        assertThat(profileOpen.isNewReelTransition).isFalse()

        // 16. Returning to Home Feed video scrubber MUST NOT misclassify as Reels
        val homeScrubber = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 112_000L,
                sourceViewId = "com.instagram.android:id/scrubber",
                rootNode = homeFeedNode(99)
            )
        )
        assertThat(homeScrubber.screen).isEqualTo(InstagramScreen.INSTAGRAM_HOME_FEED)
        assertThat(homeScrubber.isNewReelTransition).isFalse()
    }
}
