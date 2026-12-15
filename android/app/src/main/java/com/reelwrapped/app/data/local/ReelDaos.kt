package com.reelwrapped.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface InstagramProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: InstagramProfileEntity)

    @Update
    suspend fun update(profile: InstagramProfileEntity)

    @Query("SELECT * FROM instagram_profiles WHERE archivedAtMs IS NULL ORDER BY isPreferred DESC, updatedAtMs DESC")
    fun observeActiveProfiles(): Flow<List<InstagramProfileEntity>>

    @Query("SELECT * FROM instagram_profiles WHERE archivedAtMs IS NULL ORDER BY isPreferred DESC, updatedAtMs DESC")
    suspend fun getActiveProfiles(): List<InstagramProfileEntity>

    @Query("SELECT * FROM instagram_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstagramProfileEntity?

    @Query("SELECT * FROM instagram_profiles WHERE LOWER(username) = LOWER(:username) AND archivedAtMs IS NULL LIMIT 1")
    suspend fun getByUsername(username: String): InstagramProfileEntity?

    @Query("SELECT * FROM instagram_profiles WHERE igAccountId = :igAccountId AND archivedAtMs IS NULL LIMIT 1")
    suspend fun getByIgAccountId(igAccountId: String): InstagramProfileEntity?

    @Query("UPDATE instagram_profiles SET isPreferred = 0")
    suspend fun clearPreferredFlag()

    @Query("UPDATE instagram_profiles SET archivedAtMs = :archivedAtMs, isPreferred = 0, updatedAtMs = :archivedAtMs WHERE id = :id")
    suspend fun archiveProfile(id: String, archivedAtMs: Long)

    @Query("DELETE FROM instagram_profiles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM instagram_profiles")
    suspend fun deleteAll()
}

@Dao
interface TrackingSessionDao {
    @Insert
    suspend fun insert(session: TrackingSessionEntity): Long

    @Update
    suspend fun update(session: TrackingSessionEntity)

    @Query("SELECT * FROM tracking_sessions ORDER BY startedAtMs DESC LIMIT 50")
    fun observeRecentSessions(): Flow<List<TrackingSessionEntity>>

    @Query("SELECT * FROM tracking_sessions ORDER BY startedAtMs DESC")
    fun observeAllSessions(): Flow<List<TrackingSessionEntity>>

    @Query("SELECT * FROM tracking_sessions WHERE (:profileId IS NULL AND profileId IS NULL) OR profileId = :profileId ORDER BY startedAtMs DESC LIMIT 50")
    suspend fun getSessionsForScope(profileId: String?): List<TrackingSessionEntity>

    @Query("UPDATE tracking_sessions SET profileId = :newProfileId, attributionStatus = :attributionStatus WHERE id = :sessionId")
    suspend fun assignSessionToProfile(sessionId: Long, newProfileId: String?, attributionStatus: String)

    @Query("DELETE FROM tracking_sessions WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: String)

    @Query("DELETE FROM tracking_sessions")
    suspend fun deleteAll()
}

@Dao
interface RecognizedReelDao {
    @Insert
    suspend fun insert(reel: RecognizedReelEntity): Long

    @Update
    suspend fun update(reel: RecognizedReelEntity)

    @Query("SELECT * FROM recognized_reels ORDER BY lastSeenMs DESC LIMIT 120")
    suspend fun getRecentReels(): List<RecognizedReelEntity>

    @Query("SELECT * FROM recognized_reels WHERE (:profileId IS NULL AND profileId IS NULL) OR profileId = :profileId ORDER BY lastSeenMs DESC LIMIT 120")
    suspend fun getRecentReelsForScope(profileId: String?): List<RecognizedReelEntity>

    @Query("SELECT * FROM recognized_reels WHERE (:profileId IS NULL AND profileId IS NULL) OR profileId = :profileId ORDER BY lastSeenMs DESC")
    suspend fun getAllReelsForScope(profileId: String?): List<RecognizedReelEntity>

    @Query("SELECT * FROM recognized_reels WHERE contentType != 'SPONSORED_AD' ORDER BY lastSeenMs DESC LIMIT 200")
    fun observeRecentReels(): Flow<List<RecognizedReelEntity>>

