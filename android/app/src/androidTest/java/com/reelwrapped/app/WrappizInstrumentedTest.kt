package com.reelwrapped.app

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.tracking.AccessibilityNodeSnapshot
import com.reelwrapped.app.tracking.AccessibilitySignal
import com.reelwrapped.app.tracking.InstagramScreen
import com.reelwrapped.app.tracking.ReelsStateMachine
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WrappizInstrumentedTest {

    @Test
    fun databaseMigrationsPreserveLegacyRecordsAsUnassigned() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "wrappiz_migration_test.db"
        context.deleteDatabase(dbName)

        // Create v2 database with legacy records
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS tracking_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAtMs INTEGER NOT NULL, endedAtMs INTEGER, reelCount INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS recognized_reels (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, contentFingerprint TEXT NOT NULL, officialReelId TEXT, officialReelUrl TEXT, creatorUsername TEXT, captionSnippet TEXT, hashtagsCsv TEXT NOT NULL, audioLabel TEXT, isOriginalAudio INTEGER NOT NULL, detectedLanguage TEXT NOT NULL, primaryGenre TEXT NOT NULL, secondaryGenresCsv TEXT NOT NULL, detectionConfidence REAL NOT NULL, matchClassification TEXT NOT NULL, appearanceCount INTEGER NOT NULL, totalVisibleDurationMs INTEGER NOT NULL, firstSeenMs INTEGER NOT NULL, lastSeenMs INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS reel_appearances (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId INTEGER NOT NULL, recognizedReelId INTEGER NOT NULL, appearedAtMs INTEGER NOT NULL, visibleDurationMs INTEGER NOT NULL, matchClassification TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS daily_stats (dateIso TEXT NOT NULL PRIMARY KEY, totalTransitions INTEGER NOT NULL, recognizedVideos INTEGER NOT NULL, repeatedAppearances INTEGER NOT NULL, totalDurationMs INTEGER NOT NULL, trackingGapsCount INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS consent_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, permissionType TEXT NOT NULL, granted INTEGER NOT NULL, timestampMs INTEGER NOT NULL, disclosureVersion TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS accessibility_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestampMs INTEGER NOT NULL, eventType INTEGER NOT NULL, stateAfter TEXT NOT NULL, summary TEXT NOT NULL)")
                        db.execSQL("INSERT INTO daily_stats VALUES ('2026-12-01', 12, 8, 2, 120000, 0)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        )
        helper.writableDatabase.close()

        // Upgrade through MIGRATION_2_3, MIGRATION_3_4, and MIGRATION_4_5
        val upgraded = Room.databaseBuilder(context, ReelWrappedDatabase::class.java, dbName)
            .addMigrations(
                ReelWrappedDatabase.MIGRATION_2_3,
                ReelWrappedDatabase.MIGRATION_3_4,
                ReelWrappedDatabase.MIGRATION_4_5
            )
            .build()
        try {
            runTest {
                val legacyStat = upgraded.dailyStatDao().getByDateAndProfile("2026-12-01", null)
                assertThat(legacyStat).isNotNull()
                assertThat(legacyStat!!.totalTransitions).isEqualTo(12)
                assertThat(legacyStat.dataQualityFlag).isEqualTo("LEGACY_HISTORICAL")

                upgraded.instagramProfileDao().insert(
                    InstagramProfileEntity(
                        id = "prof-1",
                        username = "tester",
                        displayName = "Tester",
                        createdAtMs = 1000L,
                        updatedAtMs = 1000L
                    )
                )
                assertThat(upgraded.instagramProfileDao().getActiveProfiles()).hasSize(1)
            }
        } finally {
            upgraded.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun stateMachineFiltersHomeFeedAndCountsReelsOnAndroidRuntime() {
        val sm = ReelsStateMachine()
        val feed = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_VIEW_SCROLLED,
                timestampMs = 1000L,
                rootNode = AccessibilityNodeSnapshot(
                    children = listOf(AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/feed_tab", isSelected = true))
                )
            )
        )
        assertThat(feed.screen).isEqualTo(InstagramScreen.INSTAGRAM_HOME_FEED)
        assertThat(feed.isNewReelTransition).isFalse()

        val reel = sm.onSignal(
            AccessibilitySignal(
                packageName = "com.instagram.android",
                eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                timestampMs = 2000L,
                rootNode = AccessibilityNodeSnapshot(viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager")
            )
        )
        assertThat(reel.screen).isEqualTo(InstagramScreen.INSTAGRAM_REELS)
        assertThat(reel.isNewReelTransition).isTrue()
    }

    @Test
    fun themeRegistryAndPreferencesWorkAcrossAllFourteenThemes() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertThat(ThemeRegistry.allThemes).hasSize(14)
        assertThat(ThemeRegistry.defaultThemeId).isEqualTo(ThemeId.SUNSET_SOCIAL)

        val prefs = TrackingPreferences(context)
        ThemeId.entries.forEach { id ->
            prefs.setAppThemeId(id.storageKey)
            val resolved = ThemeRegistry.get(prefs.prefsFlow.first().appThemeId)
            assertThat(resolved.id).isEqualTo(id)
            assertThat(resolved.toOverlayStyle(resolved.resolveIsDark(ThemeVariant.SIGNATURE, false)).accentHex)
                .startsWith("#")
        }
        prefs.restoreAppearanceDefaults()
    }
}
