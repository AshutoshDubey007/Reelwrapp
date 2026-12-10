package com.reelwrapped.app.ui.theme

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.data.local.DailyStatEntity
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Official WrappiZ brand wordmark:
 * Bricolage Grotesque ExtraBold 800, tightened kerning, with distinctive coral-accented 'Z'
 * (#30201D + #E96649 in Sunset Social; adapts automatically to high-contrast light/dark theme colors).
 */
@Composable
fun WrappizWordmark(
    fontSize: TextUnit = 26.sp,
    mainColor: Color? = null,
    zColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val c = WrappizTheme.colors
    val isSunsetLight = WrappizTheme.definition.id == ThemeId.SUNSET_SOCIAL && !WrappizTheme.isDark
    val resolvedMain = mainColor ?: if (isSunsetLight) Color(0xFF30201D) else c.textPrimary
    val resolvedZ = zColor ?: if (isSunsetLight) Color(0xFFE96649) else c.primary

    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = resolvedMain)) { append("Wrappi") }
            withStyle(SpanStyle(color = resolvedZ)) { append("Z") }
        },
        fontFamily = FontRegistry.bricolageGrotesque,
        fontWeight = FontWeight.ExtraBold,
        fontSize = fontSize,
        letterSpacing = (-0.9).sp,
        modifier = modifier.semantics { contentDescription = "WrappiZ" }
    )
}

/**
 * Lightweight Canvas background layer driven by the active theme's BackgroundStyle.
 */
