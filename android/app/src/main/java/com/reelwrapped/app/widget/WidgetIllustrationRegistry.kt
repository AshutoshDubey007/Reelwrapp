package com.reelwrapped.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.core.graphics.createBitmap
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import com.reelwrapped.app.ui.theme.HeroStyle
import com.reelwrapped.app.ui.theme.ThemeDefinition
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.toHexRgb
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Generates and caches bespoke theme-styled vector illustrations for WrappiZ widgets.
 * Supports 17 domain subjects across all 14 visual themes and dynamically adapts
 * to real verified statistics without fabricating categories or extracting screenshots.
 */
object WidgetIllustrationRegistry {

    private val bitmapCache = LruCache<String, Bitmap>(28)

    fun resolveSubject(
        config: WidgetConfig,
        stats: WidgetStatsSnapshot
    ): WidgetIllustrationSubject? {
        return when (config.illustrationMode) {
            WidgetIllustrationMode.NONE -> null
            WidgetIllustrationMode.WRAPPIZ_BRAND -> WidgetIllustrationSubject.WRAPPIZ_PLAY
            WidgetIllustrationMode.MINIMAL_ICON -> WidgetIllustrationSubject.NEUTRAL_ABSTRACT
            WidgetIllustrationMode.THEME_SPECIFIC -> when (config.widgetType) {
                WrappizWidgetType.AD_EXPOSURE -> WidgetIllustrationSubject.AD_MEGAPHONE
                WrappizWidgetType.WEEKLY_ACTIVITY -> WidgetIllustrationSubject.CALENDAR_WEEK
                WrappizWidgetType.MONTHLY_WRAPPED -> WidgetIllustrationSubject.WRAPPED_CARDS
                WrappizWidgetType.DAILY_SCROLL_TIME -> WidgetIllustrationSubject.SCROLL_TIME_STOPWATCH
                WrappizWidgetType.DAILY_OVERVIEW, WrappizWidgetType.QUICK_INSIGHTS -> WidgetIllustrationSubject.DAILY_OVERVIEW_ACTIVITY
                WrappizWidgetType.DAILY_STREAK -> WidgetIllustrationSubject.STREAK_FLAME
                else -> WidgetIllustrationSubject.DAILY_COUNTER_PHONE
            }
            WidgetIllustrationMode.AUTO_FROM_STATS -> {
                if (config.privacyMode) return WidgetIllustrationSubject.NEUTRAL_ABSTRACT
                when (config.widgetType) {
                    WrappizWidgetType.AD_EXPOSURE -> WidgetIllustrationSubject.AD_MEGAPHONE
                    WrappizWidgetType.DAILY_SCROLL_TIME -> {
                        val hr = stats.peakHour24
                        when {
                            hr != null && (hr >= 21 || hr <= 5) -> WidgetIllustrationSubject.PEAK_MOON
                            hr != null && hr in 6..18 -> WidgetIllustrationSubject.PEAK_SUN
                            else -> WidgetIllustrationSubject.SCROLL_TIME_STOPWATCH
                        }
                    }
                    WrappizWidgetType.WEEKLY_ACTIVITY -> WidgetIllustrationSubject.CALENDAR_WEEK
                    WrappizWidgetType.MONTHLY_WRAPPED -> WidgetIllustrationSubject.WRAPPED_CARDS
                    WrappizWidgetType.SCROLL_DNA -> categoryToSubject(stats.topCategoryKey)
                    WrappizWidgetType.DAILY_OVERVIEW, WrappizWidgetType.QUICK_INSIGHTS -> WidgetIllustrationSubject.DAILY_OVERVIEW_ACTIVITY
                    WrappizWidgetType.MINIMAL_COUNTER -> WidgetIllustrationSubject.WRAPPIZ_PLAY
                    WrappizWidgetType.DAILY_STREAK -> WidgetIllustrationSubject.STREAK_FLAME
                    WrappizWidgetType.DAILY_COUNTER -> {
                        // Prefer verified category when present; otherwise crisp phone + play emblem
                        val catSub = categoryToSubjectOrNull(stats.topCategoryKey)
                        catSub ?: WidgetIllustrationSubject.DAILY_COUNTER_PHONE
                    }
                }
            }
        }
    }

