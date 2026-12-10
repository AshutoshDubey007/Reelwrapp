package com.reelwrapped.app.ui.screens

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing
import java.time.LocalDate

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
    onSelectTrackingProfile: (String?) -> Unit,
    onDetectInInstagram: () -> Unit,
    onAssociateCandidate: (com.reelwrapped.app.tracking.PendingAccountCandidate) -> Unit,
    onDeclineCandidate: (String) -> Unit,
    onDismissNotice: () -> Unit,
    onOpenLinkProfile: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings
    val animatedCount by animateIntAsState(
        targetValue = status.todayReelsCount,
        animationSpec = tween(durationMillis = 220),
        label = "reelCount"
    )

    val yesterdayIso = LocalDate.now().minusDays(1).toString()
    val yesterdayStat = dailyStats.firstOrNull { it.dateIso == yesterdayIso }
    val deltaVsYesterday = yesterdayStat?.let { status.todayReelsCount - it.totalTransitions }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.lg)
    ) {
        // Top Header
        item {
            Spacer(Modifier.height(RWSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildAnnotatedString {
                        append("Reel")
                        withStyle(SpanStyle(color = RWColors.Primary)) { append("Wrapped") }
                    },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = RWColors.TextPrimary
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusChip(
                        status = status.serviceStatus,
                        accessibilityOk = accessibilityOk,
                        onClick = if (!accessibilityOk) onOpenOnboarding else onOpenProfile
                    )
                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(RWColors.Surface)
                    ) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = "Profile & Settings",
                            tint = RWColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Permission / Setup Attention Banner (only shown once if Accessibility not yet granted)
        if (!accessibilityOk || !status.instagramInstalled) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RWColors.Surface)
                        .clickable { onOpenOnboarding() }
                        .padding(RWSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (!status.instagramInstalled) "Instagram not detected" else "One-time setup",
                        style = MaterialTheme.typography.titleMedium,
                        color = RWColors.Accent
                    )
                    Text(
                        text = if (!status.instagramInstalled) {
                            "Install Instagram (com.instagram.android) to start tracking Reels."
                        } else {
                            "Grant Accessibility permission once so ReelWrapped tracks automatically whenever you open Instagram."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Active Instagram Tracking Account Switcher
        item {
            ActiveTrackingAccountBar(
                status = status,
                onSelectTrackingProfile = onSelectTrackingProfile,
                onDetectInInstagram = onDetectInInstagram,
                onAddProfile = onOpenLinkProfile
            )
            val newCand = status.pendingNewAccountCandidate
            if (newCand != null) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(RWColors.Surface)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("NEW ACCOUNT DETECTED ON THIS DEVICE", style = MaterialTheme.typography.labelSmall, color = RWColors.Secondary)
                    Text(
                        text = "@${newCand.username} was observed (${(newCand.confidence * 100).toInt()}%). Reels stay unassigned until confirmed.",
                        fontSize = 12.sp,
                        color = RWColors.TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onAssociateCandidate(newCand) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RWColors.Primary, contentColor = Color(0xFF0D0D10))
                        ) {
                            Text("Associate", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onDeclineCandidate(newCand.username) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Decline", fontSize = 12.sp, color = RWColors.TextPrimary)
                        }
                    }
                }
            }
            val notice = status.lastVerificationNotice
            if (!notice.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(RWColors.Surface)
                        .clickable { onDismissNotice() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(notice, fontSize = 12.sp, color = RWColors.Primary, modifier = Modifier.weight(1f))
                    Text("Dismiss", fontSize = 11.sp, color = RWColors.TextSecondary)
                }
            }
        }

        // Hero Statistic
        item {
            val activeUser = status.attribution.activeProfileId?.let { id ->
                status.profiles.firstOrNull { it.id == id }?.username
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = activeUser?.let { "TODAY'S REELS · @$it" } ?: "TODAY'S REELS · UNASSIGNED",
                    style = MaterialTheme.typography.labelSmall
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "$animatedCount",
                        style = MaterialTheme.typography.displayLarge
                    )
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        val mins = status.todayDurationMs / 60000L
                        val secs = (status.todayDurationMs % 60000L) / 1000L
                        Text(
                            text = "${mins}m ${secs}s scrolling",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RWColors.Secondary
                        )
                        if (deltaVsYesterday != null) {
                            val prefix = if (deltaVsYesterday >= 0) "+" else ""
                            Text(
                                text = "$prefix$deltaVsYesterday vs yesterday",
                                fontSize = 12.sp,
                                color = RWColors.TextSecondary
                            )
                        }
                    }
                }
            }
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
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RWColors.Primary,
                        contentColor = Color(0xFF0D0D10)
                    )
                ) {
                    Text("Open Instagram", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (!status.trackingEnabled) onStartTracking() else onTogglePause()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    Icon(
                        imageVector = if (!status.trackingEnabled || status.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = RWColors.TextPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            !status.trackingEnabled -> "Start"
                            status.isPaused -> "Resume"
                            else -> "Pause"
                        },
                        color = RWColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Floating Counter Toggle (default OFF; background counting runs automatically)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(RWColors.Surface)
                    .clickable { onSetFloatingCounter(!status.floatingCounterEnabled) }
                    .padding(horizontal = RWSpacing.md, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Floating Counter",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RWColors.TextPrimary
                    )
                    Text(
                        text = if (status.floatingCounterEnabled) {
                            "On · Scroll Island appears over Instagram Reels"
                        } else {
                            "Off · Reels still count in background"
                        },
                        fontSize = 12.sp,
                        color = RWColors.TextSecondary
                    )
                }
                Switch(
                    checked = status.floatingCounterEnabled,
                    onCheckedChange = onSetFloatingCounter
                )
            }
        }

        // Weekly Activity Bars (real DailyStatEntity data)
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("LAST 7 DAYS", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(12.dp))
            WeeklyBarsChart(dailyStats = dailyStats.take(7).reversed())
        }

        // Recent Session & Peak Hour
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("PEAK HOUR", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = recap.scrollDna.peakHour24?.let { "${it}:00" } ?: "—",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = RWColors.TextPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("LAST SESSION", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(4.dp))
                    val latest = sessions.firstOrNull()
                    val sessionReels = if (latest != null && latest.endedAtMs == null) {
                        maxOf(latest.reelCount, status.currentSessionReelsCount)
                    } else {
                        latest?.reelCount ?: status.currentSessionReelsCount
                    }
                    Text(
                        text = if (latest == null && status.currentSessionReelsCount == 0) "No sessions" else "$sessionReels Reels",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = RWColors.TextPrimary
                    )
                }
            }
        }

        // Wrapped Preview Banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(RWColors.Surface)
                    .clickable { onOpenWrapped() }
                    .padding(RWSpacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("WRAPPED STORY", style = MaterialTheme.typography.labelSmall, color = RWColors.Secondary)
                    Text(
                        text = recap.reelPersonality,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap to play your full-screen Recap story",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = RWColors.Primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(RWSpacing.lg))
        }
    }
}

