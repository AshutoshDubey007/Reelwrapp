package com.reelwrapped.app.analytics

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import com.reelwrapped.app.R
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.ThemeDefinition
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.WrappedMotionRegistry
import com.reelwrapped.app.ui.theme.WrappedMotionStyle
import com.reelwrapped.app.ui.theme.toHexRgb
import java.text.NumberFormat
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Deterministic timeline renderer shared identically between live Share Studio Canvas previews,
 * static PNG card exports, and H.264 MP4 video exports across all 14 WrappiZ themes.
 */
object AnimatedShareCardRenderer {

    fun availableCardFocuses(
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>
    ): List<ShareCardFocus> = buildList {
        add(ShareCardFocus.FINAL_SUMMARY)
        add(ShareCardFocus.TOTAL_APPEARANCES)
        add(ShareCardFocus.DAILY_ACTIVITY)
        if (dailyStats.isNotEmpty() || recap.activeDaysCount > 0) add(ShareCardFocus.WEEKLY_RECAP)
        add(ShareCardFocus.MONTHLY_WRAPPED)
        add(ShareCardFocus.ANNUAL_WRAPPED)
        if (recap.totalDurationMinutes > 0 || recap.totalTransitions > 0) add(ShareCardFocus.SCROLL_DURATION)
        if (recap.classifiedAppearancesCount > 0 || recap.topCategoriesBreakdown.isNotEmpty()) {
            add(ShareCardFocus.TOP_CATEGORIES)
            add(ShareCardFocus.CONTENT_DIVERSITY)
        }
        if (!recap.topCreator.isNullOrBlank()) add(ShareCardFocus.TOP_CREATORS)
        if (!recap.mostActiveDate.isNullOrBlank()) add(ShareCardFocus.MOST_ACTIVE_DAY)
        if (recap.scrollDna.peakHour24 != null) add(ShareCardFocus.PEAK_HOUR)
        if (recap.longestSessionMinutes > 0) add(ShareCardFocus.LONGEST_SESSION)
        if (recap.totalTransitions > 0) add(ShareCardFocus.SCROLL_DNA)
        if (dailyStats.map { it.dateIso.take(7) }.distinct().size >= 2) add(ShareCardFocus.MONTH_OVER_MONTH)
        if (recap.sponsoredAppearancesCount > 0) add(ShareCardFocus.AD_EXPOSURE)
    }

