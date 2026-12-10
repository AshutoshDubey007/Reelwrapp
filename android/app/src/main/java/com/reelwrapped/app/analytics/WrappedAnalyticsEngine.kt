package com.reelwrapped.app.analytics

import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.GenreCategory
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId

enum class WrappedPeriod(val label: String) {
    MONTHLY("Monthly"),
    ANNUAL("Annual"),
    ALL_TIME("All Time")
}

data class ScrollDnaSummary(
    val peakHour24: Int?,
    val peakWeekday: String?,
    val avgSessionDurationMinutes: Int,
    val totalSessions: Int,
    val repeatRatePercent: Int,
    val hourlyDistribution: Map<Int, Int> = emptyMap()
)

data class AudioEraSummary(
    val topAudioLabel: String?,
    val originalAudioPercent: Int,
    val namedAudioCount: Int
)

data class MetadataCoverageSummary(
    val creatorCoveragePercent: Int,
    val captionCoveragePercent: Int,
    val audioCoveragePercent: Int,
    val genreCoveragePercent: Int
)

data class CategoryShareStat(
    val categoryKey: String,
    val displayLabel: String,
    val appearances: Int,
    val percentOfClassified: Int,
    val percentOfAllDetected: Int
)

data class WrappedRecapSummary(
    val totalTransitions: Int,
    val uniqueMetadataRecords: Int,
    val repeatedAppearances: Int,
    val totalDurationMinutes: Int,
    val activeDaysCount: Int = 0,
    val averageDailyReels: Int = 0,
    val consistencyPercent: Int = 0,
    val uniqueCategoriesCount: Int = 0,
    val topCreator: String?,
    val topGenre: String?,
    val reelPersonality: String,
    val scrollDna: ScrollDnaSummary,
    val audioEra: AudioEraSummary,
    val coverage: MetadataCoverageSummary,
    val algorithmEvolutionNote: String,
    val monthOverMonthNote: String = "Track across 2+ months for comparison.",
    val trackedDateRange: String,
    val accountLabel: String? = null,
    val mostActiveDate: String? = null,
    val longestSessionMinutes: Int = 0,
    val hallOfFameSummary: String? = null,
    val hasLegacyContaminatedWarning: Boolean = false,
    val includesImportedData: Boolean = false,
    val classifiedAppearancesCount: Int = 0,
    val unclassifiedAppearancesCount: Int = 0,
    val topCategoriesBreakdown: List<CategoryShareStat> = emptyList(),
    val eraTitle: String? = null,
    val sparseMetadataNotice: String? = null
)

/**
 * Computes Scroll DNA, Reel Personality, Algorithm Evolution, Audio Era,
 * Metadata Coverage, and Monthly/Annual Wrapped summaries strictly from real tracked local data.
 */
object WrappedAnalyticsEngine {

    fun filterByPeriod(
        reels: List<RecognizedReelEntity>,
        sessions: List<TrackingSessionEntity>,
        dailyStats: List<DailyStatEntity>,
        period: WrappedPeriod,
        zoneId: ZoneId = ZoneId.systemDefault(),
        now: LocalDate = LocalDate.now(zoneId)
    ): Triple<List<RecognizedReelEntity>, List<TrackingSessionEntity>, List<DailyStatEntity>> {
        if (period == WrappedPeriod.ALL_TIME) return Triple(reels, sessions, dailyStats)
        val prefix = when (period) {
            WrappedPeriod.MONTHLY -> YearMonth.from(now).toString() // YYYY-MM
            WrappedPeriod.ANNUAL -> Year.from(now).toString() // YYYY
            WrappedPeriod.ALL_TIME -> ""
        }
        val fDays = dailyStats.filter { it.dateIso.startsWith(prefix) }
        val fReels = reels.filter { r ->
            Instant.ofEpochMilli(r.lastSeenMs).atZone(zoneId).toLocalDate().toString().startsWith(prefix)
        }
        val fSessions = sessions.filter { s ->
            Instant.ofEpochMilli(s.startedAtMs).atZone(zoneId).toLocalDate().toString().startsWith(prefix)
        }
        return Triple(fReels, fSessions, fDays)
    }

