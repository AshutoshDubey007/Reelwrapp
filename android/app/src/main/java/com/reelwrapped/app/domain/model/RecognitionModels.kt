package com.reelwrapped.app.domain.model

enum class MatchClassification {
    EXACT_REEL_ID_MATCH,
    PROBABLE_METADATA_MATCH,
    NEWLY_DETECTED,
    UNIDENTIFIED
}

enum class ContentType {
    ORGANIC_REEL,
    SPONSORED_AD,
    NON_REEL_CONTENT,
    UNKNOWN
}

enum class InterruptionType {
    NONE,
    COMMENTS_OPEN,
    SHARE_SHEET_OPEN,
    PROFILE_OPEN,
    CAPTION_EXPANDED,
    KEYBOARD_VISIBLE,
    AUDIO_PAGE_OPEN,
    SPONSORED_CONTENT,
    ACCOUNT_SWITCHER_OPEN
}

data class ContentClassificationResult(
    val contentType: ContentType,
    val confidence: Float,
    val evidence: List<String> = emptyList()
)

enum class CounterMode {
    FLOATING_PILL,
    NOTIFICATION_ONLY,
    HIDDEN
}

enum class ClassificationSource {
    KEYWORD_AND_SEMANTIC,
    HYBRID_WITH_CREATOR_HISTORY,
    USER_CORRECTED,
    INSUFFICIENT_METADATA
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
    val confidence: Float,
    val evidenceSummary: String = ""
)

data class ClassificationResult(
    val predictions: List<GenrePrediction>,
    val primaryCategory: GenreCategory,
    val secondaryCategories: List<GenreCategory>,
    val confidence: Float,
    val evidenceType: String,
    val metadataCoverage: Float,
    val classifierVersion: String,
    val source: ClassificationSource,
    val matchedSignals: List<String> = emptyList()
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
    val detectedLanguage: String = "UNKNOWN",
    val rawHashtags: List<String> = emptyList(),
    val metadataCoverage: Float = 0f
)