    fun buildRenderData(
        focus: ShareCardFocus,
        periodLabel: String,
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>,
        config: ExportConfiguration
    ): ShareCardRenderData {
        val nf = NumberFormat.getIntegerInstance()
        val sortedRecentDays = dailyStats.sortedByDescending { it.dateIso }.take(7).reversed()
        val maxBarCount = sortedRecentDays.maxOfOrNull { it.totalTransitions } ?: 0
        val weeklyBars = if (config.includeWeeklyChart && sortedRecentDays.isNotEmpty()) {
            sortedRecentDays.map { d ->
                val dayShort = runCatching {
                    LocalDate.parse(d.dateIso).dayOfWeek.name.take(2)
                }.getOrDefault(d.dateIso.takeLast(2))
                ShareCardBar(
                    dayLabel = dayShort,
                    count = d.totalTransitions,
                    isHighlight = d.totalTransitions > 0 && d.totalTransitions == maxBarCount
                )
            }
        } else {
            emptyList()
        }

        val categoryChips = if (config.includeCategoryBreakdown) {
            recap.topCategoriesBreakdown.take(3).map {
                "${it.displayLabel} ${it.percentOfClassified}%"
            }
        } else emptyList()

        val todayStat = dailyStats.firstOrNull { it.dateIso == LocalDate.now().toString() }
        val todayCount = todayStat?.totalTransitions ?: 0
        val todayMins = ((todayStat?.totalDurationMs ?: 0L) / 60000L).toInt()
        val weeklyTotal = sortedRecentDays.sumOf { it.totalTransitions }
        val weeklyMins = (sortedRecentDays.sumOf { it.totalDurationMs } / 60000L).toInt()

        val isZeroAll = recap.totalTransitions == 0 && todayCount == 0 && recap.sponsoredAppearancesCount == 0
        val creatorText = if (config.includeCreatorHandle && !recap.topCreator.isNullOrBlank()) {
            "@${recap.topCreator}"
        } else null

        return when (focus) {
            ShareCardFocus.DAILY_ACTIVITY -> ShareCardRenderData(
                periodLabel = "TODAY · ${LocalDate.now()}",
                primaryMetricNumber = todayCount,
                primaryMetricText = nf.format(todayCount),
                primaryMetricSuffix = "organic Reel appearances",
                eyebrow = "DAILY ACTIVITY",
                headline = "${nf.format(todayMins)} min est. today",
                secondaryLine = recap.eraTitle ?: "Tracked passively on-device",
                tertiaryLine = creatorText,
                weeklyBars = weeklyBars,
                categoryChips = categoryChips,
                footerNote = "On-device · Metadata-only",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.WEEKLY_RECAP -> ShareCardRenderData(
                periodLabel = "7-DAY RHYTHM",
                primaryMetricNumber = weeklyTotal,
                primaryMetricText = nf.format(weeklyTotal),
                primaryMetricSuffix = "Reels this week",
                eyebrow = "WEEKLY RECAP",
                headline = "${nf.format(weeklyMins)} min est. scrolling",
                secondaryLine = "Peak weekday: ${recap.scrollDna.peakWeekday ?: "Unavailable"}",
                tertiaryLine = creatorText,
                weeklyBars = weeklyBars,
                categoryChips = categoryChips,
                footerNote = "On-device · Metadata-only",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.MONTHLY_WRAPPED, ShareCardFocus.ANNUAL_WRAPPED, ShareCardFocus.FINAL_SUMMARY -> {
                val scopeEyebrow = when (focus) {
                    ShareCardFocus.MONTHLY_WRAPPED -> "MONTHLY WRAPPED"
                    ShareCardFocus.ANNUAL_WRAPPED -> "ANNUAL WRAPPED"
                    else -> "${periodLabel.uppercase()} WRAPPED"
                }
                ShareCardRenderData(
                    periodLabel = recap.trackedDateRange,
                    primaryMetricNumber = recap.totalTransitions,
                    primaryMetricText = nf.format(recap.totalTransitions),
                    primaryMetricSuffix = "organic Reel appearances",
                    eyebrow = scopeEyebrow,
                    headline = recap.eraTitle ?: recap.reelPersonality,
                    secondaryLine = "${nf.format(recap.totalDurationMinutes)}m est. · ${recap.consistencyPercent}% active consistency",
                    tertiaryLine = listOfNotNull(
                        recap.topGenre?.takeIf { it != "UNKNOWN" }?.let { "Top: ${GenreCategory.fromStorageKey(it).displayName}" },
                        creatorText
                    ).joinToString(" · ").ifBlank { null },
                    weeklyBars = weeklyBars,
                    categoryChips = categoryChips,
                    footerNote = "On-device · Metadata-only · Not video watch time",
                    isIllustrative = isZeroAll
                )
            }

            ShareCardFocus.TOTAL_APPEARANCES -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = recap.totalTransitions,
                primaryMetricText = nf.format(recap.totalTransitions),
                primaryMetricSuffix = "total Reel appearances",
                eyebrow = "TOTAL APPEARANCES",
                headline = "${nf.format(recap.averageDailyReels)} Reels / active day",
                secondaryLine = "${recap.activeDaysCount} active days · ${recap.repeatedAppearances} repeat views",
                tertiaryLine = creatorText,
                weeklyBars = weeklyBars,
                categoryChips = emptyList(),
                footerNote = "On-device · Combined counter",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.SCROLL_DURATION -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = recap.totalDurationMinutes,
                primaryMetricText = nf.format(recap.totalDurationMinutes),
                primaryMetricSuffix = "estimated minutes",
                eyebrow = "ESTIMATED SCROLL DURATION",
                headline = "Avg ${recap.scrollDna.avgSessionDurationMinutes}m per session",
                secondaryLine = "Across ${recap.scrollDna.totalSessions} tracked foreground Reels sessions",
                tertiaryLine = "Estimated foreground session time, not exact video watch time",
                weeklyBars = weeklyBars,
                categoryChips = emptyList(),
                footerNote = "On-device · Estimated timing",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.TOP_CATEGORIES -> {
                val topStat = recap.topCategoriesBreakdown.firstOrNull()
                ShareCardRenderData(
                    periodLabel = "${recap.classifiedAppearancesCount} of ${recap.totalTransitions} classified",
                    primaryMetricNumber = topStat?.percentOfClassified,
                    primaryMetricText = topStat?.let { "${it.percentOfClassified}%" } ?: "Unavailable",
                    primaryMetricSuffix = topStat?.displayLabel ?: "Needs caption metadata",
                    eyebrow = "TOP OBSERVED CATEGORIES",
                    headline = recap.eraTitle ?: (topStat?.displayLabel ?: "Category Breakdown"),
                    secondaryLine = topStat?.let {
                        "${it.percentOfClassified}% of classified · ${it.percentOfAllDetected}% of all detected"
                    } ?: "Categories populate when Instagram exposes captions or hashtags",
                    tertiaryLine = recap.sparseMetadataNotice,
                    weeklyBars = emptyList(),
                    categoryChips = categoryChips,
                    footerNote = "On-device · Metadata NLP (${recap.coverage.genreCoveragePercent}% coverage)",
                    isIllustrative = isZeroAll
                )
            }

            ShareCardFocus.TOP_CREATORS -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = null,
                primaryMetricText = if (config.includeCreatorHandle && !recap.topCreator.isNullOrBlank()) "@${recap.topCreator}" else "Hidden",
                primaryMetricSuffix = "most observed handle",
                eyebrow = "OBSERVED CREATORS",
                headline = recap.hallOfFameSummary ?: "Observed from Reel metadata",
                secondaryLine = if (!config.includeCreatorHandle) "Enable creator handle toggle to reveal @username" else "${recap.coverage.creatorCoveragePercent}% creator metadata coverage",
                tertiaryLine = null,
                weeklyBars = emptyList(),
                categoryChips = emptyList(),
                footerNote = "On-device · Public Reel handles only",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.MOST_ACTIVE_DAY -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = null,
                primaryMetricText = recap.mostActiveDate?.substringBefore(" (") ?: "Unavailable",
                primaryMetricSuffix = recap.mostActiveDate?.substringAfter("(", "")?.removeSuffix(")") ?: "peak day",
                eyebrow = "MOST ACTIVE DAY",
                headline = "Peak weekday: ${recap.scrollDna.peakWeekday ?: "Unavailable"}",
                secondaryLine = "${recap.consistencyPercent}% active consistency across ${recap.activeDaysCount} days",
                tertiaryLine = null,
                weeklyBars = weeklyBars,
                categoryChips = emptyList(),
                footerNote = "On-device · Real daily count",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.PEAK_HOUR -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = recap.scrollDna.peakHour24,
                primaryMetricText = recap.scrollDna.peakHour24?.let { String.format("%02d:00", it) } ?: "--:--",
                primaryMetricSuffix = "peak scrolling hour",
                eyebrow = "PEAK SCROLL HOUR",
                headline = recap.reelPersonality,
                secondaryLine = "Repeat rate ${recap.scrollDna.repeatRatePercent}% · ${recap.scrollDna.peakWeekday.orEmpty()}",
                tertiaryLine = null,
                weeklyBars = weeklyBars,
                categoryChips = emptyList(),
                footerNote = "On-device · Local time",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.LONGEST_SESSION -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = recap.longestSessionMinutes,
                primaryMetricText = nf.format(recap.longestSessionMinutes),
                primaryMetricSuffix = "longest single session (min)",
                eyebrow = "LONGEST SESSION",
                headline = "Average session ${recap.scrollDna.avgSessionDurationMinutes} min",
                secondaryLine = "Measured strictly while Reels stayed active in foreground",
                tertiaryLine = null,
                weeklyBars = emptyList(),
                categoryChips = emptyList(),
                footerNote = "On-device · Estimated timing",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.SCROLL_DNA -> ShareCardRenderData(
                periodLabel = recap.trackedDateRange,
                primaryMetricNumber = null,
                primaryMetricText = recap.reelPersonality,
                primaryMetricSuffix = "your Scroll DNA",
                eyebrow = "SCROLL DNA",
                headline = recap.algorithmEvolutionNote,
                secondaryLine = "${nf.format(recap.totalTransitions)} organic Reels · ${recap.uniqueCategoriesCount} categories",
                tertiaryLine = recap.sparseMetadataNotice,
                weeklyBars = weeklyBars,
                categoryChips = categoryChips,
                footerNote = "On-device · No psychological profiling",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.CONTENT_DIVERSITY -> ShareCardRenderData(
                periodLabel = "${recap.classifiedAppearancesCount} classified appearances",
                primaryMetricNumber = recap.uniqueCategoriesCount,
                primaryMetricText = "${recap.uniqueCategoriesCount}",
                primaryMetricSuffix = "distinct content categories",
                eyebrow = "CONTENT DIVERSITY",
                headline = recap.algorithmEvolutionNote,
                secondaryLine = "${recap.coverage.genreCoveragePercent}% metadata classification coverage",
                tertiaryLine = recap.sparseMetadataNotice,
                weeklyBars = emptyList(),
                categoryChips = categoryChips,
                footerNote = "On-device · 27 supported categories",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.MONTH_OVER_MONTH -> ShareCardRenderData(
                periodLabel = "MONTH COMPARISON",
                primaryMetricNumber = recap.totalTransitions,
                primaryMetricText = recap.monthOverMonthNote.substringAfter(": ").takeIf { it.isNotBlank() && recap.monthOverMonthNote.contains(":") } ?: nf.format(recap.totalTransitions),
                primaryMetricSuffix = "month-over-month shift",
                eyebrow = "MONTH COMPARISON",
                headline = recap.monthOverMonthNote,
                secondaryLine = "${nf.format(recap.averageDailyReels)} avg Reels per active day",
                tertiaryLine = null,
                weeklyBars = weeklyBars,
                categoryChips = emptyList(),
                footerNote = "On-device · Verified daily stats",
                isIllustrative = isZeroAll
            )

            ShareCardFocus.AD_EXPOSURE -> ShareCardRenderData(
                periodLabel = "SEPARATE AD FILTER",
                primaryMetricNumber = recap.sponsoredAppearancesCount,
                primaryMetricText = nf.format(recap.sponsoredAppearancesCount),
                primaryMetricSuffix = "sponsored ads filtered out",
                eyebrow = "ADVERTISEMENT EXPOSURE",
                headline = "~${recap.sponsoredDurationMinutes} min est. ad exposure",
                secondaryLine = if (recap.reelsBetweenAdsAverage > 0) {
                    "~1 sponsored ad per ${recap.reelsBetweenAdsAverage} organic Reels · Excluded from organic count"
                } else {
                    "Excluded cleanly from organic counts & categories"
                },
                tertiaryLine = null,
                weeklyBars = emptyList(),
                categoryChips = emptyList(),
                footerNote = "On-device · Sponsored badges only",
                isIllustrative = isZeroAll
            )
        }
    }

    fun renderFrame(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        config: ExportConfiguration,
        recap: WrappedRecapSummary,
        dailyStats: List<DailyStatEntity>,
        periodLabel: String,
        timeSec: Float
    ) {
        val focuses = if (config.format == ShareExportFormat.COMPLETE_STORY_SEQUENCE) {
            availableCardFocuses(recap, dailyStats).take(5).ifEmpty { listOf(ShareCardFocus.FINAL_SUMMARY) }
        } else {
            listOf(config.cardFocus)
        }

        val totalDur = config.durationSeconds.coerceAtLeast(1).toFloat()
        val effectiveTime = if (config.reducedMotion) totalDur * 0.78f else timeSec
        val (activeFocus, localProgress, cardDuration) = if (focuses.size == 1) {
            Triple(focuses[0], (effectiveTime / totalDur).coerceIn(0f, 1f), totalDur)
        } else {
            val sliceDur = totalDur / focuses.size
            val idx = ((effectiveTime / sliceDur).toInt()).coerceIn(0, focuses.lastIndex)
            val localP = ((effectiveTime - idx * sliceDur) / sliceDur).coerceIn(0f, 1f)
            Triple(focuses[idx], localP, sliceDur)
        }

        val data = buildRenderData(activeFocus, periodLabel, recap, dailyStats, config)
        val def = ThemeRegistry.get(config.themeId)
        val motion = WrappedMotionRegistry.get(config.themeId)

        renderSingleCardFrame(
            context = context,
            canvas = canvas,
            width = width,
            height = height,
            def = def,
            motionStyle = motion.motionStyle,
            countEasePower = motion.countEasePower,
            barStaggerSpan = motion.barStaggerSpan,
            sharpTransitions = motion.sharpTransitions,
            quantizedSteps = motion.quantizedSteps,
            config = config,
            data = data,
            timeSec = effectiveTime,
            progress = localProgress,
            cardDuration = cardDuration
        )
    }

    private fun renderSingleCardFrame(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        def: ThemeDefinition,
        motionStyle: WrappedMotionStyle,
        countEasePower: Float,
        barStaggerSpan: Float,
        sharpTransitions: Boolean,
        quantizedSteps: Int,
        config: ExportConfiguration,
        data: ShareCardRenderData,
        timeSec: Float,
        progress: Float,
        cardDuration: Float
    ) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w / 1080f, h / 1350f)

        val useDark = when (config.backgroundStyle) {
            CardBackgroundStyle.LIGHT -> false
            CardBackgroundStyle.DARK -> true
            CardBackgroundStyle.THEME_SIGNATURE, CardBackgroundStyle.GRADIENT_WASH -> def.signatureIsDark
        }
        val colors = def.resolveColors(useDark)
        val isSunsetSig = def.id == ThemeId.SUNSET_SOCIAL && !useDark && config.backgroundStyle == CardBackgroundStyle.THEME_SIGNATURE

        val bgHex = if (isSunsetSig) colors.wrappedBackground else colors.background
        val surfaceHex = colors.surface
        val heroHex = colors.heroBackground
        val primaryHex = if (isSunsetSig) colors.wrappedAccent else colors.primary
        val secondaryHex = colors.secondary
        val inkHex = colors.textPrimary
        val mutedHex = colors.textSecondary
        val accentTextHex = colors.accentText

        val bgInt = bgHex.toHexRgb().toColorInt()
        val surfaceInt = surfaceHex.toHexRgb().toColorInt()
        val heroInt = heroHex.toHexRgb().toColorInt()
        val primaryInt = primaryHex.toHexRgb().toColorInt()
        val secondaryInt = secondaryHex.toHexRgb().toColorInt()
        val inkInt = inkHex.toHexRgb().toColorInt()
        val mutedInt = mutedHex.toHexRgb().toColorInt()
        val accentTextInt = accentTextHex.toHexRgb().toColorInt()

        // Background paint
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (config.backgroundStyle == CardBackgroundStyle.GRADIENT_WASH ||
            motionStyle == WrappedMotionStyle.AURORA_RIBBON_WAVE ||
            motionStyle == WrappedMotionStyle.FLUID_MORPH_BLOB
        ) {
            bgPaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(bgInt, heroInt, surfaceInt),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            bgPaint.color = bgInt
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val animT = if (config.reducedMotion) cardDuration * 0.72f else timeSec * config.intensity.speedMul
        val motionScale = if (config.reducedMotion) 0f else config.intensity.motionScale

        // Theme-specific motion background & decorative composition
        drawThemeMotionComposition(
            canvas = canvas,
            w = w,
            h = h,
            s = s,
            motionStyle = motionStyle,
            t = animT,
            progress = progress,
            motionScale = motionScale,
            primaryInt = primaryInt,
            secondaryInt = secondaryInt,
            heroInt = heroInt,
            inkInt = inkInt,
            surfaceInt = surfaceInt
        )

        // Frame border tailored per theme identity
        val padX = w * 0.068f
        val topMargin = h * 0.062f
        val bottomMargin = h * 0.055f
        val contentWidth = (w - padX * 2f).toInt().coerceAtLeast(100)

        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryInt
            alpha = if (sharpTransitions) 210 else 130
            style = Paint.Style.STROKE
            strokeWidth = (if (def.id == ThemeId.NEO_BRUTALISM || def.id == ThemeId.URBAN_STREETWEAR) 7f else 4f) * s
        }
        val frameCorner = when {
            sharpTransitions -> 8f * s
            else -> 42f * s
        }
        canvas.drawRoundRect(padX * 0.58f, topMargin * 0.55f, w - padX * 0.58f, h - bottomMargin * 0.55f, frameCorner, frameCorner, framePaint)

        // Typography setup with Devanagari fallback
        val wordmarkTf = FontRegistry.getCanvasTypeface(context, R.font.bricolage_grotesque_extrabold, Typeface.DEFAULT_BOLD)
        val displayTf = FontRegistry.getCanvasTypeface(context, def.typography.displayCanvasFontRes, Typeface.DEFAULT_BOLD)
        val bodyTf = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT)
        val statsTf = FontRegistry.getCanvasTypeface(context, def.typography.statsCanvasFontRes, Typeface.DEFAULT_BOLD)

        // Reveal envelope (respects reducedMotion cleanly)
        val textReveal = if (config.reducedMotion) 1f else (progress * 3.2f).coerceIn(0f, 1f)
        val alphaInt = (textReveal * 255).toInt().coerceIn(0, 255)
        val slideShiftPx = if (config.reducedMotion) 0f else (1f - textReveal) * 28f * s * motionScale

        // Wordmark: WrappiZ.
        val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            textSize = 52f * s
            typeface = wordmarkTf
        }
        val wmZPaint = Paint(wmPaint).apply { color = primaryInt }
        val yWordmark = topMargin + 54f * s
        val wrappiW = wmPaint.measureText("Wrappi")
        canvas.drawText("Wrappi", padX, yWordmark, wmPaint)
        canvas.drawText("Z.", padX + wrappiW, yWordmark, wmZPaint)

        // Eyebrow & date range
        val eyebrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentTextInt
            textSize = 23f * s
            letterSpacing = 0.09f
            typeface = bodyTf
            alpha = alphaInt
        }
        canvas.drawText("${data.eyebrow}  ·  ${data.periodLabel}".take(44), padX, yWordmark + 48f * s, eyebrowPaint)

