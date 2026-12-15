package com.reelwrapped.app.analytics

import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

enum class WrappedStorySceneKind {
    INTRO,
    REEL_COUNT,
    SCROLL_TIME,
    ACTIVITY_PATTERNS,
    PEAK_HOUR,
    TOP_CATEGORIES,
    SCROLL_DNA,
    COMPARISONS,
    FINAL_CARD,
    SHARE_OUTRO
}

data class WrappedPeriodWindow(
    val period: WrappedPeriod,
    val periodKey: String,
    val displayTitle: String,
    val rangeLabel: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val isInProgress: Boolean,
    val hasData: Boolean,
    val reelsCount: Int
)

data class WrappedStoryScene(
    val index: Int,
    val kind: WrappedStorySceneKind,
    val durationMs: Long,
    val startMs: Long,
    val endMs: Long,
    val eyebrow: String,
    val headline: String,
    val subline: String
)

/**
 * Immutable snapshot captured the instant a user opens or shares a Wrapped story.
 * Ensures the in-app story player and exported MP4 share the exact same numbers & revision key.
 */
data class WrappedSnapshot(
    val period: WrappedPeriod,
    val periodKey: String,
    val landingTitle: String,
    val periodLabel: String,
    val rangeLabel: String,
    val isInProgress: Boolean,
    val firstTrackedDateIso: String?,
    val recap: WrappedRecapSummary,
    val activityBars: List<Pair<String, Int>>,
    val activityChartSubtitle: String,
    val previousPeriodReelsCount: Int?,
    val previousPeriodLabel: String?,
    val comparisonDeltaPercent: Int?,
    val comparisonHeadline: String?,
    val comparisonNote: String?,
    val isPartialComparison: Boolean,
    val statsRevision: Long,
    val rendererVersion: Int = 3,
    val scenes: List<WrappedStoryScene>
) {
    val totalDurationMs: Long get() = scenes.lastOrNull()?.endMs ?: 0L
}

object WrappedStoryTimeline {

