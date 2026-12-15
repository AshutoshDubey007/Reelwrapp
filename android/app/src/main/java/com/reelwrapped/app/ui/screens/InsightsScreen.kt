package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.reelwrapped.app.data.local.NameCountTuple
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.ui.theme.CalendarHeatmapCard
import com.reelwrapped.app.ui.theme.HourlyDistributionChart
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemedBarChart
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.ThemedEmptyState
import com.reelwrapped.app.ui.theme.ThemedLineChart
import com.reelwrapped.app.ui.theme.WrappizTheme
import java.text.NumberFormat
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
    dailyStats: List<DailyStatEntity>,
    sessions: List<TrackingSessionEntity>,
    recentReels: List<RecognizedReelEntity>,
    topCreators: List<NameCountTuple>,
    topAudio: List<NameCountTuple>,
    topGenres: List<NameCountTuple>,
    recap: WrappedRecapSummary,
    onCorrectReelCategory: (Long, GenreCategory) -> Unit = { _, _ -> }
) {
    var selectedRange by remember { mutableStateOf(InsightsRange.WEEKLY) }
    var showCorrections by remember { mutableStateOf(false) }
    var editingReel by remember { mutableStateOf<RecognizedReelEntity?>(null) }
    val cutoffDate = LocalDate.now().minusDays(selectedRange.days - 1).toString()
    val filteredDays = dailyStats.filter { it.dateIso >= cutoffDate }
    val totalReels = filteredDays.sumOf { it.totalTransitions }
    val totalMins = filteredDays.sumOf { it.totalDurationMs } / 60000L
    val activeDaysInWindow = filteredDays.count { it.totalTransitions > 0 }.coerceAtLeast(1)
    val windowAvgPerDay = if (filteredDays.any { it.totalTransitions > 0 }) totalReels / activeDaysInWindow else 0
    val longestSessionMins = sessions
        .filter { it.endedAtMs != null && it.endedAtMs >= it.startedAtMs }
        .maxOfOrNull { (it.endedAtMs!! - it.startedAtMs) / 60000L } ?: 0L

    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val ty = WrappizTheme.typography
    val nf = remember { NumberFormat.getIntegerInstance() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.md)
    ) {
        item {
            Spacer(Modifier.height(RWSpacing.xs))
            Text("Insights", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Estimated scrolling duration is derived from visible Instagram Reels foreground sessions. WrappiZ does not analyse video pixels or audio waveforms.",
                fontFamily = ty.bodyFontFamily,
                fontSize = 11.sp,
                color = c.textSecondary
            )
            if (recap.hasLegacyContaminatedWarning || recap.includesImportedData) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (recap.hasLegacyContaminatedWarning) append("Includes historical tracked records. ")
                        if (recap.includesImportedData) append("Includes user-imported Instagram archive history.")
                    },
                    fontSize = 11.sp,
                    color = c.accentText
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InsightsRange.entries.forEach { range ->
                    val active = range == selectedRange
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(s.chipCornerDp))
                            .background(if (active) c.primary else c.surface)
                            .border(1.dp, if (active) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                            .clickable { selectedRange = range }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = range.label,
                            fontSize = 13.sp,
                            fontFamily = ty.labelFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.onPrimary else c.textSecondary
                        )
                    }
                }
            }
        }

        // Core Overview Metrics
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCol("REELS (${selectedRange.label})", nf.format(totalReels), c.textPrimary)
                        MetricCol("EST. SCROLLING", "${nf.format(totalMins)}m", c.accentText)
                        MetricCol("AVG/ACTIVE DAY", nf.format(windowAvgPerDay), c.primary)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCol("PEAK HOUR", recap.scrollDna.peakHour24?.let { "${it}:00" } ?: "—", c.textPrimary)
                        MetricCol("LONGEST SESSION", "${longestSessionMins}m", c.secondary)
                        MetricCol("CONSISTENCY", "${recap.consistencyPercent}%", c.primary)
                    }
                }
            }
        }

        // Rounded Daily Bar Chart (inspectable + Reels/Duration toggle)
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DAILY ACTIVITY BARS", style = MaterialTheme.typography.labelSmall, color = c.accentText)
                    ThemedBarChart(filteredDays.take(7).reversed(), "Watch Reels to unlock daily breakdown.", allowDurationToggle = true)
                }
            }
        }

        // Daily Trajectory Line Chart
        item {
            ThemedLineChart(filteredDays, "At least 1 tracked day needed to plot trend.")
        }

        // 28-Day Calendar Heatmap
        item {
            CalendarHeatmapCard(dailyStats)
        }

        // Hourly Activity Distribution
        item {
            HourlyDistributionChart(recap.scrollDna.hourlyDistribution)
        }

        // Category Rankings
        item {
            HorizontalDivider(color = c.divider)
            Spacer(Modifier.height(RWSpacing.sm))
            Text("OBSERVED CONTENT CATEGORIES (METADATA)", style = MaterialTheme.typography.labelSmall, color = c.accentText)
            Spacer(Modifier.height(4.dp))
            if (recap.totalTransitions > 0 || recap.sponsoredAppearancesCount > 0) {
                val adSuffix = if (recap.sponsoredAppearancesCount > 0) {
                    " · ${recap.sponsoredAppearancesCount} sponsored advertisements encountered separately"
                } else ""
                Text(
                    text = "${recap.totalTransitions} organic Reel appearances · ${recap.classifiedAppearancesCount} classified (${recap.coverage.genreCoveragePercent}% classification coverage) · ${recap.unclassifiedAppearancesCount} unknown$adSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Scroll DNA: ${recap.reelPersonality}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = c.primary
                )
                Spacer(Modifier.height(8.dp))
                if (recap.sponsoredAppearancesCount > 0) {
                    ThemedCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("SPONSORED ADVERTISEMENT FILTER (SEPARATE)", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            val freqText = if (recap.reelsBetweenAdsAverage > 0) {
                                " · ~1 ad per ${recap.reelsBetweenAdsAverage} organic Reels"
                            } else ""
                            Text(
                                text = "You encountered ${recap.sponsoredAppearancesCount} sponsored advertisements (~${recap.sponsoredDurationMinutes} min est. exposure$freqText). Sponsored ads are excluded from organic counts, categories, creators, and audio rankings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            val breakdown = recap.topCategoriesBreakdown
            val validGenres = topGenres.filter { it.name != "UNKNOWN" }
            if (breakdown.isEmpty() && validGenres.isEmpty()) {
                ThemedEmptyState(
                    title = "No classified categories yet",
                    subtitle = "Missing metadata never prevents Reel counting. Categories populate when Instagram exposes captions or hashtags."
                )
            } else if (breakdown.isNotEmpty()) {
                val maxG = breakdown.maxOf { it.appearances }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    breakdown.take(6).forEach { stat ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            RankedBarRow(label = stat.displayLabel, count = stat.appearances, maxCount = maxG, color = c.primary)
                            Text(
                                text = "${stat.percentOfClassified}% of classified · ${stat.percentOfAllDetected}% of all detected",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary
                            )
                        }
                    }
                    Text(
                        text = "Pattern over time: ${recap.algorithmEvolutionNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }
            } else {
                val maxG = validGenres.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    validGenres.take(5).forEach { g ->
                        RankedBarRow(
                            label = GenreCategory.fromStorageKey(g.name).displayName,
                            count = g.count,
                            maxCount = maxG,
                            color = c.primary
                        )
                    }
                }
            }
        }

        // Top Creators
        item {
            HorizontalDivider(color = c.divider)
            Spacer(Modifier.height(RWSpacing.sm))
            Text("MOST OBSERVED CREATORS", style = MaterialTheme.typography.labelSmall, color = c.secondary)
            Spacer(Modifier.height(8.dp))
            if (topCreators.isEmpty()) {
                ThemedEmptyState(
                    title = "No creator handles observed yet",
                    subtitle = "Creator handles only appear when visibly exposed in Instagram UI metadata."
                )
            } else {
                val maxC = topCreators.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topCreators.take(5).forEach { cr ->
                        RankedBarRow(label = "@${cr.name}", count = cr.count, maxCount = maxC, color = c.secondary)
                    }
                }
            }
        }

        // Top Audio Metadata
        item {
            HorizontalDivider(color = c.divider)
            Spacer(Modifier.height(RWSpacing.sm))
            Text("OBSERVED AUDIO LABELS", style = MaterialTheme.typography.labelSmall, color = c.accentText)
            Spacer(Modifier.height(8.dp))
            if (topAudio.isEmpty()) {
                ThemedEmptyState(
                    title = "No audio metadata yet",
                    subtitle = "Audio titles populate when Instagram exposes visible track labels."
                )
            } else {
                val maxA = topAudio.maxOf { it.count }.coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topAudio.take(5).forEach { a ->
                        RankedBarRow(label = a.name, count = a.count, maxCount = maxA, color = c.wrappedAccent)
                    }
                }
            }
        }

        // Session Duration Breakdown & History
        item {
            HorizontalDivider(color = c.divider)
            Spacer(Modifier.height(RWSpacing.sm))
            Text("RECENT VIEWING SESSIONS", style = MaterialTheme.typography.labelSmall, color = c.primary)
            Spacer(Modifier.height(8.dp))
            if (sessions.isEmpty()) {
                ThemedEmptyState(title = "No sessions yet", subtitle = "Open Instagram Reels to record your first session.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sessions.take(10).forEach { sess ->
                        SessionSummaryRow(session = sess)
                    }
                }
            }
        }

        // Metadata Coverage Honesty Card
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("METADATA COVERAGE & LOCAL CORRECTIONS", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    Text(
                        text = "Across ${recentReels.size} metadata records · Classified ${recap.classifiedAppearancesCount}/${recap.totalTransitions} appearances · Creator ${recap.coverage.creatorCoveragePercent}% · Caption ${recap.coverage.captionCoveragePercent}% · Audio ${recap.coverage.audioCoveragePercent}% · Category ${recap.coverage.genreCoveragePercent}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary
                    )
                    if (recentReels.isNotEmpty()) {
                        OutlinedButton(onClick = { showCorrections = !showCorrections }) {
                            Text(if (showCorrections) "Hide Observed Reel Classifications" else "Review / Correct Observed Categories")
                        }
                    }
                    if (showCorrections) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recentReels.take(15).forEach { reel ->
                                val genreLabel = GenreCategory.fromStorageKey(reel.primaryGenre).displayName
                                val snippet = reel.captionSnippet?.take(72)
                                    ?: reel.creatorUsername?.let { "@$it" }
                                    ?: reel.audioLabel
                                    ?: "No caption or creator metadata"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.background)
                                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                        .clickable { editingReel = reel }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = snippet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textPrimary
                                        )
                                        val confPct = (reel.detectionConfidence * 100f).toInt().coerceIn(0, 100)
                                        val suffix = if (reel.userCorrected) " · User Corrected" else " · ${confPct}% (${reel.classificationSource})"
                                        Text(
                                            text = "$genreLabel$suffix",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (reel.userCorrected) c.primary else c.textSecondary
                                        )
                                    }
                                    Text("Edit", style = MaterialTheme.typography.labelSmall, color = c.primary)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(RWSpacing.lg))
        }
    }

    editingReel?.let { target ->
        AlertDialog(
            onDismissRequest = { editingReel = null },
            title = { Text("Correct Reel Category") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = target.captionSnippet ?: target.creatorUsername?.let { "@$it" } ?: "Observed Reel #${target.id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            onCorrectReelCategory(target.id, GenreCategory.UNKNOWN)
                            editingReel = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mark as Unknown / Remove Category")
                    }
                    GenreCategory.entries
                        .filter { it != GenreCategory.UNKNOWN }
                        .forEach { cat ->
                            val isSelected = target.primaryGenre.equals(cat.name, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) c.heroBackground else c.surface)
                                    .clickable {
                                        onCorrectReelCategory(target.id, cat)
                                        editingReel = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(cat.displayName, color = c.textPrimary, style = MaterialTheme.typography.bodyMedium)
                                if (isSelected) Text("Selected", color = c.primary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingReel = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun MetricCol(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = WrappizTheme.colors.textSecondary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            fontFamily = WrappizTheme.typography.statisticsFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun RankedBarRow(label: String, count: Int, maxCount: Int, color: Color) {
    val c = WrappizTheme.colors
    val ty = WrappizTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = label,
                fontFamily = ty.resolveBodyFont(label),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = c.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${NumberFormat.getIntegerInstance().format(count)}x",
                fontFamily = ty.statisticsFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.textSecondary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(c.divider.copy(alpha = 0.5f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((count.toFloat() / maxCount).coerceIn(0.08f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun SessionSummaryRow(session: TrackingSessionEntity) {
    val c = WrappizTheme.colors
    val ty = WrappizTheme.typography
    val dateStr = remember(session.startedAtMs) {
        Instant.ofEpochMilli(session.startedAtMs)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))
    }
    val durSecs = (((session.endedAtMs ?: session.startedAtMs) - session.startedAtMs).coerceAtLeast(0L) / 1000L)
    val durLabel = if (durSecs >= 60L) "${durSecs / 60L}m est." else "${durSecs}s est."

    ThemedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$dateStr · ${session.reelCount} Reels · $durLabel",
                    fontFamily = ty.bodyFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary
                )
                Text(
                    text = session.dataQualityFlag,
                    fontFamily = ty.labelFontFamily,
                    fontSize = 11.sp,
                    color = c.textSecondary
                )
            }
            Text(
                text = "${session.reelCount}x",
                fontFamily = ty.statisticsFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = c.primary
            )
        }
    }
}