    fun buildRecap(
        reels: List<RecognizedReelEntity>,
        sessions: List<TrackingSessionEntity>,
        dailyStats: List<DailyStatEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        accountLabel: String? = null
    ): WrappedRecapSummary {
        val totalTransitions = dailyStats.sumOf { it.totalTransitions }
            .takeIf { it > 0 } ?: reels.sumOf { it.appearanceCount }
        val uniqueCount = reels.size
        val repeated = reels.sumOf { (it.appearanceCount - 1).coerceAtLeast(0) }
        val totalDurationMs = dailyStats.sumOf { it.totalDurationMs }
            .takeIf { it > 0L } ?: reels.sumOf { it.totalVisibleDurationMs }

        val topCreator = reels
            .filter { !it.creatorUsername.isNullOrBlank() }
            .groupBy { it.creatorUsername!! }
            .maxByOrNull { (_, list) -> list.sumOf { it.appearanceCount } }
            ?.key

        val knownGenres = reels
            .filter { it.primaryGenre != "UNKNOWN" }
            .groupBy { it.primaryGenre }
            .mapValues { (_, list) -> list.sumOf { it.appearanceCount } }
        val topGenre = knownGenres.maxByOrNull { it.value }?.key
        val allAppearancesDenom = totalTransitions.coerceAtLeast(reels.sumOf { it.appearanceCount })
        val classifiedAppearances = knownGenres.values.sum().coerceAtMost(allAppearancesDenom)
        val unclassifiedAppearances = (allAppearancesDenom - classifiedAppearances).coerceAtLeast(0)
        val topCategoriesBreakdown = knownGenres.entries
            .sortedByDescending { it.value }
            .map { (key, appearances) ->
                CategoryShareStat(
                    categoryKey = key,
                    displayLabel = GenreCategory.fromStorageKey(key).displayName,
                    appearances = appearances,
                    percentOfClassified = if (classifiedAppearances > 0) {
                        ((appearances * 100f) / classifiedAppearances).toInt().coerceIn(0, 100)
                    } else 0,
                    percentOfAllDetected = if (allAppearancesDenom > 0) {
                        ((appearances * 100f) / allAppearancesDenom).toInt().coerceIn(0, 100)
                    } else 0
                )
            }

        // Coverage metrics
        val creatorCov = if (uniqueCount > 0) (reels.count { !it.creatorUsername.isNullOrBlank() } * 100) / uniqueCount else 0
        val captionCov = if (uniqueCount > 0) (reels.count { !it.captionSnippet.isNullOrBlank() } * 100) / uniqueCount else 0
        val audioCov = if (uniqueCount > 0) (reels.count { !it.audioLabel.isNullOrBlank() } * 100) / uniqueCount else 0
        val genreCov = if (uniqueCount > 0) (reels.count { it.primaryGenre != "UNKNOWN" } * 100) / uniqueCount else 0
        val coverage = MetadataCoverageSummary(creatorCov, captionCov, audioCov, genreCov)
        val topGenreAppearances = topGenre?.let { knownGenres[it] } ?: 0
        val hasReliableGenreEvidence = topGenre != null && topGenreAppearances >= 3 && (genreCov >= 25 || classifiedAppearances >= 5)
        val eraTitle = if (hasReliableGenreEvidence) {
            "Your ${GenreCategory.fromStorageKey(topGenre!!).displayName} Era"
        } else null
        val sparseMetadataNotice = when {
            allAppearancesDenom == 0 -> null
            classifiedAppearances == 0 -> "No Reel metadata exposed enough signal to classify out of $allAppearancesDenom detected appearances."
            classifiedAppearances < 3 -> "Only $classifiedAppearances of $allAppearancesDenom Reel appearances had enough caption/hashtag metadata to classify reliably."
            genreCov < 35 -> "Categories reflect $classifiedAppearances classified appearances (${genreCov}% metadata coverage across $uniqueCount unique records)."
            else -> null
        }

        // Scroll DNA
        val hourCounts = mutableMapOf<Int, Int>()
        val dayCounts = mutableMapOf<String, Int>()
        for (r in reels) {
            val zdt = Instant.ofEpochMilli(r.lastSeenMs).atZone(zoneId)
            hourCounts[zdt.hour] = (hourCounts[zdt.hour] ?: 0) + r.appearanceCount
            val dayName = zdt.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
            dayCounts[dayName] = (dayCounts[dayName] ?: 0) + r.appearanceCount
        }
        val peakHour = hourCounts.maxByOrNull { it.value }?.key
        val peakWeekday = dayCounts.maxByOrNull { it.value }?.key

        val finishedSessions = sessions.filter { it.endedAtMs != null && it.endedAtMs >= it.startedAtMs }
        val avgSessionMins = if (finishedSessions.isNotEmpty()) {
            (finishedSessions.sumOf { (it.endedAtMs!! - it.startedAtMs) } / finishedSessions.size / 60000L).toInt()
        } else 0
        val longestSessionMins = finishedSessions.maxOfOrNull { (it.endedAtMs!! - it.startedAtMs) / 60000L }?.toInt() ?: 0

        val repeatRate = if (totalTransitions > 0) {
            ((repeated.toFloat() / totalTransitions) * 100f).toInt().coerceIn(0, 100)
        } else 0

        val scrollDna = ScrollDnaSummary(
            peakHour24 = peakHour,
            peakWeekday = peakWeekday,
            avgSessionDurationMinutes = avgSessionMins,
            totalSessions = sessions.size,
            repeatRatePercent = repeatRate,
            hourlyDistribution = hourCounts.toMap()
        )

        // Audio Era
        val audioReels = reels.filter { !it.audioLabel.isNullOrBlank() }
        val originalCount = audioReels.count { it.isOriginalAudio }
        val originalPct = if (audioReels.isNotEmpty()) (originalCount * 100) / audioReels.size else 0
        val topAudio = audioReels
            .groupBy { it.audioLabel!! }
            .maxByOrNull { (_, list) -> list.sumOf { it.appearanceCount } }
            ?.key
        val audioEra = AudioEraSummary(
            topAudioLabel = topAudio,
            originalAudioPercent = originalPct,
            namedAudioCount = audioReels.size
        )

        val personality = derivePersonality(
            totalTransitions = totalTransitions,
            reliableTopGenre = if (hasReliableGenreEvidence) GenreCategory.fromStorageKey(topGenre!!).displayName else null,
            peakHour = peakHour,
            repeatRate = repeatRate,
            uniqueCreators = reels.mapNotNull { it.creatorUsername }.distinct().size
        )

        val evolutionNote = computeAlgorithmEvolution(reels)

        val sortedDates = dailyStats.filter { it.totalTransitions > 0 }.map { it.dateIso }.distinct().sorted()
        val activeDaysCount = sortedDates.size
        val averageDailyReels = if (activeDaysCount > 0) totalTransitions / activeDaysCount else 0
        val consistencyPercent = if (sortedDates.size >= 2) {
            val firstD = runCatching { LocalDate.parse(sortedDates.first()) }.getOrNull()
            val lastD = runCatching { LocalDate.parse(sortedDates.last()) }.getOrNull()
            if (firstD != null && lastD != null) {
                val span = (java.time.temporal.ChronoUnit.DAYS.between(firstD, lastD).toInt() + 1).coerceAtLeast(1)
                ((activeDaysCount * 100) / span).coerceIn(0, 100)
            } else 100
        } else if (activeDaysCount == 1) 100 else 0

        val dateRange = when {
            sortedDates.size >= 2 -> "${sortedDates.first()} to ${sortedDates.last()}"
            sortedDates.size == 1 -> sortedDates.first()
            else -> "No tracked dates yet"
        }

        val monthlyTotals = dailyStats
            .groupBy { it.dateIso.take(7) }
            .mapValues { (_, list) -> list.sumOf { it.totalTransitions } }
            .entries
            .sortedBy { it.key }
        val monthOverMonthNote = if (monthlyTotals.size >= 2) {
            val prev = monthlyTotals[monthlyTotals.size - 2]
            val curr = monthlyTotals.last()
            val delta = curr.value - prev.value
            val pctStr = if (prev.value > 0) {
                val pct = ((delta.toFloat() / prev.value) * 100f).toInt()
                if (pct >= 0) "+$pct%" else "$pct%"
            } else {
                "${curr.value} Reels"
            }
            "${curr.key} (${curr.value}) vs ${prev.key} (${prev.value}): $pctStr"
        } else {
            "Track across 2+ months to unlock month-to-month comparison."
        }

        val mostActiveDate = dailyStats
            .groupBy { it.dateIso }
            .mapValues { (_, list) -> list.sumOf { it.totalTransitions } }
            .maxByOrNull { it.value }
            ?.takeIf { it.value > 0 }
            ?.let { "${it.key} (${it.value} Reels)" }

        val hallOfFame = reels
            .filter { it.appearanceCount > 1 && (!it.creatorUsername.isNullOrBlank() || !it.audioLabel.isNullOrBlank()) }
            .maxByOrNull { it.appearanceCount }
            ?.let { top ->
                val who = top.creatorUsername?.let { "@$it" } ?: top.audioLabel ?: "Recognized Reel"
                "$who (${top.appearanceCount}x appearances)"
            }

        val hasLegacyWarning = reels.any { it.dataQualityFlag == "LEGACY_HISTORICAL" } ||
            dailyStats.any { it.dataQualityFlag == "LEGACY_HISTORICAL" }
        val hasImported = reels.any { it.dataQualityFlag == "IMPORTED_HISTORY" } ||
            dailyStats.any { it.dataQualityFlag == "IMPORTED_HISTORY" }

        return WrappedRecapSummary(
            totalTransitions = totalTransitions,
            uniqueMetadataRecords = uniqueCount,
            repeatedAppearances = repeated,
            totalDurationMinutes = (totalDurationMs / 60000L).toInt(),
            activeDaysCount = activeDaysCount,
            averageDailyReels = averageDailyReels,
            consistencyPercent = consistencyPercent,
            uniqueCategoriesCount = knownGenres.size,
            topCreator = topCreator,
            topGenre = topGenre,
            reelPersonality = personality,
            scrollDna = scrollDna,
            audioEra = audioEra,
            coverage = coverage,
            algorithmEvolutionNote = evolutionNote,
            monthOverMonthNote = monthOverMonthNote,
            trackedDateRange = dateRange,
            accountLabel = accountLabel,
            mostActiveDate = mostActiveDate,
            longestSessionMinutes = longestSessionMins,
            hallOfFameSummary = hallOfFame,
            hasLegacyContaminatedWarning = hasLegacyWarning,
            includesImportedData = hasImported,
            classifiedAppearancesCount = classifiedAppearances,
            unclassifiedAppearancesCount = unclassifiedAppearances,
            topCategoriesBreakdown = topCategoriesBreakdown,
            eraTitle = eraTitle,
            sparseMetadataNotice = sparseMetadataNotice
        )
    }

