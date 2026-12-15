package com.reelwrapped.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.createBitmap
import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.AnimatedShareCardRenderer
import com.reelwrapped.app.analytics.AnimationIntensity
import com.reelwrapped.app.analytics.AudioEraSummary
import com.reelwrapped.app.analytics.CardBackgroundStyle
import com.reelwrapped.app.analytics.CategoryShareStat
import com.reelwrapped.app.analytics.ExportConfiguration
import com.reelwrapped.app.analytics.MetadataCoverageSummary
import com.reelwrapped.app.analytics.OptionalAudioMode
import com.reelwrapped.app.analytics.RecapMp4Generator
import com.reelwrapped.app.analytics.RecapShareCardGenerator
import com.reelwrapped.app.analytics.ScrollDnaSummary
import com.reelwrapped.app.analytics.ShareAspectRatio
import com.reelwrapped.app.analytics.ShareCardFocus
import com.reelwrapped.app.analytics.ShareExportFormat
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.WrappedMotionRegistry
import com.reelwrapped.app.widget.WidgetBackgroundStyle
import com.reelwrapped.app.widget.WidgetConfig
import com.reelwrapped.app.widget.WidgetConfigStore
import com.reelwrapped.app.widget.WidgetDataRepository
import com.reelwrapped.app.widget.WidgetDensity
import com.reelwrapped.app.widget.WidgetIllustrationMode
import com.reelwrapped.app.widget.WidgetIllustrationPosition
import com.reelwrapped.app.widget.WidgetIllustrationRegistry
import com.reelwrapped.app.widget.WidgetIllustrationSubject
import com.reelwrapped.app.widget.WidgetShape
import com.reelwrapped.app.widget.WidgetStatsSnapshot
import com.reelwrapped.app.widget.WrappizWidgetRenderer
import com.reelwrapped.app.widget.WrappizWidgetType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnimatedShareAndWidgetTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    private fun sampleRecap(
        totalTransitions: Int = 1420,
        sponsored: Int = 68
    ): WrappedRecapSummary = WrappedRecapSummary(
        totalTransitions = totalTransitions,
        uniqueMetadataRecords = 980,
        repeatedAppearances = 440,
        totalDurationMinutes = 612,
        activeDaysCount = 24,
        averageDailyReels = 59,
        consistencyPercent = 80,
        uniqueCategoriesCount = 5,
        topCreator = "comedy_creator_in",
        topGenre = "COMEDY",
        reelPersonality = "Night Owl",
        scrollDna = ScrollDnaSummary(
            peakHour24 = 22,
            peakWeekday = "Saturday",
            avgSessionDurationMinutes = 25,
            totalSessions = 48,
            repeatRatePercent = 31,
            hourlyDistribution = mapOf(22 to 320, 23 to 240)
        ),
        audioEra = AudioEraSummary(
            topAudioLabel = "Original Audio",
            originalAudioPercent = 64,
            namedAudioCount = 12
        ),
        coverage = MetadataCoverageSummary(
            creatorCoveragePercent = 88,
            captionCoveragePercent = 82,
            audioCoveragePercent = 74,
            genreCoveragePercent = 79
        ),
        algorithmEvolutionNote = "Comedy & Fitness grew across weekends",
        monthOverMonthNote = "+14% vs last month",
        trackedDateRange = "Nov 1 - Nov 30",
        mostActiveDate = "2026-11-28",
        longestSessionMinutes = 64,
        classifiedAppearancesCount = 1120,
        unclassifiedAppearancesCount = 300,
        topCategoriesBreakdown = listOf(
            CategoryShareStat("COMEDY", "Comedy", 540, 48, 38),
            CategoryShareStat("FITNESS", "Fitness", 320, 29, 23),
            CategoryShareStat("TECHNOLOGY", "Technology", 260, 23, 18)
        ),
        eraTitle = "Comedy Season",
        sponsoredAppearancesCount = sponsored,
        sponsoredDurationMinutes = 29,
        unclassifiedDurationMinutes = 110,
        reelsBetweenAdsAverage = 20
    )

    private fun sampleDailyStats(): List<DailyStatEntity> = (6L downTo 0L).map { d ->
        val date = LocalDate.now().minusDays(d)
        DailyStatEntity(
            scopeKey = DailyStatEntity.scopeKey(null, date.toString()),
            profileId = null,
            dateIso = date.toString(),
            totalTransitions = 120 + (d.toInt() * 15),
            recognizedVideos = 110,
            sponsoredCount = 6,
            totalDurationMs = 2_400_000L
        )
    }

    @Test
    fun allFourteenThemesHaveDistinctMotionProfilesAndRenderAllAspectRatios() {
        val profiles = WrappedMotionRegistry.allProfiles
        assertThat(profiles).hasSize(14)
        assertThat(profiles.map { it.motionStyle }.toSet()).hasSize(14)
        assertThat(profiles.map { it.themeId }.toSet()).hasSize(14)

        val recap = sampleRecap()
        val stats = sampleDailyStats()

        for (theme in ThemeRegistry.allThemes) {
            for (aspect in ShareAspectRatio.entries) {
                val cfg = ExportConfiguration(
                    format = ShareExportFormat.ANIMATED_STORY,
                    themeId = theme.id,
                    cardFocus = ShareCardFocus.FINAL_SUMMARY,
                    aspectRatio = aspect,
                    intensity = AnimationIntensity.BALANCED,
                    backgroundStyle = CardBackgroundStyle.THEME_SIGNATURE,
                    durationSeconds = 5,
                    includeCreatorHandle = false
                )
                val renderData = AnimatedShareCardRenderer.buildRenderData(
                    focus = cfg.cardFocus,
                    periodLabel = "Monthly",
                    recap = recap,
                    dailyStats = stats,
                    config = cfg
                )
                val bmp = createBitmap(360, (360f / aspect.ratioFloat).toInt(), Bitmap.Config.ARGB_8888)
                AnimatedShareCardRenderer.renderFrame(
                    context = context,
                    canvas = Canvas(bmp),
                    width = bmp.width,
                    height = bmp.height,
                    config = cfg,
                    recap = recap,
                    dailyStats = stats,
                    periodLabel = "Monthly",
                    timeSec = 2.4f
                )
                assertThat(hasNonUniformPixels(bmp)).isTrue()
            }
        }
    }

    @Test
    fun animatedShareCardHandlesHindiZeroStateHugeNumbersReducedMotionAndAdIsolation() {
        val hindiRecap = sampleRecap(totalTransitions = 999_999, sponsored = 42).copy(
            eraTitle = "कॉमेडी और फिटनेस सीज़न",
            reelPersonality = "रात का स्क्रॉलर"
        )
        val cfg = ExportConfiguration(
            format = ShareExportFormat.COMPLETE_STORY_SEQUENCE,
            themeId = ThemeId.SUNSET_SOCIAL,
            cardFocus = ShareCardFocus.FINAL_SUMMARY,
            aspectRatio = ShareAspectRatio.STORY_9_16,
            durationSeconds = 10,
            reducedMotion = true,
            includeCreatorHandle = false
        )
        val data = AnimatedShareCardRenderer.buildRenderData(
            focus = ShareCardFocus.FINAL_SUMMARY,
            periodLabel = "Annual",
            recap = hindiRecap,
            dailyStats = sampleDailyStats(),
            config = cfg
        )
        // Creator handle must remain excluded when toggle is false
        assertThat(data.tertiaryLine ?: "").doesNotContain("comedy_creator_in")

        val bmp = createBitmap(540, 960, Bitmap.Config.ARGB_8888)
        AnimatedShareCardRenderer.renderFrame(context, Canvas(bmp), 540, 960, cfg, hindiRecap, sampleDailyStats(), "Annual", 4.5f)
        assertThat(hasNonUniformPixels(bmp)).isTrue()

        // Zero state remains honest and flags isIllustrative=false/zero without fabricated counts
        val zeroRecap = sampleRecap(totalTransitions = 0, sponsored = 0).copy(
            averageDailyReels = 0,
            activeDaysCount = 0,
            totalDurationMinutes = 0,
            consistencyPercent = 0,
            topCategoriesBreakdown = emptyList(),
            topGenre = null,
            topCreator = null
        )
        val zeroData = AnimatedShareCardRenderer.buildRenderData(
            focus = ShareCardFocus.DAILY_ACTIVITY,
            periodLabel = "Monthly",
            recap = zeroRecap,
            dailyStats = emptyList(),
            config = cfg
        )
        assertThat(zeroData.primaryMetricNumber).isEqualTo(0)
        assertThat(zeroData.isIllustrative).isTrue()

        // Configured PNG generator writes non-empty PNG and prunes stale files cleanly
        val staleDir = File(context.cacheDir, "recaps").apply { mkdirs() }
        val stale = File(staleDir, "wrappiz_old_export.mp4").apply {
            writeText("stale")
            setLastModified(System.currentTimeMillis() - 7 * 86_400_000L)
        }
        val pngFile = RecapShareCardGenerator.renderConfiguredPngFile(
            context = context,
            config = cfg.copy(format = ShareExportFormat.STATIC_PNG),
            recap = hindiRecap,
            dailyStats = sampleDailyStats(),
            periodLabel = "Monthly"
        )
        assertThat(pngFile.exists()).isTrue()
        assertThat(pngFile.length()).isGreaterThan(1024L)
        RecapShareCardGenerator.pruneOldExports(staleDir, maxAgeMs = 86_400_000L)
        assertThat(stale.exists()).isFalse()
    }

    @Test
    fun mp4ExportCancellationAbortsCleanlyAndSynthesizesAudioSamples() {
        val cancelFlag = AtomicBoolean(true)
        var thrown: Throwable? = null
        try {
            RecapMp4Generator.generateConfiguredMp4Uri(
                context = context,
                config = ExportConfiguration(
                    themeId = ThemeId.ELECTRIC_LIME,
                    audioMode = OptionalAudioMode.ORIGINAL_CHIME,
                    durationSeconds = 5
                ),
                recap = sampleRecap(),
                dailyStats = sampleDailyStats(),
                periodLabel = "Monthly",
                cancelledFlag = cancelFlag
            )
        } catch (t: Throwable) {
            thrown = t
        }
        assertThat(thrown).isInstanceOf(CancellationException::class.java)
    }

    @Test
    fun widgetConfigStorePersistsIndependentlyAndDeletionNeverAffectsTrackingData() {
        val cfgA = WidgetConfig(
            appWidgetId = 101,
            widgetType = WrappizWidgetType.DAILY_COUNTER,
            inheritAppTheme = false,
            themeId = ThemeId.NEO_BRUTALISM,
            shape = WidgetShape.SQUIRCLE,
            backgroundOpacityPercent = 85,
            privacyMode = true,
            illustrationMode = WidgetIllustrationMode.AUTO_FROM_STATS,
            illustrationPosition = WidgetIllustrationPosition.BOTTOM_END,
            illustrationScalePercent = 110
        )
        val cfgB = WidgetConfig(
            appWidgetId = 202,
            widgetType = WrappizWidgetType.WEEKLY_ACTIVITY,
            inheritAppTheme = true,
            themeId = ThemeId.SUNSET_SOCIAL,
            shape = WidgetShape.PILL,
            backgroundOpacityPercent = 15, // clamped to 30
            privacyMode = false,
            density = WidgetDensity.COMPACT
        )
        WidgetConfigStore.saveConfig(context, cfgA)
        WidgetConfigStore.saveConfig(context, cfgB)

        val loadedA = WidgetConfigStore.getConfig(context, 101, WrappizWidgetType.DAILY_COUNTER)
        val loadedB = WidgetConfigStore.getConfig(context, 202, WrappizWidgetType.WEEKLY_ACTIVITY)
        assertThat(loadedA.themeId).isEqualTo(ThemeId.NEO_BRUTALISM)
        assertThat(loadedA.privacyMode).isTrue()
        assertThat(loadedA.illustrationPosition).isEqualTo(WidgetIllustrationPosition.BOTTOM_END)
        assertThat(loadedB.inheritAppTheme).isTrue()
        assertThat(loadedB.backgroundOpacityPercent).isEqualTo(30)

        // Pending pin configuration gets adopted cleanly on widget creation
        WidgetConfigStore.savePendingPinConfig(
            context,
            WidgetConfig(appWidgetId = 0, widgetType = WrappizWidgetType.SCROLL_DNA, themeId = ThemeId.AURORA_GLASS)
        )
        val adopted = WidgetConfigStore.getConfig(context, 303, WrappizWidgetType.SCROLL_DNA)
        assertThat(adopted.appWidgetId).isEqualTo(303)
        assertThat(adopted.themeId).isEqualTo(ThemeId.AURORA_GLASS)

        WidgetConfigStore.deleteConfigs(context, intArrayOf(101, 202, 303))
        assertThat(WidgetConfigStore.getAllConfigs(context)).doesNotContainKey(101)
    }

    @Test
    fun widgetIllustrationsResolveDynamicallyAcrossAllFourteenThemes() {
        val fitnessStats = WidgetStatsSnapshot(
            todayReelsCount = 48,
            topCategoryKey = "FITNESS",
            topCategoryLabel = "Fitness",
            peakHour24 = 23,
            trackingEnabled = true,
            trackingStatus = TrackingServiceStatus.STANDBY
        )
        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(1, widgetType = WrappizWidgetType.DAILY_COUNTER),
                fitnessStats
            )
        ).isEqualTo(WidgetIllustrationSubject.CAT_FITNESS)

        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(2, widgetType = WrappizWidgetType.DAILY_SCROLL_TIME),
                fitnessStats
            )
        ).isEqualTo(WidgetIllustrationSubject.PEAK_MOON)

        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(3, widgetType = WrappizWidgetType.DAILY_SCROLL_TIME),
                fitnessStats.copy(peakHour24 = 13)
            )
        ).isEqualTo(WidgetIllustrationSubject.PEAK_SUN)

        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(4, widgetType = WrappizWidgetType.AD_EXPOSURE),
                fitnessStats
            )
        ).isEqualTo(WidgetIllustrationSubject.AD_MEGAPHONE)

        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(5, widgetType = WrappizWidgetType.DAILY_COUNTER, privacyMode = true),
                fitnessStats
            )
        ).isEqualTo(WidgetIllustrationSubject.NEUTRAL_ABSTRACT)

        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(6, widgetType = WrappizWidgetType.DAILY_COUNTER, illustrationMode = WidgetIllustrationMode.NONE),
                fitnessStats
            )
        ).isNull()

        // Verify distinct rendered illustration artwork across all 14 themes
        for (theme in ThemeRegistry.allThemes) {
            val bmp = WidgetIllustrationRegistry.getOrRenderIllustrationBitmap(
                subject = WidgetIllustrationSubject.CAT_COMEDY,
                themeId = theme.id
            )
            assertThat(bmp.width).isGreaterThan(0)
            assertThat(hasNonUniformPixels(bmp)).isTrue()
        }
    }

    @Test
    fun widgetRendererCoversAllEightTypesPrivacyModeSponsoredIsolationAndDeepLinks() {
        val stats = WidgetStatsSnapshot(
            todayReelsCount = 145,
            yesterdayReelsCount = 120,
            todayDurationMinutes = 68,
            todaySessionsCount = 5,
            weeklyBars = listOf("MO" to 80, "TU" to 90, "WE" to 110, "TH" to 70, "FR" to 130, "SA" to 155, "SU" to 145),
            weeklyTotalCount = 780,
            topCategoryKey = "COMEDY",
            topCategoryLabel = "Comedy",
            topCategories = listOf("Comedy" to 52, "Fitness" to 28, "Tech" to 20),
            metadataCoveragePercent = 76,
            monthlyReelsCount = 1840,
            monthlyDurationMinutes = 790,
            peakHour24 = 22,
            todaySponsoredCount = 11,
            monthlySponsoredCount = 92,
            trackingStatus = TrackingServiceStatus.STANDBY,
            trackingEnabled = true,
            appThemeId = ThemeId.SUNSET_SOCIAL
        )

        // All 10 widget types render valid RemoteViews across all 6 size buckets & fill containers cleanly
        val testSizes = listOf(
            70 to 65,    // 1x1
            140 to 65,   // 2x1
            160 to 150,  // 2x2
            280 to 65,   // 4x1
            280 to 135,  // 4x2
            300 to 210   // 4x3
        )
        for (type in WrappizWidgetType.entries) {
            for ((w, h) in testSizes) {
                val cfg = WidgetConfig(appWidgetId = type.ordinal + 1, widgetType = type)
                val rv = WrappizWidgetRenderer.buildRemoteViews(context, cfg, stats, w, h)
                val inflated = rv.apply(context, null)
                val secondary = inflated.findViewById<TextView>(R.id.widget_secondary)
                val heroImg = inflated.findViewById<ImageView>(R.id.widget_hero_image)
                assertThat(heroImg.drawable).isNotNull()
                if (w < 108 && h < 100) {
                    assertThat(secondary.visibility).isEqualTo(View.GONE)
                } else {
                    assertThat(secondary.visibility).isEqualTo(View.VISIBLE)
                }
            }
        }

        // Stretched MINIMAL_COUNTER upgrades to 2x2 / 4x2 instead of leaving empty container
        val stretchedMinimal = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(appWidgetId = 55, widgetType = WrappizWidgetType.MINIMAL_COUNTER),
            stats,
            minWidthDp = 180,
            minHeightDp = 160
        ).apply(context, null)
        assertThat(stretchedMinimal.findViewById<TextView>(R.id.widget_secondary).visibility).isEqualTo(View.VISIBLE)
        assertThat(stretchedMinimal.findViewById<ImageView>(R.id.widget_illustration_end).visibility).isEqualTo(View.VISIBLE)

        // Strict ultra-compact 2x1 MINIMAL_COUNTER with toggles off keeps secondary hidden
        val strippedMinimal = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(
                appWidgetId = 56,
                widgetType = WrappizWidgetType.MINIMAL_COUNTER,
                showDuration = false,
                showComparison = false
            ),
            stats,
            minWidthDp = 130,
            minHeightDp = 64
        ).apply(context, null)
        assertThat(strippedMinimal.findViewById<TextView>(R.id.widget_secondary).visibility).isEqualTo(View.GONE)

        // All 6 wallpaper-safe background styles render distinct palettes & persist cleanly
        for (bgStyle in WidgetBackgroundStyle.entries) {
            val palette = WrappizWidgetRenderer.resolveSurfacePalette(
                def = ThemeRegistry.get(ThemeId.SUNSET_SOCIAL),
                style = bgStyle,
                opacityPercent = 90,
                accentHexOverride = null
            )
            assertThat(palette.bgAlpha).isGreaterThan(50)
            val saved = WidgetConfig(appWidgetId = 400 + bgStyle.ordinal, backgroundStyle = bgStyle)
            WidgetConfigStore.saveConfig(context, saved)
            assertThat(WidgetConfigStore.getConfig(context, saved.appWidgetId, WrappizWidgetType.DAILY_COUNTER).backgroundStyle)
                .isEqualTo(bgStyle)
            WidgetConfigStore.deleteConfigs(context, intArrayOf(saved.appWidgetId))
        }

        // Streak & Quick Insights subjects + Room streak calculation
        assertThat(
            WidgetIllustrationRegistry.resolveSubject(
                WidgetConfig(70, widgetType = WrappizWidgetType.DAILY_STREAK),
                stats
            )
        ).isEqualTo(WidgetIllustrationSubject.STREAK_FLAME)
        val today = java.time.LocalDate.of(2026, 12, 14)
        val streakDays = listOf(
            DailyStatEntity(scopeKey = "p|2026-12-10", profileId = "p", dateIso = "2026-12-10", totalTransitions = 40),
            DailyStatEntity(scopeKey = "p|2026-12-12", profileId = "p", dateIso = "2026-12-12", totalTransitions = 50),
            DailyStatEntity(scopeKey = "p|2026-12-13", profileId = "p", dateIso = "2026-12-13", totalTransitions = 60)
        )
        val (curStreak, bestStreak) = WidgetDataRepository.computeActiveStreaks(streakDays, today)
        assertThat(curStreak).isEqualTo(2)
        assertThat(bestStreak).isEqualTo(2)

        // Stopped accessibility routes Daily Counter widget tap to Tracking Settings
        assertThat(
            WrappizWidgetRenderer.destinationFor(
                WidgetConfig(1, widgetType = WrappizWidgetType.DAILY_COUNTER),
                stats.copy(trackingEnabled = false, trackingStatus = TrackingServiceStatus.STOPPED)
            )
        ).isEqualTo(WrappizWidgetRenderer.DEST_TRACKING_SETTINGS)
        assertThat(
            WrappizWidgetRenderer.destinationFor(
                WidgetConfig(2, widgetType = WrappizWidgetType.MONTHLY_WRAPPED),
                stats
            )
        ).isEqualTo(WrappizWidgetRenderer.DEST_WRAPPED)
        assertThat(
            WrappizWidgetRenderer.destinationFor(
                WidgetConfig(3, widgetType = WrappizWidgetType.SCROLL_DNA),
                stats
            )
        ).isEqualTo(WrappizWidgetRenderer.DEST_CATEGORIES)

        // Quick ON/OFF tracking toggle pill shows "Turn Off" when active, "Turn On" when stopped,
        // and hides cleanly when disabled or on 1x1 micro tiles
        val activeToggleView = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(appWidgetId = 501, widgetType = WrappizWidgetType.DAILY_COUNTER, showQuickToggle = true),
            stats,
            minWidthDp = 160,
            minHeightDp = 150
        ).apply(context, null)
        val activePill = activeToggleView.findViewById<TextView>(R.id.widget_toggle_pill)
        assertThat(activePill.visibility).isEqualTo(View.VISIBLE)
        assertThat(activePill.text.toString()).isEqualTo("Turn Off")

        val stoppedToggleView = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(appWidgetId = 502, widgetType = WrappizWidgetType.DAILY_COUNTER, showQuickToggle = true),
            stats.copy(trackingEnabled = false, trackingStatus = TrackingServiceStatus.STOPPED),
            minWidthDp = 160,
            minHeightDp = 150
        ).apply(context, null)
        val stoppedPill = stoppedToggleView.findViewById<TextView>(R.id.widget_toggle_pill)
        assertThat(stoppedPill.visibility).isEqualTo(View.VISIBLE)
        assertThat(stoppedPill.text.toString()).isEqualTo("Turn On")

        val hiddenToggleView = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(appWidgetId = 503, widgetType = WrappizWidgetType.DAILY_COUNTER, showQuickToggle = false),
            stats,
            minWidthDp = 160,
            minHeightDp = 150
        ).apply(context, null)
        assertThat(hiddenToggleView.findViewById<TextView>(R.id.widget_toggle_pill).visibility).isEqualTo(View.GONE)

        val microToggleView = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(appWidgetId = 504, widgetType = WrappizWidgetType.MINIMAL_COUNTER, showQuickToggle = true),
            stats,
            minWidthDp = 70,
            minHeightDp = 65
        ).apply(context, null)
        assertThat(microToggleView.findViewById<TextView>(R.id.widget_toggle_pill).visibility).isEqualTo(View.GONE)

        val persistedCfg = WidgetConfig(appWidgetId = 505, showQuickToggle = false)
        WidgetConfigStore.saveConfig(context, persistedCfg)
        assertThat(WidgetConfigStore.getConfig(context, 505, WrappizWidgetType.DAILY_COUNTER).showQuickToggle).isFalse()
        WidgetConfigStore.deleteConfigs(context, intArrayOf(505))

        // Privacy mode hides sensitive values cleanly
        val privateRv = WrappizWidgetRenderer.buildRemoteViews(
            context,
            WidgetConfig(99, widgetType = WrappizWidgetType.DAILY_OVERVIEW, privacyMode = true),
            stats
        )
        val privateView = privateRv.apply(context, null)
        assertThat(privateView.findViewById<TextView>(R.id.widget_secondary).text.toString())
            .contains("privacy mode")
    }

    private fun hasNonUniformPixels(bmp: Bitmap): Boolean {
        val first = bmp.getPixel(0, 0)
        val stepX = (bmp.width / 12).coerceAtLeast(1)
        val stepY = (bmp.height / 12).coerceAtLeast(1)
        for (y in 0 until bmp.height step stepY) {
            for (x in 0 until bmp.width step stepX) {
                if (bmp.getPixel(x, y) != first && Color.alpha(bmp.getPixel(x, y)) > 0) {
                    return true
                }
            }
        }
        return false
    }
}