@Composable
fun ThemedBackgroundCanvas(modifier: Modifier = Modifier) {
    val def = WrappizTheme.definition
    val c = WrappizTheme.colors
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
    ) {
        when (def.backgroundStyle) {
            BackgroundStyle.SUNSET_HORIZON -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(c.accent.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.08f),
                        radius = size.width * 0.65f
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.88f, size.height * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(c.wrappedBackground.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.84f),
                        radius = size.width * 0.52f
                    ),
                    radius = size.width * 0.52f,
                    center = Offset(size.width * 0.14f, size.height * 0.84f)
                )
            }
            BackgroundStyle.ELECTRIC_RAYS -> {
                drawCircle(
                    color = c.primary.copy(alpha = 0.08f),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.95f, size.height * 0.08f)
                )
                drawLine(
                    color = c.primary.copy(alpha = 0.22f),
                    start = Offset(0f, size.height * 0.14f),
                    end = Offset(size.width, size.height * 0.04f),
                    strokeWidth = 3f
                )
            }
            BackgroundStyle.EDITORIAL_MARGIN -> {
                drawLine(color = c.divider, start = Offset(36f, 0f), end = Offset(36f, size.height), strokeWidth = 2f)
                drawLine(color = c.accent.copy(alpha = 0.45f), start = Offset(0f, size.height * 0.12f), end = Offset(size.width, size.height * 0.12f), strokeWidth = 2f)
            }
            BackgroundStyle.BRUTAL_HALFTONE -> {
                for (x in 0..5) {
                    for (y in 0..3) {
                        drawCircle(color = c.primary.copy(alpha = 0.12f), radius = 5f, center = Offset(size.width - 30f - x * 24f, 40f + y * 24f))
                    }
                }
            }
            BackgroundStyle.NOTHING_DOTS -> {
                val step = 42f
                var y = 24f
                while (y < size.height * 0.45f) {
                    var x = 24f
                    while (x < size.width) {
                        drawCircle(color = c.textSecondary.copy(alpha = 0.14f), radius = 2f, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
                drawCircle(color = c.primary, radius = 8f, center = Offset(size.width - 42f, 42f))
            }
            BackgroundStyle.SOFT_HALO -> {
                drawCircle(color = c.primary.copy(alpha = 0.09f), radius = size.width * 0.55f, center = Offset(size.width * 0.85f, size.height * 0.1f))
            }
            BackgroundStyle.Y2K_SPARKLES -> {
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.primary.copy(alpha = 0.25f), Color.Transparent), center = Offset(size.width * 0.2f, size.height * 0.15f), radius = size.width * 0.5f),
                    radius = size.width * 0.5f,
                    center = Offset(size.width * 0.2f, size.height * 0.15f)
                )
                drawLine(color = c.secondary.copy(alpha = 0.4f), start = Offset(size.width * 0.85f, 60f), end = Offset(size.width * 0.85f, 108f), strokeWidth = 4f)
                drawLine(color = c.secondary.copy(alpha = 0.4f), start = Offset(size.width * 0.85f - 24f, 84f), end = Offset(size.width * 0.85f + 24f, 84f), strokeWidth = 4f)
            }
            BackgroundStyle.SWISS_GRID_LINES -> {
                drawLine(color = c.divider.copy(alpha = 0.25f), start = Offset(size.width * 0.33f, 0f), end = Offset(size.width * 0.33f, size.height), strokeWidth = 1.5f)
                drawLine(color = c.divider.copy(alpha = 0.25f), start = Offset(size.width * 0.66f, 0f), end = Offset(size.width * 0.66f, size.height), strokeWidth = 1.5f)
                drawRect(color = c.primary, topLeft = Offset(0f, 0f), size = Size(size.width * 0.18f, 10f))
            }
            BackgroundStyle.AURORA_WASH -> {
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.primary.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * 0.25f, size.height * 0.12f), radius = size.width * 0.65f),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.25f, size.height * 0.12f)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.18f), Color.Transparent), center = Offset(size.width * 0.8f, size.height * 0.35f), radius = size.width * 0.55f),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.8f, size.height * 0.35f)
                )
            }
            BackgroundStyle.PIXEL_SCANLINES -> {
                var y = 0f
                while (y < size.height * 0.35f) {
                    drawLine(color = c.primary.copy(alpha = 0.05f), start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 2f)
                    y += 14f
                }
            }
            BackgroundStyle.CHROME_BEAMS -> {
                drawLine(
                    brush = Brush.linearGradient(listOf(Color.Transparent, c.primary.copy(alpha = 0.18f), Color.Transparent)),
                    start = Offset(0f, size.height * 0.08f),
                    end = Offset(size.width, size.height * 0.28f),
                    strokeWidth = 90f
                )
            }
            BackgroundStyle.ZEN_WASHI_RINGS -> {
                drawCircle(color = c.secondary.copy(alpha = 0.15f), radius = size.width * 0.38f, center = Offset(size.width * 0.82f, size.height * 0.14f), style = Stroke(width = 3f))
            }
            BackgroundStyle.STREETWEAR_STRIPES -> {
                for (i in 0..3) {
                    drawLine(color = c.primary.copy(alpha = 0.18f), start = Offset(size.width - 140f + i * 26f, 0f), end = Offset(size.width + i * 26f, 140f), strokeWidth = 10f)
                }
            }
            BackgroundStyle.FLUID_BLOBS -> {
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.primary.copy(alpha = 0.22f), Color.Transparent), center = Offset(size.width * 0.85f, size.height * 0.12f), radius = size.width * 0.58f),
                    radius = size.width * 0.58f,
                    center = Offset(size.width * 0.85f, size.height * 0.12f)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(c.secondary.copy(alpha = 0.14f), Color.Transparent), center = Offset(size.width * 0.15f, size.height * 0.65f), radius = size.width * 0.5f),
                    radius = size.width * 0.5f,
                    center = Offset(size.width * 0.15f, size.height * 0.65f)
                )
            }
        }
    }
}

@Composable
fun ThemedCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    backgroundColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val shape = RoundedCornerShape(s.cardCornerDp)
    val bg = backgroundColor ?: if (elevated) c.surfaceElevated else c.surface

    Box(modifier = modifier) {
        if (s.hardOffsetShadowDp > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = s.hardOffsetShadowDp, y = s.hardOffsetShadowDp)
                    .clip(shape)
                    .background(c.shadow)
            )
        }
        val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .border(s.borderWidthDp, c.border, shape)
                .then(clickableMod)
                .padding(RWSpacing.md),
            content = content
        )
    }
}