    fun categoryToSubject(categoryKey: String?): WidgetIllustrationSubject =
        categoryToSubjectOrNull(categoryKey) ?: WidgetIllustrationSubject.NEUTRAL_ABSTRACT

    private fun categoryToSubjectOrNull(categoryKey: String?): WidgetIllustrationSubject? {
        return when (categoryKey?.trim()?.uppercase()) {
            "COMEDY", "MEMES" -> WidgetIllustrationSubject.CAT_COMEDY
            "FASHION", "LIFESTYLE" -> WidgetIllustrationSubject.CAT_FASHION
            "FITNESS" -> WidgetIllustrationSubject.CAT_FITNESS
            "GAMING" -> WidgetIllustrationSubject.CAT_GAMING
            "TECHNOLOGY", "ARTIFICIAL_INTELLIGENCE", "PROGRAMMING" -> WidgetIllustrationSubject.CAT_TECHNOLOGY
            "MUSIC", "DANCE" -> WidgetIllustrationSubject.CAT_MUSIC
            "FOOD" -> WidgetIllustrationSubject.CAT_FOOD
            "TRAVEL" -> WidgetIllustrationSubject.CAT_TRAVEL
            "SPORTS", "CRICKET", "FOOTBALL" -> WidgetIllustrationSubject.CAT_SPORTS
            null, "", "UNKNOWN", "OTHER" -> null
            else -> WidgetIllustrationSubject.NEUTRAL_ABSTRACT
        }
    }

    fun getOrRenderIllustrationBitmap(
        subject: WidgetIllustrationSubject,
        themeId: ThemeId,
        accentHexOverride: String? = null,
        widthPx: Int = 220,
        heightPx: Int = 160
    ): Bitmap {
        val def = ThemeRegistry.get(themeId)
        val cacheKey = "${subject.name}|${def.id.storageKey}|${accentHexOverride.orEmpty()}|${widthPx}x$heightPx"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        val bmp = createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderSubjectOnCanvas(
            canvas = canvas,
            subject = subject,
            def = def,
            accentHexOverride = accentHexOverride,
            width = widthPx.toFloat(),
            height = heightPx.toFloat()
        )
        bitmapCache.put(cacheKey, bmp)
        return bmp
    }

