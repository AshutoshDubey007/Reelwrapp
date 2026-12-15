package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.analytics.WrappedAnalyticsEngine
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import org.junit.Test
import java.time.ZoneOffset

class WrappedAnalyticsEngineTest {

    @Test
    fun `computes Scroll DNA, Reel Personality, Audio Era, and Algorithm Evolution from tracked data`() {
        val reels = listOf(
            RecognizedReelEntity(
                id = 1, contentFingerprint = "a", creatorUsername = "c1",
                audioLabel = "Track 1", isOriginalAudio = false, primaryGenre = "TECHNOLOGY",
                appearanceCount = 2, totalVisibleDurationMs = 40_000L, firstSeenMs = 1_700_000_000_000L, lastSeenMs = 1_700_000_040_000L
            ),
            RecognizedReelEntity(
                id = 2, contentFingerprint = "b", creatorUsername = "c2",
                audioLabel = "Track 2", isOriginalAudio = true, primaryGenre = "TECHNOLOGY",
                appearanceCount = 1, totalVisibleDurationMs = 20_000L, firstSeenMs = 1_700_000_100_000L, lastSeenMs = 1_700_000_120_000L
            ),
            RecognizedReelEntity(
                id = 3, contentFingerprint = "c", creatorUsername = "c1",
                audioLabel = "Track 1", isOriginalAudio = false, primaryGenre = "CRICKET",
                appearanceCount = 1, totalVisibleDurationMs = 30_000L, firstSeenMs = 1_700_000_200_000L, lastSeenMs = 1_700_000_230_000L
            ),
            RecognizedReelEntity(
                id = 4, contentFingerprint = "d", creatorUsername = "c3",
                audioLabel = "Track 3", isOriginalAudio = false, primaryGenre = "CRICKET",
                appearanceCount = 2, totalVisibleDurationMs = 50_000L, firstSeenMs = 1_700_000_300_000L, lastSeenMs = 1_700_000_350_000L
            )
        )
        val sessions = listOf(
            TrackingSessionEntity(id = 1, startedAtMs = 1_700_000_000_000L, endedAtMs = 1_700_000_360_000L, reelCount = 6)
        )
        val days = listOf(
            DailyStatEntity(
                scopeKey = DailyStatEntity.scopeKey("prof-a", "2026-12-03"),
                profileId = "prof-a",
                dateIso = "2026-12-03",
                totalTransitions = 6,
                recognizedVideos = 4,
                repeatedAppearances = 2,
                totalDurationMs = 140_000L
            )
        )

        val recap = WrappedAnalyticsEngine.buildRecap(reels, sessions, days, ZoneOffset.UTC, accountLabel = "@personal")
        assertThat(recap.totalTransitions).isEqualTo(6)
        assertThat(recap.repeatedAppearances).isEqualTo(2)
        assertThat(recap.topCreator).isEqualTo("c1")
        assertThat(recap.audioEra.topAudioLabel).isEqualTo("Track 1")
        assertThat(recap.algorithmEvolutionNote).contains("Technology")
        assertThat(recap.algorithmEvolutionNote).contains("Cricket")
        assertThat(recap.scrollDna.totalSessions).isEqualTo(1)
        assertThat(recap.accountLabel).isEqualTo("@personal")
        assertThat(recap.hallOfFameSummary).contains("@c1")
        assertThat(recap.longestSessionMinutes).isEqualTo(6)
        assertThat(recap.averageDailyReels).isEqualTo(6)
        assertThat(recap.activeDaysCount).isEqualTo(1)
        assertThat(recap.consistencyPercent).isEqualTo(100)
        assertThat(recap.uniqueCategoriesCount).isEqualTo(2)

        // Monthly/Annual period boundaries in UTC
        val novReel = RecognizedReelEntity(
            id = 5, contentFingerprint = "e", creatorUsername = "c_nov",
            primaryGenre = "FITNESS", appearanceCount = 3, totalVisibleDurationMs = 30_000L,
            firstSeenMs = java.time.Instant.parse("2026-11-28T10:00:00Z").toEpochMilli(),
            lastSeenMs = java.time.Instant.parse("2026-11-28T10:00:30Z").toEpochMilli()
        )
        val decReel = RecognizedReelEntity(
            id = 6, contentFingerprint = "f", creatorUsername = "c_dec",
            primaryGenre = "MUSIC", appearanceCount = 2, totalVisibleDurationMs = 20_000L,
            firstSeenMs = java.time.Instant.parse("2026-12-05T10:00:00Z").toEpochMilli(),
            lastSeenMs = java.time.Instant.parse("2026-12-05T10:00:20Z").toEpochMilli()
        )
        val decDay = DailyStatEntity(
            scopeKey = DailyStatEntity.scopeKey("prof-a", "2026-12-05"),
            profileId = "prof-a",
            dateIso = "2026-12-05",
            totalTransitions = 2,
            totalDurationMs = 20_000L
        )
        val (monthlyReels, _, monthlyDays) = WrappedAnalyticsEngine.filterByPeriod(
            listOf(novReel, decReel),
            emptyList(),
            listOf(decDay),
            com.reelwrapped.app.analytics.WrappedPeriod.MONTHLY,
            ZoneOffset.UTC,
            java.time.LocalDate.of(2026, 12, 10)
        )
        assertThat(monthlyReels.map { it.id }).containsExactly(6L)
        assertThat(monthlyDays.map { it.dateIso }).containsExactly("2026-12-05")
    }

