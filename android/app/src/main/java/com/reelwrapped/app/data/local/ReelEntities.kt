package com.reelwrapped.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracking_sessions")
data class TrackingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val reelCount: Int = 0
)

@Entity(tableName = "recognized_reels")
data class RecognizedReelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
    val appearanceCount: Int = 1,
    val totalVisibleDurationMs: Long = 0L,
    val firstSeenMs: Long,
    val lastSeenMs: Long
)

@Entity(tableName = "reel_appearances")
data class ReelAppearanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val recognizedReelId: Long,
    val appearedAtMs: Long,
    val visibleDurationMs: Long,
    val matchClassification: String
)

@Entity(tableName = "daily_stats")
data class DailyStatEntity(
    @PrimaryKey val dateIso: String, // YYYY-MM-DD
    val totalTransitions: Int = 0,
    val recognizedVideos: Int = 0,
    val repeatedAppearances: Int = 0,
    val totalDurationMs: Long = 0L,
    val trackingGapsCount: Int = 0
)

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