@Composable
private fun StatusChip(
    status: TrackingServiceStatus,
    accessibilityOk: Boolean,
    onClick: () -> Unit
) {
    val (label, dotColor) = when {
        !accessibilityOk -> "Setup" to RWColors.Accent
        status == TrackingServiceStatus.RUNNING -> "Live" to RWColors.Success
        status == TrackingServiceStatus.PAUSED -> "Paused" to RWColors.Accent
        else -> "Ready" to RWColors.TextSecondary
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(RWColors.Surface)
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
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RWColors.TextPrimary)
    }
}

@Composable
private fun WeeklyBarsChart(dailyStats: List<DailyStatEntity>) {
    if (dailyStats.isEmpty()) {
        Text(
            text = "Your 7-day activity will appear here as you watch Reels.",
            style = MaterialTheme.typography.bodyMedium
        )
        return
    }
    val byDate = dailyStats.associateBy { it.dateIso }
    val today = LocalDate.now()
    val sevenDays = (6L downTo 0L).map { offset ->
        val date = today.minusDays(offset)
        val iso = date.toString()
        iso to (byDate[iso]?.totalTransitions ?: 0)
    }
    val maxVal = (sevenDays.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            sevenDays.forEach { (_, count) ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (count > 0) "$count" else "",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RWColors.Primary
                    )
                }
            }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val slotCount = sevenDays.size
            val slotWidth = size.width / slotCount
            val barWidth = (slotWidth * 0.44f).coerceAtMost(28.dp.toPx()).coerceAtLeast(8f)
            sevenDays.forEachIndexed { idx, (iso, count) ->
                val isToday = iso == today.toString()
                val ratio = count.toFloat() / maxVal
                val barHeight = if (count > 0) (size.height * ratio).coerceAtLeast(10f) else 4.dp.toPx()
                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                val y = size.height - barHeight
                drawRoundRect(
                    color = when {
                        count == 0 -> RWColors.SurfaceElevated
                        isToday -> RWColors.Primary
                        else -> RWColors.Secondary.copy(alpha = 0.75f)
                    },
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            sevenDays.forEach { (iso, _) ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = iso.takeLast(2),
                        fontSize = 11.sp,
                        color = if (iso == today.toString()) RWColors.TextPrimary else RWColors.TextSecondary,
                        fontWeight = if (iso == today.toString()) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
