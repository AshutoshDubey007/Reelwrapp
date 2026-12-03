package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.domain.model.MatchClassification
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.recognition.MetadataFingerprintEngine
import org.junit.Test

class MetadataFingerprintEngineTest {

    @Test
    fun `distinguishes exact Reel ID, probable metadata match, collision avoidance, and unidentified`() {
        val history = listOf(
            RecognizedReelEntity(
                id = 10L,
                contentFingerprint = "fp10",
                officialReelId = "REEL_ABC_123",
                creatorUsername = "creator_a",
                captionSnippet = "Morning coffee and coding session in Kotlin",
                hashtagsCsv = "#kotlin,#coding",
                audioLabel = "Lo-Fi Beats · Chillhop",
                firstSeenMs = 1000L,
                lastSeenMs = 1000L
            )
        )

        // 1. Exact official Reel ID match
        val exactMeta = ReelMetadataSnapshot(
            officialReelId = "REEL_ABC_123",
            creatorUsername = "creator_a"
        )
        val exactMatch = MetadataFingerprintEngine.matchAgainstHistory(
            MetadataFingerprintEngine.buildFingerprint(exactMeta),
            exactMeta,
            history
        )
        assertThat(exactMatch.classification).isEqualTo(MatchClassification.EXACT_REEL_ID_MATCH)
        assertThat(exactMatch.matchedReelId).isEqualTo(10L)

        // 2. Probable metadata match (high caption/hashtag + creator + audio overlap)
        val probableMeta = ReelMetadataSnapshot(
            creatorUsername = "creator_a",
            caption = "Morning coffee and coding session in Kotlin!",
            hashtags = listOf("#kotlin", "#coding"),
            audioTitle = "Lo-Fi Beats",
            audioArtist = "Chillhop"
        )
        val probableMatch = MetadataFingerprintEngine.matchAgainstHistory(
            MetadataFingerprintEngine.buildFingerprint(probableMeta),
            probableMeta,
            history
        )
        assertThat(probableMatch.classification).isEqualTo(MatchClassification.PROBABLE_METADATA_MATCH)
        assertThat(probableMatch.matchedReelId).isEqualTo(10L)

        // 3. Collision avoidance: same creator + same audio, but DIFFERENT caption must NOT merge
        val differentVideoSameCreatorSong = ReelMetadataSnapshot(
            creatorUsername = "creator_a",
            caption = "Evening gym leg day workout routine",
            hashtags = listOf("#fitness", "#gym"),
            audioTitle = "Lo-Fi Beats",
            audioArtist = "Chillhop"
        )
        val nonCollision = MetadataFingerprintEngine.matchAgainstHistory(
            MetadataFingerprintEngine.buildFingerprint(differentVideoSameCreatorSong),
            differentVideoSameCreatorSong,
            history
        )
        assertThat(nonCollision.classification).isEqualTo(MatchClassification.NEWLY_DETECTED)
        assertThat(nonCollision.matchedReelId).isNull()

        // 4. Insufficient metadata -> UNIDENTIFIED
        val emptyMeta = ReelMetadataSnapshot()
        val unidentified = MetadataFingerprintEngine.matchAgainstHistory(
            MetadataFingerprintEngine.buildFingerprint(emptyMeta),
            emptyMeta,
            history
        )
        assertThat(unidentified.classification).isEqualTo(MatchClassification.UNIDENTIFIED)
    }
}