    private fun derivePersonality(
        totalTransitions: Int,
        reliableTopGenre: String?,
        peakHour: Int?,
        repeatRate: Int,
        uniqueCreators: Int
    ): String {
        if (totalTransitions < 5) return "Calibrating (track more Reels)"
        val timeTag = when {
            peakHour == null -> ""
            peakHour >= 22 || peakHour <= 4 -> "Night-Owl "
            peakHour in 5..11 -> "Morning "
            else -> ""
        }
        return when {
            repeatRate >= 25 -> "${timeTag}Loop Connoisseur"
            uniqueCreators >= 15 && reliableTopGenre != null -> "${timeTag}$reliableTopGenre Explorer"
            reliableTopGenre != null -> "${timeTag}$reliableTopGenre Enthusiast"
            else -> "${timeTag}Steady Scroller"
        }
    }

    private fun computeAlgorithmEvolution(reels: List<RecognizedReelEntity>): String {
        val known = reels.filter { it.primaryGenre != "UNKNOWN" }.sortedBy { it.firstSeenMs }
        if (known.size < 4 || known.sumOf { it.appearanceCount } < 6) {
            return "Not enough classified Reels yet to measure category shifts."
        }
        val mid = known.size / 2
        val earlyTop = known.take(mid).groupingBy { it.primaryGenre }.eachCount().maxByOrNull { it.value }?.key
        val lateTop = known.drop(mid).groupingBy { it.primaryGenre }.eachCount().maxByOrNull { it.value }?.key
        return if (earlyTop != null && lateTop != null && earlyTop != lateTop) {
            "Shifted from ${GenreCategory.fromStorageKey(earlyTop).displayName} to ${GenreCategory.fromStorageKey(lateTop).displayName}"
        } else if (lateTop != null) {
            "Consistent focus on ${GenreCategory.fromStorageKey(lateTop).displayName}"
        } else {
            "Not enough classified Reels yet to measure category shifts."
        }
    }
}
