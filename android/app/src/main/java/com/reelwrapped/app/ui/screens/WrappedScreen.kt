package com.reelwrapped.app.ui.screens

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.ui.theme.HeroStyle
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.WrappizTheme
import com.reelwrapped.app.ui.theme.WrappizWordmark
import kotlinx.coroutines.delay
import java.text.NumberFormat

private enum class WrappedStoryKind {
    INTRO,
    TOTAL_REELS,
    EST_DURATION,
    MOST_ACTIVE_DAY,
    PEAK_HOURS,
    LONGEST_SESSION,
    TOP_CATEGORY,
    TOP_CREATOR,
    AUDIO_ERA,
    PERSONALITY_EVOLUTION,
    SHARE_SUMMARY
}

@Composable
fun WrappedScreen(
    wrappedPeriod: WrappedPeriod,
    onSelectWrappedPeriod: (WrappedPeriod) -> Unit,
    excludeUsernamesByDefault: Boolean,
    recap: WrappedRecapSummary,
    exportThemeId: ThemeId,
    onCustomizeExportTheme: () -> Unit,
    onSharePng: (includeCreator: Boolean) -> Unit,
    onShareStoryPng: (includeCreator: Boolean) -> Unit = onSharePng,
    onShareMp4: (includeCreator: Boolean) -> Unit,
    onExportJson: () -> Unit,
    onCloseWrapped: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val nf = remember { NumberFormat.getIntegerInstance() }

    // Skip stories whose underlying real data is unavailable; never fabricate slides.
    val slides = remember(recap) {
        buildList {
            add(WrappedStoryKind.INTRO)
            if (recap.totalTransitions > 0) {
                add(WrappedStoryKind.TOTAL_REELS)
                add(WrappedStoryKind.EST_DURATION)
            }
            if (!recap.mostActiveDate.isNullOrBlank()) add(WrappedStoryKind.MOST_ACTIVE_DAY)
            if (recap.scrollDna.peakHour24 != null) add(WrappedStoryKind.PEAK_HOURS)
            if (recap.longestSessionMinutes > 0) add(WrappedStoryKind.LONGEST_SESSION)
            if (!recap.topGenre.isNullOrBlank() && recap.topGenre != "UNKNOWN" && recap.classifiedAppearancesCount >= 3) {
                add(WrappedStoryKind.TOP_CATEGORY)
            }
            if (!recap.topCreator.isNullOrBlank()) add(WrappedStoryKind.TOP_CREATOR)
            if (!recap.audioEra.topAudioLabel.isNullOrBlank()) add(WrappedStoryKind.AUDIO_ERA)
            if (recap.totalTransitions > 0) add(WrappedStoryKind.PERSONALITY_EVOLUTION)
            add(WrappedStoryKind.SHARE_SUMMARY)
        }
    }

    var currentSlide by remember(slides) { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var includeCreator by remember(excludeUsernamesByDefault) { mutableStateOf(!excludeUsernamesByDefault) }

    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val def = WrappizTheme.definition
    val ty = WrappizTheme.typography
    val reducedMotion = !WrappizTheme.decorativeAnimations ||
        !runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)

    // Pause autoplay when app goes to background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isPlaying, currentSlide, slides) {
        if (isPlaying && currentSlide < slides.lastIndex) {
            delay(4500L)
            currentSlide += 1
        } else if (isPlaying && currentSlide >= slides.lastIndex) {
            isPlaying = false
        }
    }

    val storyBg = when {
        def.id == ThemeId.SUNSET_SOCIAL && !WrappizTheme.isDark -> c.wrappedBackground
        def.id == ThemeId.SUNSET_SOCIAL && WrappizTheme.isDark -> c.wrappedBackground
        else -> c.surface
    }
    val storyAccent = if (def.id == ThemeId.SUNSET_SOCIAL) c.wrappedAccent else c.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md, vertical = RWSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WrappedPeriod.entries.forEach { period ->
                    val selected = period == wrappedPeriod
                    Text(
                        text = period.label,
                        fontSize = 12.sp,
                        fontFamily = ty.labelFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) c.onPrimary else c.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(s.chipCornerDp))
                            .background(if (selected) c.primary else c.surface)
                            .border(1.dp, if (selected) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                            .clickable { onSelectWrappedPeriod(period) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(s.chipCornerDp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(s.chipCornerDp))
                    .clickable { onCustomizeExportTheme() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.Palette, contentDescription = "Export Theme", tint = c.primary, modifier = Modifier.padding(end = 2.dp))
                Text(exportThemeId.displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.primary)
            }
        }

        // 9:16 Immersive Story Composition Frame
        val frameShape = RoundedCornerShape(s.cardCornerDp.coerceAtLeast(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                .clip(frameShape)
                .background(storyBg)
                .border(s.borderWidthDp, c.border, frameShape)
        ) {
            // Distinct Per-Slide & Per-Theme Original Vector Canvas Composition
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (def.heroStyle) {
                    HeroStyle.SUNSET_LAYERED -> {
                        val shift = (currentSlide % 4) * 0.08f
                        drawCircle(
                            color = c.heroBackground.copy(alpha = 0.85f),
                            radius = size.width * 0.56f,
                            center = Offset(size.width * (0.85f - shift), size.height * 0.24f)
                        )
                        drawCircle(
                            color = c.accent.copy(alpha = 0.45f),
                            radius = size.width * 0.36f,
                            center = Offset(size.width * (0.18f + shift), size.height * 0.78f)
                        )
                        drawCircle(
                            color = storyAccent.copy(alpha = 0.3f),
                            radius = size.width * 0.22f,
                            center = Offset(size.width * 0.8f, size.height * 0.88f),
                            style = Stroke(width = 6f)
                        )
                    }
                    HeroStyle.DOT_MATRIX_LED -> {
                        val step = 36f
                        var y = 40f
                        while (y < size.height) {
                            var x = 40f
                            while (x < size.width) {
                                drawCircle(c.textSecondary.copy(alpha = 0.08f), radius = 2f, center = Offset(x, y))
                                x += step
                            }
                            y += step
                        }
                    }
                    HeroStyle.SWISS_GRID, HeroStyle.EDITORIAL_ISSUE -> {
                        drawLine(c.divider.copy(alpha = 0.35f), Offset(size.width * 0.2f, 0f), Offset(size.width * 0.2f, size.height), strokeWidth = 2f)
                        drawRect(c.primary.copy(alpha = 0.16f), topLeft = Offset(0f, size.height * (0.18f + currentSlide * 0.07f)), size = Size(size.width, 56f))
                    }
                    HeroStyle.BRUTAL_STICKER, HeroStyle.STREETWEAR_POSTER -> {
                        drawRect(c.primary.copy(alpha = 0.18f), topLeft = Offset(size.width * 0.65f, 40f), size = Size(size.width * 0.3f, size.width * 0.3f))
                        drawCircle(c.secondary.copy(alpha = 0.18f), radius = size.width * 0.25f, center = Offset(size.width * 0.15f, size.height * 0.85f))
                    }
                    else -> {
                        drawCircle(
                            color = c.primary.copy(alpha = 0.14f),
                            radius = size.width * (0.38f + currentSlide * 0.04f),
                            center = Offset(size.width * 0.85f, size.height * 0.22f)
                        )
                        drawCircle(
                            color = c.secondary.copy(alpha = 0.18f),
                            radius = size.width * 0.32f,
                            center = Offset(size.width * 0.18f, size.height * 0.78f),
                            style = Stroke(width = 6f)
                        )
                    }
                }
            }

            if (currentSlide < slides.lastIndex) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(0.35f)
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (currentSlide > 0) currentSlide--
                            }
                    )
                    Box(
                        modifier = Modifier
                            .weight(0.65f)
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (currentSlide < slides.lastIndex) currentSlide++
                            }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        repeat(slides.size) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (idx <= currentSlide) storyAccent else c.divider)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WrappizWordmark(fontSize = 18.sp)
                        Row {
                            IconButton(onClick = { isPlaying = !isPlaying }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play or Pause Story",
                                    tint = c.textPrimary
                                )
                            }
                            IconButton(onClick = {
                                currentSlide = 0
                                isPlaying = !reducedMotion
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Replay,
                                    contentDescription = "Replay Story",
                                    tint = c.textPrimary
                                )
                            }
                            IconButton(onClick = onCloseWrapped) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Wrapped",
                                    tint = c.textPrimary
                                )
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = slides[currentSlide],
                    transitionSpec = {
                        if (reducedMotion) EnterTransition.None togetherWith ExitTransition.None
                        else fadeIn() togetherWith fadeOut()
                    },
                    label = "storySlide"
                ) { kind ->
                    when (kind) {
                        WrappedStoryKind.INTRO -> StorySlideLayout(
                            eyebrow = "${wrappedPeriod.label.uppercase()} WRAPPED · ${recap.trackedDateRange}",
                            headline = "That's so you.",
                            subline = if (recap.totalTransitions > 0) {
                                "${nf.format(recap.totalTransitions)} Reels observed across ${recap.activeDaysCount} active day(s). Metadata-only telemetry."
                            } else {
                                "No tracked Reels recorded in this period yet. Watch Reels in Instagram to populate your story."
                            },
                            accent = storyAccent
                        )
                        WrappedStoryKind.TOTAL_REELS -> StorySlideLayout(
                            eyebrow = "TOTAL REEL APPEARANCES",
                            headline = nf.format(recap.totalTransitions),
                            subline = "${nf.format(recap.averageDailyReels)}/day avg · ${nf.format(recap.uniqueMetadataRecords)} unique records · ${recap.consistencyPercent}% consistency",
                            accent = c.primary
                        )
                        WrappedStoryKind.EST_DURATION -> StorySlideLayout(
                            eyebrow = "ESTIMATED SCROLLING DURATION",
                            headline = "${nf.format(recap.totalDurationMinutes)} min",
                            subline = "Average session: ${recap.scrollDna.avgSessionDurationMinutes} min across ${recap.scrollDna.totalSessions} session(s).",
                            accent = c.accentText
                        )
                        WrappedStoryKind.MOST_ACTIVE_DAY -> StorySlideLayout(
                            eyebrow = "MOST ACTIVE DAY",
                            headline = recap.mostActiveDate ?: "Unavailable",
                            subline = "Peak weekday overall: ${recap.scrollDna.peakWeekday ?: "Unavailable"} · ${recap.consistencyPercent}% active consistency.",
                            accent = storyAccent
                        )
                        WrappedStoryKind.PEAK_HOURS -> StorySlideLayout(
                            eyebrow = "PEAK SCROLLING HOURS",
                            headline = "${recap.scrollDna.peakHour24}:00",
                            subline = "Scroll DNA repeat rate: ${recap.scrollDna.repeatRatePercent}% · ${recap.scrollDna.peakWeekday.orEmpty()} rhythm.",
                            accent = c.primary
                        )
                        WrappedStoryKind.LONGEST_SESSION -> StorySlideLayout(
                            eyebrow = "LONGEST SINGLE SESSION",
                            headline = "${recap.longestSessionMinutes} min",
                            subline = "Measured purely from foreground Reels transitions in this timeframe.",
                            accent = c.accentText
                        )
                        WrappedStoryKind.TOP_CATEGORY -> {
                            val topStat = recap.topCategoriesBreakdown.firstOrNull()
                            val shareText = if (topStat != null) {
                                "${topStat.percentOfClassified}% of classified (${topStat.percentOfAllDetected}% of all detected)"
                            } else {
                                "${recap.coverage.genreCoveragePercent}% metadata coverage"
                            }
                            StorySlideLayout(
                                eyebrow = if (recap.eraTitle != null) "YOUR ERA (METADATA)" else "TOP OBSERVED CATEGORY",
                                headline = recap.eraTitle ?: (recap.topGenre ?: "Unknown"),
                                subline = "$shareText · ${recap.classifiedAppearancesCount} of ${recap.totalTransitions} Reel appearances classified from captions & hashtags.",
                                accent = storyAccent
                            )
                        }
                        WrappedStoryKind.TOP_CREATOR -> StorySlideLayout(
                            eyebrow = "MOST OBSERVED CREATOR",
                            headline = "@${recap.topCreator}",
                            subline = recap.hallOfFameSummary ?: "Most frequently observed handle across tracked Reel metadata.",
                            accent = c.primary
                        )
                        WrappedStoryKind.AUDIO_ERA -> StorySlideLayout(
                            eyebrow = "AUDIO ERA (METADATA)",
                            headline = recap.audioEra.topAudioLabel ?: "No audio label",
                            subline = "${recap.audioEra.originalAudioPercent}% Original Audio · ${recap.audioEra.namedAudioCount} named audio labels observed.",
                            accent = c.accentText
                        )
                        WrappedStoryKind.PERSONALITY_EVOLUTION -> StorySlideLayout(
                            eyebrow = "YOUR SCROLL DNA",
                            headline = recap.reelPersonality,
                            subline = buildString {
                                append(recap.algorithmEvolutionNote)
                                append('\n')
                                append(recap.monthOverMonthNote)
                                recap.sparseMetadataNotice?.let { notice ->
                                    append('\n')
                                    append(notice)
                                }
                            },
                            accent = storyAccent
                        )
                        WrappedStoryKind.SHARE_SUMMARY -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("SHARE YOUR WRAPPED", style = MaterialTheme.typography.labelSmall, color = c.accentText)
                            Text(
                                text = "${exportThemeId.displayName} · ${wrappedPeriod.label}",
                                fontFamily = ty.wrappedHeadlineFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                color = c.textPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Include @creator handle", fontSize = 13.sp, color = c.textPrimary)
                                Switch(checked = includeCreator, onCheckedChange = { includeCreator = it })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onSharePng(includeCreator) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(s.buttonCornerDp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.onSecondary)
                                ) {
                                    Text("Card PNG", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { onShareStoryPng(includeCreator) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(s.buttonCornerDp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                                ) {
                                    Text("9:16 PNG", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Button(
                                    onClick = { onShareMp4(includeCreator) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(s.buttonCornerDp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.surface)
                                ) {
                                    Text("9:16 MP4", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { currentSlide = 0 },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(s.buttonCornerDp)
                                ) {
                                    Text("Back to Start", color = c.textPrimary, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = onExportJson,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(s.buttonCornerDp)
                                ) {
                                    Text("Export JSON", color = c.textPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = if (currentSlide < slides.lastIndex) {
                        "Slide ${currentSlide + 1}/${slides.size} · Tap right for next, left for previous"
                    } else {
                        "WrappiZ · Metadata-only · Handles hidden by default"
                    },
                    fontFamily = ty.labelFontFamily,
                    fontSize = 11.sp,
                    color = c.textSecondary
                )
            }
        }
    }
}

@Composable
private fun StorySlideLayout(
    eyebrow: String,
    headline: String,
    subline: String,
    accent: Color
) {
    val c = WrappizTheme.colors
    val ty = WrappizTheme.typography
    val headlineSize = when {
        headline.length > 26 -> 28.sp
        headline.length > 14 -> 34.sp
        else -> 44.sp
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = eyebrow,
            fontFamily = ty.labelFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            letterSpacing = 1.1.sp,
            color = accent
        )
        Text(
            text = headline,
            fontSize = headlineSize,
            lineHeight = headlineSize * 1.08f,
            fontFamily = ty.wrappedStatisticsFontFamily,
            fontWeight = FontWeight.ExtraBold,
            color = c.textPrimary
        )
        Text(
            text = subline,
            fontFamily = ty.resolveBodyFont(subline),
            fontSize = 15.sp,
            color = c.textSecondary,
            lineHeight = 22.sp
        )
    }
}
