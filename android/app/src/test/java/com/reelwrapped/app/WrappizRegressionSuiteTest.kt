package com.reelwrapped.app

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import androidx.work.ListenableWorker
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.ImportPreviewSummary
import com.reelwrapped.app.analytics.ImportedReelCandidate
import com.reelwrapped.app.analytics.InstagramExportImporter
import com.reelwrapped.app.auth.MetaUnifiedLoginManager
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelAppearanceEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.sync.CloudSyncWorker
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.AccountAttributionStateMachine
import com.reelwrapped.app.tracking.AccountAttributionStatus
import com.reelwrapped.app.tracking.ActiveInstagramAccountResolver
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.ReelsAccessibilityService
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.tracking.TrackingCoordinator
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.tracking.TrackingState
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WrappizRegressionSuiteTest {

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

    @Test
    fun `partial swipes, cancelled transitions, duplicate events, and comment interruptions do not double count`() {
        val sm = ReelsStateMachine()
        val reelA = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_author_username",
                    text = "creator_alpha"
                ),
                AccessibilityNodeSnapshot(
                    viewIdResourceName = "com.instagram.android:id/clips_caption_component",
                    children = listOf(AccessibilityNodeSnapshot(text = "Alpha video caption"))
                )
            )
        )

        val enter = sm.onSignal(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, rootNode = reelA)
        )
        assertThat(enter.isNewReelTransition).isTrue()

        // Partial / cancelled swipe while same metadata stays visible
        val partial = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 2_000L,
                sourceViewId = "com.instagram.android:id/clips_viewer_view_pager",
                fromIndex = 1,
                toIndex = 1,
                rootNode = reelA
            )
        )
        assertThat(partial.isNewReelTransition).isFalse()

        // Duplicate 2048 event with same Reel -> rejected
        val dup = sm.onSignal(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_CONTENT_CHANGED, 2_500L, rootNode = reelA)
        )
        assertThat(dup.isNewReelTransition).isFalse()

        // Comment interruption -> paused inside Reels, return to same Reel -> 0 extra
        val comments = sm.onSignal(
            AccessibilitySignal(
                "com.instagram.android",
                AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                3_000L,
                rootNode = AccessibilityNodeSnapshot(children = listOf(AccessibilityNodeSnapshot(text = "Add a comment...", isEditable = true)))
            )
        )
        assertThat(comments.state).isEqualTo(TrackingState.REELS_INTERRUPTED)
        assertThat(comments.isNewReelTransition).isFalse()

        val resumeSame = sm.onSignal(
            AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 4_000L, rootNode = reelA)
        )
        assertThat(resumeSame.isNewReelTransition).isFalse()
    }

    @Test
    fun `account switching, unassigned isolation, and atomic Room session reassignment preserve zero contamination`() = runTest {
        val profA = InstagramProfileEntity(
            id = "11111111-1111-4111-8111-111111111111",
            username = "acct_a",
            displayName = "Account A",
            createdAtMs = 1000L,
            updatedAtMs = 1000L
        )
        val profB = InstagramProfileEntity(
            id = "22222222-2222-4222-8222-222222222222",
            username = "acct_b",
            displayName = "Account B",
            createdAtMs = 1000L,
            updatedAtMs = 1000L
        )
        db.instagramProfileDao().insert(profA)
        db.instagramProfileDao().insert(profB)

        val dateIso = "2026-12-10"
        val sessUnassignedId = db.trackingSessionDao().insert(
            TrackingSessionEntity(profileId = null, attributionStatus = "UNASSIGNED", startedAtMs = 1_796_900_000_000L, endedAtMs = 1_796_900_060_000L, reelCount = 3)
        )
        val reelUnassignedId = db.recognizedReelDao().insert(
            RecognizedReelEntity(profileId = null, contentFingerprint = "fp_u", creatorUsername = "c_u", firstSeenMs = 1_796_900_000_000L, lastSeenMs = 1_796_900_010_000L)
        )
        db.reelAppearanceDao().insert(
            ReelAppearanceEntity(sessionId = sessUnassignedId, recognizedReelId = reelUnassignedId, profileId = null, appearedAtMs = 1_796_900_000_000L, visibleDurationMs = 10_000L, matchClassification = "NEWLY_DETECTED")
        )
        db.dailyStatDao().upsert(
            DailyStatEntity(scopeKey = DailyStatEntity.scopeKey(null, dateIso), profileId = null, dateIso = dateIso, totalTransitions = 3, totalDurationMs = 60_000L)
        )
        db.dailyStatDao().upsert(
            DailyStatEntity(scopeKey = DailyStatEntity.scopeKey(profB.id, dateIso), profileId = profB.id, dateIso = dateIso, totalTransitions = 5, totalDurationMs = 90_000L)
        )

        // Verify Account B and Unassigned are isolated
        assertThat(db.dailyStatDao().getByDateAndProfile(dateIso, profB.id)?.totalTransitions).isEqualTo(5)
        assertThat(db.dailyStatDao().getByDateAndProfile(dateIso, null)?.totalTransitions).isEqualTo(3)
        assertThat(db.recognizedReelDao().getRecentReelsForScope(profB.id)).isEmpty()

        // Atomic transaction reassigning Unassigned session to Account A
        db.withTransaction {
            db.trackingSessionDao().assignSessionToProfile(sessUnassignedId, profA.id, "MANUALLY_SELECTED")
            db.reelAppearanceDao().reassignSessionAppearances(sessUnassignedId, profA.id)
            val ids = db.reelAppearanceDao().getReelIdsForSession(sessUnassignedId)
            db.recognizedReelDao().reassignReelsByIds(ids, profA.id)
            db.dailyStatDao().upsert(DailyStatEntity(scopeKey = DailyStatEntity.scopeKey(null, dateIso), profileId = null, dateIso = dateIso, totalTransitions = 0, totalDurationMs = 0L))
            db.dailyStatDao().upsert(DailyStatEntity(scopeKey = DailyStatEntity.scopeKey(profA.id, dateIso), profileId = profA.id, dateIso = dateIso, totalTransitions = 3, totalDurationMs = 60_000L))
        }

        assertThat(db.dailyStatDao().getByDateAndProfile(dateIso, profA.id)?.totalTransitions).isEqualTo(3)
        assertThat(db.dailyStatDao().getByDateAndProfile(dateIso, profB.id)?.totalTransitions).isEqualTo(5)
        assertThat(db.dailyStatDao().getByDateAndProfile(dateIso, null)?.totalTransitions).isEqualTo(0)
        assertThat(db.recognizedReelDao().getRecentReelsForScope(profA.id)).hasSize(1)
        assertThat(db.recognizedReelDao().getRecentReelsForScope(null)).isEmpty()

        // Attribution machine opens switcher, then drops to IDENTITY_UNKNOWN / UNASSIGNED when closed unconfirmed
        val attr = AccountAttributionStateMachine()
        attr.onProfileSelectedManually(profA, 1000L)
        val openSwitcher = AccessibilityNodeSnapshot(
            children = listOf(
                AccessibilityNodeSnapshot(text = "Go to Accounts Center"),
                AccessibilityNodeSnapshot(text = "Add Instagram account")
            )
        )
        val switcherRes = ActiveInstagramAccountResolver.resolve(InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER, openSwitcher)
        attr.onResolutionResult(switcherRes, listOf(profA, profB), emptySet(), 1500L)
        val unconfirmed = attr.onSwitcherClosedWithoutConfirmation(2000L)
        assertThat(unconfirmed.newState.activeProfileId).isNull()
        assertThat(unconfirmed.newState.activeTrackingStatus).isEqualTo("UNASSIGNED")
        assertThat(unconfirmed.newState.status).isEqualTo(AccountAttributionStatus.IDENTITY_UNKNOWN)
    }

    @Test
    fun `overlay lifecycle hides on permission revocation and outside-Instagram foreground packages`() {
        val active = LiveTrackingStatus(
            trackingEnabled = true,
            floatingCounterEnabled = true,
            isPaused = false,
            counterMode = CounterMode.FLOATING_PILL,
            detectedScreen = InstagramScreen.INSTAGRAM_REELS,
            trackingState = TrackingState.REEL_ACTIVE
        )
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(active)).isTrue()

        // Permission revoked / tracking stopped -> immediate hide
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(active.copy(trackingEnabled = false))).isFalse()
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(active.copy(isPaused = true))).isFalse()
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(active.copy(detectedScreen = InstagramScreen.OUTSIDE_INSTAGRAM, trackingState = TrackingState.OUTSIDE_INSTAGRAM))).isFalse()

        // Package-filtered exit watchdog logic for GPay, IRCTC, Launcher, and null root
        assertThat(ReelsAccessibilityService.shouldHideOverlayForForegroundPackage("com.google.android.apps.nbu.paisa.user", "com.reelwrapped.app")).isTrue()
        assertThat(ReelsAccessibilityService.shouldHideOverlayForForegroundPackage("cris.org.in.prs.ima", "com.reelwrapped.app")).isTrue()
        assertThat(ReelsAccessibilityService.shouldHideOverlayForForegroundPackage(null, "com.reelwrapped.app")).isTrue()
        assertThat(ReelsAccessibilityService.shouldHideOverlayForForegroundPackage("com.instagram.android", "com.reelwrapped.app")).isFalse()
        assertThat(ReelsAccessibilityService.shouldHideOverlayForForegroundPackage("com.reelwrapped.app", "com.reelwrapped.app")).isFalse()
    }

    @Test
    fun `imported data deduplicates beyond 120 items and rejects ZIP traversal while skipping DMs`() = runTest {
        val items = (1..135).map { idx ->
            ImportedReelCandidate(
                creatorUsername = "creator_$idx",
                caption = "Imported reel caption number $idx",
                officialUrl = "https://www.instagram.com/reel/REEL_$idx/",
                timestampMs = 1_796_000_000_000L + idx * 120_000L,
                sourceKind = "LIKED_POSTS"
            )
        }
        val preview = ImportPreviewSummary("export.json", items, listOf("likes"), 0, "ok")
        val firstInsert = InstagramExportImporter.commitImport(preview, null, db.recognizedReelDao(), db.dailyStatDao())
        val secondInsert = InstagramExportImporter.commitImport(preview, null, db.recognizedReelDao(), db.dailyStatDao())

        assertThat(firstInsert).isEqualTo(135)
        assertThat(secondInsert).isEqualTo(0)

        // ZIP security: DM folder skipped, safe items parsed
        val safeZip = File(context.cacheDir, "safe_ig_export.zip")
        ZipOutputStream(FileOutputStream(safeZip)).use { zos ->
            zos.putNextEntry(ZipEntry("your_instagram_activity/messages/inbox/secret.json"))
            zos.write("""{"messages":[{"content":"private dm"}]}""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("your_instagram_activity/likes/liked_posts.json"))
            zos.write("""{"likes_media_likes":[{"title":"@creator_safe","string_list_data":[{"href":"https://www.instagram.com/reel/SAFE123/","timestamp":1796000000}]}]}""".toByteArray())
            zos.closeEntry()
        }
        val zipPreview = InstagramExportImporter.inspectExportUri(context, Uri.fromFile(safeZip))
        assertThat(zipPreview.skippedSensitiveFilesCount).isEqualTo(1)
        assertThat(zipPreview.candidateItems).hasSize(1)
        assertThat(zipPreview.candidateItems.first().creatorUsername).isEqualTo("creator_safe")

        // ZIP path traversal rejected
        val evilZip = File(context.cacheDir, "evil_ig_export.zip")
        ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../../etc/passwd.json"))
            zos.write("{}".toByteArray())
            zos.closeEntry()
        }
        var rejected = false
        try {
            InstagramExportImporter.inspectExportUri(context, Uri.fromFile(evilZip))
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertThat(rejected).isTrue()
    }

    @Test
    fun `oauth callback security rejects foreign schemes and sync retry policy distinguishes transient vs auth errors`() {
        assertThat(MetaUnifiedLoginManager.parseMetaCallbackUri(Uri.parse("https://evil.com/oauth/meta/callback?status=connected"))).isNull()
        assertThat(MetaUnifiedLoginManager.parseMetaCallbackUri(Uri.parse("wrappiz://evil/meta/callback?status=connected"))).isNull()
        assertThat(MetaUnifiedLoginManager.parseMetaCallbackUri(Uri.parse("wrappiz://oauth/meta/callback?status=error&error_code=invalid_or_replayed_state"))).isNull()
        assertThat(MetaUnifiedLoginManager.extractSupabaseAccessTokenFromUri(Uri.parse("wrappiz://oauth/supabase/callback"))).isNull()

        // Sync retry policy + dailyStats JSON serialization
        assertThat(CloudSyncWorker.resultForHttpCode(200)).isEqualTo(ListenableWorker.Result.success())
        assertThat(CloudSyncWorker.resultForHttpCode(401)).isEqualTo(ListenableWorker.Result.failure())
        assertThat(CloudSyncWorker.resultForHttpCode(503)).isEqualTo(ListenableWorker.Result.retry())
        val payload = CloudSyncWorker.buildSyncPayloadJson(
            deviceKey = "550e8400-e29b-41d4-a716-446655440000",
            deviceModel = "TestDevice",
            androidSdk = 36,
            profiles = emptyList(),
            reels = emptyList(),
            dailyStats = listOf(DailyStatEntity(scopeKey = "UNASSIGNED|2026-12-10", profileId = null, dateIso = "2026-12-10", totalTransitions = 7))
        )
        assertThat(payload.getJSONArray("dailyStats").length()).isEqualTo(1)
        assertThat(payload.getJSONArray("dailyStats").getJSONObject(0).getInt("totalTransitions")).isEqualTo(7)
    }

    @Test
    fun `combined tracking aggregates across historical accounts and new account switches without resetting`() = runTest {
        val dateIso = "2026-12-10"
        db.dailyStatDao().upsert(
            DailyStatEntity(
                scopeKey = DailyStatEntity.scopeKey("11111111-1111-4111-8111-111111111111", dateIso),
                profileId = "11111111-1111-4111-8111-111111111111",
                dateIso = dateIso,
                totalTransitions = 20,
                totalDurationMs = 180_000L
            )
        )
        db.dailyStatDao().upsert(
            DailyStatEntity(
                scopeKey = DailyStatEntity.scopeKey(null, dateIso),
                profileId = null,
                dateIso = dateIso,
                totalTransitions = 30,
                totalDurationMs = 240_000L
            )
        )
        val todayRows = db.dailyStatDao().getAllByDate(dateIso)
        assertThat(todayRows.sumOf { it.totalTransitions }).isEqualTo(50)
        assertThat(todayRows.sumOf { it.totalDurationMs }).isEqualTo(420_000L)

        // Switching Instagram account does not reset ReelsStateMachine combined session when opening switcher and returning to Reels
        val sm = ReelsStateMachine()
        val reel1 = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "creator_1"))
        )
        val reel2 = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "creator_2"))
        )
        assertThat(sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 1_000L, toIndex = 0, rootNode = reel1)).isNewReelTransition).isTrue()
        assertThat(sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 2_000L, rootNode = AccessibilityNodeSnapshot(children = listOf(AccessibilityNodeSnapshot(text = "Go to Accounts Center"))))).isNewReelTransition).isFalse()
        assertThat(sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 3_000L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", toIndex = 1, rootNode = reel2)).isNewReelTransition).isTrue()
    }

    @Test
    fun `session timing works when Scroll Island is disabled and Supabase PostgREST sync rows stay idempotent`() {
        val bgStatus = LiveTrackingStatus(
            trackingEnabled = true,
            floatingCounterEnabled = false,
            detectedScreen = InstagramScreen.INSTAGRAM_REELS,
            trackingState = TrackingState.REEL_ACTIVE
        )
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(bgStatus)).isFalse()

        val sm = ReelsStateMachine()
        val reel1 = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "bg_c1"))
        )
        val reel2 = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "bg_c2"))
        )
        val start = sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 10_000L, toIndex = 0, rootNode = reel1))
        assertThat(start.sessionStarted).isTrue()
        val next = sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_VIEW_SCROLLED, 18_500L, sourceViewId = "com.instagram.android:id/clips_viewer_view_pager", toIndex = 1, rootNode = reel2))
        assertThat(next.isNewReelTransition).isTrue()
        assertThat(next.previousReelDurationMs).isEqualTo(8_500L)
        val lock = sm.onSignal(AccessibilitySignal(null, AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 25_000L))
        assertThat(lock.sessionEnded).isTrue()
        assertThat(lock.previousReelDurationMs).isEqualTo(6_500L)

        // Direct Supabase PostgREST row builders keep null/historical profileIds intact
        val statsRows = CloudSyncWorker.buildSupabaseDailyStatRows(
            userId = "user-a-uuid",
            dailyStats = listOf(
                DailyStatEntity(scopeKey = "UNASSIGNED|2026-12-10", profileId = null, dateIso = "2026-12-10", totalTransitions = 12, totalDurationMs = 95_000L),
                DailyStatEntity(scopeKey = "prof-1|2026-12-10", profileId = "prof-1", dateIso = "2026-12-10", totalTransitions = 8, totalDurationMs = 60_000L)
            )
        )
        assertThat(statsRows.length()).isEqualTo(2)
        assertThat(statsRows.getJSONObject(0).isNull("instagram_profile_id")).isTrue()
        assertThat(statsRows.getJSONObject(1).getString("instagram_profile_id")).isEqualTo("prof-1")
    }

    @Test
    fun `explicit stop tracking ends active session cleanly and overlay hides on IRCTC and payment apps`() {
        val paymentAndTicketApps = listOf(
            "cris.org.in.prs.ima",
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm"
        )
        paymentAndTicketApps.forEach { pkg ->
            assertThat(
                ReelsAccessibilityService.shouldHideOverlayForForegroundPackage(pkg, "com.reelwrapped.app")
            ).isTrue()
        }
        assertThat(
            ReelsAccessibilityService.shouldHideOverlayForForegroundPackage("com.instagram.android", "com.reelwrapped.app")
        ).isFalse()

        // Explicit Stop Tracking safely ends active state machine session & saves dwell before disableSelf()
        val sm = ReelsStateMachine()
        val reel1 = AccessibilityNodeSnapshot(
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_author_username", text = "creator_a"))
        )
        sm.onSignal(AccessibilitySignal("com.instagram.android", AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED, 5_000L, toIndex = 0, rootNode = reel1))
        val stopped = sm.setPaused(true, 17_000L)
        assertThat(stopped.sessionEnded).isTrue()
        assertThat(stopped.previousReelDurationMs).isEqualTo(12_000L)
        assertThat(stopped.state).isEqualTo(TrackingState.TRACKING_PAUSED)

        // Calling requestDisableSelf() when service is unbound returns false safely without crash
        assertThat(ReelsAccessibilityService.requestDisableSelf()).isFalse()

        // Verify parsed XML accessibility metadata preserves minimal scope and removes typeViewClicked
        val parser = context.resources.getXml(R.xml.accessibility_service_config)
        var eventTypes = ""
        var flags = ""
        var pkgNames = ""
        var isTool = ""
        while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "accessibility-service") {
                for (i in 0 until parser.attributeCount) {
                    when (parser.getAttributeName(i)) {
                        "accessibilityEventTypes" -> eventTypes = parser.getAttributeValue(i)
                        "accessibilityFlags" -> flags = parser.getAttributeValue(i)
                        "packageNames" -> pkgNames = parser.getAttributeValue(i)
                        "isAccessibilityTool" -> isTool = parser.getAttributeValue(i)
                    }
                }
            }
        }
        assertThat(pkgNames).isEqualTo("com.instagram.android")
        assertThat(isTool).isEqualTo("false")
        assertThat(eventTypes).doesNotContain("typeViewClicked")
        assertThat(flags).doesNotContain("flagRetrieveInteractiveWindows")

        // Verify Scroll Island detaches at 0ms for DMs/Conversations and outside Instagram
        assertThat(
            ReelsAccessibilityService.shouldDetachOverlayImmediately(
                LiveTrackingStatus(
                    trackingEnabled = true,
                    floatingCounterEnabled = true,
                    detectedScreen = InstagramScreen.INSTAGRAM_DIRECT_MESSAGES,
                    trackingState = TrackingState.INSTAGRAM_NON_REELS
                )
            )
        ).isTrue()
        assertThat(
            ReelsAccessibilityService.shouldDetachOverlayImmediately(
                LiveTrackingStatus(
                    trackingEnabled = true,
                    floatingCounterEnabled = true,
                    detectedScreen = InstagramScreen.INSTAGRAM_CONVERSATION,
                    trackingState = TrackingState.INSTAGRAM_NON_REELS
                )
            )
        ).isTrue()
        assertThat(
            ReelsAccessibilityService.shouldDetachOverlayImmediately(
                LiveTrackingStatus(
                    trackingEnabled = true,
                    floatingCounterEnabled = true,
                    detectedScreen = InstagramScreen.INSTAGRAM_COMMENTS,
                    trackingState = TrackingState.REELS_INTERRUPTED
                )
            )
        ).isFalse()

        // Verify intelligent automatic lifecycle transitions:
        // Standby (Accessibility ON, outside IG) <-> Running (Active on Reels) <-> Paused (temp) <-> Stopped (Accessibility OFF)
        val standby = LiveTrackingStatus(
            trackingEnabled = true,
            accessibilityConnected = true,
            accessibilityEnabledInSettings = true,
            detectedScreen = InstagramScreen.OUTSIDE_INSTAGRAM,
            trackingState = TrackingState.OUTSIDE_INSTAGRAM
        )
        assertThat(TrackingCoordinator.computeServiceStatus(standby)).isEqualTo(TrackingServiceStatus.STANDBY)
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(standby.copy(floatingCounterEnabled = true))).isFalse()

        val activeReels = standby.copy(
            detectedScreen = InstagramScreen.INSTAGRAM_REELS,
            trackingState = TrackingState.REEL_ACTIVE,
            floatingCounterEnabled = true
        )
        assertThat(TrackingCoordinator.computeServiceStatus(activeReels)).isEqualTo(TrackingServiceStatus.RUNNING)
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(activeReels)).isTrue()

        val tempPaused = activeReels.copy(isPaused = true, trackingState = TrackingState.TRACKING_PAUSED)
        assertThat(TrackingCoordinator.computeServiceStatus(tempPaused)).isEqualTo(TrackingServiceStatus.PAUSED)
        assertThat(ReelsAccessibilityService.shouldShowScrollIsland(tempPaused)).isFalse()

        val stoppedDisabled = standby.copy(
            trackingEnabled = false,
            accessibilityConnected = false,
            accessibilityEnabledInSettings = false
        )
        assertThat(TrackingCoordinator.computeServiceStatus(stoppedDisabled)).isEqualTo(TrackingServiceStatus.STOPPED)
    }

    @Test
    fun `user category corrections persist and creator history excludes low-confidence predictions`() = runTest {
        assertThat(ReelWrappedDatabase.MIGRATION_4_5.startVersion).isEqualTo(4)
        assertThat(ReelWrappedDatabase.MIGRATION_4_5.endVersion).isEqualTo(5)

        val now = 1_796_200_000_000L
        val lowConfId = db.recognizedReelDao().insert(
            RecognizedReelEntity(
                contentFingerprint = "low-conf-fp",
                creatorUsername = "mixed_creator",
                captionSnippet = "Weak signal caption",
                primaryGenre = "TRAVEL",
                detectionConfidence = 0.42f,
                classifierVersion = "2.0-hybrid",
                classificationSource = "HYBRID_LOCAL",
                userCorrected = false,
                firstSeenMs = now,
                lastSeenMs = now
            )
        )
        db.recognizedReelDao().insert(
            RecognizedReelEntity(
                contentFingerprint = "uncertain-fp",
                creatorUsername = "mixed_creator",
                captionSnippet = "Uncertain low confidence prediction",
                primaryGenre = "GAMING",
                detectionConfidence = 0.40f,
                classifierVersion = "2.0-hybrid",
                classificationSource = "HYBRID_LOCAL",
                userCorrected = false,
                firstSeenMs = now,
                lastSeenMs = now
            )
        )
        val highConfId = db.recognizedReelDao().insert(
            RecognizedReelEntity(
                contentFingerprint = "high-conf-fp",
                creatorUsername = "mixed_creator",
                captionSnippet = "Chest and shoulder workout",
                primaryGenre = "FITNESS",
                detectionConfidence = 0.88f,
                classifierVersion = "2.0-hybrid",
                classificationSource = "HYBRID_LOCAL",
                userCorrected = false,
                firstSeenMs = now,
                lastSeenMs = now
            )
        )

        // Apply manual correction on the first row -> marks userCorrected = true & source = USER_CORRECTION
        db.recognizedReelDao().updateClassification(
            reelId = lowConfId,
            primaryGenre = "FOOD",
            secondaryGenresCsv = "",
            confidence = 1.0f,
            metadataCoverage = 0.5f,
            classifierVersion = "USER_OVERRIDE",
            classificationSource = "USER_CORRECTION",
            userCorrected = true
        )

        val updatedLow = db.recognizedReelDao().getById(lowConfId)!!
        assertThat(updatedLow.primaryGenre).isEqualTo("FOOD")
        assertThat(updatedLow.userCorrected).isTrue()
        assertThat(updatedLow.classificationSource).isEqualTo("USER_CORRECTION")

        val historyRows = db.recognizedReelDao().getHighConfidenceGenresForCreator("mixed_creator")
        assertThat(historyRows).hasSize(2)
        assertThat(historyRows.map { it.name }).containsExactly("FOOD", "FITNESS")
        assertThat(db.recognizedReelDao().getById(highConfId)?.userCorrected).isFalse()
    }
}
