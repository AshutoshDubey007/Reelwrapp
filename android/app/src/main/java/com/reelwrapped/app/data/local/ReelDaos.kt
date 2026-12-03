package com.reelwrapped.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackingSessionDao {
    @Insert
    suspend fun insert(session: TrackingSessionEntity): Long

    @Update
    suspend fun update(session: TrackingSessionEntity)

    @Query("SELECT * FROM tracking_sessions ORDER BY startedAtMs DESC LIMIT 20")
    fun observeRecentSessions(): Flow<List<TrackingSessionEntity>>

    @Query("DELETE FROM tracking_sessions")
    suspend fun deleteAll()
}

@Dao
interface RecognizedReelDao {
    @Insert
    suspend fun insert(reel: RecognizedReelEntity): Long

    @Update
    suspend fun update(reel: RecognizedReelEntity)

    @Query("SELECT * FROM recognized_reels ORDER BY lastSeenMs DESC LIMIT 100")
    suspend fun getRecentReels(): List<RecognizedReelEntity>

    @Query("SELECT * FROM recognized_reels ORDER BY lastSeenMs DESC LIMIT 50")
    fun observeRecentReels(): Flow<List<RecognizedReelEntity>>

    @Query("SELECT * FROM recognized_reels WHERE appearanceCount > 1 ORDER BY appearanceCount DESC LIMIT 20")
    fun observeRepeatedReels(): Flow<List<RecognizedReelEntity>>

    @Query(
        """
        SELECT creatorUsername AS name, SUM(appearanceCount) AS count, SUM(totalVisibleDurationMs) AS durationMs
        FROM recognized_reels
        WHERE creatorUsername IS NOT NULL AND creatorUsername != ''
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
        WHERE audioLabel IS NOT NULL AND audioLabel != ''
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
        GROUP BY primaryGenre
        ORDER BY count DESC
        LIMIT 10
        """
    )
    fun observeTopGenres(): Flow<List<NameCountTuple>>

    @Query("DELETE FROM recognized_reels")
    suspend fun deleteAll()
}

@Dao
interface ReelAppearanceDao {
    @Insert
    suspend fun insert(appearance: ReelAppearanceEntity): Long

    @Query("DELETE FROM reel_appearances")
    suspend fun deleteAll()
}

@Dao
interface DailyStatDao {
    @Query("SELECT * FROM daily_stats WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getByDate(dateIso: String): DailyStatEntity?

    @Query("SELECT * FROM daily_stats WHERE dateIso = :dateIso LIMIT 1")
    fun observeByDate(dateIso: String): Flow<DailyStatEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: DailyStatEntity)

    @Query("SELECT * FROM daily_stats ORDER BY dateIso DESC LIMIT 30")
    fun observeRecentDays(): Flow<List<DailyStatEntity>>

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