    @Test
    fun `documented category denominators and sparse metadata honesty avoid forced eras`() {
        val sparseDay = DailyStatEntity(
            scopeKey = DailyStatEntity.scopeKey(null, "2026-12-09"),
            profileId = null,
            dateIso = "2026-12-09",
            totalTransitions = 10,
            totalDurationMs = 100_000L
        )
        val oneComedy = RecognizedReelEntity(
            id = 10, contentFingerprint = "fp-1", creatorUsername = "c1",
            primaryGenre = "COMEDY", appearanceCount = 1, totalVisibleDurationMs = 10_000L,
            firstSeenMs = 1000L, lastSeenMs = 2000L
        )
        val nineUnknown = (11..19).map { idx ->
            RecognizedReelEntity(
                id = idx.toLong(), contentFingerprint = "fp-$idx",
                primaryGenre = "UNKNOWN", appearanceCount = 1, totalVisibleDurationMs = 10_000L,
                firstSeenMs = 1000L, lastSeenMs = 2000L
            )
        }
        val sparseRecap = WrappedAnalyticsEngine.buildRecap(listOf(oneComedy) + nineUnknown, emptyList(), listOf(sparseDay))
        assertThat(sparseRecap.eraTitle).isNull()
        assertThat(sparseRecap.sparseMetadataNotice).isNotNull()
        assertThat(sparseRecap.classifiedAppearancesCount).isEqualTo(1)
        assertThat(sparseRecap.unclassifiedAppearancesCount).isEqualTo(9)
        val comedyShare = sparseRecap.topCategoriesBreakdown.first()
        assertThat(comedyShare.percentOfClassified).isEqualTo(100)
        assertThat(comedyShare.percentOfAllDetected).isEqualTo(10)

        // Reliable comedy data -> Era unlocked
        val fourComedy = (20..23).map { idx ->
            RecognizedReelEntity(
                id = idx.toLong(), contentFingerprint = "fp-$idx", creatorUsername = "c$idx",
                primaryGenre = "COMEDY", appearanceCount = 2, totalVisibleDurationMs = 20_000L,
                firstSeenMs = 1000L, lastSeenMs = 2000L
            )
        }
        val eraRecap = WrappedAnalyticsEngine.buildRecap(fourComedy, emptyList(), listOf(sparseDay.copy(totalTransitions = 8)))
        assertThat(eraRecap.eraTitle).isEqualTo("Your Comedy Era")
        assertThat(eraRecap.classifiedAppearancesCount).isEqualTo(8)
        assertThat(eraRecap.unclassifiedAppearancesCount).isEqualTo(0)
    }

    @Test
    fun `weekly monthly and yearly period filters isolate matching date ranges accurately`() {
        val oldDay = DailyStatEntity(DailyStatEntity.scopeKey(null, "2025-11-10"), null, "2025-11-10", totalTransitions = 9)
        val priorMonthDay = DailyStatEntity(DailyStatEntity.scopeKey(null, "2026-11-28"), null, "2026-11-28", totalTransitions = 5)
        val thisWeekDay = DailyStatEntity(DailyStatEntity.scopeKey(null, "2026-12-08"), null, "2026-12-08", totalTransitions = 12)
        val allDays = listOf(oldDay, priorMonthDay, thisWeekDay)
        val now = java.time.LocalDate.of(2026, 12, 10)

        val (_, _, weeklyDays) = WrappedAnalyticsEngine.filterByPeriod(emptyList(), emptyList(), allDays, com.reelwrapped.app.analytics.WrappedPeriod.WEEKLY, ZoneOffset.UTC, now)
        val (_, _, monthlyDays) = WrappedAnalyticsEngine.filterByPeriod(emptyList(), emptyList(), allDays, com.reelwrapped.app.analytics.WrappedPeriod.MONTHLY, ZoneOffset.UTC, now)
        val (_, _, yearlyDays) = WrappedAnalyticsEngine.filterByPeriod(emptyList(), emptyList(), allDays, com.reelwrapped.app.analytics.WrappedPeriod.YEARLY, ZoneOffset.UTC, now)

        assertThat(weeklyDays.map { it.dateIso }).containsExactly("2026-12-08")
        assertThat(monthlyDays.map { it.dateIso }).containsExactly("2026-12-08")
        assertThat(yearlyDays.map { it.dateIso }).containsExactly("2026-11-28", "2026-12-08")
    }
}
