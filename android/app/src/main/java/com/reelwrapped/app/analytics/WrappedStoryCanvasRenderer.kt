package com.reelwrapped.app.analytics

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import com.reelwrapped.app.R
import com.reelwrapped.app.ui.theme.FontRegistry
import com.reelwrapped.app.ui.theme.ThemeDefinition
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeMotionProfile
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.WrappedMotionRegistry
import com.reelwrapped.app.ui.theme.WrappedMotionStyle
import com.reelwrapped.app.ui.theme.toHexRgb
import java.text.NumberFormat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Deterministic adaptive Canvas story renderer shared 1:1 between the in-app
 * [com.reelwrapped.app.ui.screens.FullScreenWrappedPlayer] and exported MP4 videos in [WrappedVideoRenderer].
 */
object WrappedStoryCanvasRenderer {

    fun renderSceneFrame(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        snapshot: WrappedSnapshot,
        themeId: ThemeId,
        isDark: Boolean,
        scene: WrappedStoryScene,
        sceneProgress: Float,
        globalTimeSec: Float,
        reducedMotion: Boolean,
        includeCreatorOnFinalCard: Boolean = true
    ) {
        if (width <= 0 || height <= 0) return
        val def = ThemeRegistry.get(themeId)
        val colors = def.resolveColors(isDark)
        val profile = WrappedMotionRegistry.get(themeId)

        val bgInt = (if (def.id == ThemeId.SUNSET_SOCIAL) colors.wrappedBackground else colors.background).toHexRgb().toColorInt()
        val surfaceInt = colors.surface.toHexRgb().toColorInt()
        val heroInt = colors.heroBackground.toHexRgb().toColorInt()
        val primaryInt = (if (def.id == ThemeId.SUNSET_SOCIAL) colors.wrappedAccent else colors.primary).toHexRgb().toColorInt()
        val secondaryInt = colors.secondary.toHexRgb().toColorInt()
        val accentInt = colors.accent.toHexRgb().toColorInt()
        val inkInt = colors.textPrimary.toHexRgb().toColorInt()
        val mutedInt = colors.textSecondary.toHexRgb().toColorInt()
        val borderInt = colors.border.toHexRgb().toColorInt()

        val pRaw = if (reducedMotion) 1f else sceneProgress.coerceIn(0f, 1f)
        val p = if (profile.quantizedSteps > 0 && !reducedMotion) {
            (kotlin.math.floor(pRaw * profile.quantizedSteps) / profile.quantizedSteps.toFloat()).coerceIn(0f, 1f)
        } else {
            pRaw
        }
        val tSec = if (reducedMotion) 1.5f else globalTimeSec

        canvas.drawColor(bgInt)
        drawThemeMotionBackdrop(
            canvas = canvas,
            w = width.toFloat(),
            h = height.toFloat(),
            def = def,
            profile = profile,
            primaryInt = primaryInt,
            secondaryInt = secondaryInt,
            heroInt = heroInt,
            accentInt = accentInt,
            inkInt = inkInt,
            mutedInt = mutedInt,
            sceneIdx = scene.index,
            p = p,
            tSec = tSec
        )

        val padX = width * 0.085f
        val contentW = width - padX * 2f
        val scale = width / 1080f

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryInt
            textSize = 26f * scale
            letterSpacing = 0.08f
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.overlayCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        val displayPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            textSize = 72f * scale
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.displayCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        val statsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            textSize = 156f * scale
            fontFeatureSettings = "tnum"
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.statsCanvasFontRes, Typeface.DEFAULT_BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInt
            textSize = 34f * scale
            typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT)
        }

        val easeEnter = (1f - (1f - (p / 0.35f).coerceIn(0f, 1f)).pow(profile.countEasePower))
        val slideOffsetY = (1f - easeEnter) * 44f * scale

        // Top eyebrow + period chip
        drawFittedSingleLine(
            canvas = canvas,
            text = scene.eyebrow,
            x = padX,
            y = height * 0.145f,
            maxW = contentW,
            paint = labelPaint
        )

        val nf = NumberFormat.getIntegerInstance()

        when (scene.kind) {
            WrappedStorySceneKind.INTRO -> {
                val lines = scene.headline.split("\n")
                lines.forEachIndexed { idx, line ->
                    val stagger = ((p - idx * 0.12f) / 0.32f).coerceIn(0f, 1f)
                    val ly = height * (0.34f + idx * 0.092f) + (1f - stagger) * 38f * scale
                    displayPaint.alpha = (40 + (215 * stagger)).toInt().coerceIn(0, 255)
                    displayPaint.color = if (idx == lines.lastIndex) primaryInt else inkInt
                    drawFittedSingleLine(canvas, line, padX, ly, contentW, displayPaint)
                }
                displayPaint.alpha = 255
                drawPillTag(canvas, snapshot.rangeLabel, padX, height * 0.66f, surfaceInt, borderInt, mutedInt, bodyPaint, scale)
            }

            WrappedStorySceneKind.REEL_COUNT -> {
                val animCount = (snapshot.recap.totalTransitions * easeOutPower((p / 0.65f).coerceIn(0f, 1f), profile.countEasePower)).roundToInt()
                val numText = nf.format(animCount)
                drawFittedSingleLine(canvas, numText, padX, height * 0.43f + slideOffsetY, contentW, statsPaint)
                drawFittedWrapped(canvas, "organic Reels counted", padX, height * 0.50f, contentW, displayPaint.apply { textSize = 52f * scale; color = inkInt }, 2)
                drawFittedWrapped(canvas, scene.subline, padX, height * 0.63f, contentW, bodyPaint, 2)
            }

            WrappedStorySceneKind.SCROLL_TIME -> {
                drawAnimatedClockEmblem(
                    canvas = canvas,
                    cx = width * 0.5f,
                    cy = height * 0.34f,
                    radius = width * 0.14f,
                    primaryInt = primaryInt,
                    inkInt = inkInt,
                    surfaceInt = surfaceInt,
                    progress = p
                )
                drawFittedSingleLine(canvas, scene.headline, padX, height * 0.57f + slideOffsetY, contentW, statsPaint.apply { textSize = 112f * scale })
                drawFittedWrapped(canvas, scene.subline, padX, height * 0.66f, contentW, bodyPaint, 3)
            }

            WrappedStorySceneKind.ACTIVITY_PATTERNS -> {
                drawFittedWrapped(canvas, scene.headline, padX, height * 0.21f, contentW, displayPaint.apply { textSize = 54f * scale }, 2)
                drawActivityBarsCanvas(
                    canvas = canvas,
                    bars = snapshot.activityBars,
                    left = padX,
                    top = height * 0.34f,
                    width = contentW,
                    height = height * 0.32f,
                    primaryInt = primaryInt,
                    secondaryInt = secondaryInt,
                    mutedInt = mutedInt,
                    sharpCorners = profile.sharpTransitions,
                    progress = p,
                    staggerSpan = profile.barStaggerSpan,
                    labelPaint = bodyPaint.apply { textSize = 24f * scale }
                )
                drawFittedWrapped(canvas, snapshot.activityChartSubtitle, padX, height * 0.72f, contentW, bodyPaint.apply { textSize = 30f * scale }, 2)
            }

            WrappedStorySceneKind.PEAK_HOUR -> {
                val hr = snapshot.recap.scrollDna.peakHour24 ?: 21
                drawPeakHourSkyEmblem(
                    canvas = canvas,
                    cx = width * 0.5f,
                    cy = height * 0.34f,
                    radius = width * 0.15f,
                    isDaytime = hr in 6..17,
                    primaryInt = primaryInt,
                    accentInt = accentInt,
                    inkInt = inkInt,
                    tSec = tSec
                )
                drawFittedSingleLine(canvas, scene.headline, padX, height * 0.57f + slideOffsetY, contentW, statsPaint.apply { textSize = 128f * scale })
                drawFittedWrapped(canvas, scene.subline, padX, height * 0.66f, contentW, bodyPaint, 2)
            }

            WrappedStorySceneKind.TOP_CATEGORIES -> {
                drawFittedWrapped(canvas, scene.headline, padX, height * 0.205f, contentW, displayPaint.apply { textSize = 50f * scale }, 2)
                val cats = snapshot.recap.topCategoriesBreakdown.take(5)
                val startY = height * 0.33f
                val rowH = height * 0.088f
                val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderInt; alpha = 115 }
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                val corner = if (profile.sharpTransitions) 4f else 18f * scale
                cats.forEachIndexed { idx, item ->
                    val localT = ((p - idx * 0.08f) / 0.38f).coerceIn(0f, 1f)
                    val eased = easeOutPower(localT, 2.5f)
                    val y = startY + idx * rowH
                    val rowNamePaint = TextPaint(bodyPaint).apply {
                        color = inkInt
                        textSize = 30f * scale
                        typeface = FontRegistry.getCanvasTypeface(context, def.typography.bodyCanvasFontRes, Typeface.DEFAULT_BOLD)
                    }
                    val pctPaint = TextPaint(statsPaint).apply {
                        color = if (idx == 0) primaryInt else inkInt
                        textSize = 30f * scale
                        textAlign = Paint.Align.RIGHT
                    }
                    drawFittedSingleLine(canvas, item.displayLabel, padX, y, contentW * 0.72f, rowNamePaint)
                    canvas.drawText("${item.percentOfClassified}%", padX + contentW, y, pctPaint)

                    val barTop = y + 14f * scale
                    val barH = 22f * scale
                    canvas.drawRoundRect(padX, barTop, padX + contentW, barTop + barH, corner, corner, trackPaint)
                    val fw = (contentW * (item.percentOfClassified / 100f) * eased).coerceAtLeast(if (item.percentOfClassified > 0) 14f * scale else 0f)
                    fillPaint.color = if (idx == 0) primaryInt else secondaryInt
                    canvas.drawRoundRect(padX, barTop, padX + fw, barTop + barH, corner, corner, fillPaint)
                }
                drawFittedWrapped(canvas, scene.subline, padX, height * 0.79f, contentW, bodyPaint.apply { textSize = 26f * scale }, 2)
            }

            WrappedStorySceneKind.SCROLL_DNA -> {
                drawScrollDnaOrbCanvas(
                    canvas = canvas,
                    cx = width * 0.5f,
                    cy = height * 0.34f,
                    radius = width * 0.16f,
                    primaryInt = primaryInt,
                    secondaryInt = secondaryInt,
                    accentInt = accentInt,
                    tSec = tSec,
                    p = p
                )
                drawFittedWrapped(canvas, scene.headline, padX, height * 0.56f + slideOffsetY, contentW, displayPaint.apply { textSize = 54f * scale }, 2)
                drawFittedWrapped(canvas, scene.subline, padX, height * 0.69f, contentW, bodyPaint.apply { textSize = 30f * scale }, 3)
            }

            WrappedStorySceneKind.COMPARISONS -> {
                drawFittedSingleLine(canvas, scene.headline, padX, height * 0.27f + slideOffsetY, contentW, statsPaint.apply { textSize = 86f * scale; color = primaryInt })
                val prevVal = (snapshot.previousPeriodReelsCount ?: 0).coerceAtLeast(0)
                val currVal = snapshot.recap.totalTransitions.coerceAtLeast(0)
                drawComparisonBarsCanvas(
                    canvas = canvas,
                    leftLabel = snapshot.previousPeriodLabel ?: "Previous",
                    leftVal = prevVal,
                    rightLabel = if (snapshot.isInProgress) "Current (in progress)" else snapshot.periodLabel,
                    rightVal = currVal,
                    left = padX,
                    top = height * 0.35f,
                    width = contentW,
                    height = height * 0.26f,
                    primaryInt = primaryInt,
                    mutedInt = mutedInt,
                    inkInt = inkInt,
                    sharp = profile.sharpTransitions,
                    progress = p,
                    labelPaint = bodyPaint.apply { textSize = 28f * scale }
                )
                drawFittedWrapped(canvas, scene.subline, padX, height * 0.69f, contentW, bodyPaint.apply { textSize = 28f * scale }, 3)
            }

            WrappedStorySceneKind.FINAL_CARD, WrappedStorySceneKind.SHARE_OUTRO -> {
                val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = inkInt
                    textSize = 72f * scale
                    typeface = FontRegistry.getCanvasTypeface(context, R.font.bricolage_grotesque_extrabold, Typeface.DEFAULT_BOLD)
                }
                val accentZ = TextPaint(brandPaint).apply { color = primaryInt }
                val wPart = "wrappi"
                val wWidth = brandPaint.measureText(wPart)
                val brandY = height * 0.25f + slideOffsetY
                canvas.drawText(wPart, padX, brandY, brandPaint)
                canvas.drawText("Z.", padX + wWidth, brandY, accentZ)

                drawFittedSingleLine(
                    canvas = canvas,
                    text = "${snapshot.periodLabel} Wrapped · ${snapshot.rangeLabel}",
                    x = padX,
                    y = brandY + 46f * scale,
                    maxW = contentW,
                    paint = bodyPaint.apply { color = mutedInt; textSize = 28f * scale }
                )

                val totalReels = snapshot.recap.totalTransitions
                val countDisplay = nf.format(totalReels)
                drawFittedSingleLine(
                    canvas = canvas,
                    text = countDisplay,
                    x = padX,
                    y = height * 0.44f + slideOffsetY,
                    maxW = contentW,
                    paint = statsPaint.apply { textSize = 152f * scale; color = inkInt }
                )
                drawFittedSingleLine(
                    canvas = canvas,
                    text = if (totalReels > 0) "Reel appearances" else "Reels tracked so far",
                    x = padX,
                    y = height * 0.50f + slideOffsetY,
                    maxW = contentW,
                    paint = displayPaint.apply { textSize = 44f * scale; color = primaryInt }
                )

                val hrs = snapshot.recap.totalDurationMinutes / 60
                val mins = snapshot.recap.totalDurationMinutes % 60
                val timeStr = if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
                var infoY = height * 0.61f + slideOffsetY
                drawFittedSingleLine(
                    canvas = canvas,
                    text = "Estimated scrolling time: $timeStr",
                    x = padX,
                    y = infoY,
                    maxW = contentW,
                    paint = bodyPaint.apply { color = inkInt; textSize = 32f * scale }
                )

                val topCatDisplay = if (snapshot.recap.classifiedAppearancesCount >= 3) {
                    snapshot.recap.topCategoriesBreakdown.firstOrNull()?.displayLabel
                        ?: snapshot.recap.topGenre
                            ?.takeIf { it != "UNKNOWN" }
                            ?.let { com.reelwrapped.app.domain.model.GenreCategory.fromStorageKey(it).displayName }
                } else null

                if (!topCatDisplay.isNullOrBlank()) {
                    infoY += 56f * scale
                    drawFittedSingleLine(
                        canvas = canvas,
                        text = "Top category: $topCatDisplay",
                        x = padX,
                        y = infoY,
                        maxW = contentW,
                        paint = bodyPaint.apply { color = mutedInt; textSize = 30f * scale }
                    )
                }

                if (includeCreatorOnFinalCard && !snapshot.recap.topCreator.isNullOrBlank()) {
                    infoY += 52f * scale
                    drawFittedSingleLine(
                        canvas = canvas,
                        text = "Most watched: @${snapshot.recap.topCreator}",
                        x = padX,
                        y = infoY,
                        maxW = contentW,
                        paint = bodyPaint.apply { color = mutedInt; textSize = 28f * scale }
                    )
                }
            }
        }
    }

    private fun drawThemeMotionBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        def: ThemeDefinition,
        profile: ThemeMotionProfile,
        primaryInt: Int,
        secondaryInt: Int,
        heroInt: Int,
        accentInt: Int,
        inkInt: Int,
        mutedInt: Int,
        sceneIdx: Int,
        p: Float,
        tSec: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val dx = sin(tSec * 1.1f + sceneIdx) * w * 0.04f
        val dy = cos(tSec * 0.9f + sceneIdx) * h * 0.03f
        when (profile.motionStyle) {
            WrappedMotionStyle.SUNSET_ORBIT_EXPAND -> {
                paint.color = heroInt
                paint.alpha = 215
                canvas.drawCircle(w * 0.84f + dx, h * 0.22f + dy, w * (0.48f + 0.05f * p), paint)
                paint.color = accentInt
                paint.alpha = 115
                canvas.drawCircle(w * 0.16f - dx, h * 0.80f - dy, w * 0.34f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 6f
                paint.color = primaryInt
                paint.alpha = 90
                canvas.drawCircle(w * 0.5f, h * 0.5f, w * (0.35f + p * 0.2f), paint)
            }
            WrappedMotionStyle.ELECTRIC_KINETIC_PULSE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 8f
                paint.color = primaryInt
                paint.alpha = 120
                for (i in 1..3) {
                    canvas.drawCircle(w * 0.82f, h * 0.20f, w * (0.14f * i + 0.06f * sin(tSec * 3f + i)), paint)
                }
                paint.style = Paint.Style.FILL
                paint.alpha = 38
                canvas.drawRect(0f, h * 0.72f + dy, w, h * 0.77f + dy, paint)
            }
            WrappedMotionStyle.EDITORIAL_PAGE_TURN -> {
                val splitX = w * (0.12f + 0.08f * sin(p * PI.toFloat()))
                paint.color = primaryInt
                paint.alpha = 40
                canvas.drawRect(0f, 0f, splitX, h, paint)
                paint.color = inkInt
                paint.alpha = 55
                paint.strokeWidth = 3f
                canvas.drawLine(splitX, 0f, splitX, h, paint)
            }
            WrappedMotionStyle.BRUTAL_STICKER_BOUNCE -> {
                paint.color = inkInt
                paint.alpha = 210
                canvas.drawRect(w * 0.70f + dx, h * 0.08f + 12f, w * 0.94f + dx, h * 0.18f + 12f, paint)
                paint.color = secondaryInt
                paint.alpha = 230
                canvas.drawRect(w * 0.68f + dx, h * 0.075f, w * 0.92f + dx, h * 0.175f, paint)
                paint.color = accentInt
                paint.alpha = 150
                canvas.drawCircle(w * 0.14f, h * 0.86f - dy, w * 0.12f, paint)
            }
            WrappedMotionStyle.DOT_MATRIX_SCAN -> {
                paint.color = mutedInt
                paint.alpha = 48
                val step = w * 0.055f
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        canvas.drawCircle(x, y, 2.5f, paint)
                        x += step
                    }
                    y += step
                }
                paint.color = primaryInt
                paint.alpha = 120
                val beamY = (p * h) % h
                canvas.drawRect(0f, beamY, w, beamY + 8f, paint)
            }
            WrappedMotionStyle.Y2K_ORBIT_SPARKLE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                paint.color = primaryInt
                paint.alpha = 110
                canvas.withRotation(tSec * 22f, w * 0.5f, h * 0.35f) {
                    drawOval(RectF(w * 0.12f, h * 0.24f, w * 0.88f, h * 0.46f), paint)
                }
            }
            WrappedMotionStyle.SWISS_GRID_SLIDE -> {
                paint.color = mutedInt
                paint.alpha = 55
                paint.strokeWidth = 2f
                canvas.drawLine(w * 0.28f, 0f, w * 0.28f, h, paint)
                canvas.drawLine(0f, h * 0.17f, w, h * 0.17f, paint)
                paint.color = primaryInt
                paint.alpha = 65
                canvas.drawRect(0f, h * (0.82f - 0.06f * p), w, h * (0.86f - 0.06f * p), paint)
            }
            WrappedMotionStyle.AURORA_RIBBON_WAVE, WrappedMotionStyle.FLUID_MORPH_BLOB -> {
                paint.shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf(primaryInt and 0x55FFFFFF, secondaryInt and 0x44FFFFFF, accentInt and 0x33FFFFFF),
                    null,
                    Shader.TileMode.CLAMP
                )
                val path = Path()
                path.moveTo(0f, h * 0.22f)
                path.cubicTo(w * 0.3f, h * (0.14f + 0.06f * sin(tSec)), w * 0.7f, h * (0.30f - 0.06f * cos(tSec)), w, h * 0.20f)
                path.lineTo(w, 0f)
                path.lineTo(0f, 0f)
                path.close()
                canvas.drawPath(path, paint)
                paint.shader = null
            }
            WrappedMotionStyle.PIXEL_ARCADE_STEP -> {
                val cell = w * 0.065f
                paint.color = primaryInt
                paint.alpha = 42
                for (i in 0..7) {
                    val bx = ((i * 3 + (p * 12).toInt()) % 14) * cell
                    val by = (i * 2) * cell + h * 0.06f
                    canvas.drawRect(bx, by, bx + cell, by + cell, paint)
                }
            }
            WrappedMotionStyle.CHROME_METALLIC_SHEEN -> {
                val sx = -w * 0.3f + p * w * 1.6f
                paint.shader = LinearGradient(
                    sx, 0f, sx + w * 0.35f, h * 0.5f,
                    intArrayOf(0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF),
                    null,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }
            WrappedMotionStyle.ZEN_WASHI_RIPPLE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3.5f
                paint.color = primaryInt
                for (ring in 1..3) {
                    paint.alpha = (110 - ring * 25).coerceAtLeast(20)
                    canvas.drawCircle(w * 0.80f, h * 0.76f, w * (0.14f * ring + p * 0.08f), paint)
                }
            }
            WrappedMotionStyle.STREETWEAR_POSTER_SLAM -> {
                paint.color = primaryInt
                paint.alpha = 48
                canvas.withRotation(-14f, w * 0.5f, h * 0.85f) {
                    drawRect(-w * 0.2f, h * 0.82f, w * 1.2f, h * 0.90f, paint)
                }
            }
            else -> {
                paint.color = primaryInt
                paint.alpha = 32
                canvas.drawCircle(w * 0.78f + dx, h * 0.24f + dy, w * 0.38f, paint)
            }
        }
    }

    private fun drawAnimatedClockEmblem(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        primaryInt: Int,
        inkInt: Int,
        surfaceInt: Int,
        progress: Float
    ) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceInt }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryInt; style = Paint.Style.STROKE; strokeWidth = radius * 0.11f }
        canvas.drawCircle(cx, cy, radius, fill)
        canvas.drawCircle(cx, cy, radius, ring)
        val handPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkInt; strokeWidth = radius * 0.08f; strokeCap = Paint.Cap.ROUND }
        val minAngle = (progress * 2f * PI.toFloat()) - (PI.toFloat() * 0.5f)
        val hrAngle = (progress * 0.6f * PI.toFloat()) - (PI.toFloat() * 0.2f)
        canvas.drawLine(cx, cy, cx + cos(minAngle) * radius * 0.66f, cy + sin(minAngle) * radius * 0.66f, handPaint)
        canvas.drawLine(cx, cy, cx + cos(hrAngle) * radius * 0.44f, cy + sin(hrAngle) * radius * 0.44f, handPaint)
        canvas.drawCircle(cx, cy, radius * 0.09f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryInt })
    }

    private fun drawPeakHourSkyEmblem(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        isDaytime: Boolean,
        primaryInt: Int,
        accentInt: Int,
        inkInt: Int,
        tSec: Float
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (isDaytime) {
            p.color = primaryInt
            p.alpha = 65
            canvas.drawCircle(cx, cy, radius * (1.18f + 0.06f * sin(tSec * 2f)), p)
            p.alpha = 255
            canvas.drawCircle(cx, cy, radius * 0.68f, p)
        } else {
            p.color = accentInt
            canvas.drawCircle(cx, cy, radius * 0.72f, p)
            p.color = inkInt
            canvas.drawCircle(cx + radius * 0.28f, cy - radius * 0.16f, radius * 0.58f, p)
            p.color = primaryInt
            canvas.drawCircle(cx - radius * 0.85f, cy - radius * 0.48f, radius * 0.10f, p)
            canvas.drawCircle(cx + radius * 0.80f, cy + radius * 0.35f, radius * 0.08f, p)
        }
    }

    private fun drawActivityBarsCanvas(
        canvas: Canvas,
        bars: List<Pair<String, Int>>,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        primaryInt: Int,
        secondaryInt: Int,
        mutedInt: Int,
        sharpCorners: Boolean,
        progress: Float,
        staggerSpan: Float,
        labelPaint: TextPaint
    ) {
        if (bars.isEmpty()) return
        val maxVal = bars.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
        val gap = width * 0.025f
        val barW = ((width - gap * (bars.size - 1)) / bars.size.toFloat()).coerceAtLeast(10f)
        val chartH = height - 42f
        val radius = if (sharpCorners) 3f else min(barW * 0.45f, 16f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val lp = TextPaint(labelPaint).apply { textAlign = Paint.Align.CENTER; color = mutedInt }

        bars.forEachIndexed { idx, (label, value) ->
            val st = (idx.toFloat() / bars.size.coerceAtLeast(1)) * staggerSpan
            val bt = ((progress - st) / (1f - staggerSpan).coerceAtLeast(0.2f)).coerceIn(0f, 1f)
            val eased = easeOutPower(bt, 2.4f)
            val hFrac = if (value == 0) 0.06f else ((value.toFloat() / maxVal) * eased).coerceAtLeast(0.08f)
            val bh = chartH * hFrac
            val x = left + idx * (barW + gap)
            barPaint.color = if (value == maxVal && value > 0) primaryInt else secondaryInt
            barPaint.alpha = if (value == maxVal && value > 0) 255 else 130
            canvas.drawRoundRect(x, top + chartH - bh, x + barW, top + chartH, radius, radius, barPaint)
            canvas.drawText(label, x + barW * 0.5f, top + height - 6f, lp)
        }
    }

    private fun drawScrollDnaOrbCanvas(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        primaryInt: Int,
        secondaryInt: Int,
        accentInt: Int,
        tSec: Float,
        p: Float
    ) {
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = radius * 0.08f }
        ring.color = primaryInt
        ring.alpha = 90
        canvas.drawCircle(cx, cy, radius * (0.85f + 0.1f * p), ring)
        ring.color = secondaryInt
        ring.alpha = 150
        canvas.drawCircle(cx, cy, radius * 0.58f, ring)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 4) {
            val a = tSec * 1.4f + i * (PI.toFloat() * 0.5f)
            dot.color = if (i % 2 == 0) primaryInt else accentInt
            canvas.drawCircle(cx + cos(a) * radius * 0.85f, cy + sin(a) * radius * 0.85f, radius * 0.12f, dot)
        }
    }

    private fun drawComparisonBarsCanvas(
        canvas: Canvas,
        leftLabel: String,
        leftVal: Int,
        rightLabel: String,
        rightVal: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        primaryInt: Int,
        mutedInt: Int,
        inkInt: Int,
        sharp: Boolean,
        progress: Float,
        labelPaint: TextPaint
    ) {
        val maxV = maxOf(leftVal, rightVal, 1)
        val eased = easeOutPower((progress / 0.55f).coerceIn(0f, 1f), 2.5f)
        val rowH = height * 0.44f
        val barH = rowH * 0.42f
        val r = if (sharp) 4f else barH * 0.48f
        val pPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        listOf(
            Triple(leftLabel, leftVal, mutedInt),
            Triple(rightLabel, rightVal, primaryInt)
        ).forEachIndexed { idx, (lbl, v, col) ->
            val y = top + idx * (rowH + 12f)
            drawFittedSingleLine(canvas, "$lbl ($v)", left, y + 26f, width, TextPaint(labelPaint).apply { color = inkInt })
            pPaint.color = mutedInt
            pPaint.alpha = 50
            canvas.drawRoundRect(left, y + 38f, left + width, y + 38f + barH, r, r, pPaint)
            pPaint.color = col
            pPaint.alpha = 255
            val bw = (width * (v.toFloat() / maxV) * eased).coerceAtLeast(if (v > 0) 14f else 0f)
            canvas.drawRoundRect(left, y + 38f, left + bw, y + 38f + barH, r, r, pPaint)
        }
    }

    private fun drawPillTag(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        surfaceInt: Int,
        borderInt: Int,
        textInt: Int,
        bodyPaint: TextPaint,
        scale: Float
    ) {
        val p = TextPaint(bodyPaint).apply { color = textInt; textSize = 26f * scale }
        val tw = p.measureText(text)
        val rect = RectF(x, y - 34f * scale, x + tw + 44f * scale, y + 18f * scale)
        canvas.drawRoundRect(rect, 26f * scale, 26f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceInt })
        canvas.drawRoundRect(rect, 26f * scale, 26f * scale, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderInt; style = Paint.Style.STROKE; strokeWidth = 2.5f * scale
        })
        canvas.drawText(text, x + 22f * scale, y, p)
    }

    private fun drawFittedSingleLine(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxW: Float,
        paint: TextPaint
    ) {
        val clean = TextUtils.ellipsize(text, paint, maxW.coerceAtLeast(24f), TextUtils.TruncateAt.END).toString()
        canvas.drawText(clean, x, y, paint)
    }

    private fun drawFittedWrapped(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxW: Float,
        paint: TextPaint,
        maxLines: Int
    ) {
        val layout = android.text.StaticLayout.Builder
            .obtain(text, 0, text.length, paint, maxW.toInt().coerceAtLeast(20))
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(x, y - paint.textSize)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun easeOutPower(t: Float, power: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(power)
}
