package com.reelwrapped.app.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import com.reelwrapped.app.MainActivity
import com.reelwrapped.app.R
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.ThemeDefinition
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.toHexRgb
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.min

/**
 * Renders responsive, crisp AppWidget RemoteViews + bounded bitmaps across all 10 WrappiZ widget types,
 * 6 responsive grid buckets (1x1, 2x1, 2x2, 4x1, 4x2, 4x3), 6 wallpaper-safe background styles,
 * and all 14 visual themes while keeping custom TTF fonts razor-sharp.
 */
object WrappizWidgetRenderer {

    const val EXTRA_WIDGET_DESTINATION = "wrappiz_widget_destination"
    const val DEST_HOME = "HOME"
    const val DEST_INSIGHTS = "INSIGHTS"
    const val DEST_CATEGORIES = "CATEGORIES"
    const val DEST_WRAPPED = "WRAPPED"
    const val DEST_TRACKING_SETTINGS = "TRACKING_SETTINGS"

    const val ACTION_REFRESH_WIDGET = "com.reelwrapped.app.ACTION_REFRESH_WIDGET"
    const val ACTION_TOGGLE_TRACKING = "com.reelwrapped.app.ACTION_TOGGLE_TRACKING"
    const val EXTRA_REFRESH_WIDGET_ID = "wrappiz_refresh_widget_id"

    enum class WidgetSizeBucket(val layoutRes: Int) {
        ONE_BY_ONE(R.layout.wrappiz_widget_1x1),
        TWO_BY_ONE(R.layout.wrappiz_widget_2x1),
        TWO_BY_TWO(R.layout.wrappiz_widget_2x2),
        FOUR_BY_ONE(R.layout.wrappiz_widget_4x1),
        FOUR_BY_TWO(R.layout.wrappiz_widget_4x2),
        FOUR_BY_THREE(R.layout.wrappiz_widget_4x3)
    }

    enum class WidgetLayoutTier {
        COMPACT,
        STANDARD,
        EXPANDED
    }

    data class ResolvedSurfacePalette(
        val bgStartInt: Int,
        val bgEndInt: Int,
        val bgAlpha: Int,
        val borderInt: Int,
        val borderWidth: Float,
        val primaryInt: Int,
        val inkInt: Int,
        val mutedInt: Int,
        val badgeBgInt: Int,
        val drawMinimalScrim: Boolean
    )

    fun resolveThemeId(config: WidgetConfig, stats: WidgetStatsSnapshot): ThemeId =
        if (config.inheritAppTheme) stats.appThemeId else config.themeId

    fun destinationFor(config: WidgetConfig, stats: WidgetStatsSnapshot): String = when {
        !stats.trackingEnabled && config.widgetType == WrappizWidgetType.DAILY_COUNTER -> DEST_TRACKING_SETTINGS
        config.widgetType == WrappizWidgetType.WEEKLY_ACTIVITY ||
            config.widgetType == WrappizWidgetType.AD_EXPOSURE ||
            config.widgetType == WrappizWidgetType.QUICK_INSIGHTS -> DEST_INSIGHTS
        config.widgetType == WrappizWidgetType.SCROLL_DNA -> DEST_CATEGORIES
        config.widgetType == WrappizWidgetType.MONTHLY_WRAPPED -> DEST_WRAPPED
        else -> DEST_HOME
    }

    fun resolveLayoutTier(type: WrappizWidgetType, widthDp: Int, heightDp: Int): WidgetLayoutTier = when {
        heightDp < 82 || (type == WrappizWidgetType.MINIMAL_COUNTER && heightDp < 100 && widthDp < 190) -> WidgetLayoutTier.COMPACT
        widthDp >= 210 && heightDp >= 94 -> WidgetLayoutTier.EXPANDED
        else -> WidgetLayoutTier.STANDARD
    }

    fun selectSizeBucket(
        type: WrappizWidgetType,
        widthDp: Int,
        heightDp: Int
    ): WidgetSizeBucket = when {
        widthDp < 108 && heightDp < 100 -> WidgetSizeBucket.ONE_BY_ONE
        widthDp < 200 && heightDp < 96 -> WidgetSizeBucket.TWO_BY_ONE
        widthDp >= 200 && heightDp < 96 -> WidgetSizeBucket.FOUR_BY_ONE
        widthDp < 200 -> WidgetSizeBucket.TWO_BY_TWO
        heightDp >= 175 -> WidgetSizeBucket.FOUR_BY_THREE
        else -> WidgetSizeBucket.FOUR_BY_TWO
    }

