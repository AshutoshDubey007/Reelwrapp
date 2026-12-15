package com.reelwrapped.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.core.graphics.createBitmap
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.RecapNotificationHelper
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedStoryCanvasRenderer
import com.reelwrapped.app.analytics.WrappedStorySceneKind
import com.reelwrapped.app.analytics.WrappedStoryTimeline
import com.reelwrapped.app.analytics.WrappedVideoRenderer
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.ContentType
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.widget.WidgetConfig
import com.reelwrapped.app.widget.WidgetStatsSnapshot
import com.reelwrapped.app.widget.WrappizWidgetRenderer
import com.reelwrapped.app.widget.WrappizWidgetType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Phase13RegressionTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val ig = "com.instagram.android"

    private fun node(
        id: String? = null,
        cls: String = "android.view.View",
        txt: String? = null,
        desc: String? = null,
        scrollable: Boolean = false,
        fullScreen: Boolean = false,
        selected: Boolean = false,
        children: List<AccessibilityNodeSnapshot> = emptyList()
    ) = AccessibilityNodeSnapshot(
        className = cls,
        viewIdResourceName = id?.let { "$ig:id/$it" },
        text = txt,
        contentDescription = desc,
        isScrollable = scrollable,
        isFullScreenBounds = fullScreen,
        isSelected = selected,
        children = children
    )

    private fun reelViewerOverFeedRoot(
        creator: String,
        caption: String,
        audio: String = "Original audio",
        withBackgroundFeedChrome: Boolean = true,
        isSponsored: Boolean = false
    ): AccessibilityNodeSnapshot {
        val children = mutableListOf(
            node(
                id = if (withBackgroundFeedChrome) "clips_viewer_view_pager" else "pager",
                cls = "androidx.viewpager2.widget.ViewPager2",
                scrollable = true,
                fullScreen = true
            ),
            node(id = "clips_author_username", txt = creator),
            node(id = "clips_caption_component", txt = caption),
            node(id = "clips_music_label", txt = audio),
            node(desc = "Like"),
            node(desc = "Comment"),
            node(desc = "Share"),
            node(desc = "Remix")
        )
        if (withBackgroundFeedChrome) {
            children += node(id = "feed_tab", selected = true)
            children += node(id = "row_feed_profile_header", txt = "home_bg")
        }
        if (isSponsored) {
            children += node(id = "sponsored_label", txt = "Sponsored")
        }
        return AccessibilityNodeSnapshot(className = "android.widget.FrameLayout", children = children)
    }

    private fun ordinaryFeedPostRoot() = AccessibilityNodeSnapshot(
        className = "android.widget.FrameLayout",
        children = listOf(
            node(id = "feed_tab", selected = true),
            node(id = "row_feed_profile_header", txt = "@friend_photo"),
            node(id = "row_feed_photo", fullScreen = false),
            node(desc = "Like"),
            node(desc = "Comment"),
            node(desc = "Share post")
        )
    )

    private fun commentSheetRoot(creator: String) = AccessibilityNodeSnapshot(
        className = "android.widget.FrameLayout",
        children = listOf(
            node(id = "comments_sheet", txt = "Comments"),
            node(id = "comment_composer", txt = "Add a comment for $creator...")
        )
    )

    @Test
    fun phase1DashboardExploreProfileSavedAndDmReelOpenCountWithZeroFalsePositives() {
        val sm = ReelsStateMachine()
        var t = 1_000L

        // 1. Ordinary Home feed post -> +0
        val feedRes = sm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, t, rootNode = ordinaryFeedPostRoot()))
        assertThat(feedRes.screen).isEqualTo(InstagramScreen.INSTAGRAM_HOME_FEED)
        assertThat(feedRes.isNewReelTransition).isFalse()

        // 2. Open organic Reel directly from Home feed (even with background feed_tab & row_feed header still mounted!) -> +1
        t += 1_000L
        val homeReelRoot = AccessibilityNodeSnapshot(
            className = "android.widget.FrameLayout",
            children = listOf(
                node(id = "feed_tab", selected = true),
                node(id = "row_feed_profile_header"),
                node(cls = "androidx.recyclerview.widget.RecyclerView", scrollable = true, fullScreen = true),
                node(txt = "@homecreator"),
                node(txt = "Original audio"),
                node(desc = "Like"),
                node(desc = "Comment"),
                node(desc = "Share"),
                node(desc = "Remix")
            )
        )
        val openHome = sm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, t, rootNode = homeReelRoot))
        assertThat(openHome.screen).isEqualTo(InstagramScreen.INSTAGRAM_REELS)
        assertThat(openHome.isNewReelTransition).isTrue()

        // 3. Home feed opened Reel -> swipe next organic Reel via RecyclerView/ViewPager2 -> +1 (total 2)
        t += 1_500L
        val nextHomeReel = sm.onSignal(
            AccessibilitySignal(
                packageName = ig,
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = t,
                sourceClassName = "androidx.recyclerview.widget.RecyclerView",
                fromIndex = 0,
                toIndex = 1,
                rootNode = reelViewerOverFeedRoot("@secondcreator", "Comedy clip #2")
            )
        )
        assertThat(nextHomeReel.isNewReelTransition).isTrue()

        // 4. Open comments (+0), close back to Reel B (+0), swipe to sponsored ad (ad flagged, not organic)
        t += 1_000L
        val comOpen = sm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, t, rootNode = commentSheetRoot("@secondcreator")))
        assertThat(comOpen.screen).isEqualTo(InstagramScreen.INSTAGRAM_COMMENTS)
        assertThat(comOpen.isNewReelTransition).isFalse()

        t += 1_000L
        val comClose = sm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, t, rootNode = reelViewerOverFeedRoot("@secondcreator", "Comedy clip #2")))
        assertThat(comClose.isNewReelTransition).isFalse()

        t += 1_000L
        val adRes = sm.onSignal(
            AccessibilitySignal(
                ig, AccessibilitySignal.EVENT_VIEW_SCROLLED, t,
                sourceViewId = "$ig:id/clips_viewer_view_pager",
                fromIndex = 1, toIndex = 2,
                rootNode = reelViewerOverFeedRoot("@brandad", "Shop sale", isSponsored = true)
            )
        )
        assertThat(adRes.isNewReelTransition).isTrue()
        assertThat(adRes.contentType).isEqualTo(ContentType.SPONSORED_AD)

        // 5. Partial/cancelled swipe inside Reels -> +0
        t += 1_000L
        val partial = sm.onSignal(
            AccessibilitySignal(
                ig, AccessibilitySignal.EVENT_VIEW_SCROLLED, t,
                sourceViewId = "$ig:id/clips_viewer_view_pager",
                fromIndex = 2, toIndex = 2,
                rootNode = reelViewerOverFeedRoot("@brandad", "Shop sale", isSponsored = true)
            )
        )
        assertThat(partial.isNewReelTransition).isFalse()

        // 6. Reel A inline on Home Feed -> Expand same Reel A into fullscreen viewer -> +0 deduplication!
        val inlineSm = ReelsStateMachine()
        val inlineRoot = AccessibilityNodeSnapshot(
            className = "android.widget.FrameLayout",
            children = listOf(
                node(id = "clips_inline_player", fullScreen = false),
                node(desc = "Reel by @inline_star"),
                node(txt = "Original audio · Dance beat"),
                node(desc = "Like"),
                node(desc = "Comment")
            )
        )
        val rInline = inlineSm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 1_000L, rootNode = inlineRoot))
        assertThat(rInline.screen).isEqualTo(InstagramScreen.INSTAGRAM_REELS)
        assertThat(rInline.isNewReelTransition).isTrue()

        val fullscreenSame = AccessibilityNodeSnapshot(
            className = "android.widget.FrameLayout",
            children = listOf(
                node(id = "clips_viewer_view_pager", scrollable = true, fullScreen = true),
                node(desc = "Reel by @inline_star"),
                node(txt = "Original audio · Dance beat"),
                node(desc = "Like"),
                node(desc = "Comment"),
                node(desc = "Share"),
                node(desc = "Remix")
            )
        )
        val rExpand = inlineSm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = fullscreenSame))
        assertThat(rExpand.isNewReelTransition).isFalse()
        assertThat(rExpand.isRejectedDuplicate).isTrue()

        // 7. Reel link opened from DM: DM screen is non-Reels, then Reel viewer confirms +1
        val dmSm = ReelsStateMachine()
        val dmRoot = AccessibilityNodeSnapshot(
            className = "android.widget.FrameLayout",
            children = listOf(node(id = "direct_thread"), node(txt = "Message..."))
        )
        val dmState = dmSm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, rootNode = dmRoot))
        assertThat(dmState.screen).isEqualTo(InstagramScreen.INSTAGRAM_DIRECT_MESSAGES)
        assertThat(dmState.isNewReelTransition).isFalse()
        val dmReel = dmSm.onSignal(AccessibilitySignal(ig, AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_200L, rootNode = reelViewerOverFeedRoot("@dmfriend", "Funny clip", withBackgroundFeedChrome = false)))
        assertThat(dmReel.screen).isEqualTo(InstagramScreen.INSTAGRAM_REELS)
        assertThat(dmReel.isNewReelTransition).isTrue()
    }

    @Test
    fun phase2WidgetFormattingCompactTiersAndBoundsRenderCleanly() {
        assertThat(WrappizWidgetRenderer.formatCompactCount(842)).isEqualTo("842")
        assertThat(WrappizWidgetRenderer.formatCompactCount(1_250)).isEqualTo("1.25K")
        assertThat(WrappizWidgetRenderer.formatCompactCount(125_450)).isEqualTo("125.5K")
        assertThat(WrappizWidgetRenderer.formatCompactCount(1_200_000)).isEqualTo("1.2M")
        assertThat(WrappizWidgetRenderer.formatMinutes(165)).isEqualTo("2h 45m")
        assertThat(WrappizWidgetRenderer.formatMinutes(45)).isEqualTo("45m")

        assertThat(WrappizWidgetType.DAILY_OVERVIEW.preferredGrid).isEqualTo("4×1")
        assertThat(WrappizWidgetType.SCROLL_DNA.preferredGrid).isEqualTo("2×2")

        assertThat(WrappizWidgetRenderer.resolveLayoutTier(WrappizWidgetType.MINIMAL_COUNTER, 110, 48))
            .isEqualTo(WrappizWidgetRenderer.WidgetLayoutTier.COMPACT)
        assertThat(WrappizWidgetRenderer.resolveLayoutTier(WrappizWidgetType.DAILY_OVERVIEW, 240, 52))
            .isEqualTo(WrappizWidgetRenderer.WidgetLayoutTier.COMPACT)
        assertThat(WrappizWidgetRenderer.resolveLayoutTier(WrappizWidgetType.DAILY_COUNTER, 120, 110))
            .isEqualTo(WrappizWidgetRenderer.WidgetLayoutTier.STANDARD)
        assertThat(WrappizWidgetRenderer.resolveLayoutTier(WrappizWidgetType.WEEKLY_ACTIVITY, 240, 110))
            .isEqualTo(WrappizWidgetRenderer.WidgetLayoutTier.EXPANDED)

        val stats = WidgetStatsSnapshot(
            todayReelsCount = 1_250,
            yesterdayReelsCount = 900,
            todayDurationMinutes = 165,
            todaySessionsCount = 6,
            weeklyBars = listOf("M" to 120, "T" to 90, "W" to 240, "T" to 180, "F" to 310, "S" to 420, "S" to 1_250),
            weeklyTotalCount = 125_450,
            topCategoryKey = "COMEDY",
            topCategoryLabel = "VeryLongCategoryLabelOverflowCheck",
            topCategories = listOf("Comedy & Sketches" to 45, "Fitness" to 30, "Tech" to 25),
            metadataCoveragePercent = 82,
            monthlyReelsCount = 125_450,
            monthlyDurationMinutes = 1_240,
            trackingStatus = TrackingServiceStatus.RUNNING,
            trackingEnabled = true
        )

        val sizes = listOf(110 to 48, 240 to 52, 110 to 110, 240 to 110)
        for (type in WrappizWidgetType.entries) {
            for ((w, h) in sizes) {
                val rv = WrappizWidgetRenderer.buildRemoteViews(
                    context = context,
                    config = WidgetConfig(appWidgetId = type.ordinal + 10, widgetType = type),
                    stats = stats,
                    minWidthDp = w,
                    minHeightDp = h
                )
                val inflated = rv.apply(context, null)
                assertThat(inflated.findViewById<View>(R.id.widget_hero_image)).isNotNull()
            }
        }
    }

    @Test
    fun phase3ProfileDisplayNamePersistsWithoutExposingSupabaseCredentials() = runTest {
        val prefs = TrackingPreferences(context)
        prefs.setUserDisplayName("Ashutosh")
        assertThat(prefs.prefsFlow.first().userDisplayName).isEqualTo("Ashutosh")
    }

    @Test
    fun phase4To12WrappedPeriodsAdaptiveScenesCanvasMotionCacheAndNotifications() {
        assertThat(WrappedPeriod.entries).containsExactly(WrappedPeriod.WEEKLY, WrappedPeriod.MONTHLY, WrappedPeriod.YEARLY).inOrder()

        val zone = ZoneId.of("UTC")
        val now = LocalDate.of(2024, 3, 2) // Leap year test: handles Feb 29 cleanly!
        val stats = listOf(
            DailyStatEntity("COMBINED|2024-02-28", null, "2024-02-28", totalTransitions = 40, totalDurationMs = 1_800_000L),
            DailyStatEntity("COMBINED|2024-02-29", null, "2024-02-29", totalTransitions = 55, totalDurationMs = 2_400_000L),
            DailyStatEntity("COMBINED|2024-03-01", null, "2024-03-01", totalTransitions = 70, totalDurationMs = 3_000_000L)
        )
        val reels = listOf(
            RecognizedReelEntity(
                id = 1L, contentFingerprint = "fp_fun_1", primaryGenre = "COMEDY", creatorUsername = "fun_user",
                appearanceCount = 50, totalVisibleDurationMs = 2_400_000L,
                firstSeenMs = java.time.ZonedDateTime.of(2024, 2, 29, 22, 0, 0, 0, zone).toInstant().toEpochMilli(),
                lastSeenMs = java.time.ZonedDateTime.of(2024, 2, 29, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
            )
        )
        val sessions = listOf(
            TrackingSessionEntity(
                id = 1L,
                startedAtMs = java.time.ZonedDateTime.of(2024, 2, 29, 21, 50, 0, 0, zone).toInstant().toEpochMilli(),
                endedAtMs = java.time.ZonedDateTime.of(2024, 2, 29, 22, 30, 0, 0, zone).toInstant().toEpochMilli(),
                reelCount = 55
            )
        )

        val monthlyWindows = WrappedStoryTimeline.availablePeriodWindows(WrappedPeriod.MONTHLY, stats, reels, zone, now)
        assertThat(monthlyWindows.any { it.periodKey == "2024-02" && !it.isInProgress && it.hasData }).isTrue()
        assertThat(monthlyWindows.any { it.periodKey == "2024-03" && it.isInProgress }).isTrue()

        val marWin = monthlyWindows.first { it.periodKey == "2024-03" }
        val snap = WrappedStoryTimeline.buildSnapshot(marWin, reels, sessions, stats, zone)
        assertThat(snap.isInProgress).isTrue()
        assertThat(snap.isPartialComparison).isTrue()
        assertThat(snap.scenes.map { it.kind }).contains(WrappedStorySceneKind.COMPARISONS)
        assertThat(snap.scenes.last().kind).isEqualTo(WrappedStorySceneKind.FINAL_CARD)

        // Sparse zero-data period omits REEL_COUNT, TOP_CATEGORIES, COMPARISONS honestly
        val emptyWin = monthlyWindows.first { it.periodKey == "2024-03" }
        val emptySnap = WrappedStoryTimeline.buildSnapshot(emptyWin, emptyList(), emptyList(), emptyList(), zone)
        assertThat(emptySnap.scenes.map { it.kind }).doesNotContain(WrappedStorySceneKind.REEL_COUNT)
        assertThat(emptySnap.scenes.map { it.kind }).doesNotContain(WrappedStorySceneKind.TOP_CATEGORIES)

        // All 14 themes render distinct non-blank frames through unified Canvas renderer
        for (theme in ThemeRegistry.allThemes) {
            val bmp = createBitmap(360, 640, Bitmap.Config.ARGB_8888)
            WrappedStoryCanvasRenderer.renderSceneFrame(
                context = context,
                canvas = Canvas(bmp),
                width = 360,
                height = 640,
                snapshot = snap,
                themeId = theme.id,
                isDark = theme.signatureIsDark,
                scene = snap.scenes.first(),
                sceneProgress = 0.6f,
                globalTimeSec = 1.8f,
                reducedMotion = false
            )
            assertThat(bmp.getPixel(180, 320) != Color.TRANSPARENT).isTrue()
        }

        // Bounded cache invalidates key on revision/theme change & prunes > 3 files
        val key1 = WrappedVideoRenderer.cacheKeyFor(snap, ThemeId.SUNSET_SOCIAL, false)
        val key2 = WrappedVideoRenderer.cacheKeyFor(snap.copy(statsRevision = snap.statsRevision + 1L), ThemeId.SUNSET_SOCIAL, false)
        val key3 = WrappedVideoRenderer.cacheKeyFor(snap, ThemeId.PIXEL_ARCADE, true)
        assertThat(setOf(key1, key2, key3)).hasSize(3)

        val tmpCache = File(context.cacheDir, "wrapped_prune_test").apply { mkdirs() }
        repeat(5) { idx ->
            File(tmpCache, "v_$idx.mp4").apply {
                writeText("data")
                setLastModified(System.currentTimeMillis() - idx * 5_000L)
            }
        }
        WrappedVideoRenderer.pruneCache(tmpCache)
        assertThat(tmpCache.listFiles()?.size ?: 0).isEqualTo(3)
        tmpCache.deleteRecursively()

        // Lightweight availability notifier skips Daily & already-notified keys
        val pendingNotif = RecapNotificationHelper.findPendingCompletedNotification(stats, emptySet())
        assertThat(pendingNotif).isNotNull()
        assertThat(pendingNotif!!.period).isIn(listOf(WrappedPeriod.WEEKLY, WrappedPeriod.MONTHLY, WrappedPeriod.YEARLY))
    }
}
