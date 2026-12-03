package com.reelwrapped.app.analytics

import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import java.time.Instant
import java.time.ZoneId

data class ScrollDnaSummary(
    val peakHour24: Int?,
    val peakWeekday: String?,
    val avgSessionDurationMinutes: Int,
    val totalSessions: Int,
    val repeatRatePercent: Int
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

data class WrappedRecapSummary(
    val totalTransitions: Int,
    val uniqueMetadataRecords: Int,
    val repeatedAppearances: Int,
    val totalDurationMinutes: Int,
    val topCreator: String?,
    val topGenre: String?,
    val reelPersonality: String,
    val scrollDna: ScrollDnaSummary,
    val audioEra: AudioEraSummary,
    val coverage: MetadataCoverageSummary,
    val algorithmEvolutionNote: String,
    val trackedDateRange: String
)

/**
 * Computes Scroll DNA, Reel Personality, Algorithm Evolution, Audio Era,
 * Metadata Coverage, and Monthly/Annual Wrapped summaries strictly from real tracked local data.
 */
object WrappedAnalyticsEngine {

    fun buildRecap(
        reels: List<RecognizedReelEntity>,
        sessions: List<TrackingSessionEntity>,
        dailyStats: List<DailyStatEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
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

        // Coverage metrics
        val creatorCov = if (uniqueCount > 0) (reels.count { !it.creatorUsername.isNullOrBlank() } * 100) / uniqueCount else 0
        val captionCov = if (uniqueCount > 0) (reels.count { !it.captionSnippet.isNullOrBlank() } * 100) / uniqueCount else 0
        val audioCov = if (uniqueCount > 0) (reels.count { !it.audioLabel.isNullOrBlank() } * 100) / uniqueCount else 0
        val genreCov = if (uniqueCount > 0) (reels.count { it.primaryGenre != "UNKNOWN" } * 100) / uniqueCount else 0
        val coverage = MetadataCoverageSummary(creatorCov, captionCov, audioCov, genreCov)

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

        val repeatRate = if (totalTransitions > 0) {
            ((repeated.toFloat() / totalTransitions) * 100f).toInt().coerceIn(0, 100)
        } else 0

        val scrollDna = ScrollDnaSummary(
            peakHour24 = peakHour,
            peakWeekday = peakWeekday,
            avgSessionDurationMinutes = avgSessionMins,
            totalSessions = sessions.size,
            repeatRatePercent = repeatRate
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
            topGenre = topGenre,
            peakHour = peakHour,
            repeatRate = repeatRate,
            uniqueCreators = reels.mapNotNull { it.creatorUsername }.distinct().size
        )

        val evolutionNote = computeAlgorithmEvolution(reels)

        val sortedDates = dailyStats.map { it.dateIso }.sorted()
        val dateRange = when {
            sortedDates.size >= 2 -> "${sortedDates.first()} to ${sortedDates.last()}"
            sortedDates.size == 1 -> sortedDates.first()
            else -> "No tracked dates yet"
        }

        return WrappedRecapSummary(
            totalTransitions = totalTransitions,
            uniqueMetadataRecords = uniqueCount,
            repeatedAppearances = repeated,
            totalDurationMinutes = (totalDurationMs / 60000L).toInt(),
            topCreator = topCreator,
            topGenre = topGenre,
            reelPersonality = personality,
            scrollDna = scrollDna,
            audioEra = audioEra,
            coverage = coverage,
            algorithmEvolutionNote = evolutionNote,
            trackedDateRange = dateRange
        )
    }

    private fun derivePersonality(
        totalTransitions: Int,
        topGenre: String?,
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
            uniqueCreators >= 15 && topGenre != null -> "${timeTag}$topGenre Explorer"
            topGenre != null -> "${timeTag}$topGenre Enthusiast"
            else -> "${timeTag}Quiet Scroller"
        }
    }

    private fun computeAlgorithmEvolution(reels: List<RecognizedReelEntity>): String {
        val known = reels.filter { it.primaryGenre != "UNKNOWN" }.sortedBy { it.firstSeenMs }
        if (known.size < 4) return "Not enough classified Reels yet to measure evolution."
        val mid = known.size / 2
        val earlyTop = known.take(mid).groupingBy { it.primaryGenre }.eachCount().maxByOrNull { it.value }?.key
        val lateTop = known.drop(mid).groupingBy { it.primaryGenre }.eachCount().maxByOrNull { it.value }?.key
        return if (earlyTop != null && lateTop != null && earlyTop != lateTop) {
            "Shifted from $earlyTop to $lateTop"
        } else if (lateTop != null) {
            "Consistent focus on $lateTop"
        } else {
            "Not enough classified Reels yet to measure evolution."
        }
    }
}
