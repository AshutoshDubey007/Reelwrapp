package com.reelwrapped.app.analytics

import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry

enum class ShareExportFormat(val label: String) {
    STATIC_PNG("Static PNG"),
    ANIMATED_VIDEO("Animated Card"),
    ANIMATED_STORY("Animated Story"),
    COMPLETE_STORY_SEQUENCE("Full Wrapped Sequence")
}

enum class ShareAspectRatio(
    val label: String,
    val ratioFloat: Float,
    val widthPx: Int,
    val heightPx: Int,
    val fallbackWidthPx: Int,
    val fallbackHeightPx: Int
) {
    STORY_9_16("9:16 Stories", 9f / 16f, 1080, 1920, 720, 1280),
    POST_4_5("4:5 Post", 4f / 5f, 1080, 1350, 720, 900),
    SQUARE_1_1("1:1 Square", 1f, 1080, 1080, 720, 720)
}

enum class ShareCardFocus(val label: String) {
    FINAL_SUMMARY("Recap Summary"),
    TOTAL_APPEARANCES("Total Appearances"),
    DAILY_ACTIVITY("Daily Activity"),
    WEEKLY_RECAP("Weekly Recap"),
    MONTHLY_WRAPPED("Monthly Wrapped"),
    ANNUAL_WRAPPED("Annual Wrapped"),
    SCROLL_DURATION("Scroll Duration"),
    TOP_CATEGORIES("Top Categories"),
    TOP_CREATORS("Top Creators"),
    MOST_ACTIVE_DAY("Most Active Day"),
    PEAK_HOUR("Peak Scroll Hour"),
    LONGEST_SESSION("Longest Session"),
    SCROLL_DNA("Scroll DNA"),
    CONTENT_DIVERSITY("Content Diversity"),
    MONTH_OVER_MONTH("Month Comparison"),
    AD_EXPOSURE("Ad Exposure")
}

enum class AnimationIntensity(val label: String, val speedMul: Float, val motionScale: Float) {
    SUBTLE("Subtle", 0.72f, 0.55f),
    BALANCED("Balanced", 1.0f, 1.0f),
    DYNAMIC("Dynamic", 1.28f, 1.35f)
}

enum class CardBackgroundStyle(val label: String) {
    THEME_SIGNATURE("Signature"),
    LIGHT("Light"),
    DARK("Dark"),
    GRADIENT_WASH("Gradient Wash")
}

enum class OptionalAudioMode(val label: String) {
    SILENT("Silent (Default)"),
    ORIGINAL_CHIME("Original Soft Chime")
}

data class ExportConfiguration(
    val format: ShareExportFormat = ShareExportFormat.ANIMATED_STORY,
    val themeId: ThemeId = ThemeRegistry.defaultThemeId,
    val cardFocus: ShareCardFocus = ShareCardFocus.FINAL_SUMMARY,
    val aspectRatio: ShareAspectRatio = ShareAspectRatio.STORY_9_16,
    val intensity: AnimationIntensity = AnimationIntensity.BALANCED,
    val backgroundStyle: CardBackgroundStyle = CardBackgroundStyle.THEME_SIGNATURE,
    val durationSeconds: Int = 5,
    val includeCreatorHandle: Boolean = false,
    val includeCategoryBreakdown: Boolean = true,
    val includeWeeklyChart: Boolean = true,
    val audioMode: OptionalAudioMode = OptionalAudioMode.SILENT,
    val reducedMotion: Boolean = false
)

data class ShareCardBar(
    val dayLabel: String,
    val count: Int,
    val isHighlight: Boolean
)

data class ShareCardRenderData(
    val periodLabel: String,
    val primaryMetricNumber: Int?,
    val primaryMetricText: String,
    val primaryMetricSuffix: String,
    val eyebrow: String,
    val headline: String,
    val secondaryLine: String,
    val tertiaryLine: String?,
    val weeklyBars: List<ShareCardBar>,
    val categoryChips: List<String>,
    val footerNote: String,
    val isIllustrative: Boolean
)