    @Query("SELECT * FROM recognized_reels ORDER BY lastSeenMs DESC")
    fun observeAllReels(): Flow<List<RecognizedReelEntity>>

    @Query("SELECT * FROM recognized_reels WHERE contentType != 'SPONSORED_AD' AND appearanceCount > 1 ORDER BY appearanceCount DESC LIMIT 20")
    fun observeRepeatedReels(): Flow<List<RecognizedReelEntity>>

    @Query(
        """
        SELECT creatorUsername AS name, SUM(appearanceCount) AS count, SUM(totalVisibleDurationMs) AS durationMs
        FROM recognized_reels
        WHERE contentType != 'SPONSORED_AD' AND creatorUsername IS NOT NULL AND creatorUsername != ''
        GROUP BY creatorUsername
        ORDER BY count DESC
        LIMIT 10
        """
    )
    fun observeTopCreators(): Flow<List<NameCountTuple>>

    @Query(
        """
        SELECT audioLabel AS name, SUM(appearanceCount) AS count, SUM(totalVisibleDurationMs) AS durationMs
        FROM recognized_reels
        WHERE contentType != 'SPONSORED_AD' AND audioLabel IS NOT NULL AND audioLabel != ''
        GROUP BY audioLabel
        ORDER BY count DESC
        LIMIT 10
        """
    )
    fun observeTopAudio(): Flow<List<NameCountTuple>>

    @Query(
        """
        SELECT primaryGenre AS name, SUM(appearanceCount) AS count, SUM(totalVisibleDurationMs) AS durationMs
        FROM recognized_reels
        WHERE contentType != 'SPONSORED_AD'
        GROUP BY primaryGenre
        ORDER BY count DESC
        LIMIT 10
        """
    )
    fun observeTopGenres(): Flow<List<NameCountTuple>>

