package com.reelwrapped.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.DataExportHelper
import com.reelwrapped.app.analytics.WrappedAnalyticsEngine
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelAppearanceEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.domain.model.ContentType
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.ml.GenreClassifier
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.ReelsSignatureConfig
import com.reelwrapped.app.tracking.SponsoredContentDetector
import com.reelwrapped.app.tracking.TrackingCoordinator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TrackingIntegrityAndClassificationTest {

    private lateinit var context: Context
    private lateinit var db: ReelWrappedDatabase

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, ReelWrappedDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun makeCoordinator(prefs: TrackingPreferences = TrackingPreferences(context)): TrackingCoordinator {
        return TrackingCoordinator(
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
    }

    private fun reelTree(
        creator: String?,
        caption: String?,
        hashtags: String = "",
        audio: String? = "Original audio",
        extraChildren: List<AccessibilityNodeSnapshot> = emptyList()
    ): AccessibilityNodeSnapshot {
        val fullCap = listOfNotNull(caption, hashtags.takeIf { it.isNotBlank() }).joinToString(" ").ifBlank { null }
        val children = mutableListOf(
            AccessibilityNodeSnapshot(
                className = "androidx.viewpager2.widget.ViewPager2",
                viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
                isScrollable = true,
                isFullScreenBounds = true
            ),
            AccessibilityNodeSnapshot(contentDescription = "Like"),
            AccessibilityNodeSnapshot(contentDescription = "Comment"),
            AccessibilityNodeSnapshot(contentDescription = "Share"),
            AccessibilityNodeSnapshot(contentDescription = "Remix")
        )
        if (!creator.isNullOrBlank()) {
            children += AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_author_username",
                text = creator
            )
        }
        if (!fullCap.isNullOrBlank()) {
            children += AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                text = fullCap
            )
        }
        if (!audio.isNullOrBlank()) {
            children += AccessibilityNodeSnapshot(
                viewIdResourceName = "com.instagram.android:id/clips_music_label",
                text = audio,
                contentDescription = audio
            )
        }
        children.addAll(extraChildren)
        return AccessibilityNodeSnapshot(className = "android.widget.FrameLayout", children = children)
    }

    @Test
    fun `generation isolation blocks ViewPager2 residue carryover and handles missing metadata without inheritance`() = runTest {
        val prefs = TrackingPreferences(context).apply { setTrackingEnabled(true) }
        val coordinator = makeCoordinator(prefs)
        coordinator.startTracking()
        coordinator.liveStatus.first { it.trackingEnabled && !it.isPaused }

        var monoMs = 1_000L
        coordinator.monotonicClockProvider = { monoMs }

        // 1. Reel A: Food
        val reelA = reelTree("chef_aarav", "Creamy butter chicken recipe", "#food #biryani", "Calm Kitchen · Chill Beats")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 10_000L, toIndex = 0, rootNode = reelA)
        )

        // 2. Transition to Reel B while ViewPager2 STILL holds Reel A's stale caption/creator/hashtags on T=0 scroll frame
        monoMs += 3_000L
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal(
                "com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 13_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0, toIndex = 1,
                rootNode = reelA
            )
        )

        // 180ms later: Reel B settles with actual Kotlin coding metadata
        monoMs += 180L
        val reelB = reelTree("code_with_dev", "Kotlin StateFlow coroutines explained cleanly", "#kotlin #coding", "Original audio")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 13_180L, toIndex = 1, rootNode = reelB)
        )

        // 3. Transition to Reel C with completely missing caption & missing creator -> must remain empty/UNKNOWN!
        monoMs += 4_000L
        val reelEmpty = reelTree(creator = null, caption = null, audio = null)
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal(
                "com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 17_180L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 1, toIndex = 2,
                rootNode = reelEmpty
            )
        )

        // Leave Instagram to finalize Reel C
        monoMs += 2_000L
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android.launcher", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 19_180L)
        )

        val storedReels = db.recognizedReelDao().observeAllReels().first().sortedBy { it.firstSeenMs }
        assertThat(storedReels).hasSize(3)
        val b = storedReels[1]
        assertThat(b.creatorUsername).isEqualTo("code_with_dev")
        assertThat(b.hashtagsCsv).doesNotContain("#food")
        assertThat(b.hashtagsCsv).doesNotContain("#biryani")
        assertThat(b.captionSnippet).doesNotContain("butter chicken")
        assertThat(b.primaryGenre).isEqualTo("PROGRAMMING")

        val c = storedReels[2]
        assertThat(c.creatorUsername).isNull()
        assertThat(c.captionSnippet).isNull()
        assertThat(c.primaryGenre).isEqualTo("UNKNOWN")
        assertThat(coordinator.liveStatus.value.diagnostics.staleMetadataStrippedCount).isAtLeast(1)
    }

    @Test
    fun monotonicDurationAndClockSafety() = runTest {
        val prefs = TrackingPreferences(context).apply { setTrackingEnabled(true) }
        val coordinator = makeCoordinator(prefs)
        coordinator.startTracking()
        coordinator.liveStatus.first { it.trackingEnabled && !it.isPaused }

        var monoMs = 50_000L
        coordinator.monotonicClockProvider = { monoMs }

        // Enter Reel 1 at wall t=100_000
        val r1 = reelTree("comic_a", "Standup joke #comedy")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 100_000L, toIndex = 0, rootNode = r1)
        )

        // Watch actively for 4,000ms monotonic
        monoMs += 4_000L
        val commentsRoot = AccessibilityNodeSnapshot(
            className = "android.widget.FrameLayout",
            children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/comments_sheet", text = "Comments"))
        )
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 104_000L, rootNode = commentsRoot)
        )

        // Spend 6,000ms inside comments -> must NOT add to Reel exposure duration
        monoMs += 6_000L
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 110_000L, toIndex = 0, rootNode = r1)
        )

        // Watch 3,000ms more, even if wall clock jumped backwards! Total Reel 1 active exposure = 7,000ms
        monoMs += 3_000L
        val r2 = reelTree("fast_clip", "Quick sub-second clip #travel")
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal(
                "com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 90_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0, toIndex = 1,
                rootNode = r2
            )
        )

        // Rapid sub-second swipe on Reel 2 (450ms) -> preserved cleanly, not discarded!
        monoMs += 450L
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android.launcher", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 90_450L)
        )

        val appearances = db.reelAppearanceDao().getAllAppearances().sortedBy { it.transitionGenerationId }
        assertThat(appearances).hasSize(2)
        assertThat(appearances[0].monotonicDurationMs).isEqualTo(7_000L)
        assertThat(appearances[1].monotonicDurationMs).isEqualTo(450L)
    }

    @Test
    fun rapidScrollStress20to250Reconciles() = runTest {
        for (targetCount in listOf(20, 50, 100, 250)) {
            val freshDb = Room.inMemoryDatabaseBuilder(context, ReelWrappedDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                val prefs = TrackingPreferences(context).apply { setTrackingEnabled(true) }
                val coord = TrackingCoordinator(
                    context = context,
                    database = freshDb,
                    preferences = prefs,
                    profileDao = freshDb.instagramProfileDao(),
                    sessionDao = freshDb.trackingSessionDao(),
                    reelDao = freshDb.recognizedReelDao(),
                    appearanceDao = freshDb.reelAppearanceDao(),
                    dailyStatDao = freshDb.dailyStatDao(),
                    consentDao = freshDb.consentRecordDao(),
                    accessibilityLogDao = freshDb.accessibilityLogDao()
                )
                coord.startTracking()
                coord.liveStatus.first { it.trackingEnabled && !it.isPaused }

                var mono = 1_000L
                coord.monotonicClockProvider = { mono }
                var t = 1_000L

                // First Reel (#1)
                coord.processSignalSynchronouslyForTest(
                    AccessibilitySignal(
                        "com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, t,
                        toIndex = 0,
                        rootNode = reelTree("creator_0", "Comedy clip #comedy 0")
                    )
                )

                // Subsequent (targetCount - 1) rapid swipes + bounce noise + 2048 bursts
                for (i in 1 until targetCount) {
                    mono += 320L
                    t += 320L
                    // Inject occasional partial bounce deceleration on same from==to index -> must be +0!
                    if (i % 7 == 0) {
                        coord.processSignalSynchronouslyForTest(
                            AccessibilitySignal(
                                "com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, t - 20L,
                                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                                fromIndex = i - 1, toIndex = i - 1, scrollDeltaY = 120,
                                rootNode = reelTree("creator_${i - 1}", "Comedy clip #comedy ${i - 1}")
                            )
                        )
                    }
                    // Repeat Reel A fingerprint every 25th item to verify A -> B -> A repeat attribution!
                    val isRepeatA = (i == 2 && targetCount >= 20)
                    val creator = if (isRepeatA) "creator_0" else "creator_$i"
                    val cap = if (isRepeatA) "Comedy clip #comedy 0" else "Reel story number $i #fitness #workout"
                    coord.processSignalSynchronouslyForTest(
                        AccessibilitySignal(
                            "com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, t,
                            sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                            fromIndex = i - 1, toIndex = i, scrollDeltaY = 800,
                            rootNode = reelTree(creator, cap)
                        )
                    )
                }

                mono += 500L
                t += 500L
                coord.processSignalSynchronouslyForTest(
                    AccessibilitySignal("com.instagram.android.launcher", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, t)
                )

                val allApps = freshDb.reelAppearanceDao().getAllAppearances()
                val allReels = freshDb.recognizedReelDao().observeAllReels().first()
                val days = freshDb.dailyStatDao().observeRecentDays().first()
                val dailySum = days.sumOf { it.totalTransitions }
                val reelAppearanceSum = allReels.sumOf { it.appearanceCount }

                assertThat(coord.liveStatus.value.todayReelsCount).isEqualTo(targetCount)
                assertThat(allApps).hasSize(targetCount)
                assertThat(allApps.all { it.isFinalized }).isTrue()
                assertThat(dailySum).isEqualTo(targetCount)
                assertThat(reelAppearanceSum).isEqualTo(targetCount)

                // Verify JSON export reconciles 100% with DB & Dashboard
                val recap = WrappedAnalyticsEngine.buildRecap(allReels, emptyList(), days, ZoneOffset.UTC)
                val exported = DataExportHelper.buildExportJson(allReels, recap, "Combined", allApps)
                assertThat(exported.getInt("confirmedOrganicAppearances")).isEqualTo(targetCount)
                assertThat(exported.getInt("totalTransitions")).isEqualTo(targetCount)
                assertThat(exported.getJSONArray("appearances").length()).isEqualTo(targetCount)
            } finally {
                freshDb.close()
            }
        }
    }

    @Test
    fun `ambiguity traps, background audio guard, organic promos, and Scroll DNA honesty pass strictly`() {
        // 1. Flirting with figurative animal words -> NEVER Animals
        val flirtRes = GenreClassifier.classifyDetailed(
            ReelMetadataSnapshot(caption = "Looking like a fox tonight with puppy eyes, you're a beast!", hashtags = listOf("#flirt", "#crush"))
        )
        assertThat(flirtRes.primaryCategory).isNotEqualTo(GenreCategory.ANIMALS)

        // 2. Comedy with gym reference -> Comedy, NOT Fitness
        val gymComedyRes = GenreClassifier.classifyDetailed(
            ReelMetadataSnapshot(caption = "When your bro at the gym spends 40 mins flexing in the mirror 😂", hashtags = listOf("#comedy", "#funny"))
        )
        assertThat(gymComedyRes.primaryCategory).isEqualTo(GenreCategory.COMEDY)

        // 3. Background trending audio alone -> NEVER Music
        val bgMusicRes = GenreClassifier.classifyDetailed(
            ReelMetadataSnapshot(caption = null, audioTitle = "Kesariya · Song", audioArtist = "Arijit Singh")
        )
        assertThat(bgMusicRes.primaryCategory).isEqualTo(GenreCategory.UNKNOWN)

        // 4. AI-generated comedy -> Comedy/Memes, NOT Artificial Intelligence
        val aiComedyRes = GenreClassifier.classifyDetailed(
            ReelMetadataSnapshot(caption = "When AI imagines your desi mom arguing over tiffin 😂", hashtags = listOf("#comedy", "#ai", "#funny"))
        )
        assertThat(aiComedyRes.primaryCategory).isAnyOf(GenreCategory.COMEDY, GenreCategory.MEMES)

        // 5. Organic Spotify/Lenskart sponsor/review -> ORGANIC_REEL, NOT SPONSORED_AD
        val promoRoot = reelTree(
            creator = "tech_creator",
            caption = "Sponsored by Lenskart glasses review while streaming on Spotify",
            audio = "Original audio"
        )
        assertThat(SponsoredContentDetector.classify(promoRoot, com.reelwrapped.app.tracking.InstagramScreen.INSTAGRAM_REELS, ReelsSignatureConfig()).contentType)
            .isEqualTo(ContentType.ORGANIC_REEL)

        // 6. Scroll DNA Honesty: 100 Reels with only 15% classified -> "Your Scroll DNA is still taking shape."
        val stats = listOf(DailyStatEntity("COMBINED|2026-12-14", null, "2026-12-14", totalTransitions = 100, totalDurationMs = 3_600_000L))
        val reels = (1..15).map { idx ->
            RecognizedReelEntity(id = idx.toLong(), contentFingerprint = "k_$idx", primaryGenre = "COMEDY", appearanceCount = 1, totalVisibleDurationMs = 30_000L, firstSeenMs = 1000L, lastSeenMs = 2000L)
        } + (16..100).map { idx ->
            RecognizedReelEntity(id = idx.toLong(), contentFingerprint = "u_$idx", primaryGenre = "UNKNOWN", appearanceCount = 1, totalVisibleDurationMs = 30_000L, firstSeenMs = 1000L, lastSeenMs = 2000L)
        }
        val sparseDnaRecap = WrappedAnalyticsEngine.buildRecap(reels, emptyList(), stats, ZoneOffset.UTC)
        assertThat(sparseDnaRecap.reelPersonality).isEqualTo("Your Scroll DNA is still taking shape.")
        assertThat(sparseDnaRecap.eraTitle).isNull()
        assertThat(sparseDnaRecap.coverage.genreCoveragePercent).isEqualTo(15)
    }

    @Test
    fun idempotentUuidAndMigration5to7() = runTest {
        val id1 = db.reelAppearanceDao().insertIdempotent(
            ReelAppearanceEntity(
                sessionId = 1L, recognizedReelId = 1L, appearedAtMs = 1000L, visibleDurationMs = 5000L,
                matchClassification = "NEWLY_DETECTED", appearanceUuid = "fixed-uuid-123",
                transitionGenerationId = 1L, monotonicDurationMs = 5000L, dateIso = "2026-12-14", isFinalized = true
            )
        )
        val id2 = db.reelAppearanceDao().insertIdempotent(
            ReelAppearanceEntity(
                sessionId = 1L, recognizedReelId = 1L, appearedAtMs = 1000L, visibleDurationMs = 5000L,
                matchClassification = "NEWLY_DETECTED", appearanceUuid = "fixed-uuid-123",
                transitionGenerationId = 1L, monotonicDurationMs = 5000L, dateIso = "2026-12-14", isFinalized = true
            )
        )
        assertThat(id1).isGreaterThan(0L)
        assertThat(id2).isEqualTo(-1L)
        assertThat(db.reelAppearanceDao().getAllAppearances()).hasSize(1)

        val dbName = "migration_6_7_integrity.db"
        context.deleteDatabase(dbName)
        File(context.filesDir, "backups/${dbName}_pre_v7.bak").delete()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS instagram_profiles (id TEXT NOT NULL PRIMARY KEY, userId TEXT, username TEXT NOT NULL, displayName TEXT NOT NULL, avatarColourHex TEXT NOT NULL, identificationMethod TEXT NOT NULL, igAccountId TEXT, oauthProvider TEXT, oauthConnectedAtMs INTEGER, isPreferred INTEGER NOT NULL, createdAtMs INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, lastConfirmedAtMs INTEGER, archivedAtMs INTEGER)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS tracking_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, profileId TEXT, attributionStatus TEXT NOT NULL, dataQualityFlag TEXT NOT NULL, startedAtMs INTEGER NOT NULL, endedAtMs INTEGER, reelCount INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS recognized_reels (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, profileId TEXT, dataQualityFlag TEXT NOT NULL, contentFingerprint TEXT NOT NULL, officialReelId TEXT, officialReelUrl TEXT, creatorUsername TEXT, captionSnippet TEXT, hashtagsCsv TEXT NOT NULL, audioLabel TEXT, isOriginalAudio INTEGER NOT NULL, detectedLanguage TEXT NOT NULL, primaryGenre TEXT NOT NULL, secondaryGenresCsv TEXT NOT NULL, detectionConfidence REAL NOT NULL, matchClassification TEXT NOT NULL, metadataCoverage REAL NOT NULL, classifierVersion TEXT NOT NULL, classificationSource TEXT NOT NULL, userCorrected INTEGER NOT NULL, contentType TEXT NOT NULL, adEvidenceCsv TEXT NOT NULL, isAdUncertain INTEGER NOT NULL, appearanceCount INTEGER NOT NULL, totalVisibleDurationMs INTEGER NOT NULL, firstSeenMs INTEGER NOT NULL, lastSeenMs INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS reel_appearances (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId INTEGER NOT NULL, recognizedReelId INTEGER NOT NULL, profileId TEXT, appearedAtMs INTEGER NOT NULL, visibleDurationMs INTEGER NOT NULL, matchClassification TEXT NOT NULL, contentType TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS daily_stats (scopeKey TEXT NOT NULL PRIMARY KEY, profileId TEXT, dateIso TEXT NOT NULL, totalTransitions INTEGER NOT NULL, recognizedVideos INTEGER NOT NULL, repeatedAppearances INTEGER NOT NULL, totalDurationMs INTEGER NOT NULL, trackingGapsCount INTEGER NOT NULL, sponsoredCount INTEGER NOT NULL, sponsoredDurationMs INTEGER NOT NULL, unclassifiedDurationMs INTEGER NOT NULL, dataQualityFlag TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS consent_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, permissionType TEXT NOT NULL, granted INTEGER NOT NULL, timestampMs INTEGER NOT NULL, disclosureVersion TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS accessibility_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestampMs INTEGER NOT NULL, eventType INTEGER NOT NULL, stateAfter TEXT NOT NULL, summary TEXT NOT NULL)")
                        db.execSQL("INSERT INTO recognized_reels (profileId, dataQualityFlag, contentFingerprint, hashtagsCsv, isOriginalAudio, detectedLanguage, primaryGenre, secondaryGenresCsv, detectionConfidence, matchClassification, metadataCoverage, classifierVersion, classificationSource, userCorrected, contentType, adEvidenceCsv, isAdUncertain, appearanceCount, totalVisibleDurationMs, firstSeenMs, lastSeenMs) VALUES (NULL, 'VERIFIED_LIVE', 'legacy549', '#comedy', 0, 'en', 'COMEDY', '', 0.8, 'NEWLY_DETECTED', 0.6, '2.0-hybrid', 'KEYWORD', 0, 'ORGANIC_REEL', '', 0, 1, 5000, 1000, 6000)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        val backupCreated = ReelWrappedDatabase.createBackupBeforeUpgradeIfNeeded(context, dbName)
        val upgraded = Room.databaseBuilder(context, ReelWrappedDatabase::class.java, dbName)
            .addMigrations(*ReelWrappedDatabase.ALL_MIGRATIONS)
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.TRUNCATE)
            .allowMainThreadQueries()
            .build()
        try {
            assertThat(backupCreated?.exists()).isTrue()
            val preserved = upgraded.recognizedReelDao().observeAllReels().first()
            assertThat(preserved).hasSize(1)
            assertThat(preserved.first().metadataCompleteness).isEqualTo("LEGACY_UNSCORED")
            assertThat(preserved.first().contentFingerprint).isEqualTo("legacy549")
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
            File(context.filesDir, "backups/${dbName}_pre_v7.bak").delete()
        }
    }

    @Test
    fun `single swipe with ViewPager2 fling settle and delayed metadata counts once not +2`() = runTest {
        val prefs = TrackingPreferences(context).apply { setTrackingEnabled(true) }
        val coordinator = makeCoordinator(prefs)
        coordinator.startTracking()
        coordinator.liveStatus.first { it.trackingEnabled && !it.isPaused }

        var monoMs = 1_000L
        coordinator.monotonicClockProvider = { monoMs }

        val reels = (0..5).map { idx ->
            reelTree(
                creator = "creator_$idx",
                caption = "Real reel #$idx #comedy",
                hashtags = "#funny",
                audio = "Audio Track $idx"
            )
        }

        // Initial Reel 0
        coordinator.processSignalSynchronouslyForTest(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 10_000L, toIndex = 0, rootNode = reels[0])
        )
        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(1)

        var ts = 10_000L
        for (i in 1..5) {
            // t=0 of swipe: ViewPager2 changes index while outgoing Reel (i-1) is still bound
            ts += 2_000L
            monoMs += 2_000L
            coordinator.processSignalSynchronouslyForTest(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                    timestampMs = ts,
                    sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                    fromIndex = i - 1,
                    toIndex = i,
                    rootNode = reels[i - 1]
                )
            )

            // Trailing fling deceleration events (from=i, to=i) that previously armed lastClipsScrollAttemptAtMs
            for (delta in listOf(60L, 140L, 240L)) {
                coordinator.processSignalSynchronouslyForTest(
                    AccessibilitySignal(
                        packageName = "com.instagram.android",
                        eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                        timestampMs = ts + delta,
                        sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                        fromIndex = i,
                        toIndex = i,
                        rootNode = reels[i - 1]
                    )
                )
            }

            // 320ms after swipe (> minRapidSwipeIntervalMs): Instagram finishes binding new Reel i metadata
            ts += 320L
            monoMs += 320L
            coordinator.processSignalSynchronouslyForTest(
                AccessibilitySignal(
                    packageName = "com.instagram.android",
                    eventType = AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED,
                    timestampMs = ts,
                    toIndex = i,
                    rootNode = reels[i]
                )
            )
            assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(i + 1)
        }

        assertThat(coordinator.liveStatus.value.todayReelsCount).isEqualTo(6)
    }

    @Test
    fun `delayed ViewPager2 index catchup after metadata promotion does not double count`() {
        val sm = com.reelwrapped.app.tracking.ReelsStateMachine()
        val r0 = reelTree("creator_a", "First video #tech")
        val r1 = reelTree("creator_b", "Second video #gaming")

        assertThat(
            sm.onSignal(
                AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = r0)
            ).isNewReelTransition
        ).isTrue()

        // Recycled/drag start before ViewPager updates toIndex
        val dragStart = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 4_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0,
                toIndex = 0,
                rootNode = r0
            )
        )
        assertThat(dragStart.isNewReelTransition).isFalse()

        // Metadata swaps to r1 -> counts once (+1)
        val metaPromoted = sm.onSignal(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 4_280L, rootNode = r1)
        )
        assertThat(metaPromoted.isNewReelTransition).isTrue()

        // 80ms later ViewPager finishes snapping and reports toIndex = 1 with r1 still active -> MUST NOT count +2
        val delayedIndexSnap = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 4_360L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 0,
                toIndex = 1,
                rootNode = r1
            )
        )
        assertThat(delayedIndexSnap.isNewReelTransition).isFalse()
    }

    @Test
    fun `ReelsEventThrottle drops mid-scroll floods while keeping index transitions`() {
        com.reelwrapped.app.tracking.ReelsEventThrottle.reset()
        // New page index always passes immediately
        assertThat(
            com.reelwrapped.app.tracking.ReelsEventThrottle.shouldSkipHotEvent(
                trackingState = com.reelwrapped.app.tracking.TrackingState.REEL_ACTIVE,
                isPaused = false,
                uiInspectorEnabled = false,
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED,
                fromIndex = 0,
                toIndex = 1,
                nowMs = 1_000L
            )
        ).isFalse()

        // Same-index fling frames within 260ms are skipped without IPC
        assertThat(
            com.reelwrapped.app.tracking.ReelsEventThrottle.shouldSkipHotEvent(
                trackingState = com.reelwrapped.app.tracking.TrackingState.REEL_ACTIVE,
                isPaused = false,
                uiInspectorEnabled = false,
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED,
                fromIndex = 1,
                toIndex = 1,
                nowMs = 1_040L
            )
        ).isTrue()

        // Mid-animation content change within 85ms is skipped
        assertThat(
            com.reelwrapped.app.tracking.ReelsEventThrottle.shouldSkipHotEvent(
                trackingState = com.reelwrapped.app.tracking.TrackingState.REEL_ACTIVE,
                isPaused = false,
                uiInspectorEnabled = false,
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                fromIndex = -1,
                toIndex = -1,
                nowMs = 1_050L
            )
        ).isTrue()

        // Post-settle metadata load passes cleanly
        assertThat(
            com.reelwrapped.app.tracking.ReelsEventThrottle.shouldSkipHotEvent(
                trackingState = com.reelwrapped.app.tracking.TrackingState.REEL_ACTIVE,
                isPaused = false,
                uiInspectorEnabled = false,
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                fromIndex = -1,
                toIndex = -1,
                nowMs = 1_250L
            )
        ).isFalse()

        // Next page transition passes immediately even right after settle
        assertThat(
            com.reelwrapped.app.tracking.ReelsEventThrottle.shouldSkipHotEvent(
                trackingState = com.reelwrapped.app.tracking.TrackingState.REEL_ACTIVE,
                isPaused = false,
                uiInspectorEnabled = false,
                eventType = android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED,
                fromIndex = 1,
                toIndex = 2,
                nowMs = 1_270L
            )
        ).isFalse()
        com.reelwrapped.app.tracking.ReelsEventThrottle.reset()
    }
}