    fun renderSubjectOnCanvas(
        canvas: Canvas,
        subject: WidgetIllustrationSubject,
        def: ThemeDefinition,
        accentHexOverride: String? = null,
        width: Float,
        height: Float
    ) {
        val c = def.resolveColors(def.signatureIsDark)
        val primaryInt = runCatching {
            accentHexOverride?.takeIf { it.startsWith("#") }?.toColorInt()
        }.getOrNull() ?: c.primary.toHexRgb().toColorInt()
        val secondaryInt = c.heroBackground.toHexRgb().toColorInt()
        val softAccentInt = c.secondary.toHexRgb().toColorInt()
        val inkInt = c.textPrimary.toHexRgb().toColorInt()
        val surfaceInt = c.surface.toHexRgb().toColorInt()

        val minDim = min(width, height)
        val cx = width * 0.54f
        val cy = height * 0.52f
        val r = minDim * 0.36f

        val bgFill = Paint(Paint.ANTI_ALIAS_FLAG)
        val fgStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkInt
            style = Paint.Style.STROKE
            strokeCap = if (def.id == ThemeId.PIXEL_ARCADE || def.id == ThemeId.SWISS_TYPOGRAPHY) Paint.Cap.SQUARE else Paint.Cap.ROUND
            strokeJoin = if (def.id == ThemeId.NEO_BRUTALISM || def.id == ThemeId.PIXEL_ARCADE) Paint.Join.MITER else Paint.Join.ROUND
            strokeWidth = when (def.id) {
                ThemeId.NEO_BRUTALISM, ThemeId.URBAN_STREETWEAR -> minDim * 0.042f
                ThemeId.JAPANESE_ZEN, ThemeId.SOFT_MINIMALISM -> minDim * 0.022f
                else -> minDim * 0.032f
            }
        }
        val fgFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryInt
            style = Paint.Style.FILL
        }

        // Theme-specific backdrop signature (makes every theme visually distinct)
        when (def.id) {
            ThemeId.SUNSET_SOCIAL -> {
                bgFill.color = secondaryInt
                canvas.drawCircle(cx + r * 0.25f, cy - r * 0.12f, r * 1.15f, bgFill)
                bgFill.color = softAccentInt
                canvas.drawCircle(cx - r * 0.15f, cy + r * 0.25f, r * 0.72f, bgFill)
            }
            ThemeId.ELECTRIC_LIME -> {
                fgFill.alpha = 42
                canvas.withRotation(-14f, cx, cy) {
                    drawRect(cx - r * 1.25f, cy - r * 0.85f, cx + r * 1.25f, cy + r * 0.85f, fgFill)
                }
                fgFill.alpha = 255
            }
            ThemeId.RETRO_EDITORIAL -> {
                bgFill.color = softAccentInt
                bgFill.alpha = 110
                canvas.drawCircle(cx, cy, r * 1.05f, bgFill)
                val rule = Paint(fgStroke).apply { strokeWidth = 2f; alpha = 90 }
                canvas.drawLine(width * 0.08f, height * 0.88f, width * 0.92f, height * 0.88f, rule)
            }
            ThemeId.NEO_BRUTALISM -> {
                val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkInt }
                canvas.drawRoundRect(cx - r * 1.02f + 7f, cy - r * 0.9f + 7f, cx + r * 1.02f + 7f, cy + r * 0.9f + 7f, 16f, 16f, shadow)
                bgFill.color = surfaceInt
                canvas.drawRoundRect(cx - r * 1.02f, cy - r * 0.9f, cx + r * 1.02f, cy + r * 0.9f, 16f, 16f, bgFill)
                canvas.drawRoundRect(cx - r * 1.02f, cy - r * 0.9f, cx + r * 1.02f, cy + r * 0.9f, 16f, 16f, fgStroke)
            }
            ThemeId.NOTHING_OS -> {
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkInt; alpha = 55 }
                var y = height * 0.14f
                while (y < height * 0.92f) {
                    var x = width * 0.12f
                    while (x < width * 0.94f) {
                        canvas.drawCircle(x, y, 2f, dot)
                        x += 14f
                    }
                    y += 14f
                }
            }
            ThemeId.PIXEL_ARCADE -> {
                bgFill.color = secondaryInt
                val cell = minDim * 0.09f
                for (row in 0..4) {
                    for (col in 0..5) {
                        if ((row + col) % 2 == 0) {
                            canvas.drawRect(cx - r * 0.9f + col * cell, cy - r * 0.8f + row * cell, cx - r * 0.9f + (col + 0.85f) * cell, cy - r * 0.8f + (row + 0.85f) * cell, bgFill)
                        }
                    }
                }
            }
            ThemeId.JAPANESE_ZEN -> {
                val ripple = Paint(fgStroke).apply { strokeWidth = 2.2f; color = primaryInt; alpha = 125 }
                canvas.drawCircle(cx, cy, r * 1.15f, ripple)
                canvas.drawCircle(cx, cy, r * 0.85f, ripple)
            }
            ThemeId.LIQUID_CHROME -> {
                bgFill.shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, intArrayOf(secondaryInt, surfaceInt, softAccentInt), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(cx, cy, r * 1.05f, bgFill)
                bgFill.shader = null
            }
            ThemeId.AURORA_GLASS, ThemeId.FLUID_GRADIENT -> {
                bgFill.color = softAccentInt
                bgFill.alpha = 90
                canvas.drawOval(RectF(cx - r * 1.25f, cy - r * 0.8f, cx + r * 1.15f, cy + r * 0.95f), bgFill)
            }
            ThemeId.Y2K_DIGITAL_POP -> {
                val orbit = Paint(fgStroke).apply { strokeWidth = 2.5f; color = primaryInt }
                canvas.drawCircle(cx, cy, r * 1.08f, orbit)
                canvas.drawCircle(cx + r * 0.95f, cy - r * 0.55f, r * 0.16f, fgFill)
            }
            ThemeId.SWISS_TYPOGRAPHY -> {
                val grid = Paint(fgStroke).apply { strokeWidth = 1.8f; alpha = 60 }
                canvas.drawLine(cx - r * 1.2f, cy, cx + r * 1.2f, cy, grid)
                canvas.drawLine(cx, cy - r * 1.1f, cx, cy + r * 1.1f, grid)
            }
            ThemeId.URBAN_STREETWEAR -> {
                fgFill.alpha = 65
                canvas.withRotation(-18f, cx, cy) {
                    drawRect(cx - r * 1.3f, cy - r * 0.25f, cx + r * 1.3f, cy + r * 0.25f, fgFill)
                }
                fgFill.alpha = 255
            }
            ThemeId.SOFT_MINIMALISM -> {
                bgFill.color = secondaryInt
                bgFill.alpha = 135
                canvas.drawCircle(cx, cy, r * 1.02f, bgFill)
            }
        }

        // Foreground Domain Illustration Geometry
        when (subject) {
            WidgetIllustrationSubject.DAILY_COUNTER_PHONE, WidgetIllustrationSubject.DAILY_OVERVIEW_ACTIVITY -> {
                val ph = RectF(cx - r * 0.58f, cy - r * 0.92f, cx + r * 0.58f, cy + r * 0.92f)
                bgFill.color = surfaceInt
                canvas.drawRoundRect(ph, r * 0.2f, r * 0.2f, bgFill)
                canvas.drawRoundRect(ph, r * 0.2f, r * 0.2f, fgStroke)
                val tri = Path().apply {
                    moveTo(cx - r * 0.16f, cy - r * 0.24f)
                    lineTo(cx + r * 0.28f, cy)
                    lineTo(cx - r * 0.16f, cy + r * 0.24f)
                    close()
                }
                canvas.drawPath(tri, fgFill)
                if (subject == WidgetIllustrationSubject.DAILY_OVERVIEW_ACTIVITY) {
                    canvas.drawRect(cx - r * 0.95f, cy + r * 0.35f, cx - r * 0.72f, cy + r * 0.9f, fgFill)
                    canvas.drawRect(cx - r * 1.25f, cy + r * 0.58f, cx - r * 1.02f, cy + r * 0.9f, fgFill)
                }
            }

            WidgetIllustrationSubject.SCROLL_TIME_STOPWATCH -> {
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.78f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawCircle(cx, cy + r * 0.08f, r * 0.78f, fgStroke)
                canvas.drawLine(cx - r * 0.22f, cy - r * 0.85f, cx + r * 0.22f, cy - r * 0.85f, fgStroke)
                canvas.drawLine(cx, cy + r * 0.08f, cx, cy - r * 0.38f, fgStroke)
                canvas.drawLine(cx, cy + r * 0.08f, cx + r * 0.36f, cy + r * 0.22f, Paint(fgStroke).apply { color = primaryInt })
            }

            WidgetIllustrationSubject.WEEKLY_CHART -> {
                val hs = floatArrayOf(0.45f, 0.78f, 0.55f, 1.0f, 0.68f)
                val bw = r * 0.28f
                val gap = r * 0.12f
                val startX = cx - (hs.size * (bw + gap) - gap) * 0.5f
                val bottomY = cy + r * 0.78f
                hs.forEachIndexed { idx, frac ->
                    val left = startX + idx * (bw + gap)
                    val top = bottomY - (r * 1.35f * frac)
                    val p = Paint(fgFill).apply { alpha = if (idx == 3) 255 else 155 }
                    canvas.drawRoundRect(left, top, left + bw, bottomY, 6f, 6f, p)
                }
            }

            WidgetIllustrationSubject.MONTHLY_WRAPPED_GIFT -> {
                val box = RectF(cx - r * 0.72f, cy - r * 0.42f, cx + r * 0.72f, cy + r * 0.82f)
                canvas.drawRoundRect(box, 12f, 12f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawRoundRect(box, 12f, 12f, fgStroke)
                canvas.drawRect(cx - r * 0.12f, cy - r * 0.42f, cx + r * 0.12f, cy + r * 0.82f, fgFill)
                canvas.drawRect(cx - r * 0.72f, cy - r * 0.12f, cx + r * 0.72f, cy + r * 0.12f, fgFill)
                canvas.drawCircle(cx - r * 0.22f, cy - r * 0.58f, r * 0.18f, fgStroke)
                canvas.drawCircle(cx + r * 0.22f, cy - r * 0.58f, r * 0.18f, fgStroke)
            }

            WidgetIllustrationSubject.PEAK_SUN -> {
                canvas.drawCircle(cx, cy, r * 0.52f, fgFill)
                for (i in 0 until 8) {
                    val ang = i * (Math.PI / 4.0)
                    val x1 = cx + cos(ang).toFloat() * r * 0.68f
                    val y1 = cy + sin(ang).toFloat() * r * 0.68f
                    val x2 = cx + cos(ang).toFloat() * r * 0.94f
                    val y2 = cy + sin(ang).toFloat() * r * 0.94f
                    canvas.drawLine(x1, y1, x2, y2, fgStroke)
                }
            }

            WidgetIllustrationSubject.PEAK_MOON -> {
                val moon = Path().apply {
                    addCircle(cx, cy, r * 0.76f, Path.Direction.CW)
                }
                canvas.drawPath(moon, fgFill)
                canvas.drawCircle(cx + r * 0.34f, cy - r * 0.22f, r * 0.62f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawCircle(cx - r * 0.78f, cy - r * 0.58f, r * 0.1f, fgStroke)
            }

            WidgetIllustrationSubject.CAT_COMEDY -> {
                canvas.drawCircle(cx, cy, r * 0.76f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawCircle(cx, cy, r * 0.76f, fgStroke)
                canvas.drawLine(cx - r * 0.34f, cy - r * 0.18f, cx - r * 0.12f, cy - r * 0.18f, fgStroke)
                canvas.drawLine(cx + r * 0.12f, cy - r * 0.18f, cx + r * 0.34f, cy - r * 0.18f, fgStroke)
                canvas.drawArc(RectF(cx - r * 0.4f, cy - r * 0.05f, cx + r * 0.4f, cy + r * 0.48f), 0f, 180f, true, fgFill)
            }

            WidgetIllustrationSubject.CAT_FITNESS -> {
                canvas.drawRect(cx - r * 0.95f, cy - r * 0.46f, cx - r * 0.62f, cy + r * 0.46f, fgFill)
                canvas.drawRect(cx + r * 0.62f, cy - r * 0.46f, cx + r * 0.95f, cy + r * 0.46f, fgFill)
                canvas.drawLine(cx - r * 0.62f, cy, cx + r * 0.62f, cy, fgStroke)
                canvas.drawRect(cx - r * 0.95f, cy - r * 0.46f, cx - r * 0.62f, cy + r * 0.46f, fgStroke)
                canvas.drawRect(cx + r * 0.62f, cy - r * 0.46f, cx + r * 0.95f, cy + r * 0.46f, fgStroke)
            }

            WidgetIllustrationSubject.CAT_GAMING -> {
                val body = RectF(cx - r * 0.92f, cy - r * 0.44f, cx + r * 0.92f, cy + r * 0.44f)
                canvas.drawRoundRect(body, r * 0.42f, r * 0.42f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawRoundRect(body, r * 0.42f, r * 0.42f, fgStroke)
                canvas.drawLine(cx - r * 0.48f, cy - r * 0.18f, cx - r * 0.48f, cy + r * 0.18f, fgStroke)
                canvas.drawLine(cx - r * 0.66f, cy, cx - r * 0.30f, cy, fgStroke)
                canvas.drawCircle(cx + r * 0.38f, cy - r * 0.12f, r * 0.10f, fgFill)
                canvas.drawCircle(cx + r * 0.56f, cy + r * 0.10f, r * 0.10f, fgFill)
            }

            WidgetIllustrationSubject.CAT_FASHION -> {
                // Stylized sneaker silhouette
                val shoe = Path().apply {
                    moveTo(cx - r * 0.9f, cy + r * 0.48f)
                    lineTo(cx + r * 0.9f, cy + r * 0.48f)
                    lineTo(cx + r * 0.82f, cy + r * 0.12f)
                    lineTo(cx + r * 0.15f, cy - r * 0.05f)
                    lineTo(cx - r * 0.25f, cy - r * 0.48f)
                    lineTo(cx - r * 0.82f, cy - r * 0.28f)
                    close()
                }
                canvas.drawPath(shoe, fgFill)
                canvas.drawPath(shoe, fgStroke)
            }

            WidgetIllustrationSubject.CAT_TECHNOLOGY -> {
                val chip = RectF(cx - r * 0.54f, cy - r * 0.54f, cx + r * 0.54f, cy + r * 0.54f)
                canvas.drawRoundRect(chip, 10f, 10f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawRoundRect(chip, 10f, 10f, fgStroke)
                canvas.drawRect(cx - r * 0.24f, cy - r * 0.24f, cx + r * 0.24f, cy + r * 0.24f, fgFill)
                for (k in -1..1) {
                    val o = k * r * 0.28f
                    canvas.drawLine(cx + o, cy - r * 0.54f, cx + o, cy - r * 0.82f, fgStroke)
                    canvas.drawLine(cx + o, cy + r * 0.54f, cx + o, cy + r * 0.82f, fgStroke)
                }
            }

            WidgetIllustrationSubject.CAT_MUSIC -> {
                canvas.drawArc(RectF(cx - r * 0.72f, cy - r * 0.72f, cx + r * 0.72f, cy + r * 0.58f), 180f, 180f, false, fgStroke)
                canvas.drawRoundRect(cx - r * 0.86f, cy - r * 0.05f, cx - r * 0.52f, cy + r * 0.62f, 10f, 10f, fgFill)
                canvas.drawRoundRect(cx + r * 0.52f, cy - r * 0.05f, cx + r * 0.86f, cy + r * 0.62f, 10f, 10f, fgFill)
            }

            WidgetIllustrationSubject.CAT_FOOD -> {
                canvas.drawArc(RectF(cx - r * 0.76f, cy - r * 0.1f, cx + r * 0.76f, cy + r * 0.85f), 0f, 180f, true, fgFill)
                canvas.drawArc(RectF(cx - r * 0.76f, cy - r * 0.1f, cx + r * 0.76f, cy + r * 0.85f), 0f, 180f, true, fgStroke)
                canvas.drawLine(cx - r * 0.25f, cy - r * 0.65f, cx - r * 0.10f, cy - r * 0.15f, fgStroke)
                canvas.drawLine(cx + r * 0.22f, cy - r * 0.65f, cx + r * 0.05f, cy - r * 0.15f, fgStroke)
            }

            WidgetIllustrationSubject.CAT_TRAVEL -> {
                val bag = RectF(cx - r * 0.68f, cy - r * 0.36f, cx + r * 0.68f, cy + r * 0.72f)
                canvas.drawRoundRect(bag, 14f, 14f, fgFill)
                canvas.drawRoundRect(bag, 14f, 14f, fgStroke)
                canvas.drawArc(RectF(cx - r * 0.28f, cy - r * 0.76f, cx + r * 0.28f, cy - r * 0.20f), 180f, 180f, false, fgStroke)
            }

            WidgetIllustrationSubject.CAT_SPORTS -> {
                canvas.drawCircle(cx, cy, r * 0.72f, fgFill)
                canvas.drawCircle(cx, cy, r * 0.72f, fgStroke)
                val seam = Paint(fgStroke).apply {
                    color = surfaceInt
                    pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
                }
                canvas.drawArc(RectF(cx - r * 0.45f, cy - r * 0.55f, cx + r * 0.45f, cy + r * 0.55f), -60f, 120f, false, seam)
            }

            WidgetIllustrationSubject.AD_MEGAPHONE -> {
                val horn = Path().apply {
                    moveTo(cx - r * 0.76f, cy - r * 0.12f)
                    lineTo(cx + r * 0.62f, cy - r * 0.68f)
                    lineTo(cx + r * 0.62f, cy + r * 0.48f)
                    lineTo(cx - r * 0.76f, cy + r * 0.12f)
                    close()
                }
                canvas.drawPath(horn, fgFill)
                canvas.drawPath(horn, fgStroke)
                canvas.drawLine(cx - r * 0.46f, cy + r * 0.15f, cx - r * 0.35f, cy + r * 0.68f, fgStroke)
            }

            WidgetIllustrationSubject.STREAK_FLAME -> {
                // Restrained cartoon flame with warm inner tongue
                val outerFlame = Path().apply {
                    moveTo(cx, cy - r * 0.92f)
                    cubicTo(cx + r * 0.56f, cy - r * 0.42f, cx + r * 0.78f, cy + r * 0.28f, cx + r * 0.44f, cy + r * 0.68f)
                    cubicTo(cx + r * 0.18f, cy + r * 0.92f, cx - r * 0.22f, cy + r * 0.92f, cx - r * 0.48f, cy + r * 0.66f)
                    cubicTo(cx - r * 0.80f, cy + r * 0.28f, cx - r * 0.48f, cy - r * 0.28f, cx - r * 0.18f, cy - r * 0.52f)
                    cubicTo(cx - r * 0.10f, cy - r * 0.72f, cx - r * 0.05f, cy - r * 0.86f, cx, cy - r * 0.92f)
                    close()
                }
                canvas.drawPath(outerFlame, fgFill)
                canvas.drawPath(outerFlame, fgStroke)
                val innerFlame = Path().apply {
                    moveTo(cx, cy - r * 0.28f)
                    cubicTo(cx + r * 0.30f, cy + r * 0.04f, cx + r * 0.32f, cy + r * 0.56f, cx, cy + r * 0.68f)
                    cubicTo(cx - r * 0.32f, cy + r * 0.56f, cx - r * 0.28f, cy + r * 0.06f, cx, cy - r * 0.28f)
                    close()
                }
                canvas.drawPath(innerFlame, Paint(bgFill).apply { color = surfaceInt })
            }

            WidgetIllustrationSubject.WRAPPED_CARDS -> {
                // Stacked comic-style Wrapped story cards
                canvas.withRotation(-10f, cx - r * 0.15f, cy + r * 0.05f) {
                    val back = RectF(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.24f, cy + r * 0.62f)
                    drawRoundRect(back, 12f, 12f, Paint(bgFill).apply { color = surfaceInt })
                    drawRoundRect(back, 12f, 12f, fgStroke)
                }
                canvas.withRotation(7f, cx + r * 0.15f, cy) {
                    val front = RectF(cx - r * 0.32f, cy - r * 0.56f, cx + r * 0.64f, cy + r * 0.72f)
                    drawRoundRect(front, 12f, 12f, fgFill)
                    drawRoundRect(front, 12f, 12f, fgStroke)
                    drawCircle(cx + r * 0.16f, cy - r * 0.06f, r * 0.14f, Paint(bgFill).apply { color = surfaceInt })
                }
            }

            WidgetIllustrationSubject.CALENDAR_WEEK -> {
                // Restrained cartoon calendar card
                val card = RectF(cx - r * 0.76f, cy - r * 0.54f, cx + r * 0.76f, cy + r * 0.76f)
                canvas.drawRoundRect(card, 14f, 14f, Paint(bgFill).apply { color = surfaceInt })
                canvas.drawRoundRect(card, 14f, 14f, fgStroke)
                val header = RectF(cx - r * 0.76f, cy - r * 0.54f, cx + r * 0.76f, cy - r * 0.16f)
                canvas.drawRoundRect(header, 12f, 12f, fgFill)
                canvas.drawLine(cx - r * 0.38f, cy - r * 0.72f, cx - r * 0.38f, cy - r * 0.42f, fgStroke)
                canvas.drawLine(cx + r * 0.38f, cy - r * 0.72f, cx + r * 0.38f, cy - r * 0.42f, fgStroke)
                for (row in 0..1) {
                    for (col in 0..2) {
                        val px = cx - r * 0.40f + col * r * 0.40f
                        val py = cy + r * 0.14f + row * r * 0.34f
                        canvas.drawCircle(px, py, r * 0.09f, if (row == 1 && col == 2) fgFill else fgStroke)
                    }
                }
            }

            WidgetIllustrationSubject.WRAPPIZ_PLAY, WidgetIllustrationSubject.NEUTRAL_ABSTRACT -> {
                canvas.drawCircle(cx, cy, r * 0.72f, fgStroke)
                val play = Path().apply {
                    moveTo(cx - r * 0.20f, cy - r * 0.30f)
                    lineTo(cx + r * 0.34f, cy)
                    lineTo(cx - r * 0.20f, cy + r * 0.30f)
                    close()
                }
                canvas.drawPath(play, fgFill)
            }
        }
    }
}
