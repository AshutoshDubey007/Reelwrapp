package com.reelwrapped.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "instagram_profiles")
data class InstagramProfileEntity(
    @PrimaryKey val id: String,
    val userId: String? = null,
    val username: String,
    val displayName: String,
    val avatarColourHex: String = "#A78BFA",
    val identificationMethod: String = "USER_LINKED",
    val igAccountId: String? = null,
    val oauthProvider: String? = null,
    val oauthConnectedAtMs: Long? = null,
    val isPreferred: Boolean = false,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val lastConfirmedAtMs: Long? = null,
    val archivedAtMs: Long? = null
)

@Entity(tableName = "tracking_sessions")
data class TrackingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String? = null,
    val attributionStatus: String = "UNASSIGNED",
    val dataQualityFlag: String = "VERIFIED_LIVE",
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val reelCount: Int = 0
)

@Entity(tableName = "recognized_reels")
data class RecognizedReelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String? = null,
    val dataQualityFlag: String = "VERIFIED_LIVE",
    val contentFingerprint: String,
    val officialReelId: String? = null,
    val officialReelUrl: String? = null,
    val creatorUsername: String? = null,
    val captionSnippet: String? = null,
    val hashtagsCsv: String = "",
    val audioLabel: String? = null,
    val isOriginalAudio: Boolean = false,
    val detectedLanguage: String = "UNKNOWN",
    val primaryGenre: String = "UNKNOWN",
    val secondaryGenresCsv: String = "",
    val detectionConfidence: Float = 0f,
    val matchClassification: String = "NEWLY_DETECTED",
    val metadataCoverage: Float = 0f,
    val classifierVersion: String = "1.0-legacy",
    val classificationSource: String = "KEYWORD_AND_SEMANTIC",
    val userCorrected: Boolean = false,
    val contentType: String = "ORGANIC_REEL",
    val adEvidenceCsv: String = "",
    val isAdUncertain: Boolean = false,
    val transitionGenerationId: Long = 0L,
    val metadataCompleteness: String = "LEGACY_UNSCORED",
    val reelDetectionConfidence: Float = 0f,
    val appearanceCount: Int = 1,
    val totalVisibleDurationMs: Long = 0L,
    val firstSeenMs: Long,
    val lastSeenMs: Long
)

@Entity(
    tableName = "reel_appearances",
    indices = [Index(value = ["appearanceUuid"], unique = true)]
)
data class ReelAppearanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val recognizedReelId: Long,
    val profileId: String? = null,
    val appearedAtMs: Long,
    val visibleDurationMs: Long,
    val matchClassification: String,
    val contentType: String = "ORGANIC_REEL",
    val appearanceUuid: String? = null,
    val transitionGenerationId: Long = 0L,
    val monotonicDurationMs: Long = 0L,
    val dateIso: String = "",
    val contentFingerprint: String = "",
    val isFinalized: Boolean = false,
    val metadataCompleteness: String = "LEGACY_UNSCORED"
)

@Entity(tableName = "daily_stats")
data class DailyStatEntity(
    @PrimaryKey val scopeKey: String, // "${profileId ?: "UNASSIGNED"}|$dateIso"
    val profileId: String? = null,
    val dateIso: String, // YYYY-MM-DD
    val totalTransitions: Int = 0,
    val recognizedVideos: Int = 0,
    val repeatedAppearances: Int = 0,
    val totalDurationMs: Long = 0L,
    val trackingGapsCount: Int = 0,
    val sponsoredCount: Int = 0,
    val sponsoredDurationMs: Long = 0L,
    val unclassifiedDurationMs: Long = 0L,
    val dataQualityFlag: String = "VERIFIED_LIVE"
) {
    companion object {
        fun scopeKey(profileId: String?, dateIso: String): String =
            "${profileId ?: "UNASSIGNED"}|$dateIso"
    }
}

@Entity(tableName = "consent_records")
data class ConsentRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val permissionType: String,
    val granted: Boolean,
    val timestampMs: Long,
    val disclosureVersion: String = "2.0-metadata"
)

@Entity(tableName = "accessibility_logs")
data class AccessibilityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val eventType: Int,
    val stateAfter: String,
    val summary: String
)

data class NameCountTuple(
    val name: String,
    val count: Int,
    val durationMs: Long
)
