package com.reelwrapped.app

import com.google.common.truth.Truth.assertThat
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.domain.model.MatchClassification
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.recognition.MetadataFingerprintEngine
import org.junit.Test

class MetadataFingerprintEngineTest {

    @Test
    fun `distinguishes exact Reel ID match, probable metadata match, and unidentified`() {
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

        // Exact official Reel ID match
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

        // Probable metadata match (no official ID)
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

        // Insufficient metadata -> UNIDENTIFIED
        val emptyMeta = ReelMetadataSnapshot()
        val unidentified = MetadataFingerprintEngine.matchAgainstHistory(
            MetadataFingerprintEngine.buildFingerprint(emptyMeta),
            emptyMeta,
            history
        )
        assertThat(unidentified.classification).isEqualTo(MatchClassification.UNIDENTIFIED)
    }
}