        // Hero animated numeric / primary metric
        val countRawP = if (config.reducedMotion) 1f else (progress / 0.58f).coerceIn(0f, 1f)
        val easedCountP = if (quantizedSteps > 0) {
            val step = (countRawP * quantizedSteps).roundToInt().toFloat() / quantizedSteps
            1f - (1f - step).pow(countEasePower)
        } else {
            1f - (1f - countRawP).pow(countEasePower)
        }
        val renderedMetric = if (data.primaryMetricNumber != null) {
            val animVal = (data.primaryMetricNumber * easedCountP).roundToInt()
            if (data.focusSuffixIsPercent(data)) "$animVal%" else NumberFormat.getIntegerInstance().format(animVal)
        } else {
            data.primaryMetricText
        }

        val isLongText = renderedMetric.length > 9
        val heroNumPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            textSize = when {
                renderedMetric.length > 16 -> 68f * s
                isLongText -> 86f * s
                else -> 148f * s
            }
            typeface = FontRegistry.getCanvasTypefaceForText(context, renderedMetric, def.typography.statsCanvasFontRes, true)
            fontFeatureSettings = "tnum"
            alpha = alphaInt
        }

        val yHeroStart = h * 0.27f + (if (motionStyle == WrappedMotionStyle.SWISS_GRID_SLIDE || motionStyle == WrappedMotionStyle.BRUTAL_STICKER_BOUNCE) slideShiftPx else 0f)
        val heroLayout = StaticLayout.Builder
            .obtain(renderedMetric, 0, renderedMetric.length, heroNumPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        canvas.withTranslation(padX, yHeroStart) {
            heroLayout.draw(this)
        }

        val suffixPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 31f * s
            typeface = FontRegistry.getCanvasTypefaceForText(context, data.primaryMetricSuffix, def.typography.bodyCanvasFontRes, false)
            alpha = alphaInt
        }
        val ySuffix = yHeroStart + heroLayout.height + 16f * s
        canvas.drawText(data.primaryMetricSuffix, padX, ySuffix + 24f * s, suffixPaint)

        // Animated 7-day bar chart (middle-lower band when present)
        var yAfterChart = ySuffix + 64f * s
        if (data.weeklyBars.isNotEmpty()) {
            val chartTop = h * 0.54f
            val chartHeight = h * 0.16f
            val barMaxVal = data.weeklyBars.maxOf { it.count }.coerceAtLeast(1)
            val gap = 16f * s
            val barCount = data.weeklyBars.size
            val barW = ((contentWidth - gap * (barCount - 1)) / barCount.toFloat()).coerceAtLeast(24f * s)
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInt
                textSize = 20f * s
                textAlign = Paint.Align.CENTER
                typeface = bodyTf
                alpha = alphaInt
            }
            data.weeklyBars.forEachIndexed { idx, bar ->
                val delayStart = 0.14f + idx * (barStaggerSpan / barCount.coerceAtLeast(1))
                val barP = if (config.reducedMotion) 1f else ((progress - delayStart) / 0.34f).coerceIn(0f, 1f)
                val easedBarP = if (quantizedSteps > 0) {
                    val segs = 6
                    ((barP * segs).roundToInt().toFloat() / segs)
                } else {
                    1f - (1f - barP).pow(2.4f)
                }
                val rawH = chartHeight * (bar.count.toFloat() / barMaxVal).coerceIn(0.08f, 1f) * easedBarP
                val bx = padX + idx * (barW + gap)
                val byTop = chartTop + chartHeight - rawH
                barPaint.color = if (bar.isHighlight) primaryInt else secondaryInt
                barPaint.alpha = if (bar.isHighlight) 255 else 155

                if (motionStyle == WrappedMotionStyle.PIXEL_ARCADE_STEP) {
                    canvas.drawRect(bx, byTop, bx + barW, chartTop + chartHeight, barPaint)
                } else {
                    val rad = if (sharpTransitions) 4f * s else 14f * s
                    canvas.drawRoundRect(bx, byTop, bx + barW, chartTop + chartHeight, rad, rad, barPaint)
                }
                canvas.drawText(bar.dayLabel, bx + barW * 0.5f, chartTop + chartHeight + 28f * s, labelPaint)
            }
            yAfterChart = chartTop + chartHeight + 56f * s
        }

        // Headline & contextual lines
        val headlinePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            textSize = 44f * s
            typeface = FontRegistry.getCanvasTypefaceForText(context, data.headline, def.typography.displayCanvasFontRes, true)
            alpha = alphaInt
        }
        val headlineLayout = StaticLayout.Builder
            .obtain(data.headline, 0, data.headline.length, headlinePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        val yHeadline = yAfterChart.coerceAtMost(h - bottomMargin - 210f * s)
        canvas.withTranslation(padX, yHeadline) {
            headlineLayout.draw(this)
        }

        val secPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 27f * s
            typeface = FontRegistry.getCanvasTypefaceForText(context, data.secondaryLine, def.typography.bodyCanvasFontRes, false)
            alpha = alphaInt
        }
        val secLayout = StaticLayout.Builder
            .obtain(data.secondaryLine, 0, data.secondaryLine.length, secPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        val ySec = yHeadline + headlineLayout.height + 12f * s
        canvas.withTranslation(padX, ySec) {
            secLayout.draw(this)
        }

        // Category pills if space allows
        var yChips = ySec + secLayout.height + 16f * s
        if (data.categoryChips.isNotEmpty() && yChips < h - bottomMargin - 90f * s) {
            var cx = padX
            val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = surfaceInt
                alpha = 215
            }
            val chipBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryInt
                style = Paint.Style.STROKE
                strokeWidth = 2f * s
            }
            val chipTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkInt
                textSize = 22f * s
                typeface = statsTf
                alpha = alphaInt
            }
            for (chip in data.categoryChips) {
                val tw = chipTextPaint.measureText(chip)
                val cw = tw + 34f * s
                if (cx + cw > w - padX) break
                val rect = RectF(cx, yChips, cx + cw, yChips + 42f * s)
                val cr = if (sharpTransitions) 6f * s else 21f * s
                canvas.drawRoundRect(rect, cr, cr, chipPaint)
                canvas.drawRoundRect(rect, cr, cr, chipBorder)
                canvas.drawText(chip, cx + 17f * s, yChips + 28f * s, chipTextPaint)
                cx += cw + 12f * s
            }
            yChips += 52f * s
        }

        data.tertiaryLine?.takeIf { it.isNotBlank() && yChips < h - bottomMargin - 50f * s }?.let { tert ->
            val tertPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentTextInt
                textSize = 23f * s
                typeface = FontRegistry.getCanvasTypefaceForText(context, tert, def.typography.bodyCanvasFontRes, false)
                alpha = alphaInt
            }
            canvas.drawText(tert.take(54), padX, yChips + 18f * s, tertPaint)
        }

        // Honest footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 20f * s
            typeface = bodyTf
            alpha = 185
        }
        val footerMsg = if (data.isIllustrative) "${data.footerNote} · Illustrative zero state" else data.footerNote
        canvas.drawText(footerMsg, padX, h - bottomMargin * 0.85f, footerPaint)
    }

    private fun ShareCardRenderData.focusSuffixIsPercent(d: ShareCardRenderData): Boolean =
        d.primaryMetricText.endsWith("%")

    private fun drawThemeMotionComposition(
        canvas: Canvas,
        w: Float,
        h: Float,
        s: Float,
        motionStyle: WrappedMotionStyle,
        t: Float,
        progress: Float,
        motionScale: Float,
        primaryInt: Int,
        secondaryInt: Int,
        heroInt: Int,
        inkInt: Int,
        surfaceInt: Int
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f * s
        }
        val cx = w * 0.78f
        val cy = h * 0.22f

        when (motionStyle) {
            WrappedMotionStyle.SUNSET_ORBIT_EXPAND -> {
                for (i in 0..3) {
                    val pulse = sin((t * 1.7f + i * 0.75f).toDouble()).toFloat() * 14f * s * motionScale
                    val rad = (240f - i * 48f) * s + pulse
                    fillPaint.color = if (i % 2 == 0) heroInt else primaryInt
                    fillPaint.alpha = (180 - i * 25).coerceIn(40, 210)
                    canvas.drawCircle(cx, cy, rad.coerceAtLeast(24f * s), fillPaint)
                }
                fillPaint.color = secondaryInt
                fillPaint.alpha = 55
                canvas.drawCircle(w * 0.16f, h * 0.84f, (125f + sin(t.toDouble()).toFloat() * 10f * motionScale) * s, fillPaint)
            }

            WrappedMotionStyle.ELECTRIC_KINETIC_PULSE -> {
                canvas.withRotation(t * 14f * motionScale, cx, cy) {
                    for (i in 0..5) {
                        strokePaint.color = if (i % 2 == 0) primaryInt else secondaryInt
                        strokePaint.alpha = (200 - i * 26).coerceAtLeast(35)
                        strokePaint.strokeWidth = 6f * s
                        val sz = (90f + i * 38f) * s
                        drawRect(cx - sz, cy - sz * 0.65f, cx + sz, cy + sz * 0.65f, strokePaint)
                    }
                }
                // Kinetic progress bar across top
                fillPaint.color = primaryInt
                fillPaint.alpha = 220
                canvas.drawRect(0f, 0f, w * progress, 12f * s, fillPaint)
            }

            WrappedMotionStyle.EDITORIAL_PAGE_TURN -> {
                // Magazine hairline columns + turning corner fold
                strokePaint.color = inkInt
                strokePaint.alpha = 45
                strokePaint.strokeWidth = 2f * s
                canvas.drawLine(w * 0.068f, h * 0.18f, w * 0.932f, h * 0.18f, strokePaint)
                canvas.drawLine(w * 0.068f, h * 0.86f, w * 0.932f, h * 0.86f, strokePaint)

                val fold = (0.5f + 0.5f * sin(t.toDouble()).toFloat()) * 110f * s * motionScale + 60f * s
                val tri = Path().apply {
                    moveTo(w, 0f)
                    lineTo(w - fold, 0f)
                    lineTo(w, fold)
                    close()
                }
                fillPaint.color = primaryInt
                fillPaint.alpha = 190
                canvas.drawPath(tri, fillPaint)
            }

            WrappedMotionStyle.BRUTAL_STICKER_BOUNCE -> {
                val bounce = abs(sin((t * 2.2f).toDouble())).toFloat() * 24f * s * motionScale
                val stickerX = w * 0.72f
                val stickerY = h * 0.17f - bounce
                canvas.withRotation(-8f + sin(t.toDouble()).toFloat() * 4f * motionScale, stickerX, stickerY) {
                    fillPaint.color = inkInt
                    fillPaint.alpha = 230
                    drawRoundRect(stickerX + 10f * s, stickerY + 10f * s, stickerX + 210f * s, stickerY + 92f * s, 18f * s, 18f * s, fillPaint)
                    fillPaint.color = primaryInt
                    fillPaint.alpha = 255
                    drawRoundRect(stickerX, stickerY, stickerX + 200f * s, stickerY + 82f * s, 18f * s, 18f * s, fillPaint)
                    strokePaint.color = inkInt
                    strokePaint.alpha = 255
                    strokePaint.strokeWidth = 5f * s
                    drawRoundRect(stickerX, stickerY, stickerX + 200f * s, stickerY + 82f * s, 18f * s, 18f * s, strokePaint)
                }
            }

            WrappedMotionStyle.DOT_MATRIX_SCAN -> {
                val step = 34f * s
                fillPaint.color = inkInt
                fillPaint.alpha = 32
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        canvas.drawCircle(x, y, 2.3f * s, fillPaint)
                        x += step
                    }
                    y += step
                }
                // Red optical scanline sweeping vertically
                val scanY = ((t * 0.28f) % 1f) * h
                fillPaint.color = primaryInt
                fillPaint.alpha = 85
                canvas.drawRect(0f, scanY, w, scanY + 6f * s, fillPaint)
            }

            WrappedMotionStyle.MINIMAL_FADE_GROW -> {
                val breath = 1f + 0.06f * sin(t.toDouble()).toFloat() * motionScale
                fillPaint.color = primaryInt
                fillPaint.alpha = 32
                canvas.withScale(breath, breath, cx, cy) {
                    drawCircle(cx, cy, 220f * s, fillPaint)
                }
            }

            WrappedMotionStyle.Y2K_ORBIT_SPARKLE -> {
                strokePaint.color = primaryInt
                strokePaint.alpha = 140
                strokePaint.strokeWidth = 3f * s
                canvas.drawCircle(cx, cy, 155f * s, strokePaint)
                val angle = t * 1.4f * motionScale
                val ox = cx + cos(angle.toDouble()).toFloat() * 155f * s
                val oy = cy + sin(angle.toDouble()).toFloat() * 155f * s
                fillPaint.color = secondaryInt
                fillPaint.alpha = 210
                canvas.drawCircle(ox, oy, 22f * s, fillPaint)
                // 4-point sparkles
                for (k in 0..2) {
                    val sx = w * (0.64f + k * 0.13f)
                    val sy = h * (0.12f + (k % 2) * 0.14f)
                    val spR = (14f + 7f * sin((t * 3f + k).toDouble()).toFloat() * motionScale) * s
                    fillPaint.color = primaryInt
                    fillPaint.alpha = 190
                    val star = Path().apply {
                        moveTo(sx, sy - spR)
                        lineTo(sx + spR * 0.3f, sy - spR * 0.3f)
                        lineTo(sx + spR, sy)
                        lineTo(sx + spR * 0.3f, sy + spR * 0.3f)
                        lineTo(sx, sy + spR)
                        lineTo(sx - spR * 0.3f, sy + spR * 0.3f)
                        lineTo(sx - spR, sy)
                        lineTo(sx - spR * 0.3f, sy - spR * 0.3f)
                        close()
                    }
                    canvas.drawPath(star, fillPaint)
                }
            }

            WrappedMotionStyle.SWISS_GRID_SLIDE -> {
                strokePaint.color = inkInt
                strokePaint.alpha = 28
                strokePaint.strokeWidth = 2f * s
                for (col in 1..3) {
                    val gx = w * (col / 4f)
                    canvas.drawLine(gx, 0f, gx, h, strokePaint)
                }
                for (row in 1..4) {
                    val gy = h * (row / 5f)
                    canvas.drawLine(0f, gy, w, gy, strokePaint)
                }
                fillPaint.color = primaryInt
                fillPaint.alpha = 215
                val barSlide = w * 0.16f * progress
                canvas.drawRect(w * 0.62f + barSlide * 0.2f, h * 0.11f, w * 0.93f, h * 0.135f, fillPaint)
            }

            WrappedMotionStyle.AURORA_RIBBON_WAVE -> {
                val path = Path().apply {
                    moveTo(0f, h * 0.34f)
                    val wave = sin((t * 1.1f).toDouble()).toFloat() * 55f * s * motionScale
                    cubicTo(w * 0.35f, h * 0.18f + wave, w * 0.68f, h * 0.42f - wave, w, h * 0.25f)
                    lineTo(w, 0f)
                    lineTo(0f, 0f)
                    close()
                }
                fillPaint.color = primaryInt
                fillPaint.alpha = 52
                canvas.drawPath(path, fillPaint)
                fillPaint.color = secondaryInt
                fillPaint.alpha = 38
                canvas.drawCircle(w * 0.25f, h * 0.72f, 210f * s, fillPaint)
            }

            WrappedMotionStyle.PIXEL_ARCADE_STEP -> {
                val block = 26f * s
                val stepIndex = ((t * 4f).roundToInt() % 6)
                fillPaint.color = primaryInt
                fillPaint.alpha = 180
                for (bx in 0..5) {
                    val x0 = w * 0.64f + bx * (block + 8f * s)
                    val y0 = h * 0.14f + (if ((bx + stepIndex) % 2 == 0) 0f else block)
                    canvas.drawRect(x0, y0, x0 + block, y0 + block, fillPaint)
                }
            }

            WrappedMotionStyle.CHROME_METALLIC_SHEEN -> {
                val sweepX = ((t * 0.35f) % 1.4f - 0.2f) * w
                fillPaint.color = secondaryInt
                fillPaint.alpha = 38
                val band = Path().apply {
                    moveTo(sweepX, 0f)
                    lineTo(sweepX + 160f * s, 0f)
                    lineTo(sweepX - 80f * s, h)
                    lineTo(sweepX - 240f * s, h)
                    close()
                }
                canvas.drawPath(band, fillPaint)
                strokePaint.color = primaryInt
                strokePaint.alpha = 110
                canvas.drawArc(RectF(cx - 170f * s, cy - 170f * s, cx + 170f * s, cy + 170f * s), t * 35f, 240f, false, strokePaint)
            }

            WrappedMotionStyle.ZEN_WASHI_RIPPLE -> {
                for (rIdx in 0..3) {
                    val phase = ((t * 0.22f + rIdx * 0.25f) % 1f)
                    strokePaint.color = primaryInt
                    strokePaint.alpha = ((1f - phase) * 140).toInt().coerceIn(0, 160)
                    strokePaint.strokeWidth = 3f * s
                    canvas.drawCircle(cx, cy, (40f + phase * 230f) * s, strokePaint)
                }
            }

            WrappedMotionStyle.STREETWEAR_POSTER_SLAM -> {
                fillPaint.color = primaryInt
                fillPaint.alpha = 185
                canvas.withRotation(-14f, cx, cy) {
                    drawRect(w * 0.56f, h * 0.11f, w * 1.1f, h * 0.165f, fillPaint)
                    fillPaint.color = surfaceInt
                    fillPaint.alpha = 180
                    drawRect(w * 0.60f, h * 0.185f, w * 1.1f, h * 0.215f, fillPaint)
                }
            }

            WrappedMotionStyle.FLUID_MORPH_BLOB -> {
                val dx = sin((t * 1.2f).toDouble()).toFloat() * 28f * s * motionScale
                val dy = cos((t * 0.9f).toDouble()).toFloat() * 22f * s * motionScale
                fillPaint.color = primaryInt
                fillPaint.alpha = 72
                canvas.drawOval(RectF(cx - 210f * s + dx, cy - 160f * s + dy, cx + 190f * s - dx, cy + 180f * s - dy), fillPaint)
                fillPaint.color = secondaryInt
                fillPaint.alpha = 52
                canvas.drawCircle(w * 0.22f - dx, h * 0.80f + dy, 170f * s, fillPaint)
            }
        }
    }
}