    /**
     * Android 12+ (API 31+) native responsive widget mapping using launcher-reported SizeF buckets.
     * Ensures dragging a resize handle swaps between dedicated 1x1, 2x1, 2x2, 4x1, 4x2, 4x3 layouts immediately.
     */
    fun buildSizeMappedRemoteViews(
        context: Context,
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        reportedSizes: List<SizeF>?,
        fallbackWidthDp: Int,
        fallbackHeightDp: Int
    ): RemoteViews {
        val uniqueSizes = reportedSizes
            ?.filter { it.width >= 40f && it.height >= 40f }
            ?.distinctBy { "${it.width.toInt()}x${it.height.toInt()}" }
            .orEmpty()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && uniqueSizes.size > 1) {
            val map = linkedMapOf<SizeF, RemoteViews>()
            for (sz in uniqueSizes) {
                map[sz] = buildRemoteViews(
                    context = context,
                    config = config,
                    stats = stats,
                    minWidthDp = sz.width.toInt(),
                    minHeightDp = sz.height.toInt()
                )
            }
            return RemoteViews(map)
        }
        val single = uniqueSizes.firstOrNull()
        return buildRemoteViews(
            context = context,
            config = config,
            stats = stats,
            minWidthDp = single?.width?.toInt() ?: fallbackWidthDp,
            minHeightDp = single?.height?.toInt() ?: fallbackHeightDp
        )
    }

    fun buildRemoteViews(
        context: Context,
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        minWidthDp: Int = 180,
        minHeightDp: Int = 110
    ): RemoteViews {
        val themeId = resolveThemeId(config, stats)
        val def = ThemeRegistry.get(themeId)
        val bucket = selectSizeBucket(config.widgetType, minWidthDp, minHeightDp)
        val palette = resolveSurfacePalette(
            def = def,
            style = config.backgroundStyle,
            opacityPercent = config.backgroundOpacityPercent,
            accentHexOverride = config.accentHexOverride
        )

        val rv = RemoteViews(context.packageName, bucket.layoutRes)

        val bgBmp = renderBackgroundBitmap(
            def = def,
            shape = config.shape,
            backgroundStyle = config.backgroundStyle,
            opacityPercent = config.backgroundOpacityPercent,
            accentColorInt = palette.primaryInt,
            widthDp = minWidthDp,
            heightDp = minHeightDp
        )
        rv.setImageViewBitmap(R.id.widget_bg_image, bgBmp)

        val effectiveDensity = when (bucket) {
            WidgetSizeBucket.ONE_BY_ONE -> WidgetDensity.COMPACT
            WidgetSizeBucket.TWO_BY_ONE -> WidgetDensity.COMPACT
            WidgetSizeBucket.FOUR_BY_THREE -> if (config.density == WidgetDensity.COMPACT) WidgetDensity.BALANCED else config.density
            else -> config.density
        }
        val isMicro = bucket == WidgetSizeBucket.ONE_BY_ONE
        val isWideCompact = bucket == WidgetSizeBucket.FOUR_BY_ONE
        val isExpanded = bucket == WidgetSizeBucket.FOUR_BY_TWO || bucket == WidgetSizeBucket.FOUR_BY_THREE

        val exactFormatter = NumberFormat.getIntegerInstance(Locale.getDefault())
        val (heroWidthPx, heroHeightPx) = when (bucket) {
            WidgetSizeBucket.ONE_BY_ONE -> 180 to 92
            WidgetSizeBucket.TWO_BY_ONE -> 220 to 82
            WidgetSizeBucket.TWO_BY_TWO -> if (config.widgetType == WrappizWidgetType.WEEKLY_ACTIVITY || config.widgetType == WrappizWidgetType.SCROLL_DNA) 320 to 176 else 280 to 116
            WidgetSizeBucket.FOUR_BY_ONE -> 190 to 72
            WidgetSizeBucket.FOUR_BY_TWO -> 300 to 120
            WidgetSizeBucket.FOUR_BY_THREE -> 340 to 124
        }

        if (config.privacyMode) {
            rv.setTextViewText(R.id.widget_eyebrow, "WRAPPIZ · PRIVATE")
            rv.setTextColor(R.id.widget_eyebrow, palette.primaryInt)
            rv.setImageViewBitmap(
                R.id.widget_hero_image,
                renderSingleMetricBitmap(
                    context = context,
                    def = def,
                    text = "WrappiZ.",
                    colorInt = palette.primaryInt,
                    widthPx = heroWidthPx,
                    heightPx = heroHeightPx,
                    isNumber = false,
                    centered = isMicro
                )
            )
            rv.setContentDescription(R.id.widget_hero_image, "WrappiZ privacy mode enabled")
            rv.setTextViewText(R.id.widget_secondary, "Stats hidden in privacy mode")
            rv.setTextColor(R.id.widget_secondary, palette.inkInt)
            rv.setViewVisibility(R.id.widget_secondary, if (isMicro) View.GONE else View.VISIBLE)
            val footerStr = if (!isMicro && config.showTrackingStatus) trackingStatusLabel(stats.trackingStatus) else ""
            rv.setTextViewText(R.id.widget_footer, footerStr)
            rv.setTextColor(R.id.widget_footer, palette.mutedInt)
            rv.setViewVisibility(R.id.widget_footer, if (footerStr.isBlank()) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.widget_chart_image, View.GONE)
            rv.setViewVisibility(R.id.widget_extra_badge, View.GONE)
        } else {
            val eyebrow = resolveEyebrow(config.widgetType, isMicro)
            rv.setTextViewText(R.id.widget_eyebrow, eyebrow)
            rv.setTextColor(R.id.widget_eyebrow, palette.primaryInt)

            val heroBitmap = buildHeroBitmap(
                context = context,
                def = def,
                config = config,
                stats = stats,
                bucket = bucket,
                palette = palette,
                widthPx = heroWidthPx,
                heightPx = heroHeightPx
            )
            rv.setImageViewBitmap(R.id.widget_hero_image, heroBitmap)

            val secLine = buildSecondaryLine(config, stats, bucket, exactFormatter)
            val footerLine = if (isMicro || bucket == WidgetSizeBucket.TWO_BY_ONE || effectiveDensity == WidgetDensity.COMPACT) {
                if (isWideCompact) buildFooterLine(config, stats) else ""
            } else {
                buildFooterLine(config, stats)
            }

            // Show meaningful secondary stats in 2x1, 2x2, 4x1, 4x2, 4x3 (including expanded MINIMAL_COUNTER!).
            // Preserve View.GONE for ultra-compact MINIMAL_COUNTER on tiny boxes.
            val showSecondary = when {
                isMicro -> false
                config.widgetType == WrappizWidgetType.MINIMAL_COUNTER && bucket == WidgetSizeBucket.TWO_BY_ONE && !config.showDuration && !config.showComparison -> false
                secLine.isBlank() -> false
                else -> true
            }
            rv.setTextViewText(R.id.widget_secondary, secLine)
            rv.setTextColor(R.id.widget_secondary, palette.inkInt)
            rv.setViewVisibility(R.id.widget_secondary, if (showSecondary) View.VISIBLE else View.GONE)

            rv.setTextViewText(R.id.widget_footer, footerLine)
            rv.setTextColor(R.id.widget_footer, palette.mutedInt)
            rv.setViewVisibility(R.id.widget_footer, if (footerLine.isBlank()) View.GONE else View.VISIBLE)

            val extraBadge = buildExtraBadgeText(config, stats, bucket, exactFormatter)
            if (extraBadge.isNotBlank() && (isExpanded || bucket == WidgetSizeBucket.TWO_BY_TWO)) {
                rv.setTextViewText(R.id.widget_extra_badge, extraBadge)
                rv.setTextColor(R.id.widget_extra_badge, palette.primaryInt)
                rv.setViewVisibility(R.id.widget_extra_badge, View.VISIBLE)
            } else {
                rv.setViewVisibility(R.id.widget_extra_badge, View.GONE)
            }

            // Secondary chart / breakdown panel for 4x1, 4x2, 4x3
            val showChartSlot = bucket == WidgetSizeBucket.FOUR_BY_TWO ||
                bucket == WidgetSizeBucket.FOUR_BY_THREE ||
                (bucket == WidgetSizeBucket.FOUR_BY_ONE && config.widgetType in setOf(
                    WrappizWidgetType.WEEKLY_ACTIVITY,
                    WrappizWidgetType.DAILY_OVERVIEW,
                    WrappizWidgetType.QUICK_INSIGHTS
                ))
            if (showChartSlot) {
                val chartW = when (bucket) {
                    WidgetSizeBucket.FOUR_BY_ONE -> 180
                    WidgetSizeBucket.FOUR_BY_THREE -> 520
                    else -> 340
                }
                val chartH = when (bucket) {
                    WidgetSizeBucket.FOUR_BY_ONE -> 84
                    WidgetSizeBucket.FOUR_BY_THREE -> 196
                    else -> 164
                }
                rv.setImageViewBitmap(
                    R.id.widget_chart_image,
                    buildSecondaryVisualBitmap(context, def, config, stats, palette, bucket, chartW, chartH)
                )
                rv.setViewVisibility(R.id.widget_chart_image, View.VISIBLE)
            } else {
                rv.setViewVisibility(R.id.widget_chart_image, View.GONE)
            }

            val spokenSummary = buildAccessibilityDescription(config, stats, eyebrow, secLine, footerLine, exactFormatter)
            rv.setContentDescription(R.id.widget_root, spokenSummary)
            rv.setContentDescription(R.id.widget_hero_image, spokenSummary)
        }

        // Restrained cartoon vector / category sticker illustration placed cleanly per bucket
        val subject = WidgetIllustrationRegistry.resolveSubject(config, stats)
        if (subject == null) {
            rv.setViewVisibility(R.id.widget_illustration_start, View.GONE)
            rv.setViewVisibility(R.id.widget_illustration_end, View.GONE)
        } else {
            val illScale = (config.illustrationScalePercent.coerceIn(70, 120) / 100f)
            val px = (132 * illScale).toInt().coerceIn(88, 176)
            val illBmp = WidgetIllustrationRegistry.getOrRenderIllustrationBitmap(
                subject = subject,
                themeId = themeId,
                accentHexOverride = config.accentHexOverride,
                widthPx = px,
                heightPx = px
            )
            when (bucket) {
                WidgetSizeBucket.ONE_BY_ONE -> {
                    rv.setImageViewBitmap(R.id.widget_illustration_start, illBmp)
                    rv.setViewVisibility(R.id.widget_illustration_start, View.VISIBLE)
                    rv.setViewVisibility(R.id.widget_illustration_end, View.GONE)
                }
                WidgetSizeBucket.FOUR_BY_ONE -> {
                    rv.setImageViewBitmap(R.id.widget_illustration_start, illBmp)
                    rv.setViewVisibility(R.id.widget_illustration_start, View.VISIBLE)
                    rv.setViewVisibility(R.id.widget_illustration_end, View.GONE)
                }
                else -> {
                    if (config.illustrationPosition == WidgetIllustrationPosition.LEFT_SIDE) {
                        rv.setImageViewBitmap(R.id.widget_illustration_start, illBmp)
                        rv.setViewVisibility(R.id.widget_illustration_start, View.VISIBLE)
                        rv.setViewVisibility(R.id.widget_illustration_end, View.GONE)
                    } else {
                        rv.setImageViewBitmap(R.id.widget_illustration_end, illBmp)
                        rv.setViewVisibility(R.id.widget_illustration_end, View.VISIBLE)
                        rv.setViewVisibility(R.id.widget_illustration_start, View.GONE)
                    }
                }
            }
        }

        // Refresh button visibility & contrast tint
        val showRefresh = !isMicro && bucket != WidgetSizeBucket.TWO_BY_ONE ||
            (bucket == WidgetSizeBucket.TWO_BY_ONE && config.widgetType != WrappizWidgetType.MINIMAL_COUNTER)
        rv.setViewVisibility(R.id.widget_refresh_btn, if (showRefresh) View.VISIBLE else View.GONE)
        rv.setInt(R.id.widget_refresh_btn, "setColorFilter", palette.mutedInt)

        // Quick 1-tap Tracking & Accessibility Permission toggle pill (disabled cleanly on 1x1 or when turned off)
        val showToggle = config.showQuickToggle && !isMicro
        if (!showToggle) {
            rv.setViewVisibility(R.id.widget_toggle_pill, View.GONE)
        } else {
            val isPermissionActive = stats.trackingEnabled &&
                stats.trackingStatus != TrackingServiceStatus.STOPPED &&
                stats.trackingStatus != TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY
            rv.setViewVisibility(R.id.widget_toggle_pill, View.VISIBLE)
            rv.setTextViewText(R.id.widget_toggle_pill, if (isPermissionActive) "Turn Off" else "Turn On")
            rv.setTextColor(R.id.widget_toggle_pill, if (isPermissionActive) palette.primaryInt else palette.inkInt)
            rv.setContentDescription(
                R.id.widget_toggle_pill,
                if (isPermissionActive) {
                    "Turn off tracking and disable accessibility permission"
                } else {
                    "Open accessibility settings to turn tracking back on"
                }
            )
            if (isPermissionActive) {
                val toggleOffIntent = Intent(context, WidgetRefreshCoordinator.providerClassFor(config.widgetType)).apply {
                    action = ACTION_TOGGLE_TRACKING
                    putExtra(EXTRA_REFRESH_WIDGET_ID, config.appWidgetId)
                }
                val toggleOffPi = PendingIntent.getBroadcast(
                    context,
                    config.appWidgetId.coerceAtLeast(1) * 10 + 3,
                    toggleOffIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                rv.setOnClickPendingIntent(R.id.widget_toggle_pill, toggleOffPi)
            } else {
                val enableIntent = Intent(context, WidgetEnableAccessibilityActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val enablePi = PendingIntent.getActivity(
                    context,
                    config.appWidgetId.coerceAtLeast(1) * 10 + 4,
                    enableIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                rv.setOnClickPendingIntent(R.id.widget_toggle_pill, enablePi)
            }
        }

        // Click -> deep link directly into WrappiZ destination
        val destination = destinationFor(config, stats)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(EXTRA_WIDGET_DESTINATION, destination)
            putExtra("wrappiz_widget_id", config.appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            config.appWidgetId.coerceAtLeast(1) * 10 + 1,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.widget_root, pi)

        val refreshIntent = Intent(context, WidgetRefreshCoordinator.providerClassFor(config.widgetType)).apply {
            action = ACTION_REFRESH_WIDGET
            putExtra(EXTRA_REFRESH_WIDGET_ID, config.appWidgetId)
        }
        val refreshPi = PendingIntent.getBroadcast(
            context,
            config.appWidgetId.coerceAtLeast(1) * 10 + 2,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        rv.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPi)

        return rv
    }

    private fun resolveEyebrow(type: WrappizWidgetType, isMicro: Boolean): String = when (type) {
        WrappizWidgetType.DAILY_COUNTER -> if (isMicro) "REELS" else "TODAY'S REELS"
        WrappizWidgetType.DAILY_SCROLL_TIME -> if (isMicro) "TIME" else "SCROLL DURATION"
        WrappizWidgetType.DAILY_OVERVIEW -> if (isMicro) "TODAY" else "TODAY'S OVERVIEW"
        WrappizWidgetType.WEEKLY_ACTIVITY -> if (isMicro) "7 DAYS" else "WEEKLY RHYTHM"
        WrappizWidgetType.SCROLL_DNA -> if (isMicro) "DNA" else "SCROLL DNA"
        WrappizWidgetType.MONTHLY_WRAPPED -> if (isMicro) "MONTH" else "MONTHLY WRAPPED"
        WrappizWidgetType.MINIMAL_COUNTER -> "REELS"
        WrappizWidgetType.AD_EXPOSURE -> if (isMicro) "ADS" else "AD FILTER"
        WrappizWidgetType.DAILY_STREAK -> if (isMicro) "STREAK" else "ACTIVE STREAK"
        WrappizWidgetType.QUICK_INSIGHTS -> if (isMicro) "STATS" else "QUICK INSIGHTS"
    }

    private fun buildHeroBitmap(
        context: Context,
        def: ThemeDefinition,
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        bucket: WidgetSizeBucket,
        palette: ResolvedSurfacePalette,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        val useLeftAlign = bucket != WidgetSizeBucket.ONE_BY_ONE
        val compactFont = bucket == WidgetSizeBucket.ONE_BY_ONE || bucket == WidgetSizeBucket.TWO_BY_ONE || bucket == WidgetSizeBucket.FOUR_BY_ONE
        val centered = bucket == WidgetSizeBucket.ONE_BY_ONE || !useLeftAlign

        return when (config.widgetType) {
            WrappizWidgetType.WEEKLY_ACTIVITY -> {
                if (bucket == WidgetSizeBucket.TWO_BY_TWO) {
                    renderWeeklyBarsBitmap(
                        context = context,
                        def = def,
                        bars = stats.weeklyBars.ifEmpty { defaultEmptyBars() },
                        primaryInt = palette.primaryInt,
                        mutedInt = palette.mutedInt,
                        widthPx = widthPx,
                        heightPx = heightPx
                    )
                } else {
                    renderSingleMetricBitmap(
                        context = context,
                        def = def,
                        text = formatCompactCount(stats.weeklyTotalCount),
                        colorInt = palette.inkInt,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        isNumber = true,
                        centered = centered,
                        compact = compactFont
                    )
                }
            }
            WrappizWidgetType.SCROLL_DNA -> {
                if (bucket == WidgetSizeBucket.TWO_BY_TWO) {
                    renderScrollDnaBarsBitmap(
                        context = context,
                        def = def,
                        categories = stats.topCategories,
                        primaryInt = palette.primaryInt,
                        inkInt = palette.inkInt,
                        mutedInt = palette.mutedInt,
                        widthPx = widthPx,
                        heightPx = heightPx
                    )
                } else {
                    val label = stats.topCategoryLabel ?: "Observing"
                    renderSingleMetricBitmap(
                        context = context,
                        def = def,
                        text = label,
                        colorInt = palette.inkInt,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        isNumber = false,
                        centered = centered,
                        compact = compactFont
                    )
                }
            }
            WrappizWidgetType.DAILY_SCROLL_TIME -> renderSingleMetricBitmap(
                context = context,
                def = def,
                text = formatMinutes(stats.todayDurationMinutes),
                colorInt = palette.inkInt,
                widthPx = widthPx,
                heightPx = heightPx,
                isNumber = true,
                centered = centered,
                compact = compactFont
            )
            WrappizWidgetType.MONTHLY_WRAPPED -> renderSingleMetricBitmap(
                context = context,
                def = def,
                text = formatCompactCount(stats.monthlyReelsCount),
                colorInt = palette.inkInt,
                widthPx = widthPx,
                heightPx = heightPx,
                isNumber = true,
                centered = centered,
                compact = compactFont
            )
            WrappizWidgetType.AD_EXPOSURE -> renderSingleMetricBitmap(
                context = context,
                def = def,
                text = "${formatCompactCount(stats.todaySponsoredCount)} ads",
                colorInt = palette.inkInt,
                widthPx = widthPx,
                heightPx = heightPx,
                isNumber = true,
                centered = centered,
                compact = compactFont
            )
            WrappizWidgetType.DAILY_STREAK -> {
                val text = if (bucket == WidgetSizeBucket.ONE_BY_ONE) "${stats.currentStreakDays}d" else "${stats.currentStreakDays} days"
                renderSingleMetricBitmap(
                    context = context,
                    def = def,
                    text = text,
                    colorInt = palette.inkInt,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    isNumber = true,
                    centered = centered,
                    compact = compactFont
                )
            }
            else -> renderSingleMetricBitmap(
                context = context,
                def = def,
                text = formatCompactCount(stats.todayReelsCount),
                colorInt = palette.inkInt,
                widthPx = widthPx,
                heightPx = heightPx,
                isNumber = true,
                centered = centered,
                compact = compactFont
            )
        }
    }

    private fun buildSecondaryVisualBitmap(
        context: Context,
        def: ThemeDefinition,
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        palette: ResolvedSurfacePalette,
        bucket: WidgetSizeBucket,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        return when (config.widgetType) {
            WrappizWidgetType.SCROLL_DNA -> renderScrollDnaBarsBitmap(
                context = context,
                def = def,
                categories = stats.topCategories,
                primaryInt = palette.primaryInt,
                inkInt = palette.inkInt,
                mutedInt = palette.mutedInt,
                widthPx = widthPx,
                heightPx = heightPx
            )
            WrappizWidgetType.MONTHLY_WRAPPED -> renderWrappedMiniCardBitmap(
                context = context,
                def = def,
                stats = stats,
                palette = palette,
                widthPx = widthPx,
                heightPx = heightPx
            )
            WrappizWidgetType.AD_EXPOSURE -> renderAdComparisonBitmap(
                context = context,
                def = def,
                stats = stats,
                palette = palette,
                widthPx = widthPx,
                heightPx = heightPx
            )
            WrappizWidgetType.DAILY_STREAK -> renderStreakWeekStripBitmap(
                context = context,
                def = def,
                bars = stats.weeklyBars.ifEmpty { defaultEmptyBars() },
                palette = palette,
                widthPx = widthPx,
                heightPx = heightPx
            )
            else -> renderWeeklyBarsBitmap(
                context = context,
                def = def,
                bars = stats.weeklyBars.ifEmpty { defaultEmptyBars() },
                primaryInt = palette.primaryInt,
                mutedInt = palette.mutedInt,
                widthPx = widthPx,
                heightPx = heightPx,
                compact = bucket == WidgetSizeBucket.FOUR_BY_ONE
            )
        }
    }

    private fun defaultEmptyBars(): List<Pair<String, Int>> =
        listOf("MO" to 0, "TU" to 0, "WE" to 0, "TH" to 0, "FR" to 0, "SA" to 0, "SU" to 0)

    fun formatCompactCount(value: Int): String {
        val absVal = kotlin.math.abs(value)
        val sign = if (value < 0) "-" else ""
        return when {
            absVal < 1_000 -> "$value"
            absVal < 10_000 -> {
                val formatted = String.format(Locale.US, "%.2f", absVal / 1_000.0)
                    .trimEnd('0').trimEnd('.')
                "${sign}${formatted}K"
            }
            absVal < 1_000_000 -> {
                val formatted = String.format(Locale.US, "%.1f", absVal / 1_000.0)
                    .trimEnd('0').trimEnd('.')
                "${sign}${formatted}K"
            }
            else -> {
                val formatted = String.format(Locale.US, "%.1f", absVal / 1_000_000.0)
                    .trimEnd('0').trimEnd('.')
                "${sign}${formatted}M"
            }
        }
    }

    private fun buildExtraBadgeText(
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        bucket: WidgetSizeBucket,
        exactFormatter: NumberFormat
    ): String = when (config.widgetType) {
        WrappizWidgetType.DAILY_COUNTER, WrappizWidgetType.MINIMAL_COUNTER ->
            if (bucket == WidgetSizeBucket.FOUR_BY_TWO || bucket == WidgetSizeBucket.FOUR_BY_THREE) {
                "Exact: ${exactFormatter.format(stats.todayReelsCount)} · 7D chart"
            } else ""
        WrappizWidgetType.WEEKLY_ACTIVITY -> "Peak ${stats.weeklyBars.maxByOrNull { it.second }?.first ?: "—"}"
        WrappizWidgetType.SCROLL_DNA -> "${stats.metadataCoveragePercent}% classified"
        WrappizWidgetType.MONTHLY_WRAPPED -> "Tap to launch Recap"
        WrappizWidgetType.DAILY_STREAK -> "Best: ${stats.bestStreakDays}d streak"
        WrappizWidgetType.QUICK_INSIGHTS -> "${stats.weeklyTotalCount} weekly · ${stats.topCategoryLabel ?: "Observing"}"
        else -> ""
    }

    private fun buildSecondaryLine(
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        bucket: WidgetSizeBucket,
        exactFormatter: NumberFormat
    ): String {
        val isCompact = bucket == WidgetSizeBucket.TWO_BY_ONE || bucket == WidgetSizeBucket.ONE_BY_ONE
        return when (config.widgetType) {
            WrappizWidgetType.DAILY_COUNTER -> {
                val durPart = if (config.showDuration) formatMinutes(stats.todayDurationMinutes) else ""
                val deltaPart = if (config.showComparison && stats.yesterdayReelsCount > 0) {
                    val delta = stats.todayReelsCount - stats.yesterdayReelsCount
                    val pct = ((delta.toFloat() / stats.yesterdayReelsCount) * 100f).toInt()
                    val sign = if (pct >= 0) "+" else ""
                    "$sign$pct% vs yest"
                } else if (stats.todaySessionsCount > 0) {
                    "${stats.todaySessionsCount} sessions"
                } else ""
                listOf(durPart, deltaPart).filter { it.isNotBlank() }.joinToString(" · ").ifBlank {
                    "Today (${exactFormatter.format(stats.todayReelsCount)})"
                }
            }
            WrappizWidgetType.DAILY_SCROLL_TIME ->
                "${stats.todaySessionsCount} sessions · ${formatCompactCount(stats.todayReelsCount)} Reels"
            WrappizWidgetType.DAILY_OVERVIEW -> {
                val dur = if (config.showDuration) formatMinutes(stats.todayDurationMinutes) else ""
                val delta = if (config.showComparison && stats.yesterdayReelsCount > 0) {
                    val d = stats.todayReelsCount - stats.yesterdayReelsCount
                    if (d >= 0) "+${formatCompactCount(d)} vs yest" else "${formatCompactCount(d)} vs yest"
                } else ""
                listOf(dur, delta).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Today's overview" }
            }
            WrappizWidgetType.WEEKLY_ACTIVITY -> "${formatCompactCount(stats.weeklyTotalCount)} Reels (7 days)"
            WrappizWidgetType.SCROLL_DNA -> stats.topCategoryLabel?.let { lbl ->
                val shortLbl = if (isCompact && lbl.length > 9) lbl.take(8) + "…" else lbl
                "$shortLbl · ${stats.metadataCoveragePercent}%"
            } ?: "Tracking metadata (${stats.metadataCoveragePercent}%)"
            WrappizWidgetType.MONTHLY_WRAPPED -> {
                val dur = if (config.showDuration) " · ${formatMinutes(stats.monthlyDurationMinutes)}" else ""
                "Reels this month$dur"
            }
            WrappizWidgetType.MINIMAL_COUNTER -> {
                val dur = if (config.showDuration && stats.todayDurationMinutes > 0) " · ${formatMinutes(stats.todayDurationMinutes)}" else ""
                "Today$dur"
            }
            WrappizWidgetType.AD_EXPOSURE -> "${formatCompactCount(stats.monthlySponsoredCount)} ads/mo · +0 organic"
            WrappizWidgetType.DAILY_STREAK -> "Best ${stats.bestStreakDays}d · ${formatCompactCount(stats.todayReelsCount)} today"
            WrappizWidgetType.QUICK_INSIGHTS -> {
                val cat = stats.topCategoryLabel ?: "Observing"
                "${formatMinutes(stats.todayDurationMinutes)} · ${stats.currentStreakDays}d streak · $cat"
            }
        }
    }

    private fun buildFooterLine(config: WidgetConfig, stats: WidgetStatsSnapshot): String {
        val statusText = if (config.showTrackingStatus) trackingStatusLabel(stats.trackingStatus) else ""
        val extra = if (stats.isIllustrative) "Preview" else ""
        return listOf(statusText, extra).filter { it.isNotBlank() }.joinToString(" · ")
    }

    private fun buildAccessibilityDescription(
        config: WidgetConfig,
        stats: WidgetStatsSnapshot,
        eyebrow: String,
        secLine: String,
        footerLine: String,
        exactFormatter: NumberFormat
    ): String {
        val primaryExact = when (config.widgetType) {
            WrappizWidgetType.DAILY_SCROLL_TIME -> formatMinutes(stats.todayDurationMinutes)
            WrappizWidgetType.WEEKLY_ACTIVITY -> "${exactFormatter.format(stats.weeklyTotalCount)} Reels in 7 days"
            WrappizWidgetType.MONTHLY_WRAPPED -> "${exactFormatter.format(stats.monthlyReelsCount)} Reels this month"
            WrappizWidgetType.AD_EXPOSURE -> "${exactFormatter.format(stats.todaySponsoredCount)} sponsored ads filtered today"
            WrappizWidgetType.DAILY_STREAK -> "${stats.currentStreakDays} day streak"
            WrappizWidgetType.SCROLL_DNA -> "Top category ${stats.topCategoryLabel ?: "unknown"}"
            else -> "${exactFormatter.format(stats.todayReelsCount)} Reels today"
        }
        return listOf(eyebrow, primaryExact, secLine, footerLine).filter { it.isNotBlank() }.joinToString(". ")
    }

    fun trackingStatusLabel(status: TrackingServiceStatus): String = when (status) {
        TrackingServiceStatus.RUNNING -> "● Live Reels"
        TrackingServiceStatus.STANDBY -> "● Standby"
        TrackingServiceStatus.PAUSED -> "❚❚ Paused"
        TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY -> "Enable Access."
        TrackingServiceStatus.STOPPED -> "Tracking off"
    }

    fun formatMinutes(totalMinutes: Int): String = if (totalMinutes >= 60) {
        "${totalMinutes / 60}h ${totalMinutes % 60}m"
    } else {
        "${totalMinutes}m"
    }

    fun resolveSurfacePalette(
        def: ThemeDefinition,
        style: WidgetBackgroundStyle,
        opacityPercent: Int,
        accentHexOverride: String?
    ): ResolvedSurfacePalette {
        val colors = def.resolveColors(def.signatureIsDark)
        val primaryInt = runCatching {
            accentHexOverride?.takeIf { it.startsWith("#") }?.toColorInt()
        }.getOrNull() ?: colors.primary.toHexRgb().toColorInt()
        val themeSurface = colors.surface.toHexRgb().toColorInt()
        val themeHero = colors.heroBackground.toHexRgb().toColorInt()
        val themeInk = colors.textPrimary.toHexRgb().toColorInt()
        val themeMuted = colors.textSecondary.toHexRgb().toColorInt()
        val themeBorder = if (def.id == ThemeId.NEO_BRUTALISM) themeInk else colors.border.toHexRgb().toColorInt()

        val clampedPct = opacityPercent.coerceIn(30, 100)
        val fullAlpha = ((clampedPct / 100f) * 255f).toInt().coerceIn(76, 255)

        return when (style) {
            WidgetBackgroundStyle.SOLID_THEME -> ResolvedSurfacePalette(
                bgStartInt = themeSurface,
                bgEndInt = themeSurface,
                bgAlpha = fullAlpha,
                borderInt = if (def.id == ThemeId.ELECTRIC_LIME || def.id == ThemeId.NOTHING_OS) primaryInt else themeBorder,
                borderWidth = if (def.id == ThemeId.NEO_BRUTALISM) 5f else 2.5f,
                primaryInt = primaryInt,
                inkInt = themeInk,
                mutedInt = themeMuted,
                badgeBgInt = themeHero,
                drawMinimalScrim = false
            )
            WidgetBackgroundStyle.SOFT_GRADIENT -> ResolvedSurfacePalette(
                bgStartInt = themeSurface,
                bgEndInt = ColorUtils.blendARGB(themeSurface, themeHero, 0.72f),
                bgAlpha = fullAlpha,
                borderInt = if (def.id == ThemeId.ELECTRIC_LIME || def.id == ThemeId.NOTHING_OS) primaryInt else themeBorder,
                borderWidth = if (def.id == ThemeId.NEO_BRUTALISM) 5f else 2.5f,
                primaryInt = primaryInt,
                inkInt = themeInk,
                mutedInt = themeMuted,
                badgeBgInt = themeHero,
                drawMinimalScrim = false
            )
            WidgetBackgroundStyle.SEMI_TRANSPARENT -> ResolvedSurfacePalette(
                bgStartInt = themeSurface,
                bgEndInt = themeHero,
                bgAlpha = (fullAlpha * 0.72f).toInt().coerceIn(84, 215),
                borderInt = ColorUtils.setAlphaComponent(primaryInt, 185),
                borderWidth = 3f,
                primaryInt = primaryInt,
                inkInt = themeInk,
                mutedInt = themeMuted,
                badgeBgInt = ColorUtils.setAlphaComponent(themeHero, 180),
                drawMinimalScrim = true
            )
            WidgetBackgroundStyle.DARK -> ResolvedSurfacePalette(
                bgStartInt = "#181413".toColorInt(),
                bgEndInt = "#241D1A".toColorInt(),
                bgAlpha = fullAlpha.coerceAtLeast(215),
                borderInt = ColorUtils.setAlphaComponent(primaryInt, 150),
                borderWidth = 2.5f,
                primaryInt = ColorUtils.blendARGB(primaryInt, Color.WHITE, 0.14f),
                inkInt = "#FFF8F3".toColorInt(),
                mutedInt = "#D3BFB4".toColorInt(),
                badgeBgInt = "#332824".toColorInt(),
                drawMinimalScrim = false
            )
            WidgetBackgroundStyle.LIGHT -> ResolvedSurfacePalette(
                bgStartInt = "#FFFFFF".toColorInt(),
                bgEndInt = "#FAF4EF".toColorInt(),
                bgAlpha = fullAlpha.coerceAtLeast(220),
                borderInt = "#E6D8CF".toColorInt(),
                borderWidth = 2.5f,
                primaryInt = ColorUtils.blendARGB(primaryInt, "#1C1412".toColorInt(), 0.08f),
                inkInt = "#261916".toColorInt(),
                mutedInt = "#715A50".toColorInt(),
                badgeBgInt = "#FFE6D6".toColorInt(),
                drawMinimalScrim = false
            )
            WidgetBackgroundStyle.MINIMAL_TRANSPARENT -> ResolvedSurfacePalette(
                bgStartInt = "#120F0E".toColorInt(),
                bgEndInt = "#1C1715".toColorInt(),
                bgAlpha = (fullAlpha * 0.34f).toInt().coerceIn(58, 128),
                borderInt = ColorUtils.setAlphaComponent(Color.WHITE, 110),
                borderWidth = 2f,
                primaryInt = ColorUtils.blendARGB(primaryInt, Color.WHITE, 0.24f),
                inkInt = Color.WHITE,
                mutedInt = "#EAE1DC".toColorInt(),
                badgeBgInt = ColorUtils.setAlphaComponent("#120F0E".toColorInt(), 150),
                drawMinimalScrim = true
            )
        }
    }

    private fun renderBackgroundBitmap(
        def: ThemeDefinition,
        shape: WidgetShape,
        backgroundStyle: WidgetBackgroundStyle,
        opacityPercent: Int,
        accentColorInt: Int,
        widthDp: Int,
        heightDp: Int
    ): Bitmap {
        val w = (widthDp.coerceIn(52, 460) * 2)
        val h = (heightDp.coerceIn(48, 380) * 2)
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val palette = resolveSurfacePalette(def, backgroundStyle, opacityPercent, null)

        val maxR = min(w, h) * 0.44f
        val radius = when (shape) {
            WidgetShape.SHARP -> 10f
            WidgetShape.ROUNDED -> min(maxR, 38f)
            WidgetShape.SQUIRCLE -> min(maxR, 48f)
            WidgetShape.PILL -> maxR
        }
        val rect = RectF(3f, 3f, w - 3f, h - 3f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (palette.bgStartInt != palette.bgEndInt) {
            fillPaint.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                ColorUtils.setAlphaComponent(palette.bgStartInt, palette.bgAlpha),
                ColorUtils.setAlphaComponent(palette.bgEndInt, palette.bgAlpha),
                Shader.TileMode.CLAMP
            )
        } else {
            fillPaint.color = ColorUtils.setAlphaComponent(palette.bgStartInt, palette.bgAlpha)
        }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        if (palette.drawMinimalScrim) {
            val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.45f,
                    h * 0.52f,
                    min(w, h) * 0.72f,
                    ColorUtils.setAlphaComponent("#0D0B0A".toColorInt(), 115),
                    ColorUtils.setAlphaComponent("#0D0B0A".toColorInt(), 36),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, radius, radius, scrim)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (backgroundStyle == WidgetBackgroundStyle.SOLID_THEME || backgroundStyle == WidgetBackgroundStyle.SOFT_GRADIENT) {
                if (def.id == ThemeId.ELECTRIC_LIME || def.id == ThemeId.NOTHING_OS) accentColorInt else palette.borderInt
            } else {
                palette.borderInt
            }
            style = Paint.Style.STROKE
            strokeWidth = palette.borderWidth
            alpha = palette.bgAlpha.coerceAtLeast(135)
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
        return bmp
    }

    private fun renderSingleMetricBitmap(
        context: Context,
        def: ThemeDefinition,
        text: String,
        colorInt: Int,
        widthPx: Int,
        heightPx: Int,
        isNumber: Boolean,
        centered: Boolean,
        compact: Boolean = false
    ): Bitmap {
        val maxW = widthPx.coerceAtLeast(120)
        val h = heightPx.coerceAtLeast(56)
        val resId = if (isNumber) def.typography.statsCanvasFontRes else def.typography.displayCanvasFontRes
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            typeface = FontRegistry.getCanvasTypefaceForText(context, text, resId, true)
            fontFeatureSettings = "tnum"
            textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
            textSize = (h * if (compact) 0.78f else 0.86f).coerceIn(36f, 108f)
        }
        val availableW = (maxW - 12f).coerceAtLeast(60f)
        var measured = paint.measureText(text)
        if (measured > availableW && measured > 0f) {
            paint.textSize = (paint.textSize * (availableW / measured)).coerceAtLeast(22f)
            measured = paint.measureText(text)
        }
        // Tight-crop non-centered bitmaps so ImageView fitCenter/fitStart never pads tiny numbers with empty horizontal canvas
        val bmpW = if (centered) maxW else (measured + 12f).toInt().coerceIn(72, maxW)
        val bmp = createBitmap(bmpW, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val fm = paint.fontMetrics
        val baseline = (h - (fm.descent + fm.ascent)) * 0.5f
        val x = if (centered) bmpW * 0.5f else 2f
        canvas.drawText(text, x, baseline, paint)
        return bmp
    }

    private fun renderWeeklyBarsBitmap(
        context: Context,
        def: ThemeDefinition,
        bars: List<Pair<String, Int>>,
        primaryInt: Int,
        mutedInt: Int,
        widthPx: Int,
        heightPx: Int,
        compact: Boolean = false
    ): Bitmap {
        val w = widthPx.coerceAtLeast(140)
        val h = heightPx.coerceAtLeast(72)
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val maxVal = bars.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        val n = bars.size.coerceAtLeast(1)
        val gap = if (compact) 5f else 10f
        val barW = ((w - 10f - gap * (n - 1)) / n.toFloat()).coerceAtLeast(10f)
        val labelReserve = if (compact) 4f else 26f
        val chartH = (h - labelReserve).coerceAtLeast(30f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 17f
            textAlign = Paint.Align.CENTER
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT)
        }
        val radius = if (def.id == ThemeId.PIXEL_ARCADE || def.id == ThemeId.SWISS_TYPOGRAPHY) 2f else if (compact) 4f else 8f
        bars.forEachIndexed { idx, (day, count) ->
            val hFrac = if (count == 0) 0.10f else (count.toFloat() / maxVal).coerceIn(0.14f, 1f)
            val bh = chartH * hFrac
            val x = 4f + idx * (barW + gap)
            val top = chartH - bh
            barPaint.color = if (count > 0 && count == maxVal) primaryInt else mutedInt
            barPaint.alpha = if (count > 0 && count == maxVal) 255 else 135
            canvas.drawRoundRect(x, top, x + barW, chartH, radius, radius, barPaint)
            if (!compact) {
                canvas.drawText(day.take(2), x + barW / 2f, h - 4f, labelPaint)
            }
        }
        return bmp
    }

    private fun renderScrollDnaBarsBitmap(
        context: Context,
        def: ThemeDefinition,
        categories: List<Pair<String, Int>>,
        primaryInt: Int,
        inkInt: Int,
        mutedInt: Int,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        val w = widthPx.coerceAtLeast(180)
        val h = heightPx.coerceAtLeast(92)
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            textSize = 20f
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        if (categories.isEmpty()) {
            labelPaint.color = mutedInt
            canvas.drawText("Observing Scroll DNA…", 6f, h * 0.54f, labelPaint)
            return bmp
        }
        val rowCount = if (h < 130) 2 else if (h >= 180) 4 else 3
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rowH = (h / rowCount.toFloat()).coerceIn(30f, 46f)
        val maxW = (w - 14f).coerceAtLeast(80f)
        categories.take(rowCount).forEachIndexed { i, (name, pct) ->
            val yTop = i * rowH + 2f
            val fittedLabel = TextUtils.ellipsize(
                "$name · $pct%",
                labelPaint,
                maxW,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(fittedLabel, 4f, yTop + 18f, labelPaint)
            val barW = ((w - 12f) * (pct / 100f)).coerceIn(14f, w - 12f)
            barPaint.color = if (i == 0) primaryInt else mutedInt
            barPaint.alpha = if (i == 0) 255 else 155
            canvas.drawRoundRect(4f, yTop + 23f, 4f + barW, yTop + 31f, 5f, 5f, barPaint)
        }
        return bmp
    }

    private fun renderWrappedMiniCardBitmap(
        context: Context,
        def: ThemeDefinition,
        stats: WidgetStatsSnapshot,
        palette: ResolvedSurfacePalette,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        val w = widthPx.coerceAtLeast(180)
        val h = heightPx.coerceAtLeast(92)
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgCard = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.badgeBgInt
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primaryInt
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val rect = RectF(4f, 6f, w - 4f, h - 6f)
        canvas.drawRoundRect(rect, 20f, 20f, bgCard)
        canvas.drawRoundRect(rect, 20f, 20f, stroke)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primaryInt
            textSize = 20f
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.inkInt
            textSize = 24f
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.displayCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        val topCat = stats.topCategoryLabel ?: "Your Month"
        val peakText = stats.peakHour24?.let { hr -> String.format(Locale.US, "Peak %02d:00", hr) } ?: "${stats.weeklyTotalCount} weekly"
        canvas.drawText("ERA: ${topCat.uppercase(Locale.US)}", 18f, h * 0.38f, titlePaint)
        canvas.drawText(TextUtils.ellipsize(peakText, subPaint, w - 34f, TextUtils.TruncateAt.END).toString(), 18f, h * 0.74f, subPaint)
        return bmp
    }

    private fun renderStreakWeekStripBitmap(
        context: Context,
        def: ThemeDefinition,
        bars: List<Pair<String, Int>>,
        palette: ResolvedSurfacePalette,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        val w = widthPx.coerceAtLeast(180)
        val h = heightPx.coerceAtLeast(92)
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val items = bars.takeLast(7)
        val step = (w - 16f) / items.size.coerceAtLeast(1)
        val dotR = min(step * 0.28f, h * 0.16f).coerceIn(10f, 22f)
        val cy = h * 0.44f
        val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.primaryInt }
        val idlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedInt
            alpha = 70
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.inkInt
            textSize = 18f
            textAlign = Paint.Align.CENTER
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        items.forEachIndexed { idx, (day, cnt) ->
            val cx = 8f + step * idx + step * 0.5f
            canvas.drawCircle(cx, cy, dotR, if (cnt > 0) activePaint else idlePaint)
            canvas.drawText(day.take(1), cx, h - 10f, labelPaint)
        }
        return bmp
    }

    private fun renderAdComparisonBitmap(
        context: Context,
        def: ThemeDefinition,
        stats: WidgetStatsSnapshot,
        palette: ResolvedSurfacePalette,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        val w = widthPx.coerceAtLeast(180)
        val h = heightPx.coerceAtLeast(92)
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val total = (stats.todayReelsCount + stats.todaySponsoredCount).coerceAtLeast(1)
        val orgFrac = stats.todayReelsCount.toFloat() / total.toFloat()
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.inkInt
            textSize = 20f
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        canvas.drawText("Organic vs Sponsored", 6f, 26f, labelPaint)
        val barRect = RectF(6f, 38f, w - 8f, 60f)
        canvas.drawRoundRect(barRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedInt
            alpha = 90
        })
        val orgW = ((w - 14f) * orgFrac).coerceIn(14f, w - 14f)
        canvas.drawRoundRect(RectF(6f, 38f, 6f + orgW, 60f), 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primaryInt
        })
        labelPaint.color = palette.mutedInt
        labelPaint.textSize = 18f
        canvas.drawText("${stats.todayReelsCount} organic · ${stats.todaySponsoredCount} filtered", 6f, h - 10f, labelPaint)
        return bmp
    }
}
