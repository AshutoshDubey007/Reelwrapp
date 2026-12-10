# WrappiZ R8 / ProGuard rules
# Keep Android entry points, Room entities/DAOs, Hilt, and WorkManager workers

-keep class com.reelwrapped.app.tracking.ReelsAccessibilityService { *; }
-keep class com.reelwrapped.app.overlay.FloatingCounterService { *; }
-keep class com.reelwrapped.app.tracking.BootCompletedReceiver { *; }
-keep class com.reelwrapped.app.sync.CloudSyncWorker { *; }

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

-dontwarn org.robolectric.**

-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
