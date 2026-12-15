package com.reelwrapped.app.widget

import android.content.Context
import com.reelwrapped.app.analytics.WrappedAnalyticsEngine
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.tracking.TrackingCoordinator
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.ThemeId
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Loads authoritative Reel, duration, weekly, category, Monthly Wrapped, and separate
 * sponsored-ad counts directly from Room + DataStore (works even offline or with
 * AccessibilityService disabled).
 */
object WidgetDataRepository {

    suspend fun loadSnapshot(
        context: Context,
        db: ReelWrappedDatabase,
        preferences: TrackingPreferences,
        isAccessibilityConnected: Boolean = false,
        liveStatusOverride: TrackingServiceStatus? = null
    ): WidgetStatsSnapshot {
        val prefs = preferences.prefsFlow.first()
        val appTheme = ThemeId.fromKey(prefs.appThemeId)
        val today = LocalDate.now()
        val todayIso = today.toString()
        val yesterdayIso = today.minusDays(1).toString()

        val allDays = db.dailyStatDao().observeRecentDays().first()
        val allReels = db.recognizedReelDao().observeAllReels().first()
        val allSessions = db.trackingSessionDao().observeAllSessions().first()

        val todayRows = allDays.filter { it.dateIso == todayIso }
        val yestRows = allDays.filter { it.dateIso == yesterdayIso }

        val todayCount = todayRows.sumOf { it.totalTransitions }
        val yesterdayCount = yestRows.sumOf { it.totalTransitions }
        val todayDurationMin = (todayRows.sumOf { it.totalDurationMs } / 60000L).toInt()
        val todaySponsored = todayRows.sumOf { it.sponsoredCount }

        val todaySessions = allSessions.count { sess ->
            java.time.Instant.ofEpochMilli(sess.startedAtMs)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDate() == today
        }

        val weeklyBars = (6L downTo 0L).map { minusDays ->
            val d = today.minusDays(minusDays)
            val iso = d.toString()
            val c = allDays.filter { it.dateIso == iso }.sumOf { it.totalTransitions }
            d.dayOfWeek.name.take(2) to c
        }
        val weeklyTotal = weeklyBars.sumOf { it.second }

        val (mReels, mSess, mDays) = WrappedAnalyticsEngine.filterByPeriod(
            reels = allReels,
            sessions = allSessions,
            dailyStats = allDays,
            period = WrappedPeriod.MONTHLY
        )
        val monthlyRecap = WrappedAnalyticsEngine.buildRecap(mReels, mSess, mDays)
        val allTimeRecap = WrappedAnalyticsEngine.buildRecap(allReels, allSessions, allDays)
        val (currentStreak, bestStreak) = computeActiveStreaks(allDays, today)

        val chosenTopCatKey = monthlyRecap.topGenre ?: allTimeRecap.topGenre
        val chosenTopCatLabel = chosenTopCatKey?.takeIf { it != "UNKNOWN" }?.let {
            GenreCategory.fromStorageKey(it).displayName
        }
        val topCatList = (monthlyRecap.topCategoriesBreakdown.ifEmpty { allTimeRecap.topCategoriesBreakdown })
            .take(4)
            .map { it.displayLabel to it.percentOfClassified }
        val covPercent = monthlyRecap.coverage.genreCoveragePercent.takeIf { monthlyRecap.totalTransitions > 0 }
            ?: allTimeRecap.coverage.genreCoveragePercent

        val effectiveServiceStatus = liveStatusOverride ?: when {
            !prefs.trackingEnabled || prefs.userStoppedTracking -> TrackingServiceStatus.STOPPED
            isAccessibilityConnected -> TrackingServiceStatus.STANDBY
            else -> TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY
        }

        return WidgetStatsSnapshot(
            todayReelsCount = todayCount,
            yesterdayReelsCount = yesterdayCount,
            todayDurationMinutes = todayDurationMin,
            todaySessionsCount = todaySessions,
            weeklyBars = weeklyBars,
            weeklyTotalCount = weeklyTotal,
            topCategoryKey = chosenTopCatKey,
            topCategoryLabel = chosenTopCatLabel,
            topCategories = topCatList,
            metadataCoveragePercent = covPercent,
            monthlyReelsCount = monthlyRecap.totalTransitions,
            monthlyDurationMinutes = monthlyRecap.totalDurationMinutes,
            peakHour24 = allTimeRecap.scrollDna.peakHour24,
            todaySponsoredCount = todaySponsored,
            monthlySponsoredCount = monthlyRecap.sponsoredAppearancesCount,
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            snapshotDateIso = todayIso,
            trackingStatus = effectiveServiceStatus,
            trackingEnabled = prefs.trackingEnabled && !prefs.userStoppedTracking,
            appThemeId = appTheme,
            isIllustrative = false
        )
    }

    /**
     * Computes consecutive active days (days with >= 1 confirmed organic Reel appearance).
     * Today is optional if the user hasn't opened Instagram yet today, so yesterday's live streak stays intact.
     */
    internal fun computeActiveStreaks(
        allDays: List<com.reelwrapped.app.data.local.DailyStatEntity>,
        today: LocalDate = LocalDate.now()
    ): Pair<Int, Int> {
        val activeDates = allDays
            .groupBy { it.dateIso }
            .filterValues { rows -> rows.sumOf { it.totalTransitions } > 0 }
            .keys
            .mapNotNull { iso -> runCatching { LocalDate.parse(iso) }.getOrNull() }
            .toSet()

        if (activeDates.isEmpty()) return 0 to 0

        var current = 0
        var probe = if (activeDates.contains(today)) today else today.minusDays(1)
        while (activeDates.contains(probe)) {
            current++
            probe = probe.minusDays(1)
        }

        val sorted = activeDates.sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in sorted) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            if (run > best) best = run
            prev = d
        }
        return current to best
    }

    /**
     * Used strictly inside Widget Studio preview when a brand-new user has zero recorded data;
     * clearly flagged [WidgetStatsSnapshot.isIllustrative] = true. Launcher widgets never show fake stats.
     */
    fun illustrativePreviewSnapshot(appThemeId: ThemeId): WidgetStatsSnapshot = WidgetStatsSnapshot(
        todayReelsCount = 124,
        yesterdayReelsCount = 148,
        todayDurationMinutes = 52,
        todaySessionsCount = 4,
        weeklyBars = listOf("MO" to 85, "TU" to 132, "WE" to 96, "TH" to 164, "FR" to 118, "SA" to 140, "SU" to 124),
        weeklyTotalCount = 859,
        topCategoryKey = "COMEDY",
        topCategoryLabel = "Comedy",
        topCategories = listOf("Comedy" to 42, "Fitness" to 28, "Tech" to 18),
        metadataCoveragePercent = 76,
        monthlyReelsCount = 1840,
        monthlyDurationMinutes = 790,
        peakHour24 = 22,
        todaySponsoredCount = 9,
        monthlySponsoredCount = 94,
        currentStreakDays = 7,
        bestStreakDays = 14,
        snapshotDateIso = LocalDate.now().toString(),
        trackingStatus = TrackingServiceStatus.STANDBY,
        trackingEnabled = true,
        appThemeId = appThemeId,
        isIllustrative = true
    )
}
