package com.reelwrapped.app.domain.model

enum class MatchClassification {
    EXACT_REEL_ID_MATCH,
    PROBABLE_METADATA_MATCH,
    NEWLY_DETECTED,
    UNIDENTIFIED
}

enum class CounterMode {
    FLOATING_PILL,
    NOTIFICATION_ONLY,
    HIDDEN
}

data class MetadataFingerprint(
    val fingerprintHex: String,
    val normalizedCreator: String?,
    val normalizedAudio: String?,
    val tokenSet: Set<String>,
    val hasSufficientSignal: Boolean
)

data class MetadataMatchResult(
    val classification: MatchClassification,
    val matchedReelId: Long?,
    val confidence: Float,
    val similarityScore: Float
)

data class GenrePrediction(
    val category: GenreCategory,
    val confidence: Float
)

data class ReelMetadataSnapshot(
    val creatorUsername: String? = null,
    val caption: String? = null,
    val hashtags: List<String> = emptyList(),
    val audioTitle: String? = null,
    val audioArtist: String? = null,
    val isOriginalAudio: Boolean = false,
    val accessibleDescriptions: List<String> = emptyList(),
    val officialReelId: String? = null,
    val officialReelUrl: String? = null,
    val detectedLanguage: String = "UNKNOWN"
)
