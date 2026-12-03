package com.reelwrapped.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackingSessionEntity::class,
        RecognizedReelEntity::class,
        ReelAppearanceEntity::class,
        DailyStatEntity::class,
        ConsentRecordEntity::class,
        AccessibilityLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ReelWrappedDatabase : RoomDatabase() {
    abstract fun trackingSessionDao(): TrackingSessionDao
    abstract fun recognizedReelDao(): RecognizedReelDao
    abstract fun reelAppearanceDao(): ReelAppearanceDao
    abstract fun dailyStatDao(): DailyStatDao
    abstract fun consentRecordDao(): ConsentRecordDao
    abstract fun accessibilityLogDao(): AccessibilityLogDao
}
