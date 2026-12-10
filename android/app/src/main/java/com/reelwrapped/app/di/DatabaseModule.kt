package com.reelwrapped.app.di

import android.content.Context
import androidx.room.Room
import com.reelwrapped.app.data.local.AccessibilityLogDao
import com.reelwrapped.app.data.local.ConsentRecordDao
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.InstagramProfileDao
import com.reelwrapped.app.data.local.RecognizedReelDao
import com.reelwrapped.app.data.local.ReelAppearanceDao
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingSessionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ReelWrappedDatabase {
        return Room.databaseBuilder(
            context,
            ReelWrappedDatabase::class.java,
            "reelwrapped_poc.db"
        ).addMigrations(
            ReelWrappedDatabase.MIGRATION_2_3,
            ReelWrappedDatabase.MIGRATION_3_4,
            ReelWrappedDatabase.MIGRATION_4_5
        ).build()
    }

    @Provides fun provideInstagramProfileDao(db: ReelWrappedDatabase): InstagramProfileDao = db.instagramProfileDao()
    @Provides fun provideSessionDao(db: ReelWrappedDatabase): TrackingSessionDao = db.trackingSessionDao()
    @Provides fun provideReelDao(db: ReelWrappedDatabase): RecognizedReelDao = db.recognizedReelDao()
    @Provides fun provideAppearanceDao(db: ReelWrappedDatabase): ReelAppearanceDao = db.reelAppearanceDao()
    @Provides fun provideDailyStatDao(db: ReelWrappedDatabase): DailyStatDao = db.dailyStatDao()
    @Provides fun provideConsentDao(db: ReelWrappedDatabase): ConsentRecordDao = db.consentRecordDao()
    @Provides fun provideAccessibilityLogDao(db: ReelWrappedDatabase): AccessibilityLogDao = db.accessibilityLogDao()
}
