package com.reelwrapped.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        InstagramProfileEntity::class,
        TrackingSessionEntity::class,
        RecognizedReelEntity::class,
        ReelAppearanceEntity::class,
        DailyStatEntity::class,
        ConsentRecordEntity::class,
        AccessibilityLogEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class ReelWrappedDatabase : RoomDatabase() {
    abstract fun instagramProfileDao(): InstagramProfileDao
    abstract fun trackingSessionDao(): TrackingSessionDao
    abstract fun recognizedReelDao(): RecognizedReelDao
    abstract fun reelAppearanceDao(): ReelAppearanceDao
    abstract fun dailyStatDao(): DailyStatDao
    abstract fun consentRecordDao(): ConsentRecordDao
    abstract fun accessibilityLogDao(): AccessibilityLogDao

    companion object {
        /**
         * Preserves all existing historical user records as UNASSIGNED + LEGACY_HISTORICAL
         * so database upgrades never erase prior Reel data or falsely attribute it to a newly linked account.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS instagram_profiles (
                        id TEXT NOT NULL PRIMARY KEY,
                        userId TEXT,
                        username TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        avatarColourHex TEXT NOT NULL,
                        identificationMethod TEXT NOT NULL,
                        isPreferred INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        lastConfirmedAtMs INTEGER,
                        archivedAtMs INTEGER
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE tracking_sessions ADD COLUMN profileId TEXT")
                db.execSQL("ALTER TABLE tracking_sessions ADD COLUMN attributionStatus TEXT NOT NULL DEFAULT 'UNASSIGNED'")
                db.execSQL("ALTER TABLE tracking_sessions ADD COLUMN dataQualityFlag TEXT NOT NULL DEFAULT 'LEGACY_HISTORICAL'")

                db.execSQL("ALTER TABLE recognized_reels ADD COLUMN profileId TEXT")
                db.execSQL("ALTER TABLE recognized_reels ADD COLUMN dataQualityFlag TEXT NOT NULL DEFAULT 'LEGACY_HISTORICAL'")

                db.execSQL("ALTER TABLE reel_appearances ADD COLUMN profileId TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_stats_new (
                        scopeKey TEXT NOT NULL PRIMARY KEY,
                        profileId TEXT,
                        dateIso TEXT NOT NULL,
                        totalTransitions INTEGER NOT NULL,
                        recognizedVideos INTEGER NOT NULL,
                        repeatedAppearances INTEGER NOT NULL,
                        totalDurationMs INTEGER NOT NULL,
                        trackingGapsCount INTEGER NOT NULL,
                        dataQualityFlag TEXT NOT NULL DEFAULT 'VERIFIED_LIVE'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO daily_stats_new (scopeKey, profileId, dateIso, totalTransitions, recognizedVideos, repeatedAppearances, totalDurationMs, trackingGapsCount, dataQualityFlag)
                    SELECT 'UNASSIGNED|' || dateIso, NULL, dateIso, totalTransitions, recognizedVideos, repeatedAppearances, totalDurationMs, trackingGapsCount, 'LEGACY_HISTORICAL'
                    FROM daily_stats
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE daily_stats")
                db.execSQL("ALTER TABLE daily_stats_new RENAME TO daily_stats")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE instagram_profiles ADD COLUMN igAccountId TEXT")
                db.execSQL("ALTER TABLE instagram_profiles ADD COLUMN oauthProvider TEXT")
                db.execSQL("ALTER TABLE instagram_profiles ADD COLUMN oauthConnectedAtMs INTEGER")
            }
        }
    }
}
