package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemedBarChart
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.ThemedHeroCounter
import com.reelwrapped.app.ui.theme.WrappizTheme
import com.reelwrapped.app.ui.theme.WrappizWordmark
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(
    status: LiveTrackingStatus,
    dailyStats: List<DailyStatEntity>,
    sessions: List<TrackingSessionEntity>,
    recap: WrappedRecapSummary,
    onOpenInstagram: () -> Unit,
    onStartTracking: () -> Unit,
    onTogglePause: () -> Unit,
    onSetFloatingCounter: (Boolean) -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenWidgetStudio: () -> Unit = {}
) {
    val haptic = LocalHapticFeedback.current
    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val ty = WrappizTheme.typography

    val todayDate = remember { LocalDate.now() }
    val todayLabel = remember(todayDate) {
        todayDate.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val yesterdayIso = todayDate.minusDays(1).toString()
    val yesterdayStat = dailyStats.firstOrNull { it.dateIso == yesterdayIso }
    val deltaVsYesterday = yesterdayStat?.let { status.todayReelsCount - it.totalTransitions }

    val longestSessionMins = sessions
        .filter { it.endedAtMs != null && it.endedAtMs >= it.startedAtMs }
        .maxOfOrNull { (it.endedAtMs!! - it.startedAtMs) / 60000L } ?: 0L

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.md)
    ) {
        // Signature Header: WrappiZ Wordmark, Date, Greeting, Status & Profile Avatar
        item {
            Spacer(Modifier.height(RWSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    WrappizWordmark(fontSize = 28.sp)
                    Text(
                        text = "$greeting · $todayLabel",
                        fontFamily = ty.bodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(
                        status = status.serviceStatus,
                        accessibilityOk = accessibilityOk,
                        onClick = if (!accessibilityOk) onOpenOnboarding else onOpenProfile
                    )
                    IconButton(
                        onClick = onOpenThemePicker,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(c.surface)
                            .border(1.dp, c.border, CircleShape)
                    ) {
                        Icon(
                            Icons.Default.Palette,
                            contentDescription = "Appearance & 14 Themes",
                            tint = c.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (status.googleAuthSignedIn) c.primary else c.heroBackground)
                            .border(1.dp, c.border, CircleShape)
                            .clickable(onClick = onOpenProfile),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (status.googleAuthSignedIn) "G" else "W",
                            fontFamily = ty.brandFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = if (status.googleAuthSignedIn) c.onPrimary else c.textPrimary
                        )
                    }
                }
            }
        }

        // Permission / Setup Attention Banner
        if (!accessibilityOk || !status.instagramInstalled || status.serviceStatus == TrackingServiceStatus.STOPPED) {
            item {
                ThemedCard(onClick = onOpenOnboarding) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = when {
                                !status.instagramInstalled -> "Instagram not detected"
                                status.serviceStatus == TrackingServiceStatus.STOPPED && !accessibilityOk -> "Reel tracking is stopped"
                                else -> "One-time tracking setup"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = c.accentText
                        )
                        Text(
                            text = when {
                                !status.instagramInstalled -> "Install Instagram (com.instagram.android) to begin counting Reels."
                                status.serviceStatus == TrackingServiceStatus.STOPPED && !accessibilityOk ->
                                    "Accessibility Service is disabled and all history is safely preserved. Payment & railway apps (like IRCTC) can be used freely. Tap to re-enable in Android Accessibility Settings when ready."
                                else -> "Grant Accessibility permission once so WrappiZ detects Reels automatically whenever you open Instagram."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.textSecondary
                        )
                    }
                }
            }
        }

        // Optional Theme Onboarding Card (always skippable)
        if (!status.hasCompletedThemeOnboarding) {
            item {
                ThemedCard(onClick = onOpenThemePicker) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Make it yours.", style = MaterialTheme.typography.titleMedium, color = c.accentText)
                            Text("14 styles. One WrappiZ. Tap to preview or keep Sunset Social.", fontSize = 12.sp, color = c.textSecondary)
                        }
                        Icon(Icons.Default.Palette, contentDescription = null, tint = c.primary)
                    }
                }
            }
        }

        // Main Hero (Peach Sunset Layered illustration + Dominant Bricolage Grotesque Count)
        item {
            ThemedHeroCounter(
                count = status.todayReelsCount,
                durationMs = status.todayDurationMs,
                deltaVsYesterday = deltaVsYesterday,
                isLiveTracking = status.serviceStatus == TrackingServiceStatus.RUNNING
            )
        }

        // Primary Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onOpenInstagram()
                    },
                    enabled = status.instagramInstalled,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp),
                    shape = RoundedCornerShape(s.buttonCornerDp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary
                    )
                ) {
                    Text(
                        text = "Open Instagram",
                        fontFamily = ty.buttonFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        when {
                            !accessibilityOk -> onOpenOnboarding()
                            !status.trackingEnabled -> onStartTracking()
                            else -> onTogglePause()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    shape = RoundedCornerShape(s.buttonCornerDp)
                ) {
                    Icon(
                        imageVector = if (!accessibilityOk || !status.trackingEnabled || status.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = c.textPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            !accessibilityOk -> "Enable"
                            !status.trackingEnabled -> "Start"
                            status.isPaused -> "Resume"
                            else -> "Pause"
                        },
                        fontFamily = ty.buttonFontFamily,
                        color = c.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Floating Counter Toggle (default OFF)
        item {
            ThemedCard(onClick = { onSetFloatingCounter(!status.floatingCounterEnabled) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Scroll Island Overlay",
                            fontFamily = ty.titleFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary
                        )
                        Text(
                            text = if (status.floatingCounterEnabled) {
                                "On · Live counter over Instagram Reels"
                            } else {
                                "Off · Reels & session timer track quietly in background"
                            },
                            fontFamily = ty.bodyFontFamily,
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                    }
                    Switch(
                        checked = status.floatingCounterEnabled,
                        onCheckedChange = onSetFloatingCounter
                    )
                }
            }
        }

        // Contextual Home Screen Widget Studio entry
        item {
            ThemedCard(onClick = onOpenWidgetStudio) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Home Screen Widgets",
                            fontFamily = ty.titleFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.textPrimary
                        )
                        Text(
                            text = "Add custom 14-theme counter, timer, weekly & Scroll DNA widgets",
                            fontFamily = ty.bodyFontFamily,
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                    }
                    Text(
                        text = "Widget Studio →",
                        fontFamily = ty.buttonFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.primary
                    )
                }
            }
        }

        // Weekly Rhythm Interactive Chart
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "WEEKLY RHYTHM",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accentText
                    )
                    ThemedBarChart(
                        dailyStats = dailyStats.take(7).reversed(),
                        emptyMessage = "Your 7-day rhythm populates automatically as you watch Reels.",
                        allowDurationToggle = true
                    )
                }
            }
        }

        // Additional Insights (4 concise signals, never overcrowded)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactInsightTile(
                    modifier = Modifier.weight(1f),
                    label = "SESSIONS",
                    value = "${sessions.size}",
                    accent = c.textPrimary
                )
                CompactInsightTile(
                    modifier = Modifier.weight(1f),
                    label = "LONGEST",
                    value = "${longestSessionMins}m",
                    accent = c.accentText
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactInsightTile(
                    modifier = Modifier.weight(1f),
                    label = "PEAK HOUR",
                    value = recap.scrollDna.peakHour24?.let { "${it}:00" } ?: "—",
                    accent = c.textPrimary
                )
                val reliableGenre = recap.topGenre?.takeIf { it != "UNKNOWN" }
                CompactInsightTile(
                    modifier = Modifier.weight(1f),
                    label = "TOP CATEGORY",
                    value = reliableGenre ?: "Calibrating",
                    accent = if (reliableGenre != null) c.primary else c.textSecondary
                )
            }
        }

        // Warm-Yellow Editorial Wrapped Section ("That's so you.")
        item {
            ThemedCard(
                backgroundColor = c.wrappedBackground,
                onClick = onOpenWrapped
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "WRAPPED PREVIEW",
                            fontFamily = ty.labelFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            letterSpacing = 1.1.sp,
                            color = c.wrappedAccent
                        )
                        Text(
                            text = "That's so you.",
                            fontFamily = ty.wrappedHeadlineFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp,
                            color = c.textPrimary
                        )
                        Text(
                            text = if (recap.totalTransitions > 0) {
                                "${recap.reelPersonality} · ${recap.totalTransitions} tracked Reels across ${recap.trackedDateRange}"
                            } else {
                                "Watch Reels in Instagram to unlock your personalised recap cards — no fake stats, ever."
                            },
                            fontFamily = ty.bodyFontFamily,
                            fontSize = 13.sp,
                            color = c.textSecondary
                        )
                        Text(
                            text = if (recap.totalTransitions > 0) "Open Wrapped Story →" else "Explore Wrapped →",
                            fontFamily = ty.buttonFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = c.accentText
                        )
                    }
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = c.wrappedAccent,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Spacer(Modifier.height(RWSpacing.lg))
        }
    }
}

@Composable
private fun CompactInsightTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color
) {
    val c = WrappizTheme.colors
    val ty = WrappizTheme.typography
    ThemedCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = label,
                fontFamily = ty.labelFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = c.textSecondary
            )
            Text(
                text = value,
                fontFamily = ty.statisticsFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StatusChip(
    status: TrackingServiceStatus,
    accessibilityOk: Boolean,
    onClick: () -> Unit
) {
    val c = WrappizTheme.colors
    val (label, dotColor) = when {
        status == TrackingServiceStatus.STOPPED && !accessibilityOk -> "Stopped" to c.error
        !accessibilityOk -> "Setup" to c.error
        status == TrackingServiceStatus.RUNNING -> "Live" to c.success
        status == TrackingServiceStatus.STANDBY -> "Standby" to c.primary
        status == TrackingServiceStatus.PAUSED -> "Paused" to c.wrappedAccent
        else -> "Ready" to c.textSecondary
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(WrappizTheme.shapes.chipCornerDp))
            .background(c.surface)
            .border(1.dp, c.border, RoundedCornerShape(WrappizTheme.shapes.chipCornerDp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            fontFamily = WrappizTheme.typography.navigationFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = c.textPrimary
        )
    }
}
