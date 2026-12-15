package com.reelwrapped.app.widget

import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry

enum class WrappizWidgetType(
    val storageKey: String,
    val displayName: String,
    val preferredGrid: String,
    val description: String
) {
    DAILY_COUNTER("DAILY_COUNTER", "Daily Reel Counter", "2×2", "Today's organic Reel count, delta & status"),
    DAILY_SCROLL_TIME("DAILY_SCROLL_TIME", "Scroll Duration", "2×1", "Estimated today scrolling duration & sessions"),
    DAILY_OVERVIEW("DAILY_OVERVIEW", "Daily Overview", "4×1", "Organic count, yesterday delta & scroll time"),
    WEEKLY_ACTIVITY("WEEKLY_ACTIVITY", "Weekly Activity", "4×2", "7-day activity rhythm & weekly total"),
    SCROLL_DNA("SCROLL_DNA", "Your Scroll DNA", "2×2", "Top observed categories & coverage"),
    MONTHLY_WRAPPED("MONTHLY_WRAPPED", "Monthly Wrapped", "4×2", "Monthly recap cards & direct Wrapped launcher"),
    MINIMAL_COUNTER("MINIMAL_COUNTER", "Minimal Counter", "1×1", "Compact organic Reel counter chip (scales 1×1 to 2×2)"),
    AD_EXPOSURE("AD_EXPOSURE", "Ad Filter Counter", "2×2", "Filtered sponsored ads (excluded from organic)"),
    DAILY_STREAK("DAILY_STREAK", "Scrolling Streak", "2×2", "Consecutive tracked days & personal best"),
    QUICK_INSIGHTS("QUICK_INSIGHTS", "Quick Insights", "4×3", "Detailed multi-metric analytics & weekly chart");

    companion object {
        fun fromKey(key: String?): WrappizWidgetType =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: DAILY_COUNTER
    }
}

enum class WidgetBackgroundStyle(
    val storageKey: String,
    val label: String,
    val description: String
) {
    SOLID_THEME("SOLID_THEME", "Solid", "Full theme card surface & subtle border"),
    SOFT_GRADIENT("SOFT_GRADIENT", "Soft Gradient", "Warm layered theme gradient with soft highlight"),
    SEMI_TRANSPARENT("SEMI_TRANSPARENT", "Frosted Glass", "Translucent card with crisp edge rim"),
    DARK("DARK", "Dark", "Deep charcoal card for bright wallpapers"),
    LIGHT("LIGHT", "Light", "Crisp bright card for dark wallpapers"),
    MINIMAL_TRANSPARENT("MINIMAL_TRANSPARENT", "Minimal Scrim", "Wallpaper-first transparent card with readability scrim");

    companion object {
        fun fromKey(key: String?): WidgetBackgroundStyle =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: SOFT_GRADIENT
    }
}

enum class WidgetShape(val storageKey: String, val label: String, val cornerDp: Float) {
    ROUNDED("ROUNDED", "Rounded", 24f),
    SQUIRCLE("SQUIRCLE", "Squircle", 28f),
    PILL("PILL", "Pill", 42f),
    SHARP("SHARP", "Sharp", 4f);

    companion object {
        fun fromKey(key: String?): WidgetShape =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: ROUNDED
    }
}

enum class WidgetDensity(val storageKey: String, val label: String) {
    COMPACT("COMPACT", "Compact"),
    BALANCED("BALANCED", "Balanced"),
    EXPANDED("EXPANDED", "Expanded");

    companion object {
        fun fromKey(key: String?): WidgetDensity =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: BALANCED
    }
}

enum class WidgetIllustrationMode(val storageKey: String, val label: String) {
    AUTO_FROM_STATS("AUTO_FROM_STATS", "Auto from Stats"),
    THEME_SPECIFIC("THEME_SPECIFIC", "Theme Artwork"),
    WRAPPIZ_BRAND("WRAPPIZ_BRAND", "WrappiZ Brand"),
    MINIMAL_ICON("MINIMAL_ICON", "Minimal Icon"),
    NONE("NONE", "None");

    companion object {
        fun fromKey(key: String?): WidgetIllustrationMode =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: AUTO_FROM_STATS
    }
}

enum class WidgetIllustrationPosition(val storageKey: String, val label: String) {
    TOP_END("TOP_END", "Top Right"),
    BOTTOM_END("BOTTOM_END", "Bottom Right"),
    LEFT_SIDE("LEFT_SIDE", "Left Side");

    companion object {
        fun fromKey(key: String?): WidgetIllustrationPosition =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) } ?: TOP_END
    }
}

enum class WidgetIllustrationSubject {
    DAILY_COUNTER_PHONE,
    SCROLL_TIME_STOPWATCH,
    DAILY_OVERVIEW_ACTIVITY,
    WEEKLY_CHART,
    MONTHLY_WRAPPED_GIFT,
    PEAK_SUN,
    PEAK_MOON,
    CAT_COMEDY,
    CAT_FASHION,
    CAT_FITNESS,
    CAT_GAMING,
    CAT_TECHNOLOGY,
    CAT_MUSIC,
    CAT_FOOD,
    CAT_TRAVEL,
    CAT_SPORTS,
    AD_MEGAPHONE,
    STREAK_FLAME,
    WRAPPED_CARDS,
    CALENDAR_WEEK,
    WRAPPIZ_PLAY,
    NEUTRAL_ABSTRACT
}

data class WidgetConfig(
    val appWidgetId: Int,
    val widgetType: WrappizWidgetType = WrappizWidgetType.DAILY_COUNTER,
    val inheritAppTheme: Boolean = false,
    val themeId: ThemeId = ThemeRegistry.defaultThemeId,
    val shape: WidgetShape = WidgetShape.ROUNDED,
    val backgroundStyle: WidgetBackgroundStyle = WidgetBackgroundStyle.SOFT_GRADIENT,
    val backgroundOpacityPercent: Int = 95,
    val accentHexOverride: String? = null,
    val showDuration: Boolean = true,
    val showComparison: Boolean = true,
    val showTrackingStatus: Boolean = true,
    val showQuickToggle: Boolean = true,
    val density: WidgetDensity = WidgetDensity.BALANCED,
    val privacyMode: Boolean = false,
    val illustrationMode: WidgetIllustrationMode = WidgetIllustrationMode.AUTO_FROM_STATS,
    val illustrationPosition: WidgetIllustrationPosition = WidgetIllustrationPosition.TOP_END,
    val illustrationScalePercent: Int = 100,
    val updatedAtMs: Long = 0L
)

data class WidgetStatsSnapshot(
    val todayReelsCount: Int = 0,
    val yesterdayReelsCount: Int = 0,
    val todayDurationMinutes: Int = 0,
    val todaySessionsCount: Int = 0,
    val weeklyBars: List<Pair<String, Int>> = emptyList(),
    val weeklyTotalCount: Int = 0,
    val topCategoryKey: String? = null,
    val topCategoryLabel: String? = null,
    val topCategories: List<Pair<String, Int>> = emptyList(),
    val metadataCoveragePercent: Int = 0,
    val monthlyReelsCount: Int = 0,
    val monthlyDurationMinutes: Int = 0,
    val peakHour24: Int? = null,
    val todaySponsoredCount: Int = 0,
    val monthlySponsoredCount: Int = 0,
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val snapshotDateIso: String = "",
    val trackingStatus: TrackingServiceStatus = TrackingServiceStatus.STOPPED,
    val trackingEnabled: Boolean = false,
    val appThemeId: ThemeId = ThemeRegistry.defaultThemeId,
    val isIllustrative: Boolean = false
)
