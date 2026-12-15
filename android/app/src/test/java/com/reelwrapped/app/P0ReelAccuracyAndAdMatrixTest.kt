package com.reelwrapped.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.WrappedAnalyticsEngine
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.domain.model.ContentType
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.ml.GenreClassifier
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.MetadataExtractor
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.tracking.SponsoredContentDetector
import com.reelwrapped.app.tracking.TrackingCoordinator
import com.reelwrapped.app.tracking.TrackingState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class P0ReelAccuracyAndAdMatrixTest {

    private lateinit var context: Context
    private lateinit var db: ReelWrappedDatabase

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, ReelWrappedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun organicReel(
        creator: String,
        caption: String,
        audio: String = "Artist · Track",
        extraChildren: List<AccessibilityNodeSnapshot> = emptyList()
    ): AccessibilityNodeSnapshot = AccessibilityNodeSnapshot(
        viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
        className = "androidx.viewpager.widget.ViewPager",
        isScrollable = true,
        isFullScreenBounds = true,
        children = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_author_username",
                text = creator
            ),
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                children = listOf(AccessibilityNodeSnapshot(text = caption))
            ),
            AccessibilityNodeSnapshot(contentDescription = audio),
            AccessibilityNodeSnapshot(contentDescription = "Like"),
            AccessibilityNodeSnapshot(contentDescription = "Comment number is 12. View comments")
        ) + extraChildren
    )

    private fun sponsoredAdReel(
        advertiser: String = "brand_winter",
        caption: String = "Shop our new winter collection",
        ctaText: String = "Shop now",
        includeSponsoredBadge: Boolean = true,
        localizedLabel: String = "Sponsored"
    ): AccessibilityNodeSnapshot {
        val extras = mutableListOf<AccessibilityNodeSnapshot>()
        if (includeSponsoredBadge) {
            extras.add(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_ad_sponsored_label",
                    text = localizedLabel
                )
            )
        }
        extras.add(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_ad_cta_button",
                className = "android.widget.Button",
                text = ctaText
            )
        )
        return organicReel(creator = advertiser, caption = caption, extraChildren = extras)
    }

    private fun commentSheetNode(
        composerText: String = "Add a comment...",
        extraText: String? = null
    ): AccessibilityNodeSnapshot = AccessibilityNodeSnapshot(
        viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
        children = listOf(
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_author_username",
                text = "creator_a"
            ),
            AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/comments_sheet_container",
                children = buildList {
                    add(AccessibilityNodeSnapshot(text = "Comments"))
                    add(
                        AccessibilityNodeSnapshot(
                            viewIdResourceName = "com.instagram.android:id/comment_list",
                            isScrollable = true,
                            children = listOf(
                                AccessibilityNodeSnapshot(
                                    viewIdResourceName = "com.instagram.android:id/row_comment_textview_comment",
                                    text = "@comment_user Private user comment text should never be stored"
                                )
                            )
                        )
                    )
                    if (extraText != null) {
                        add(AccessibilityNodeSnapshot(text = extraText))
                    }
                    add(
                        AccessibilityNodeSnapshot(
                            viewIdResourceName = "com.instagram.android:id/comment_composer_edittext",
                            text = composerText,
                            isEditable = true
                        )
                    )
                }
            )
        )
    )

    private fun profileNode(username: String = "commenter_profile"): AccessibilityNodeSnapshot = AccessibilityNodeSnapshot(
        children = listOf(
            AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_tab", isSelected = true),
            AccessibilityNodeSnapshot(text = username),
            AccessibilityNodeSnapshot(text = "Follow"),
            AccessibilityNodeSnapshot(text = "Followers"),
            AccessibilityNodeSnapshot(text = "Following"),
            AccessibilityNodeSnapshot(text = "Posts")
        )
    )

    private fun shareSheetNode(): AccessibilityNodeSnapshot = AccessibilityNodeSnapshot(
        children = listOf(
            AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/direct_share_sheet", text = "Send to"),
            AccessibilityNodeSnapshot(text = "Copy link")
        )
    )

    @Test
    fun `p0 comment section regression matrix guarantees zero false increments across all interactions`() {
        // Case 1: Open first Reel -> Open Comments -> Close Comments = 1
        run {
            val sm = ReelsStateMachine()
            val r1 = organicReel("creator_a", "Fitness workout #gym")
            var count = 0
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = commentSheetNode())).isNewReelTransition) count++
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 3_000L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            assertThat(count).isEqualTo(1)
        }

        // Case 2: Open Reel -> Scroll 50 comments -> Expand/collapse replies -> Switch sorting -> Back = 1
        run {
            val sm = ReelsStateMachine()
            val r1 = organicReel("creator_a", "Fitness workout #gym")
            var count = 0
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = commentSheetNode())).isNewReelTransition) count++
            for (i in 1..50) {
                // Even if a scroll fires on RecyclerView without comment resourceId, sticky COMMENTS_OPEN blocks counting
                val scr = sm.onSignal(
                    AccessibilitySignal(
                        packageName = "com.instagram.android",
                        eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                        timestampMs = 2_000L + i * 80L,
                        sourceViewId = if (i % 2 == 0) "com.instagram.android:id/comment_list" else "androidx.recyclerview.widget.RecyclerView",
                        fromIndex = i - 1,
                        toIndex = i,
                        rootNode = commentSheetNode(extraText = if (i == 10) "View replies (4)" else if (i == 20) "Most recent" else null)
                    )
                )
                assertThat(scr.screen).isEqualTo(InstagramScreen.INSTAGRAM_COMMENTS)
                if (scr.isNewReelTransition) count++
            }
            // Dismiss back to Reel 1 (even with transient null root animation frame)
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 7_000L, rootNode = null)).isNewReelTransition) count++
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 7_200L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            assertThat(count).isEqualTo(1)
        }

        // Case 3: Open comments 10 times + type text (clearing "Add a comment...") + keyboard open/close = 1
        run {
            val sm = ReelsStateMachine()
            val r1 = organicReel("creator_a", "Comedy skit #comedy")
            var count = 0
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            for (cycle in 1..10) {
                val base = 2_000L + cycle * 1_000L
                if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, base, rootNode = commentSheetNode())).isNewReelTransition) count++
                // Typing replaces hint "Add a comment..." with "Haha nice!" -> must STILL stay INSTAGRAM_COMMENTS!
                val typed = sm.onSignal(
                    AccessibilitySignal(
                        packageName = "com.instagram.android",
                        eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                        timestampMs = base + 200L,
                        windowClassName = "android.inputmethodservice.SoftInputWindow",
                        rootNode = commentSheetNode(composerText = "Haha nice!")
                    )
                )
                assertThat(typed.isNewReelTransition).isFalse()
                assertThat(typed.state).isEqualTo(TrackingState.REELS_INTERRUPTED)
                // Close comments & keyboard
                if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, base + 500L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            }
            assertThat(count).isEqualTo(1)
        }

        // Case 4: Open Reel -> Comments -> Profile -> Return (even with identity temporarily null on 1st return frame) = 1
        run {
            val sm = ReelsStateMachine()
            val r1 = organicReel("creator_a", "Alpha caption")
            var count = 0
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = commentSheetNode())).isNewReelTransition) count++
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 4_000L, rootNode = profileNode("other_user"))).isNewReelTransition) count++
            // First return frame without caption/creator populated yet -> STILL restores Reel 1 without counting!
            val partialReturn = sm.onSignal(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                    timestampMs = 10_000L,
                    rootNode = AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager")
                )
            )
            assertThat(partialReturn.isNewReelTransition).isFalse()
            if (partialReturn.isNewReelTransition) count++
            // Full metadata settles -> still 1
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 10_300L, toIndex = 0, rootNode = r1)).isNewReelTransition) count++
            // Now swipe to Reel 2 -> becomes 2
            val r2 = organicReel("creator_b", "Second Reel")
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 12_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 0, toIndex = 1, rootNode = r2)).isNewReelTransition) count++
            assertThat(count).isEqualTo(2)
        }

        // Case 5: MetadataExtractor must never extract comment contents
        val metaDuringOverlap = MetadataExtractor.extract(commentSheetNode(composerText = "My private typed draft"))
        assertThat(metaDuringOverlap.caption).isNull()
        assertThat(metaDuringOverlap.creatorUsername).isEqualTo("creator_a")
        assertThat(metaDuringOverlap.accessibleDescriptions.joinToString(" ")).doesNotContain("Private user comment text")
    }

    @Test
    fun `p0 interactions, share sheet, caption expansion, Reel A-B-A, and 20 Reels match Section 19 matrix`() {
        val sm = ReelsStateMachine()
        val reelA = organicReel("creator_a", "Short caption... more")
        val reelAExpanded = organicReel("creator_a", "Short caption extended full details for testing #fitness", extraChildren = listOf(AccessibilityNodeSnapshot(text = "See less")))
        val reelB = organicReel("creator_b", "Reel B funny clip")
        var organicCount = 0

        // Open Reel A -> 1
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = reelA)).isNewReelTransition) organicCount++
        // Share sheet open/close -> stays 1
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = shareSheetNode())).isNewReelTransition) organicCount++
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_500L, toIndex = 0, rootNode = reelA)).isNewReelTransition) organicCount++
        // Expand & scroll caption (`clips_caption_component`) & collapse -> stays 1
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 3_000L, sourceViewId = "com.instagram.android:id/clips_caption_component", rootNode = reelAExpanded)).isNewReelTransition) organicCount++
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 3_500L, rootNode = reelA)).isNewReelTransition) organicCount++
        // Like, save, buffering, stationary 60s, partial swipe cancel -> stays 1
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_CLICKED, 4_000L, sourceViewId = "com.instagram.android:id/like_button", rootNode = reelA)).isNewReelTransition) organicCount++
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 10_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 0, toIndex = 0, rootNode = reelA)).isNewReelTransition) organicCount++
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 70_000L, rootNode = reelA)).isNewReelTransition) organicCount++
        assertThat(organicCount).isEqualTo(1)

        // Swipe Reel A -> Reel B -> 2
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 72_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 0, toIndex = 1, rootNode = reelB)).isNewReelTransition) organicCount++
        assertThat(organicCount).isEqualTo(2)

        // Swipe back up Reel B -> Reel A -> 3 (counts appearances, not unique deduplication!)
        if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 74_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 1, toIndex = 0, rootNode = reelA)).isNewReelTransition) organicCount++
        assertThat(organicCount).isEqualTo(3)

        // Remaining 17 organic Reels -> total 20
        for (i in 4..20) {
            val r = organicReel("creator_$i", "Reel caption $i")
            if (sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 75_000L + i * 500L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = i - 1, toIndex = i, rootNode = r)).isNewReelTransition) organicCount++
        }
        assertThat(organicCount).isEqualTo(20)
    }

    @Test
    fun `p0 advertisement detection separates inserted ads from organic promos and paid partnerships`() {
        // Section 13 Ex 7: "Shop our new winter collection" + Instagram Sponsored badge -> SPONSORED_AD
        val adNode = sponsoredAdReel(caption = "Shop our new winter collection #fashion", ctaText = "Shop now", includeSponsoredBadge = true)
        val adClass = SponsoredContentDetector.classify(adNode, InstagramScreen.INSTAGRAM_REELS)
        assertThat(adClass.contentType).isEqualTo(ContentType.SPONSORED_AD)

        // Section 13 Ex 8: "My favourite winter outfits" + Paid partnership (no Sponsored badge) -> ORGANIC_REEL + FASHION
        val paidPartnershipNode = organicReel(
            creator = "fashion_creator",
            caption = "My favourite winter outfits #fashion #ootd",
            extraChildren = listOf(AccessibilityNodeSnapshot(text = "Paid partnership with StyleCo"))
        )
        val ppClass = SponsoredContentDetector.classify(paidPartnershipNode, InstagramScreen.INSTAGRAM_REELS)
        assertThat(ppClass.contentType).isEqualTo(ContentType.ORGANIC_REEL)
        assertThat(GenreClassifier.classifyDetailed(MetadataExtractor.extract(paidPartnershipNode)).primaryCategory)
            .isEqualTo(GenreCategory.FASHION)

        // Generic promotional creator Reel without Sponsored badge ("shop now" only inside caption) -> ORGANIC_REEL
        val organicPromo = organicReel("shop_creator", "Use code SAVE20 to shop now on our website #fashion")
        assertThat(SponsoredContentDetector.classify(organicPromo, InstagramScreen.INSTAGRAM_REELS).contentType)
            .isEqualTo(ContentType.ORGANIC_REEL)
    }

    @Test
    fun `end to end coordinator, delayed ad reconciliation, Room persistence, and Wrapped exclusion work atomically`() = runTest {
        val prefs = TrackingPreferences(context)
        prefs.setTrackingEnabled(true)
        val coordinator = TrackingCoordinator(
            context = context,
            database = db,
            preferences = prefs,
            profileDao = db.instagramProfileDao(),
            sessionDao = db.trackingSessionDao(),
            reelDao = db.recognizedReelDao(),
            appearanceDao = db.reelAppearanceDao(),
            dailyStatDao = db.dailyStatDao(),
            consentDao = db.consentRecordDao(),
            accessibilityLogDao = db.accessibilityLogDao()
        )
        coordinator.startTracking()
        coordinator.liveStatus.first { it.trackingEnabled && !it.isPaused }

        // 1. Open Organic Reel 1 (Fitness)
        val r1 = organicReel("coach_max", "Best exercises for bigger biceps #gym #workout")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 10_000L, toIndex = 0, rootNode = r1)
        )
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(1)
        assertThat(coordinator.liveStatus.value.todaySponsoredCount).isEqualTo(0)

        // 2. Open comments + scroll comments + close -> count stays 1!
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 12_000L, rootNode = commentSheetNode())
        )
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 13_000L, sourceViewId = "com.instagram.android:id/comment_list", fromIndex = 0, toIndex = 12, rootNode = commentSheetNode())
        )
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 14_000L, toIndex = 0, rootNode = r1)
        )
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(1)

        // 3. Swipe to an ad whose "Sponsored" label is DELAYED by 300ms (initial frame has no Sponsored badge)
        val delayedAdInitial = organicReel("winter_ads", "Shop our new winter collection #fashion")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 16_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 0, toIndex = 1, rootNode = delayedAdInitial)
        )
        // Temporarily increments to 2 until Sponsored badge appears
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(2)

        // 300ms later: delayed "Sponsored" badge renders -> atomically reconciles back to 1 organic & +1 sponsored!
        val delayedAdRevealed = sponsoredAdReel("winter_ads", "Shop our new winter collection #fashion", includeSponsoredBadge = true)
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 16_300L, rootNode = delayedAdRevealed)
        )
        // Repeat identical 2048 update to prove reconciliation is 100% idempotent (never double-decrements!)
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 16_600L, rootNode = delayedAdRevealed)
        )
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(1)
        assertThat(coordinator.liveStatus.value.todaySponsoredCount).isEqualTo(1)

        // 4. Swipe to immediate Sponsored Ad #2 (stays stationary) -> organic stays 1, sponsored becomes 2!
        val ad2 = sponsoredAdReel("brand_two", "Download our game app #gaming", ctaText = "Install now")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 20_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 1, toIndex = 2, rootNode = ad2)
        )
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(1)
        assertThat(coordinator.liveStatus.value.todaySponsoredCount).isEqualTo(2)

        // 5. Swipe to Organic Reel 2 (Comedy) -> organic becomes 2! Ad identity must not leak!
        val r2 = organicReel("comic_rahul", "When your friend says he's five minutes away #memes")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 25_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", fromIndex = 2, toIndex = 3, rootNode = r2)
        )
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(2)
        assertThat(coordinator.liveStatus.value.currentContentType).isEqualTo(ContentType.ORGANIC_REEL)

        // 6. Leave Instagram -> finalizes Reel 2 cleanly
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android.launcher", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 30_000L)
        )

        val todayStat = db.dailyStatDao().getByScopeKey(DailyStatEntity.scopeKey(null, LocalDate.now().toString()))!!
        assertThat(todayStat.totalTransitions).isEqualTo(2)
        assertThat(todayStat.sponsoredCount).isEqualTo(2)
        assertThat(todayStat.sponsoredDurationMs).isEqualTo(9_000L) // 4s ad1 + 5s ad2

        // DAO queries and Wrapped recap MUST exclude ads from organic categories, creators, and counts
        val topCreators = db.recognizedReelDao().observeTopCreators().first()
        assertThat(topCreators.map { it.name }).doesNotContain("winter_ads")
        assertThat(topCreators.map { it.name }).doesNotContain("brand_two")

        val allReels = db.recognizedReelDao().observeAllReels().first()
        val allDays = db.dailyStatDao().observeRecentDays().first()
        val recap = WrappedAnalyticsEngine.buildRecap(allReels, emptyList(), allDays, ZoneOffset.UTC)
        assertThat(recap.totalTransitions).isEqualTo(2)
        assertThat(recap.sponsoredAppearancesCount).isEqualTo(2)
        assertThat(recap.topCategoriesBreakdown.map { it.categoryKey }).doesNotContain("FASHION")
        assertThat(recap.topCategoriesBreakdown.map { it.categoryKey }).doesNotContain("GAMING")
    }

    @Test
    fun `migration 5 to 6 preserves legacy organic records cleanly`() {
        val dbName = "migration_5_6_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS instagram_profiles (id TEXT NOT NULL PRIMARY KEY, userId TEXT, username TEXT NOT NULL, displayName TEXT NOT NULL, avatarColourHex TEXT NOT NULL, identificationMethod TEXT NOT NULL, igAccountId TEXT, oauthProvider TEXT, oauthConnectedAtMs INTEGER, isPreferred INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, lastConfirmedAtMs INTEGER, archivedAtMs INTEGER)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS tracking_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, profileId TEXT, attributionStatus TEXT NOT NULL, dataQualityFlag TEXT NOT NULL, startedAtMs INTEGER NOT NULL, endedAtMs INTEGER, reelCount INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS recognized_reels (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, profileId TEXT, dataQualityFlag TEXT NOT NULL, contentFingerprint TEXT NOT NULL, officialReelId TEXT, officialReelUrl TEXT, creatorUsername TEXT, captionSnippet TEXT, hashtagsCsv TEXT NOT NULL, audioLabel TEXT, isOriginalAudio INTEGER NOT NULL, detectedLanguage TEXT NOT NULL, primaryGenre TEXT NOT NULL, secondaryGenresCsv TEXT NOT NULL, detectionConfidence REAL NOT NULL, matchClassification TEXT NOT NULL, metadataCoverage REAL NOT NULL, classifierVersion TEXT NOT NULL, classificationSource TEXT NOT NULL, userCorrected INTEGER NOT NULL, appearanceCount INTEGER NOT NULL, totalVisibleDurationMs INTEGER NOT NULL, firstSeenMs INTEGER NOT NULL, lastSeenMs INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS reel_appearances (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId INTEGER NOT NULL, recognizedReelId INTEGER NOT NULL, profileId TEXT, appearedAtMs INTEGER NOT NULL, visibleDurationMs INTEGER NOT NULL, matchClassification TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS daily_stats (scopeKey TEXT NOT NULL PRIMARY KEY, profileId TEXT, dateIso TEXT NOT NULL, totalTransitions INTEGER NOT NULL, recognizedVideos INTEGER NOT NULL, repeatedAppearances INTEGER NOT NULL, totalDurationMs INTEGER NOT NULL, trackingGapsCount INTEGER NOT NULL, dataQualityFlag TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS consent_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, permissionType TEXT NOT NULL, granted INTEGER NOT NULL, timestampMs INTEGER NOT NULL, disclosureVersion TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS accessibility_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestampMs INTEGER NOT NULL, eventType INTEGER NOT NULL, stateAfter TEXT NOT NULL, summary TEXT NOT NULL)")
                        db.execSQL("INSERT INTO daily_stats VALUES ('UNASSIGNED|2026-12-09', NULL, '2026-12-09', 42, 30, 5, 420000, 0, 'VERIFIED_LIVE')")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val upgraded = Room.databaseBuilder(context, ReelWrappedDatabase::class.java, dbName)
            .addMigrations(ReelWrappedDatabase.MIGRATION_5_6, ReelWrappedDatabase.MIGRATION_6_7)
            .build()
        try {
            runTest {
                val stat = upgraded.dailyStatDao().getByScopeKey("UNASSIGNED|2026-12-09")
                assertThat(stat?.totalTransitions).isEqualTo(42)
                assertThat(stat?.sponsoredCount).isEqualTo(0)
            }
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `rapid scrolling never freezes counting even on recycled ViewPager with delayed 2048 metadata`() {
        val sm = ReelsStateMachine()
        val r1 = organicReel("creator_1", "First rapid reel #comedy")
        val r2 = organicReel("creator_2", "Second rapid reel #gaming")
        val r3 = organicReel("creator_3", "Third rapid reel #fitness")
        val r4 = organicReel("creator_4", "Fourth rapid reel #travel")

        // Enter Reel 1
        assertThat(sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, rootNode = r1)).isNewReelTransition).isTrue()

        // Rapid scroll bursts ~280ms apart where pager reports recycled fromIndex=0, toIndex=0
        val s2 = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_VIEW_SCROLLED,
                1_300L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0,
                toIndex = 0,
                scrollDeltaY = 1200,
                rootNode = r2
            )
        )
        assertThat(s2.isNewReelTransition).isTrue()

        // Swipe 3 fires only 290ms later while old r2 metadata is briefly stale, followed 90ms later by r3 metadata
        val s3Hold = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_VIEW_SCROLLED,
                1_590L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0,
                toIndex = 0,
                scrollDeltaY = 1150,
                rootNode = r2
            )
        )
        assertThat(s3Hold.isNewReelTransition).isFalse()
        val s3Delayed = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                1_680L,
                rootNode = r3
            )
        )
        assertThat(s3Delayed.isNewReelTransition).isTrue()

        // Swipe 4 at +260ms with vertical index advance counts cleanly
        val s4 = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_VIEW_SCROLLED,
                1_940L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0,
                toIndex = 1,
                scrollDeltaY = 1100,
                rootNode = r4
            )
        )
        assertThat(s4.isNewReelTransition).isTrue()
    }

    @Test
    fun `home feed launched Reels count cleanly while normal Home Feed posts remain rejected`() {
        val sm = ReelsStateMachine()
        val feedRoot = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/feed_tab", isSelected = true),
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/row_feed_photo"),
                AccessibilityNodeSnapshot(text = "Liked by someone and others")
            )
        )
        val feedRes = sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, rootNode = feedRoot))
        assertThat(feedRes.screen).isEqualTo(InstagramScreen.INSTAGRAM_HOME_FEED)
        assertThat(feedRes.isNewReelTransition).isFalse()

        // User taps a Reel from the Home feed: Clips viewer opens WITHOUT clips_tab selected (even with feed_tab in background!)
        val homeLaunchedReel = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/feed_tab", isSelected = true),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_item_overlay_component",
                    isFullScreenBounds = true,
                    children = listOf(
                        AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "home_creator"),
                        AccessibilityNodeSnapshot(contentDescription = "Like"),
                        AccessibilityNodeSnapshot(contentDescription = "Comment"),
                        AccessibilityNodeSnapshot(contentDescription = "Share")
                    )
                )
            )
        )
        val reelRes = sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_200L, rootNode = homeLaunchedReel))
        assertThat(reelRes.screen).isEqualTo(InstagramScreen.INSTAGRAM_REELS)
        assertThat(reelRes.isNewReelTransition).isTrue()
    }

    @Test
    fun `closing comments on first Reel ignores index -1 to 0 settle scroll and combined TalkBack Sponsored label classifies as ad`() {
        val sm = ReelsStateMachine()
        val r1 = organicReel("first_creator", "Opening Reel #comedy")
        assertThat(sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, rootNode = r1)).confirmedAppearanceId).isEqualTo(1L)

        // Open & scroll comments while lastPagerIndex is still -1
        sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = commentSheetNode()))
        sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 2_400L, sourceViewId = "com.instagram.android:id/comment_list", rootNode = commentSheetNode()))

        // Close comments, followed 150ms later by pager settle EVENT_VIEW_SCROLLED toIndex=0 -> MUST NOT increment!
        assertThat(sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 3_000L, rootNode = r1)).isNewReelTransition).isFalse()
        val settleScroll = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_VIEW_SCROLLED,
                3_150L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0,
                toIndex = 0,
                rootNode = r1
            )
        )
        assertThat(settleScroll.isNewReelTransition).isFalse()
        assertThat(sm.confirmedAppearanceId).isEqualTo(1L)

        // Combined TalkBack contentDescription "Acme Store · Sponsored" must classify immediately as SPONSORED_AD
        val talkbackAdRoot = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager", isFullScreenBounds = true),
                AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "acme_store", contentDescription = "acme_store · Sponsored")
            )
        )
        val eval = SponsoredContentDetector.classify(talkbackAdRoot, InstagramScreen.INSTAGRAM_REELS)
        assertThat(eval.contentType).isEqualTo(ContentType.SPONSORED_AD)
    }
}
