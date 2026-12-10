package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.data.local.NameCountTuple
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.ui.AnalyticsScope
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.RWSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class InsightsRange(val label: String, val days: Long) {
    DAILY("Today", 1),
    WEEKLY("7D", 7),
    MONTHLY("30D", 30),
    YEARLY("1Y", 365)
}

@Composable
fun InsightsScreen(
    profiles: List<InstagramProfileEntity>,
    analyticsScope: AnalyticsScope,
    onSelectAnalyticsScope: (AnalyticsScope) -> Unit,
    dailyStats: List<DailyStatEntity>,
    sessions: List<TrackingSessionEntity>,
    recentReels: List<RecognizedReelEntity>,
    topCreators: List<NameCountTuple>,
    topAudio: List<NameCountTuple>,
    topGenres: List<NameCountTuple>,
    recap: WrappedRecapSummary,
    onAssignSessionToProfile: (TrackingSessionEntity, String?) -> Unit
) {
    var selectedRange by remember { mutableStateOf(InsightsRange.WEEKLY) }
    val cutoffDate = LocalDate.now().minusDays(selectedRange.days - 1).toString()
    val filteredDays = dailyStats.filter { it.dateIso >= cutoffDate }
    val totalReels = filteredDays.sumOf { it.totalTransitions }
    val totalMins = filteredDays.sumOf { it.totalDurationMs } / 60000L
    val longestSessionMins = sessions
        .filter { it.endedAtMs != null && it.endedAtMs >= it.startedAtMs }
        .maxOfOrNull { (it.endedAtMs!! - it.startedAtMs) / 60000L } ?: 0L

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.lg)
    ) {
        item {
            Spacer(Modifier.height(RWSpacing.sm))
            Text("Insights", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            AnalyticsScopeFilterBar(
                profiles = profiles,
                selectedScope = analyticsScope,
                onSelectScope = onSelectAnalyticsScope
            )
            if (recap.hasLegacyContaminatedWarning || recap.includesImportedData) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = buildString {
                        if (recap.hasLegacyContaminatedWarning) append("Includes pre-update historical data marked LEGACY_HISTORICAL. ")
                        if (recap.includesImportedData) append("Includes user-imported Instagram archive history.")
                    },
                    fontSize = 11.sp,
                    color = RWColors.Accent
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InsightsRange.entries.forEach { range ->
                    val active = range == selectedRange
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (active) RWColors.Primary else RWColors.Surface)
                            .clickable { selectedRange = range }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = range.label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) Color(0xFF0D0D10) else RWColors.TextSecondary
                        )
                    }
                }
            }
        }

        // Summary Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MetricCol("REELS", "$totalReels", RWColors.TextPrimary)
                MetricCol("DURATION", "${totalMins}m", RWColors.Secondary)
                MetricCol("LONGEST", "${longestSessionMins}m", RWColors.Primary)
                MetricCol("PEAK HOUR", recap.scrollDna.peakHour24?.let { "${it}:00" } ?: "—", RWColors.Accent)
            }
        }

        // Top Content Categories
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("CONTENT CATEGORIES", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
            Spacer(Modifier.height(10.dp))
            val validGenres = topGenres.filter { it.name != "UNKNOWN" }
            if (validGenres.isEmpty()) {
                EmptyMetadataNote("No classified genres yet. Categories appear automatically as captions, hashtags, or audio metadata are observed.")
            } else {
                val maxG = validGenres.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    validGenres.take(5).forEach { g ->
                        RankedBarRow(label = g.name, count = g.count, maxCount = maxG, color = RWColors.Primary)
                    }
                }
            }
        }

        // Top Creators
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("TOP CREATORS", style = MaterialTheme.typography.labelSmall, color = RWColors.Secondary)
            Spacer(Modifier.height(10.dp))
            if (topCreators.isEmpty()) {
                EmptyMetadataNote("No creator handles extracted yet. Handles appear when Instagram exposes visible creator labels.")
            } else {
                val maxC = topCreators.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topCreators.take(5).forEach { c ->
                        RankedBarRow(label = "@${c.name}", count = c.count, maxCount = maxC, color = RWColors.Secondary)
                    }
                }
            }
        }

        // Top Audio
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("TOP AUDIO (METADATA)", style = MaterialTheme.typography.labelSmall, color = RWColors.Accent)
            Spacer(Modifier.height(10.dp))
            if (topAudio.isEmpty()) {
                EmptyMetadataNote("No audio metadata extracted yet.")
            } else {
                val maxA = topAudio.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topAudio.take(5).forEach { a ->
                        RankedBarRow(label = a.name, count = a.count, maxCount = maxA, color = RWColors.Accent)
                    }
                }
            }
        }

        // Viewing History & Unassigned/Misattributed Session Reassignment
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("SESSION HISTORY & ATTRIBUTION", style = MaterialTheme.typography.labelSmall, color = RWColors.Primary)
            Spacer(Modifier.height(8.dp))
            if (sessions.isEmpty()) {
                EmptyMetadataNote("No sessions recorded in this scope yet.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.take(10).forEach { sess ->
                        SessionAttributionRow(
                            session = sess,
                            profiles = profiles,
                            onReassign = { targetId -> onAssignSessionToProfile(sess, targetId) }
                        )
                    }
                }
            }
        }

        // Metadata Recognition Coverage
        item {
            HorizontalDivider(color = RWColors.Divider)
            Spacer(Modifier.height(RWSpacing.md))
            Text("METADATA RECOGNITION COVERAGE", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Based on ${recentReels.size} tracked Reel records · Creator ${recap.coverage.creatorCoveragePercent}% · Caption ${recap.coverage.captionCoveragePercent}% · Audio ${recap.coverage.audioCoveragePercent}% · Genre ${recap.coverage.genreCoveragePercent}%",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(RWSpacing.lg))
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun RankedBarRow(label: String, count: Int, maxCount: Int, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = RWColors.TextPrimary, modifier = Modifier.weight(1f))
            Text("${count}x", fontSize = 13.sp, color = RWColors.TextSecondary)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(RWColors.Surface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((count.toFloat() / maxCount).coerceIn(0.08f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun EmptyMetadataNote(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(RWColors.Surface)
            .padding(14.dp)
    )
}

@Composable
private fun SessionAttributionRow(
    session: TrackingSessionEntity,
    profiles: List<InstagramProfileEntity>,
    onReassign: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val owner = session.profileId?.let { id -> profiles.firstOrNull { it.id == id } }
    val dateStr = remember(session.startedAtMs) {
        Instant.ofEpochMilli(session.startedAtMs)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))
    }
    val durMins = ((session.endedAtMs ?: session.startedAtMs) - session.startedAtMs).coerceAtLeast(0L) / 60000L

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(RWColors.Surface)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$dateStr · ${session.reelCount} Reels · ${durMins}m",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = RWColors.TextPrimary
                )
                Text(
                    text = if (owner != null) "@${owner.username} (${session.attributionStatus})" else "Unassigned (${session.dataQualityFlag})",
                    fontSize = 11.sp,
                    color = if (owner == null) RWColors.Accent else RWColors.TextSecondary
                )
            }
            Text("Assign", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = RWColors.Primary)
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = RWColors.SurfaceElevated
        ) {
            profiles.forEach { p ->
                DropdownMenuItem(
                    text = { Text("${p.displayName} (@${p.username})", color = RWColors.TextPrimary) },
                    onClick = {
                        expanded = false
                        onReassign(p.id)
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Mark Unassigned", color = RWColors.Accent) },
                onClick = {
                    expanded = false
                    onReassign(null)
                }
            )
        }
    }
}
