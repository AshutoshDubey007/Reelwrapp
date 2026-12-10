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
        assertThat(recap.algorithmEvolutionNote).contains("TECHNOLOGY")
        assertThat(recap.algorithmEvolutionNote).contains("CRICKET")
        assertThat(recap.scrollDna.totalSessions).isEqualTo(1)
        assertThat(recap.accountLabel).isEqualTo("@personal")
        assertThat(recap.hallOfFameSummary).contains("@c1")
        assertThat(recap.longestSessionMinutes).isEqualTo(6)
    }
}