@Composable
fun ThemedHeroCounter(
    count: Int,
    durationMs: Long,
    deltaVsYesterday: Int?,
    eyebrowPrefix: String = "TODAY'S REELS",
    isLiveTracking: Boolean = false,
    subtitleOverride: String? = null
) {
    val def = WrappizTheme.definition
    val c = WrappizTheme.colors
    val mins = durationMs / 60000L
    val secs = (durationMs % 60000L) / 1000L

    val targetAnimDuration = if (WrappizTheme.decorativeAnimations) WrappizTheme.motion.countAnimMs else 0
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = tween(durationMillis = targetAnimDuration),
        label = "themedReelCount"
    )
    val formattedCount = remember(animatedCount) {
        NumberFormat.getIntegerInstance().format(animatedCount)
    }

    // Scale font down cleanly for huge numbers so numerals never wrap or overlap illustrations
    val heroNumeralSp = when {
        formattedCount.length >= 9 -> 44.sp
        formattedCount.length >= 7 -> 52.sp
        formattedCount.length >= 5 -> 60.sp
        else -> def.typography.heroFontSize
    }

    if (def.heroStyle == HeroStyle.SUNSET_LAYERED) {
        val shape = RoundedCornerShape(WrappizTheme.shapes.cardCornerDp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(c.heroBackground)
                .border(WrappizTheme.shapes.borderWidthDp, c.border, shape)
        ) {
            // Layered abstract sunset motif tucked cleanly on right/bottom without overlapping numerals
            Canvas(
                modifier = Modifier
                    .matchParentSize()
            ) {
                val sunCenter = Offset(size.width * 0.86f, size.height * 0.62f)
                drawCircle(
                    color = c.accent.copy(alpha = 0.85f),
                    radius = size.height * 0.44f,
                    center = sunCenter
                )
                drawCircle(
                    color = c.secondary.copy(alpha = 0.55f),
                    radius = size.height * 0.30f,
                    center = sunCenter
                )
                drawCircle(
                    color = c.primary.copy(alpha = 0.45f),
                    radius = size.height * 0.18f,
                    center = sunCenter
                )
                val ridgePath = Path().apply {
                    moveTo(size.width * 0.48f, size.height)
                    quadraticTo(size.width * 0.68f, size.height * 0.72f, size.width, size.height * 0.82f)
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(ridgePath, color = c.wrappedBackground.copy(alpha = 0.65f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isLiveTracking) c.success else c.primary)
                        )
                        Text(
                            text = if (isLiveTracking) "LIVE · $eyebrowPrefix" else eyebrowPrefix,
                            fontFamily = def.typography.labelFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            letterSpacing = 1.1.sp,
                            color = c.accentText
                        )
                    }
                    Text(
                        text = def.id.displayName,
                        fontFamily = def.typography.labelFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        color = c.accentText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(WrappizTheme.shapes.chipCornerDp))
                            .background(c.surface.copy(alpha = 0.8f))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                // Dominant numeral area constrained away from right-edge sunset center
                Text(
                    text = formattedCount,
                    fontFamily = def.typography.statisticsFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = heroNumeralSp,
                    lineHeight = heroNumeralSp * 1.02f,
                    letterSpacing = def.typography.heroLetterSpacing,
                    color = c.textPrimary,
                    maxLines = 1,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontSize = heroNumeralSp
                    ),
                    modifier = Modifier.fillMaxWidth(0.76f)
                )

                Text(
                    text = subtitleOverride ?: "${mins}m ${secs}s est. scrolling time",
                    fontFamily = def.typography.bodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = c.accentText
                )

                val comparisonText = when {
                    deltaVsYesterday == null -> "Detected Reels counted from Instagram transitions"
                    deltaVsYesterday > 0 -> "+${NumberFormat.getIntegerInstance().format(deltaVsYesterday)} more than yesterday"
                    deltaVsYesterday < 0 -> "${NumberFormat.getIntegerInstance().format(deltaVsYesterday)} vs yesterday"
                    else -> "Matching yesterday's pace"
                }
                Text(
                    text = comparisonText,
                    fontFamily = def.typography.bodyFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = c.textSecondary
                )
            }
        }
        return
    }

    ThemedCard(elevated = def.heroStyle == HeroStyle.Y2K_WINDOW || def.heroStyle == HeroStyle.ARCADE_SCOREBOARD) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val eyebrow = when (def.heroStyle) {
                    HeroStyle.EDITORIAL_ISSUE -> "VOL. DAILY · $eyebrowPrefix"
                    HeroStyle.DOT_MATRIX_LED -> "TELEMETRY // $eyebrowPrefix"
                    HeroStyle.ARCADE_SCOREBOARD -> "HI-SCORE // $eyebrowPrefix"
                    HeroStyle.SWISS_GRID -> "01 / $eyebrowPrefix"
                    else -> eyebrowPrefix
                }
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.primary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(WrappizTheme.shapes.chipCornerDp))
                        .background(c.primary.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = def.id.displayName,
                        fontSize = 10.sp,
                        fontFamily = def.typography.labelFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = c.primary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = formattedCount,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontSize = heroNumeralSp
                    ),
                    color = if (def.heroStyle == HeroStyle.ARCADE_SCOREBOARD || def.heroStyle == HeroStyle.OVERSIZED_CONDENSED) c.primary else c.textPrimary,
                    maxLines = 1
                )
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        text = subtitleOverride ?: "${mins}m ${secs}s est. scrolling time",
                        fontFamily = def.typography.bodyFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.secondary
                    )
                    if (deltaVsYesterday != null) {
                        val prefix = if (deltaVsYesterday >= 0) "+" else ""
                        Text(
                            text = "$prefix${NumberFormat.getIntegerInstance().format(deltaVsYesterday)} vs yesterday",
                            fontFamily = def.typography.bodyFontFamily,
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThemedBarChart(
    dailyStats: List<DailyStatEntity>,
    emptyMessage: String,
    allowDurationToggle: Boolean = true
) {
    val c = WrappizTheme.colors
    val chart = WrappizTheme.chartStyle
    val ty = WrappizTheme.typography

    if (dailyStats.isEmpty()) {
        ThemedEmptyState(title = "No 7-day data yet", subtitle = emptyMessage)
        return
    }

    var showDurationMins by remember { mutableStateOf(false) }
    var selectedDateIso by remember { mutableStateOf<String?>(null) }

    val byDate = dailyStats.groupBy { it.dateIso }.mapValues { (_, rows) ->
        rows.sumOf { it.totalTransitions } to (rows.sumOf { it.totalDurationMs } / 60000L).toInt()
    }
    val today = LocalDate.now()
    val sevenDays = (6L downTo 0L).map { offset ->
        val date = today.minusDays(offset)
        val iso = date.toString()
        val pair = byDate[iso] ?: (0 to 0)
        Triple(iso, pair.first, pair.second)
    }
    val activeValues = sevenDays.map { if (showDurationMins) it.third else it.second }
    val maxVal = (activeValues.maxOrNull() ?: 1).coerceAtLeast(1)
    val nf = remember { NumberFormat.getIntegerInstance() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (allowDurationToggle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val inspected = selectedDateIso?.let { iso -> sevenDays.firstOrNull { it.first == iso } }
                Text(
                    text = if (inspected != null) {
                        "${inspected.first}: ${nf.format(inspected.second)} Reels · ${inspected.third}m est."
                    } else {
                        "Tap any day to inspect"
                    },
                    fontFamily = ty.bodyFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (inspected != null) c.accentText else c.textSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(false to "Reels", true to "Est. min").forEach { (durMode, label) ->
                        val active = showDurationMins == durMode
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontFamily = ty.labelFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.onPrimary else c.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(WrappizTheme.shapes.chipCornerDp))
                                .background(if (active) c.primary else c.surface)
                                .border(1.dp, if (active) c.primary else c.border, RoundedCornerShape(WrappizTheme.shapes.chipCornerDp))
                                .clickable { showDurationMins = durMode }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            sevenDays.forEach { (iso, count, mins) ->
                val v = if (showDurationMins) mins else count
                val isSelected = selectedDateIso == iso
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (v > 0) (if (showDurationMins) "${v}m" else nf.format(v)) else "",
                        fontSize = 10.sp,
                        fontFamily = ty.statisticsFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) c.accentText else c.primary
                    )
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            if (chart.showGridLines) {
                for (i in 1..2) {
                    val gy = size.height * i / 3f
                    drawLine(
                        color = c.divider.copy(alpha = 0.35f),
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }
            }
            val slotWidth = size.width / sevenDays.size
            val barWidth = when (chart.visualStyle) {
                ChartVisualStyle.ZEN_THIN -> (slotWidth * 0.24f).coerceAtMost(14.dp.toPx())
                else -> (slotWidth * 0.48f).coerceAtMost(30.dp.toPx()).coerceAtLeast(8f)
            }
            val cornerPx = chart.barCornerDp.toPx()

            sevenDays.forEachIndexed { idx, (iso, count, mins) ->
                val v = if (showDurationMins) mins else count
                val isToday = iso == today.toString()
                val isSelected = selectedDateIso == iso
                val ratio = v.toFloat() / maxVal
                val barHeight = if (v > 0) (size.height * ratio).coerceAtLeast(10f) else 4.dp.toPx()
                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                val y = size.height - barHeight
                val barColor = when {
                    v == 0 -> c.divider.copy(alpha = 0.7f)
                    isSelected -> c.accentText
                    isToday -> c.primary
                    else -> c.secondary.copy(alpha = 0.78f)
                }

                when (chart.visualStyle) {
                    ChartVisualStyle.DOT_MATRIX -> {
                        val dotSize = (barWidth * 0.45f).coerceIn(6f, 12f)
                        val rows = ((barHeight / (dotSize * 1.4f)).toInt()).coerceAtLeast(1)
                        val cx = x + barWidth / 2f
                        for (r in 0 until rows) {
                            val cy = size.height - dotSize / 2f - r * (dotSize * 1.4f)
                            drawCircle(color = if (v == 0) c.divider else barColor, radius = dotSize / 2f, center = Offset(cx, cy))
                        }
                    }
                    ChartVisualStyle.OUTLINED_BRUTAL -> {
                        drawRoundRect(color = barColor, topLeft = Offset(x, y), size = Size(barWidth, barHeight), cornerRadius = CornerRadius(cornerPx, cornerPx))
                        if (v > 0) {
                            drawRoundRect(color = c.border, topLeft = Offset(x, y), size = Size(barWidth, barHeight), cornerRadius = CornerRadius(cornerPx, cornerPx), style = Stroke(width = 3f))
                        }
                    }
                    else -> {
                        drawRoundRect(color = barColor, topLeft = Offset(x, y), size = Size(barWidth, barHeight), cornerRadius = CornerRadius(cornerPx, cornerPx))
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            sevenDays.forEach { (iso, _, _) ->
                val dayLabel = runCatching {
                    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("EEE")).take(2)
                }.getOrDefault(iso.takeLast(2))
                val isSelected = selectedDateIso == iso
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { selectedDateIso = if (isSelected) null else iso }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dayLabel,
                        fontSize = 11.sp,
                        fontFamily = ty.labelFontFamily,
                        color = if (iso == today.toString() || isSelected) c.textPrimary else c.textSecondary,
                        fontWeight = if (iso == today.toString() || isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun ThemedLineChart(
    dailyStats: List<DailyStatEntity>,
    emptyMessage: String
) {
    val c = WrappizTheme.colors
    if (dailyStats.isEmpty()) {
        ThemedEmptyState(title = "Not enough timeline points", subtitle = emptyMessage)
        return
    }
    val ordered = dailyStats
        .groupBy { it.dateIso }
        .map { (date, rows) -> date to rows.sumOf { it.totalTransitions } }
        .sortedBy { it.first }
        .takeLast(14)
    val maxV = (ordered.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    ThemedCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ACTIVITY TRAJECTORY", style = MaterialTheme.typography.labelSmall, color = c.accentText)
                Text("${ordered.size} days", fontSize = 11.sp, color = c.textSecondary)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
            ) {
                if (ordered.size == 1) {
                    val cy = size.height * 0.4f
                    drawCircle(color = c.primary, radius = 8f, center = Offset(size.width / 2f, cy))
                    return@Canvas
                }
                val stepX = size.width / (ordered.size - 1).coerceAtLeast(1)
                val linePath = Path()
                val pts = ordered.mapIndexed { idx, (_, count) ->
                    val x = idx * stepX
                    val y = size.height - ((count.toFloat() / maxV) * (size.height - 20f)) - 10f
                    Offset(x, y)
                }
                pts.forEachIndexed { idx, pt ->
                    if (idx == 0) linePath.moveTo(pt.x, pt.y) else linePath.lineTo(pt.x, pt.y)
                }
                drawPath(path = linePath, color = c.primary, style = Stroke(width = 5f, cap = StrokeCap.Round))
                pts.forEachIndexed { idx, pt ->
                    drawCircle(
                        color = if (idx == pts.lastIndex) c.primary else c.secondary,
                        radius = if (idx == pts.lastIndex) 7f else 4.5f,
                        center = pt
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(ordered.first().first, fontSize = 10.sp, color = c.textSecondary)
                Text(ordered.last().first, fontSize = 10.sp, color = c.textSecondary)
            }
        }
    }
}

@Composable
fun CalendarHeatmapCard(dailyStats: List<DailyStatEntity>) {
    val c = WrappizTheme.colors
    val byDate = dailyStats.groupBy { it.dateIso }.mapValues { (_, rows) -> rows.sumOf { it.totalTransitions } }
    val today = LocalDate.now()
    val days = (27L downTo 0L).map { today.minusDays(it).toString() to (byDate[today.minusDays(it).toString()] ?: 0) }
    val maxDay = (days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    ThemedCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("28-DAY CONSISTENCY HEATMAP", style = MaterialTheme.typography.labelSmall, color = c.accentText)
                Text("${days.count { it.second > 0 }}/28 active", fontSize = 11.sp, color = c.textSecondary)
            }
            val weeks = days.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                weeks.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        week.forEach { (_, count) ->
                            val alpha = when {
                                count <= 0 -> 0.14f
                                count >= maxDay * 0.75f -> 0.95f
                                count >= maxDay * 0.40f -> 0.65f
                                else -> 0.36f
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (count <= 0) c.divider.copy(alpha = 0.45f) else c.primary.copy(alpha = alpha))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HourlyDistributionChart(hourlyDistribution: Map<Int, Int>) {
    val c = WrappizTheme.colors
    if (hourlyDistribution.isEmpty()) {
        ThemedEmptyState(
            title = "No hourly data yet",
            subtitle = "Watch Reels in Instagram to see which hours of the day you scroll most."
        )
        return
    }
    val maxHour = (hourlyDistribution.values.maxOrNull() ?: 1).coerceAtLeast(1)
    val peakHour = hourlyDistribution.maxByOrNull { it.value }?.key
    ThemedCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("HOURLY DISTRIBUTION (00–23H)", style = MaterialTheme.typography.labelSmall, color = c.accentText)
                if (peakHour != null) {
                    Text("Peak ${peakHour}:00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.primary)
                }
            }
            val chartCornerDp = WrappizTheme.chartStyle.barCornerDp
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
            ) {
                val slot = size.width / 24f
                val barW = (slot * 0.6f).coerceAtLeast(3f)
                val corner = chartCornerDp.toPx().coerceAtMost(barW / 2f)
                for (h in 0 until 24) {
                    val count = hourlyDistribution[h] ?: 0
                    val bh = if (count > 0) (size.height * (count.toFloat() / maxHour)).coerceAtLeast(6f) else 3.dp.toPx()
                    drawRoundRect(
                        color = when {
                            count == 0 -> c.divider.copy(alpha = 0.55f)
                            h == peakHour -> c.primary
                            else -> c.secondary.copy(alpha = 0.72f)
                        },
                        topLeft = Offset(h * slot + (slot - barW) / 2f, size.height - bh),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(corner, corner)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("00:00", fontSize = 10.sp, color = c.textSecondary)
                Text("08:00", fontSize = 10.sp, color = c.textSecondary)
                Text("16:00", fontSize = 10.sp, color = c.textSecondary)
                Text("23:00", fontSize = 10.sp, color = c.textSecondary)
            }
        }
    }
}

@Composable
fun ThemedEmptyState(
    title: String,
    subtitle: String
) {
    val c = WrappizTheme.colors
    val def = WrappizTheme.definition
    ThemedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(modifier = Modifier.size(40.dp)) {
                when (def.heroStyle) {
                    HeroStyle.SUNSET_LAYERED -> {
                        drawCircle(c.heroBackground, radius = size.minDimension / 2f)
                        drawCircle(c.primary.copy(alpha = 0.7f), radius = size.minDimension / 4f, center = Offset(size.width * 0.56f, size.height * 0.56f))
                    }
                    HeroStyle.DOT_MATRIX_LED -> {
                        drawCircle(c.primary.copy(alpha = 0.25f), radius = size.minDimension / 2f)
                        drawCircle(c.primary, radius = size.minDimension / 6f)
                    }
                    HeroStyle.BRUTAL_STICKER, HeroStyle.ARCADE_SCOREBOARD -> {
                        drawRect(c.primary.copy(alpha = 0.2f), size = size)
                        drawRect(c.border, size = size, style = Stroke(width = 4f))
                    }
                    else -> {
                        drawCircle(color = c.primary.copy(alpha = 0.22f), radius = size.minDimension / 2.1f)
                        drawCircle(color = c.secondary.copy(alpha = 0.65f), radius = size.minDimension / 4.2f, style = Stroke(width = 4f))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 14.sp, fontFamily = def.typography.titleFontFamily, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text(subtitle, fontSize = 12.sp, fontFamily = def.typography.bodyFontFamily, color = c.textSecondary)
            }
        }
    }
}
