package com.reelwrapped.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedStoryCanvasRenderer
import com.reelwrapped.app.analytics.WrappedStorySceneKind
import com.reelwrapped.app.analytics.WrappedStoryTimeline
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.InstallIntroStore
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.ui.theme.ThemeRegistry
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
class FullscreenIntroAndWrappedTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun installIntroStoreEnforcesNoBackupDirAndHandlesAllLifecycleCases() = runTest {
        val markerFile = File(context.noBackupFilesDir, InstallIntroStore.MARKER_FILE_NAME)
        markerFile.delete()

        var simulatedInstallTimes = InstallIntroStore.InstallTimes(
            firstInstallTimeMs = 1_700_000_000_000L,
            lastUpdateTimeMs = 1_700_000_000_000L
        )
        val timingProvider = object : InstallIntroStore.InstallTimingProvider {
            override fun getInstallTimes(): InstallIntroStore.InstallTimes = simulatedInstallTimes
        }
        val store = InstallIntroStore(context, timingProvider)

        // 1. Fresh install -> intro must play
        assertThat(store.hasCompletedForCurrentInstall(legacyDataStoreCompleted = false)).isFalse()

        // 2. Backup-restore simulation (DataStore pref restored on fresh install where first == lastUpdate) -> intro STILL plays
        assertThat(store.hasCompletedForCurrentInstall(legacyDataStoreCompleted = true)).isFalse()

        // 3. User watches or skips intro -> stored in noBackupFilesDir
        store.markCompletedForCurrentInstall()
        assertThat(markerFile.exists()).isTrue()
        assertThat(markerFile.parentFile?.absolutePath).isEqualTo(context.noBackupFilesDir.absolutePath)
        assertThat(store.hasCompletedForCurrentInstall()).isTrue()

        // 4. Sign out / sign in with existing account -> intro does NOT play again
        val prefs = TrackingPreferences(context)
        prefs.setSupabaseAccessToken("jwt-token-user-a")
        prefs.setSupabaseAccessToken("")
        prefs.setSupabaseAccessToken("jwt-token-user-a-relogin")
        assertThat(store.hasCompletedForCurrentInstall()).isTrue()

        // 5. Normal app update (same firstInstallTime, newer lastUpdateTime) -> does NOT play again
        simulatedInstallTimes = InstallIntroStore.InstallTimes(
            firstInstallTimeMs = 1_700_000_000_000L,
            lastUpdateTimeMs = 1_700_100_000_000L
        )
        assertThat(store.hasCompletedForCurrentInstall()).isTrue()

        // 6. Legacy user updating from DataStore-only build -> migrates cleanly on update
        markerFile.delete()
        assertThat(store.hasCompletedForCurrentInstall(legacyDataStoreCompleted = true)).isTrue()
        assertThat(markerFile.exists()).isTrue()

        // 7. Uninstall + reinstall (even if file existed from different installTime) -> plays again
        simulatedInstallTimes = InstallIntroStore.InstallTimes(
            firstInstallTimeMs = 1_700_200_000_000L,
            lastUpdateTimeMs = 1_700_200_000_000L
        )
        assertThat(store.hasCompletedForCurrentInstall(legacyDataStoreCompleted = true)).isFalse()
        assertThat(markerFile.exists()).isFalse()

        // 8. Clear application data -> plays again
        store.markCompletedForCurrentInstall()
        assertThat(store.hasCompletedForCurrentInstall()).isTrue()
        store.clear()
        assertThat(store.hasCompletedForCurrentInstall()).isFalse()
        assertThat(prefs.prefsFlow.first().appThemeId).isNotEmpty()
    }

    @Test
    fun wrappedFinalRecapSceneExcludesTechnicalCopyAndHandlesAllPeriodsAndThemes() {
        val zone = ZoneId.of("UTC")
        val now = LocalDate.of(2026, 12, 14)
        val stats = listOf(
            DailyStatEntity("COMBINED|2026-12-10", null, "2026-12-10", totalTransitions = 28, totalDurationMs = 1_200_000L),
            DailyStatEntity("COMBINED|2026-12-14", null, "2026-12-14", totalTransitions = 44, totalDurationMs = 1_900_000L)
        )
        val ts = java.time.ZonedDateTime.of(2026, 12, 14, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
        val reels = listOf(
            RecognizedReelEntity(
                id = 1L,
                contentFingerprint = "fp_com_1",
                primaryGenre = "COMEDY",
                creatorUsername = "private_creator",
                appearanceCount = 12,
                totalVisibleDurationMs = 900_000L,
                firstSeenMs = ts,
                lastSeenMs = ts
            )
        )
        val sessions = listOf(TrackingSessionEntity(id = 1L, startedAtMs = ts - 600_000L, endedAtMs = ts, reelCount = 12))

        for (period in WrappedPeriod.entries) {
            val win = WrappedStoryTimeline.defaultWindowFor(period, stats, reels, zone, now)
            val snap = WrappedStoryTimeline.buildSnapshot(win, reels, sessions, stats, zone)
            val lastScene = snap.scenes.last()
            assertThat(lastScene.kind).isEqualTo(WrappedStorySceneKind.FINAL_CARD)
            assertThat(lastScene.subline).doesNotContain("Metadata-only")
            assertThat(lastScene.subline).doesNotContain("@private_creator")
            assertThat(lastScene.subline).doesNotContain("Direct Animated Share")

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
                    scene = lastScene,
                    sceneProgress = 1f,
                    globalTimeSec = 2.0f,
                    reducedMotion = false,
                    includeCreatorOnFinalCard = false
                )
                assertThat(bmp.getPixel(180, 320) != Color.TRANSPARENT).isTrue()
            }
        }
    }
}
