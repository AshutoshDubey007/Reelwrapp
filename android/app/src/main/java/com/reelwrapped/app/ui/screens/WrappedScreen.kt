package com.reelwrapped.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.ui.AnalyticsScope
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing
import kotlinx.coroutines.delay

@Composable
fun WrappedScreen(
    profiles: List<InstagramProfileEntity>,
    analyticsScope: AnalyticsScope,
    onSelectAnalyticsScope: (AnalyticsScope) -> Unit,
    wrappedPeriod: WrappedPeriod,
    onSelectWrappedPeriod: (WrappedPeriod) -> Unit,
    excludeUsernamesByDefault: Boolean,
    recap: WrappedRecapSummary,
    onSharePng: (includeCreator: Boolean, includeAccountUsername: Boolean) -> Unit,
    onShareMp4: (includeCreator: Boolean, includeAccountUsername: Boolean) -> Unit,
    onExportJson: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val slideCount = 6
    var currentSlide by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var includeCreator by remember(excludeUsernamesByDefault) { mutableStateOf(!excludeUsernamesByDefault) }
    var includeAccountUsername by remember(excludeUsernamesByDefault) { mutableStateOf(!excludeUsernamesByDefault) }

    val themeAccent = when (recap.topGenre) {
        "GAMING" -> Color(0xFF38BDF8)
        "FITNESS" -> RWColors.Accent
        "MUSIC", "DANCE" -> RWColors.Secondary
        "COMEDY", "MEMES" -> Color(0xFFFACC15)
        "TECHNOLOGY", "ARTIFICIAL_INTELLIGENCE" -> RWColors.Primary
        "TRAVEL" -> RWColors.Success
        else -> RWColors.Primary
    }

    LaunchedEffect(isPlaying, currentSlide) {
        if (isPlaying && currentSlide < slideCount - 1) {
            delay(4500L)
            currentSlide += 1
        } else if (isPlaying && currentSlide == slideCount - 1) {
            isPlaying = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md, vertical = RWSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnalyticsScopeFilterBar(
            profiles = profiles,
            selectedScope = analyticsScope,
            onSelectScope = onSelectAnalyticsScope
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WrappedPeriod.entries.forEach { period ->
                val selected = period == wrappedPeriod
                Text(
                    text = period.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) Color(0xFF0D0D10) else RWColors.TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) RWColors.Secondary else RWColors.Surface)
                        .clickable { onSelectWrappedPeriod(period) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        // 9:16 Immersive Story Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(28.dp))
                .background(RWColors.Surface)
        ) {
            // Distinct Geometric Canvas Backdrop per slide
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (currentSlide) {
                    0 -> {
                        drawCircle(
                            color = themeAccent.copy(alpha = 0.14f),
                            radius = size.width * 0.55f,
                            center = Offset(size.width * 0.85f, size.height * 0.2f)
                        )
                        drawCircle(
                            color = RWColors.Secondary.copy(alpha = 0.18f),
                            radius = size.width * 0.35f,
                            center = Offset(size.width * 0.15f, size.height * 0.8f),
                            style = Stroke(width = 6f)
                        )
                    }
                    1 -> {
                        for (i in 1..4) {
                            drawCircle(
                                color = RWColors.Secondary.copy(alpha = 0.12f * i / 4f),
                                radius = size.width * 0.18f * i,
                                center = Offset(size.width * 0.5f, size.height * 0.55f),
                                style = Stroke(width = 3f)
                            )
                        }
                    }
                    2 -> {
                        for (i in 0..5) {
                            drawLine(
                                color = themeAccent.copy(alpha = 0.12f),
                                start = Offset(0f, size.height * (0.2f + i * 0.12f)),
                                end = Offset(size.width, size.height * (0.12f + i * 0.12f)),
                                strokeWidth = 4f
                            )
                        }
                    }
                    else -> {
                        drawCircle(
                            color = themeAccent.copy(alpha = 0.16f),
                            radius = size.width * 0.45f,
                            center = Offset(size.width * 0.5f, size.height * 0.3f)
                        )
                    }
                }
            }

            // Tap zones for left/right story navigation (disabled on final share slide)
            if (currentSlide < slideCount - 1) {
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
                                if (currentSlide < slideCount - 1) currentSlide++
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
                // Top Story Progress Bars + Controls
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        repeat(slideCount) { idx ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (idx <= currentSlide) themeAccent else RWColors.SurfaceElevated
                                    )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = recap.trackedDateRange,
                            fontSize = 11.sp,
                            color = RWColors.TextSecondary
                        )
                        Row {
                            IconButton(onClick = { isPlaying = !isPlaying }) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause Story",
                                    tint = RWColors.TextPrimary
                                )
                            }
                            IconButton(onClick = {
                                currentSlide = 0
                                isPlaying = true
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Replay,
                                    contentDescription = "Replay Story",
                                    tint = RWColors.TextPrimary
                                )
                            }
                        }
                    }
                }

                // Kinetic Slide Body
                AnimatedContent(
                    targetState = currentSlide,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "storySlide"
                ) { slide ->
                    when (slide) {
                        0 -> StorySlideLayout(
                            eyebrow = "TOTAL ENCOUNTERED",
                            headline = "${recap.totalTransitions}",
                            subline = "Reels watched across ${recap.uniqueMetadataRecords} unique records",
                            accent = themeAccent
                        )
                        1 -> StorySlideLayout(
                            eyebrow = "TIME & PEAK HOUR",
                            headline = "${recap.totalDurationMinutes} min",
                            subline = "Peak scrolling hour: ${recap.scrollDna.peakHour24?.let { "${it}:00" } ?: "Unavailable"} · ${recap.scrollDna.peakWeekday ?: ""}",
                            accent = RWColors.Secondary
                        )
                        2 -> StorySlideLayout(
                            eyebrow = "TOP CREATOR & AUDIO",
                            headline = recap.topCreator?.let { "@$it" } ?: "Unavailable",
                            subline = "Audio Era: ${recap.audioEra.topAudioLabel ?: "No audio metadata yet"}",
                            accent = RWColors.Accent
                        )
                        3 -> StorySlideLayout(
                            eyebrow = "REEL PERSONALITY",
                            headline = recap.reelPersonality,
                            subline = "Top Genre: ${recap.topGenre ?: "Unknown"} · Repeat Rate: ${recap.scrollDna.repeatRatePercent}%",
                            accent = themeAccent
                        )
                        4 -> StorySlideLayout(
                            eyebrow = "ALGORITHM EVOLUTION",
                            headline = recap.algorithmEvolutionNote,
                            subline = "Coverage: Creator ${recap.coverage.creatorCoveragePercent}% · Caption ${recap.coverage.captionCoveragePercent}% · Genre ${recap.coverage.genreCoveragePercent}%",
                            accent = RWColors.Primary
                        )
                        else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("SHARE YOUR WRAPPED", style = MaterialTheme.typography.labelSmall, color = themeAccent)
                            Text(
                                text = recap.accountLabel?.let { "$it · ${wrappedPeriod.label}" } ?: "Ready to Post",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Include @username on card", fontSize = 13.sp, color = RWColors.TextPrimary)
                                Switch(checked = includeAccountUsername, onCheckedChange = { includeAccountUsername = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Include @creator handle", fontSize = 13.sp, color = RWColors.TextPrimary)
                                Switch(checked = includeCreator, onCheckedChange = { includeCreator = it })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onSharePng(includeCreator, includeAccountUsername) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = RWColors.Secondary)
                                ) {
                                    Text("Share PNG")
                                }
                                Button(
                                    onClick = { onShareMp4(includeCreator, includeAccountUsername) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
                                ) {
                                    Text("Share MP4")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { currentSlide = 0 },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Back to Start", color = RWColors.TextPrimary)
                                }
                                OutlinedButton(
                                    onClick = onExportJson,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Export JSON", color = RWColors.TextPrimary)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = if (currentSlide < slideCount - 1) "Tap right to continue · Tap left to go back" else "ReelWrapped · Metadata-only",
                    fontSize = 11.sp,
                    color = RWColors.TextSecondary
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
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(eyebrow, style = MaterialTheme.typography.labelSmall, color = accent)
        Text(
            text = headline,
            fontSize = 40.sp,
            lineHeight = 44.sp,
            fontWeight = FontWeight.Black,
            color = RWColors.TextPrimary
        )
        Text(subline, fontSize = 15.sp, color = RWColors.TextSecondary, lineHeight = 22.sp)
    }
}