    @Query("SELECT * FROM recognized_reels WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecognizedReelEntity?

    @Query(
        """
        UPDATE recognized_reels
        SET primaryGenre = :primaryGenre,
            secondaryGenresCsv = :secondaryGenresCsv,
            detectionConfidence = :confidence,
            metadataCoverage = :metadataCoverage,
            classifierVersion = :classifierVersion,
            classificationSource = :classificationSource,
            userCorrected = :userCorrected
        WHERE id = :reelId
          AND (:expectedGenerationId <= 0 OR transitionGenerationId = 0 OR transitionGenerationId = :expectedGenerationId)
        """
    )
    suspend fun updateClassification(
        reelId: Long,
        primaryGenre: String,
        secondaryGenresCsv: String,
        confidence: Float,
        metadataCoverage: Float,
        classifierVersion: String,
        classificationSource: String,
        userCorrected: Boolean,
        expectedGenerationId: Long = 0L
    )

    @Query(
        """
        SELECT primaryGenre AS name, SUM(appearanceCount) AS count, SUM(totalVisibleDurationMs) AS durationMs
        FROM recognized_reels
        WHERE LOWER(creatorUsername) = LOWER(:creatorUsername)
          AND contentType != 'SPONSORED_AD'
          AND primaryGenre != 'UNKNOWN'
          AND primaryGenre != 'OTHER'
          AND (detectionConfidence >= 0.65 OR userCorrected = 1)
        GROUP BY primaryGenre
        """
    )
    suspend fun getHighConfidenceGenresForCreator(creatorUsername: String): List<NameCountTuple>

    @Query(
        """
        UPDATE recognized_reels
        SET contentType = 'SPONSORED_AD',
            adEvidenceCsv = :evidenceCsv,
            primaryGenre = 'UNKNOWN',
            secondaryGenresCsv = '',
            detectionConfidence = 0.0
        WHERE id = :reelId AND contentType != 'SPONSORED_AD'
        """
    )
    suspend fun markAsSponsoredAd(reelId: Long, evidenceCsv: String): Int

    @Query("UPDATE recognized_reels SET profileId = :newProfileId WHERE id IN (:ids)")
    suspend fun reassignReelsByIds(ids: List<Long>, newProfileId: String?)

    @Query("DELETE FROM recognized_reels WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: String)

    @Query("DELETE FROM recognized_reels WHERE dataQualityFlag = 'IMPORTED_HISTORY'")
    suspend fun deleteImportedData()

    @Query("DELETE FROM recognized_reels")
    suspend fun deleteAll()
}

@Dao
interface ReelAppearanceDao {
    @Insert
    suspend fun insert(appearance: ReelAppearanceEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIdempotent(appearance: ReelAppearanceEntity): Long

    @Query(
        """
        UPDATE reel_appearances
        SET recognizedReelId = :recognizedReelId,
            contentFingerprint = :fingerprint,
            visibleDurationMs = :durationMs,
            monotonicDurationMs = :monotonicDurationMs,
            matchClassification = :matchClassification,
            contentType = :contentType,
            isFinalized = 1,
            metadataCompleteness = :completeness
        WHERE id = :appearanceId
        """
    )
    suspend fun finalizeById(
        appearanceId: Long,
        recognizedReelId: Long,
        fingerprint: String,
        durationMs: Long,
        monotonicDurationMs: Long,
        matchClassification: String,
        contentType: String,
        completeness: String
    )

    @Query("UPDATE reel_appearances SET contentType = 'SPONSORED_AD', isFinalized = 1 WHERE id = :appearanceId")
    suspend fun markAsSponsoredAdById(appearanceId: Long): Int

    @Query("SELECT * FROM reel_appearances ORDER BY appearedAtMs DESC")
    fun observeAllAppearances(): Flow<List<ReelAppearanceEntity>>

    @Query("SELECT * FROM reel_appearances ORDER BY appearedAtMs DESC")
    suspend fun getAllAppearances(): List<ReelAppearanceEntity>

    @Query("SELECT * FROM reel_appearances WHERE contentType != 'SPONSORED_AD' AND dateIso = :dateIso")
    suspend fun getOrganicAppearancesForDate(dateIso: String): List<ReelAppearanceEntity>

    @Query("SELECT recognizedReelId FROM reel_appearances WHERE sessionId = :sessionId")
    suspend fun getReelIdsForSession(sessionId: Long): List<Long>

    @Query("UPDATE reel_appearances SET profileId = :newProfileId WHERE sessionId = :sessionId")
    suspend fun reassignSessionAppearances(sessionId: Long, newProfileId: String?)

    @Query("DELETE FROM reel_appearances WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: String)

    @Query("DELETE FROM reel_appearances")
    suspend fun deleteAll()
}

@Dao
interface DailyStatDao {
    @Query("SELECT * FROM daily_stats WHERE scopeKey = :scopeKey LIMIT 1")
    suspend fun getByScopeKey(scopeKey: String): DailyStatEntity?

    @Query("SELECT * FROM daily_stats WHERE dateIso = :dateIso AND ((:profileId IS NULL AND profileId IS NULL) OR profileId = :profileId) LIMIT 1")
    suspend fun getByDateAndProfile(dateIso: String, profileId: String?): DailyStatEntity?

    @Query("SELECT * FROM daily_stats WHERE dateIso = :dateIso")
    suspend fun getAllByDate(dateIso: String): List<DailyStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: DailyStatEntity)

    @Query("SELECT * FROM daily_stats ORDER BY dateIso DESC LIMIT 365")
    fun observeRecentDays(): Flow<List<DailyStatEntity>>

    @Query("DELETE FROM daily_stats WHERE profileId = :profileId")
    suspend fun deleteByProfile(profileId: String)

    @Query("DELETE FROM daily_stats WHERE dataQualityFlag = 'IMPORTED_HISTORY'")
    suspend fun deleteImportedData()

    @Query("DELETE FROM daily_stats")
    suspend fun deleteAll()
}

@Dao
interface ConsentRecordDao {
    @Insert
    suspend fun insert(record: ConsentRecordEntity)

    @Query("DELETE FROM consent_records")
    suspend fun deleteAll()
}

@Dao
interface AccessibilityLogDao {
    @Insert
    suspend fun insert(log: AccessibilityLogEntity)

    @Query("SELECT * FROM accessibility_logs ORDER BY timestampMs DESC LIMIT 40")
    fun observeLatestLogs(): Flow<List<AccessibilityLogEntity>>

    @Query("DELETE FROM accessibility_logs")
    suspend fun deleteAll()
}
