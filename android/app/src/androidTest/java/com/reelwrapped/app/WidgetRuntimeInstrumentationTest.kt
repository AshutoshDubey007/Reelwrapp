package com.reelwrapped.app

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.widget.WidgetBackgroundStyle
import com.reelwrapped.app.widget.WidgetConfig
import com.reelwrapped.app.widget.WidgetConfigStore
import com.reelwrapped.app.widget.WidgetDateChangeReceiver
import com.reelwrapped.app.widget.WidgetDataRepository
import com.reelwrapped.app.widget.WidgetStatsSnapshot
import com.reelwrapped.app.widget.WrappizWidgetRenderer
import com.reelwrapped.app.widget.WrappizWidgetType
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class WidgetRuntimeInstrumentationTest {

    @Test
    fun allTenWidgetProvidersRegisteredAndInflateAcrossSixSizesOnDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mgr = AppWidgetManager.getInstance(context)
        val ourProviders = mgr.installedProviders.filter { it.provider.packageName == context.packageName }
        assertThat(ourProviders.size).isAtLeast(10)
        ourProviders.forEach { info ->
            assertThat(info.configure?.className).contains("WrappizWidgetConfigureActivity")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                assertThat(info.previewLayout).isNotEqualTo(0)
            }
        }

        val stats = WidgetStatsSnapshot(
            todayReelsCount = 546,
            yesterdayReelsCount = 412,
            todayDurationMinutes = 94,
            todaySessionsCount = 5,
            weeklyBars = listOf("MO" to 120, "TU" to 210, "WE" to 305, "TH" to 190, "FR" to 420, "SA" to 502, "SU" to 546),
            weeklyTotalCount = 2_293,
            topCategoryKey = "COMEDY",
            topCategoryLabel = "Comedy",
            topCategories = listOf("Comedy" to 48, "Fitness" to 32, "Tech" to 20),
            metadataCoveragePercent = 84,
            monthlyReelsCount = 12_540,
            monthlyDurationMinutes = 1_450,
            peakHour24 = 22,
            todaySponsoredCount = 18,
            monthlySponsoredCount = 165,
            currentStreakDays = 7,
            bestStreakDays = 14,
            snapshotDateIso = LocalDate.now().toString(),
            trackingStatus = TrackingServiceStatus.STANDBY,
            trackingEnabled = true,
            appThemeId = ThemeId.SUNSET_SOCIAL
        )

        val host = FrameLayout(context)
        val buckets = listOf(
            70 to 65,    // 1x1
            145 to 65,   // 2x1
            160 to 150,  // 2x2
            280 to 65,   // 4x1
            280 to 135,  // 4x2
            300 to 210   // 4x3
        )
        for (type in WrappizWidgetType.entries) {
            for (bgStyle in WidgetBackgroundStyle.entries) {
                val cfg = WidgetConfig(
                    appWidgetId = type.ordinal * 10 + bgStyle.ordinal,
                    widgetType = type,
                    backgroundStyle = bgStyle,
                    themeId = ThemeRegistry.defaultThemeId
                )
                for ((w, h) in buckets) {
                    val rv = WrappizWidgetRenderer.buildRemoteViews(context, cfg, stats, w, h)
                    val view = rv.apply(context, host)
                    val hero = view.findViewById<ImageView>(R.id.widget_hero_image)
                    val bg = view.findViewById<ImageView>(R.id.widget_bg_image)
                    val secondary = view.findViewById<TextView>(R.id.widget_secondary)
                    assertThat(hero.drawable).isNotNull()
                    assertThat(bg.drawable).isNotNull()
                    if (w < 108 && h < 100) {
                        assertThat(secondary.visibility).isEqualTo(View.GONE)
                    } else {
                        assertThat(secondary.visibility).isEqualTo(View.VISIBLE)
                    }
                }
            }
        }

        // Size-mapped RemoteViews across all SizeF entries
        val mappedRv = WrappizWidgetRenderer.buildSizeMappedRemoteViews(
            context = context,
            config = WidgetConfig(appWidgetId = 901, widgetType = WrappizWidgetType.DAILY_COUNTER),
            stats = stats,
            reportedSizes = listOf(SizeF(70f, 65f), SizeF(160f, 150f), SizeF(280f, 140f)),
            fallbackWidthDp = 160,
            fallbackHeightDp = 150
        )
        assertThat(mappedRv).isNotNull()
    }

    @Test
    fun roomSnapshotAndConfigStoreVerifyZeroStateLargeCountsStreaksAndRolloverOnDevice() = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "wrappiz_widget_inst.db"
        context.deleteDatabase(dbName)
        val db = Room.databaseBuilder(context, ReelWrappedDatabase::class.java, dbName).build()
        try {
            val prefs = TrackingPreferences(context)
            // Empty zero state stays 0 (never fabricated)
            val emptySnap = WidgetDataRepository.loadSnapshot(context, db, prefs)
            assertThat(emptySnap.todayReelsCount).isEqualTo(0)
            assertThat(emptySnap.currentStreakDays).isEqualTo(0)
            assertThat(emptySnap.isIllustrative).isFalse()

            val today = LocalDate.now()
            val yest = today.minusDays(1)
            val twoAgo = today.minusDays(2)
            db.dailyStatDao().upsert(
                DailyStatEntity(
                    scopeKey = DailyStatEntity.scopeKey(null, twoAgo.toString()),
                    dateIso = twoAgo.toString(),
                    totalTransitions = 100,
                    totalDurationMs = 1_800_000L
                )
            )
            db.dailyStatDao().upsert(
                DailyStatEntity(
                    scopeKey = DailyStatEntity.scopeKey(null, yest.toString()),
                    dateIso = yest.toString(),
                    totalTransitions = 412,
                    totalDurationMs = 4_200_000L
                )
            )
            db.dailyStatDao().upsert(
                DailyStatEntity(
                    scopeKey = DailyStatEntity.scopeKey(null, today.toString()),
                    dateIso = today.toString(),
                    totalTransitions = 125_450,
                    totalDurationMs = 14_400_000L,
                    sponsoredCount = 29
                )
            )
            val nowMs = System.currentTimeMillis()
            db.trackingSessionDao().insert(TrackingSessionEntity(startedAtMs = nowMs - 600_000L, endedAtMs = nowMs, reelCount = 45))
            db.recognizedReelDao().insert(
                RecognizedReelEntity(
                    contentFingerprint = "fp-comedy-1",
                    creatorUsername = "@creator_comedy",
                    captionSnippet = "Standup clip",
                    primaryGenre = "COMEDY",
                    matchClassification = "EXACT",
                    detectionConfidence = 0.92f,
                    appearanceCount = 1,
                    totalVisibleDurationMs = 15_000L,
                    firstSeenMs = nowMs - 30_000L,
                    lastSeenMs = nowMs - 15_000L
                )
            )

            val loaded = WidgetDataRepository.loadSnapshot(context, db, prefs, isAccessibilityConnected = true)
            assertThat(loaded.todayReelsCount).isEqualTo(125_450)
            assertThat(loaded.yesterdayReelsCount).isEqualTo(412)
            assertThat(loaded.todaySponsoredCount).isEqualTo(29)
            assertThat(loaded.currentStreakDays).isEqualTo(3)
            assertThat(loaded.topCategoryKey).isEqualTo("COMEDY")

            // Verify large number formatting and TalkBack unrounded value
            assertThat(WrappizWidgetRenderer.formatCompactCount(loaded.todayReelsCount)).isEqualTo("125.5K")
            val largeRv = WrappizWidgetRenderer.buildRemoteViews(
                context,
                WidgetConfig(appWidgetId = 902, widgetType = WrappizWidgetType.DAILY_COUNTER, backgroundStyle = WidgetBackgroundStyle.DARK),
                loaded,
                minWidthDp = 280,
                minHeightDp = 140
            )
            val largeView = largeRv.apply(context, FrameLayout(context))
            assertThat(largeView.findViewById<View>(R.id.widget_root).contentDescription.toString()).contains("125,450")

            // Verify config isolation, quick toggle persistence & non-destructive deletion
            WidgetConfigStore.saveConfig(
                context,
                WidgetConfig(appWidgetId = 903, backgroundStyle = WidgetBackgroundStyle.MINIMAL_TRANSPARENT, showQuickToggle = false)
            )
            val saved903 = WidgetConfigStore.getConfig(context, 903, WrappizWidgetType.DAILY_COUNTER)
            assertThat(saved903.backgroundStyle).isEqualTo(WidgetBackgroundStyle.MINIMAL_TRANSPARENT)
            assertThat(saved903.showQuickToggle).isFalse()
            WidgetConfigStore.deleteConfigs(context, intArrayOf(903))
            assertThat(db.dailyStatDao().getByScopeKey(DailyStatEntity.scopeKey(null, today.toString()))?.totalTransitions)
                .isEqualTo(125_450)

            // Verify quick toggle pill state & safe ACTION_TOGGLE_TRACKING / DATE_CHANGED broadcasts
            val togglePill = largeView.findViewById<TextView>(R.id.widget_toggle_pill)
            assertThat(togglePill.visibility).isEqualTo(View.VISIBLE)
            assertThat(togglePill.text.toString()).isEqualTo("Turn Off")
            val stoppedView = WrappizWidgetRenderer.buildRemoteViews(
                context,
                WidgetConfig(appWidgetId = 904, widgetType = WrappizWidgetType.DAILY_COUNTER),
                loaded.copy(trackingEnabled = false, trackingStatus = TrackingServiceStatus.STOPPED),
                minWidthDp = 160,
                minHeightDp = 150
            ).apply(context, FrameLayout(context))
            assertThat(stoppedView.findViewById<TextView>(R.id.widget_toggle_pill).text.toString()).isEqualTo("Turn On")

            com.reelwrapped.app.widget.WrappizDailyCounterWidgetProvider().onReceive(
                context,
                Intent(WrappizWidgetRenderer.ACTION_TOGGLE_TRACKING)
            )
            val receiver = WidgetDateChangeReceiver()
            receiver.onReceive(context, Intent(Intent.ACTION_DATE_CHANGED))
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