    /**
     * Enumerates available calendar windows (completed + current in-progress) strictly for
     * Weekly, Monthly, and Yearly periods using consistent local calendar boundaries.
     */
    fun availablePeriodWindows(
        period: WrappedPeriod,
        dailyStats: List<DailyStatEntity>,
        reels: List<RecognizedReelEntity> = emptyList(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        now: LocalDate = LocalDate.now(zoneId)
    ): List<WrappedPeriodWindow> {
        val organicDaily = mutableMapOf<LocalDate, Int>()
        for (stat in dailyStats) {
            val d = runCatching { LocalDate.parse(stat.dateIso) }.getOrNull() ?: continue
            organicDaily[d] = (organicDaily[d] ?: 0) + stat.totalTransitions
        }
        if (organicDaily.isEmpty()) {
            for (r in reels.filter { it.contentType != "SPONSORED_AD" }) {
                val d = Instant.ofEpochMilli(r.lastSeenMs).atZone(zoneId).toLocalDate()
                organicDaily[d] = (organicDaily[d] ?: 0) + r.appearanceCount
            }
        }
        val firstDate = organicDaily.keys.minOrNull()

        return when (period) {
            WrappedPeriod.WEEKLY -> {
                val currentWeekStart = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val candidateStarts = mutableListOf(currentWeekStart)
                // Add completed calendar weeks that contain data (plus last completed week)
                candidateStarts.add(currentWeekStart.minusWeeks(1))
                organicDaily.keys
                    .map { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
                    .distinct()
                    .sortedDescending()
                    .forEach { if (it !in candidateStarts) candidateStarts.add(it) }

                val wf = WeekFields.ISO
                candidateStarts.take(12).map { ws ->
                    val we = ws.plusDays(6)
                    val isCurrent = ws == currentWeekStart
                    val weekNum = ws.get(wf.weekOfWeekBasedYear())
                    val key = "%04d-W%02d".format(Locale.US, ws.get(wf.weekBasedYear()), weekNum)
                    val count = organicDaily.entries.filter { (d, _) -> !d.isBefore(ws) && !d.isAfter(we) }.sumOf { it.value }
                    val effectiveStart = if (isCurrent && firstDate != null && firstDate.isAfter(ws)) firstDate else ws
                    val effectiveEnd = if (isCurrent) now else we
                    val rangeStr = formatRange(effectiveStart, effectiveEnd)
                    val title = if (isCurrent) "This Week · In progress" else "Week $weekNum · Completed"
                    WrappedPeriodWindow(
                        period = period,
                        periodKey = key,
                        displayTitle = title,
                        rangeLabel = rangeStr,
                        startDate = ws,
                        endDate = we,
                        isInProgress = isCurrent,
                        hasData = count > 0,
                        reelsCount = count
                    )
                }.filter { it.isInProgress || it.hasData }
            }

            WrappedPeriod.MONTHLY -> {
                val currentYm = YearMonth.from(now)
                val months = linkedSetOf(currentYm, currentYm.minusMonths(1))
                organicDaily.keys.map { YearMonth.from(it) }.sortedDescending().forEach { months.add(it) }
                months.take(12).map { ym ->
                    val start = ym.atDay(1)
                    val end = ym.atEndOfMonth()
                    val isCurrent = ym == currentYm
                    val count = organicDaily.entries.filter { (d, _) -> !d.isBefore(start) && !d.isAfter(end) }.sumOf { it.value }
                    val label = "${ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${ym.year}"
                    WrappedPeriodWindow(
                        period = period,
                        periodKey = ym.toString(),
                        displayTitle = if (isCurrent) "$label · In progress" else "$label · Completed",
                        rangeLabel = formatRange(if (isCurrent && firstDate != null && firstDate.isAfter(start)) firstDate else start, if (isCurrent) now else end),
                        startDate = start,
                        endDate = end,
                        isInProgress = isCurrent,
                        hasData = count > 0,
                        reelsCount = count
                    )
                }.filter { it.isInProgress || it.hasData }
            }

            WrappedPeriod.YEARLY -> {
                val currentYear = Year.from(now)
                val years = linkedSetOf(currentYear, currentYear.minusYears(1))
                organicDaily.keys.map { Year.from(it) }.sortedDescending().forEach { years.add(it) }
                years.take(6).map { yr ->
                    val start = yr.atDay(1)
                    val end = yr.atMonth(12).atEndOfMonth()
                    val isCurrent = yr == currentYear
                    val count = organicDaily.entries.filter { (d, _) -> !d.isBefore(start) && !d.isAfter(end) }.sumOf { it.value }
                    WrappedPeriodWindow(
                        period = period,
                        periodKey = yr.toString(),
                        displayTitle = if (isCurrent) "${yr.value} · In progress" else "${yr.value} · Completed",
                        rangeLabel = formatRange(if (isCurrent && firstDate != null && firstDate.isAfter(start)) firstDate else start, if (isCurrent) now else end),
                        startDate = start,
                        endDate = end,
                        isInProgress = isCurrent,
                        hasData = count > 0,
                        reelsCount = count
                    )
                }.filter { it.isInProgress || it.hasData }
            }
        }
    }

    fun defaultWindowFor(
        period: WrappedPeriod,
        dailyStats: List<DailyStatEntity>,
        reels: List<RecognizedReelEntity> = emptyList(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        now: LocalDate = LocalDate.now(zoneId)
    ): WrappedPeriodWindow {
        val windows = availablePeriodWindows(period, dailyStats, reels, zoneId, now)
        // Prefer latest completed period with data; fall back to current in-progress period cleanly
        return windows.firstOrNull { !it.isInProgress && it.hasData }
            ?: windows.firstOrNull { it.hasData }
            ?: windows.first()
    }

    fun buildSnapshot(
        window: WrappedPeriodWindow,
        reels: List<RecognizedReelEntity>,
        sessions: List<TrackingSessionEntity>,
        dailyStats: List<DailyStatEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WrappedSnapshot {
        val fReels = reels.filter { r ->
            val d = Instant.ofEpochMilli(r.lastSeenMs).atZone(zoneId).toLocalDate()
            !d.isBefore(window.startDate) && !d.isAfter(window.endDate)
        }
        val fSessions = sessions.filter { s ->
            val d = Instant.ofEpochMilli(s.startedAtMs).atZone(zoneId).toLocalDate()
            !d.isBefore(window.startDate) && !d.isAfter(window.endDate)
        }
        val startIso = window.startDate.toString()
        val endIso = window.endDate.toString()
        val fDays = dailyStats.filter { it.dateIso in startIso..endIso }

        val recap = WrappedAnalyticsEngine.buildRecap(fReels, fSessions, fDays, zoneId = zoneId)
        val firstTrackedDateIso = dailyStats.filter { it.totalTransitions > 0 }.minByOrNull { it.dateIso }?.dateIso

        // Adapted chart bars by period density
        val (bars, chartSubtitle) = buildActivitySeries(window, fDays, fReels, zoneId)

        // Equivalent previous period comparison
        val (prevStart, prevEnd, prevLabel) = when (window.period) {
            WrappedPeriod.WEEKLY -> Triple(window.startDate.minusWeeks(1), window.endDate.minusWeeks(1), "Previous week")
            WrappedPeriod.MONTHLY -> {
                val pm = YearMonth.from(window.startDate).minusMonths(1)
                Triple(pm.atDay(1), pm.atEndOfMonth(), pm.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()))
            }
            WrappedPeriod.YEARLY -> {
                val py = Year.from(window.startDate).minusYears(1)
                Triple(py.atDay(1), py.atMonth(12).atEndOfMonth(), py.value.toString())
            }
        }
        val pStartIso = prevStart.toString()
        val pEndIso = prevEnd.toString()
        val prevDays = dailyStats.filter { it.dateIso in pStartIso..pEndIso }
        val prevReelsTotal = prevDays.sumOf { it.totalTransitions }.takeIf { it > 0 }
            ?: reels.filter { r ->
                val d = Instant.ofEpochMilli(r.lastSeenMs).atZone(zoneId).toLocalDate()
                r.contentType != "SPONSORED_AD" && !d.isBefore(prevStart) && !d.isAfter(prevEnd)
            }.sumOf { it.appearanceCount }.takeIf { it > 0 }

        var compDeltaPct: Int? = null
        var compHeadline: String? = null
        var compNote: String? = null
        if (prevReelsTotal != null && prevReelsTotal > 0 && recap.totalTransitions > 0) {
            val delta = recap.totalTransitions - prevReelsTotal
            val pct = ((delta.toFloat() / prevReelsTotal) * 100f).toInt()
            compDeltaPct = pct
            val sign = if (pct >= 0) "+" else ""
            compHeadline = "$sign$pct% vs $prevLabel"
            compNote = if (window.isInProgress) {
                "${recap.totalTransitions} Reels so far (in progress) compared with $prevReelsTotal full-period Reels in $prevLabel."
            } else {
                "${recap.totalTransitions} Reels compared with $prevReelsTotal Reels in $prevLabel."
            }
        }

        val landingTitle = when (window.period) {
            WrappedPeriod.WEEKLY -> "Your week in Reels."
            WrappedPeriod.MONTHLY -> "Your month in moments."
            WrappedPeriod.YEARLY -> "Your year in scrolling."
        }

        val revHash = computeRevisionHash(window.periodKey, recap, bars)
        val scenes = buildAdaptiveScenes(
            window = window,
            recap = recap,
            activityBars = bars,
            comparisonHeadline = compHeadline,
            comparisonNote = compNote
        )

        return WrappedSnapshot(
            period = window.period,
            periodKey = window.periodKey,
            landingTitle = landingTitle,
            periodLabel = window.period.label,
            rangeLabel = window.rangeLabel,
            isInProgress = window.isInProgress,
            firstTrackedDateIso = firstTrackedDateIso,
            recap = recap,
            activityBars = bars,
            activityChartSubtitle = chartSubtitle,
            previousPeriodReelsCount = prevReelsTotal,
            previousPeriodLabel = prevLabel,
            comparisonDeltaPercent = compDeltaPct,
            comparisonHeadline = compHeadline,
            comparisonNote = compNote,
            isPartialComparison = window.isInProgress,
            statsRevision = revHash,
            scenes = scenes
        )
    }

    private fun buildActivitySeries(
        window: WrappedPeriodWindow,
        days: List<DailyStatEntity>,
        reels: List<RecognizedReelEntity>,
        zoneId: ZoneId
    ): Pair<List<Pair<String, Int>>, String> {
        val byDate = mutableMapOf<LocalDate, Int>()
        for (d in days) {
            val ld = runCatching { LocalDate.parse(d.dateIso) }.getOrNull() ?: continue
            byDate[ld] = (byDate[ld] ?: 0) + d.totalTransitions
        }
        if (byDate.isEmpty()) {
            for (r in reels.filter { it.contentType != "SPONSORED_AD" }) {
                val ld = Instant.ofEpochMilli(r.lastSeenMs).atZone(zoneId).toLocalDate()
                byDate[ld] = (byDate[ld] ?: 0) + r.appearanceCount
            }
        }
        return when (window.period) {
            WrappedPeriod.WEEKLY -> {
                val list = (0L..6L).map { off ->
                    val dt = window.startDate.plusDays(off)
                    dt.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2) to (byDate[dt] ?: 0)
                }
                list to "Daily organic Reels across this week"
            }
            WrappedPeriod.MONTHLY -> {
                val ym = YearMonth.from(window.startDate)
                val maxDay = ym.lengthOfMonth()
                val buckets = listOf(1..7, 8..14, 15..21, 22..28, 29..maxDay).filter { !it.isEmpty() }
                val list = buckets.mapIndexed { idx, r ->
                    val sum = (r.first..r.last).sumOf { dayNum -> byDate[ym.atDay(dayNum)] ?: 0 }
                    "W${idx + 1}" to sum
                }
                list to "Weekly totals across ${ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())}"
            }
            WrappedPeriod.YEARLY -> {
                val yr = Year.from(window.startDate)
                val list = (1..12).map { m ->
                    val ym = yr.atMonth(m)
                    val sum = byDate.entries.filter { (dt, _) -> YearMonth.from(dt) == ym }.sumOf { it.value }
                    ym.month.getDisplayName(TextStyle.NARROW, Locale.getDefault()) to sum
                }
                list to "Monthly organic Reels in ${yr.value}"
            }
        }
    }

    private fun buildAdaptiveScenes(
        window: WrappedPeriodWindow,
        recap: WrappedRecapSummary,
        activityBars: List<Pair<String, Int>>,
        comparisonHeadline: String?,
        comparisonNote: String?
    ): List<WrappedStoryScene> {
        val defs = mutableListOf<Triple<WrappedStorySceneKind, Long, Triple<String, String, String>>>()

        val periodWord = when (window.period) {
            WrappedPeriod.WEEKLY -> "Your week."
            WrappedPeriod.MONTHLY -> "Your month."
            WrappedPeriod.YEARLY -> "Your year."
        }
        defs += Triple(
            WrappedStorySceneKind.INTRO,
            3_400L,
            Triple(
                window.displayTitle.uppercase(Locale.getDefault()),
                "$periodWord\nYour moments.\nYour Wrapped.",
                window.rangeLabel
            )
        )

        if (recap.totalTransitions > 0) {
            defs += Triple(
                WrappedStorySceneKind.REEL_COUNT,
                3_800L,
                Triple(
                    "ORGANIC REEL APPEARANCES",
                    "${recap.totalTransitions}",
                    "${recap.activeDaysCount} active day(s) · avg ${recap.averageDailyReels}/day"
                )
            )
        }

        if (recap.totalDurationMinutes > 0 || recap.totalTransitions > 0) {
            val hrs = recap.totalDurationMinutes / 60
            val mins = recap.totalDurationMinutes % 60
            val durStr = if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
            defs += Triple(
                WrappedStorySceneKind.SCROLL_TIME,
                3_800L,
                Triple(
                    "ESTIMATED SCROLLING TIME",
                    durStr,
                    "Based on active Reels sessions"
                )
            )
        }

        if (activityBars.any { it.second > 0 }) {
            val peakBar = activityBars.maxByOrNull { it.second }
            defs += Triple(
                WrappedStorySceneKind.ACTIVITY_PATTERNS,
                4_200L,
                Triple(
                    "ACTIVITY PATTERNS",
                    peakBar?.let { "Peak on ${it.first} (${it.second})" } ?: "Your rhythm",
                    when (window.period) {
                        WrappedPeriod.WEEKLY -> "Daily organic Reels breakdown"
                        WrappedPeriod.MONTHLY -> "Weekly momentum across the month"
                        WrappedPeriod.YEARLY -> "12-month scrolling timeline"
                    }
                )
            )
        }

        val peakHour = recap.scrollDna.peakHour24
        if (peakHour != null && recap.totalTransitions >= 3) {
            val h12 = when {
                peakHour == 0 -> "12 AM"
                peakHour < 12 -> "$peakHour AM"
                peakHour == 12 -> "12 PM"
                else -> "${peakHour - 12} PM"
            }
            val zoneDesc = when (peakHour) {
                in 5..11 -> "Morning scroll window"
                in 12..17 -> "Afternoon break bursts"
                in 18..21 -> "Evening wind-down hours"
                else -> "Late-night scroll streak"
            }
            defs += Triple(
                WrappedStorySceneKind.PEAK_HOUR,
                3_600L,
                Triple("PEAK SCROLLING HOUR", h12, zoneDesc)
            )
        }

        if (recap.topCategoriesBreakdown.isNotEmpty() && recap.classifiedAppearancesCount >= 3) {
            val topCat = recap.topCategoriesBreakdown.first()
            defs += Triple(
                WrappedStorySceneKind.TOP_CATEGORIES,
                4_200L,
                Triple(
                    "TOP CATEGORIES",
                    "${topCat.displayLabel} · ${topCat.percentOfClassified}%",
                    "Based on ${recap.classifiedAppearancesCount} categorized Reels"
                )
            )
        }

        if (recap.classifiedAppearancesCount >= 3 || recap.totalTransitions >= 5) {
            val dnaHeadline = recap.eraTitle ?: recap.reelPersonality
            val dnaSub = recap.sparseMetadataNotice
                ?: "Repeat rate ${recap.scrollDna.repeatRatePercent}% · ${recap.coverage.genreCoveragePercent}% metadata classified"
            defs += Triple(
                WrappedStorySceneKind.SCROLL_DNA,
                4_000L,
                Triple("YOUR SCROLL DNA", dnaHeadline, dnaSub)
            )
        }

        if (!comparisonHeadline.isNullOrBlank() && !comparisonNote.isNullOrBlank()) {
            defs += Triple(
                WrappedStorySceneKind.COMPARISONS,
                4_000L,
                Triple("PERIOD COMPARISON", comparisonHeadline, comparisonNote)
            )
        }

        defs += Triple(
            WrappedStorySceneKind.FINAL_CARD,
            5_200L,
            Triple(
                "${window.period.label.uppercase(Locale.getDefault())} WRAPPED",
                if (recap.totalTransitions > 0) "${recap.totalTransitions}" else "Ready to track",
                if (recap.totalTransitions > 0) window.rangeLabel else "Watch Reels on Instagram to build this recap."
            )
        )

        var cursor = 0L
        return defs.mapIndexed { idx, (kind, dur, texts) ->
            val st = cursor
            val en = cursor + dur
            cursor = en
            WrappedStoryScene(
                index = idx,
                kind = kind,
                durationMs = dur,
                startMs = st,
                endMs = en,
                eyebrow = texts.first,
                headline = texts.second,
                subline = texts.third
            )
        }
    }

    private fun computeRevisionHash(periodKey: String, recap: WrappedRecapSummary, bars: List<Pair<String, Int>>): Long {
        var h = periodKey.hashCode().toLong()
        h = h * 31L + recap.totalTransitions
        h = h * 31L + recap.totalDurationMinutes
        h = h * 31L + recap.classifiedAppearancesCount
        h = h * 31L + (recap.topGenre?.hashCode() ?: 0)
        h = h * 31L + bars.sumOf { it.second }
        return h xor (h ushr 16)
    }

    private fun formatRange(start: LocalDate, end: LocalDate): String {
        val m1 = start.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        val m2 = end.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        return if (start.year == end.year) {
            if (start == end) "$m1 ${start.dayOfMonth}, ${start.year}"
            else "$m1 ${start.dayOfMonth} – $m2 ${end.dayOfMonth}, ${end.year}"
        } else {
            "$m1 ${start.dayOfMonth}, ${start.year} – $m2 ${end.dayOfMonth}, ${end.year}"
        }
    }
}
