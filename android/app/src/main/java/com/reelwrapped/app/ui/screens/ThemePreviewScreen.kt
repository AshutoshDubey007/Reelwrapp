package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.ThemedBackgroundCanvas
import com.reelwrapped.app.ui.theme.ThemedBarChart
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.ThemedHeroCounter
import com.reelwrapped.app.ui.theme.WrappizTheme

enum class PreviewTargetMode(val applyLabel: String) {
    APP_THEME("Apply App Theme"),
    SCROLL_ISLAND("Use for Scroll Island"),
    WRAPPED_EXPORT("Use for Wrapped Export")
}

@Composable
fun ThemePreviewScreen(
    initialThemeId: ThemeId,
    initialVariant: ThemeVariant,
    decorativeAnimations: Boolean,
    liveStatus: LiveTrackingStatus,
    realDailyStats: List<DailyStatEntity>,
    realRecap: WrappedRecapSummary,
    targetMode: PreviewTargetMode = PreviewTargetMode.APP_THEME,
    onApplyTheme: (ThemeId, ThemeVariant) -> Unit,
    onClose: () -> Unit
) {
    var previewThemeId by remember(initialThemeId) { mutableStateOf(initialThemeId) }
    var previewVariant by remember(initialVariant) { mutableStateOf(initialVariant) }
    var previewSurfaceTab by remember { mutableIntStateOf(0) } // 0=Home, 1=Insights, 2=Wrapped, 3=Scroll Island, 4=Nav Bar

    val hasRealData = realRecap.totalTransitions > 0 || liveStatus.todayReelsCount > 0
    val previewStats = remember(hasRealData, realDailyStats) {
        if (hasRealData && realDailyStats.isNotEmpty()) realDailyStats else ThemeRegistry.illustrativePreviewDailyStats()
    }
    val previewRecap = remember(hasRealData, realRecap) {
        if (hasRealData && realRecap.totalTransitions > 0) realRecap else ThemeRegistry.illustrativePreviewRecap()
    }
    val previewCount = if (hasRealData) liveStatus.todayReelsCount else 42
    val previewDurationMs = if (hasRealData) liveStatus.todayDurationMs else 1_120_000L

    WrappizTheme(
        themeId = previewThemeId,
        variant = previewVariant,
        decorativeAnimations = decorativeAnimations
    ) {
        val c = WrappizTheme.colors
        val s = WrappizTheme.shapes
        val def = WrappizTheme.definition
        val overlayStyle = WrappizTheme.overlayStyle

        Box(modifier = Modifier.fillMaxSize()) {
            ThemedBackgroundCanvas()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = RWSpacing.md, vertical = RWSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE PREVIEW · ${def.id.displayName.uppercase()}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = c.primary
                        )
                        Text(
                            text = if (hasRealData) "Using your real tracked data" else "Illustrative preview data (no records modified)",
                            fontSize = 11.sp,
                            color = c.textSecondary
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Close Preview", tint = c.textPrimary)
                    }
                }

                // Switch between all 14 themes inline inside preview
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ThemeRegistry.allThemes.forEach { item ->
                        val active = item.id == previewThemeId
                        Text(
                            text = item.id.displayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.onPrimary else c.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(s.chipCornerDp))
                                .background(if (active) c.primary else c.surface)
                                .border(1.dp, if (active) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                                .clickable { previewThemeId = item.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Variant switcher
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThemeVariant.entries.forEach { v ->
                        val active = v == previewVariant
                        Text(
                            text = v.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.onSecondary else c.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(s.chipCornerDp))
                                .background(if (active) c.secondary else c.surface)
                                .clickable { previewVariant = v }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Preview Surface Tabs
                val tabs = listOf("Home", "Insights", "Wrapped", "Scroll Island", "Nav Bar")
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val selected = idx == previewSurfaceTab
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) c.onPrimary else c.textPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(s.chipCornerDp))
                                .background(if (selected) c.primary else c.surfaceElevated)
                                .clickable { previewSurfaceTab = idx }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                // Surface Preview Stage
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (previewSurfaceTab) {
                        0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            ThemedHeroCounter(
                                count = previewCount,
                                durationMs = previewDurationMs,
                                deltaVsYesterday = if (hasRealData) null else 8
                            )
                            ThemedCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("LAST 7 DAYS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.primary)
                                    ThemedBarChart(previewStats, "Track Reels to populate.")
                                }
                            }
                        }
                        1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ThemedCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("COMBINED INSIGHTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.primary)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        PreviewMetric("REELS", "${previewRecap.totalTransitions}", c.textPrimary)
                                        PreviewMetric("AVG/DAY", "${previewRecap.averageDailyReels}", c.primary)
                                        PreviewMetric("CONSISTENCY", "${previewRecap.consistencyPercent}%", c.secondary)
                                    }
                                    Text(
                                        text = "Top Category: ${previewRecap.topGenre ?: "Calibrating"} · Peak: ${previewRecap.scrollDna.peakHour24?.let { "${it}:00" } ?: "—"}",
                                        fontSize = 12.sp,
                                        color = c.textSecondary
                                    )
                                }
                            }
                            ThemedBarChart(previewStats, "Track Reels to view charts.")
                        }
                        2 -> Column(modifier = Modifier.fillMaxWidth()) {
                            ThemedCard(elevated = true) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("WRAPPED · ${WrappedPeriod.ALL_TIME.label.uppercase()}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.primary)
                                    Text(
                                        text = "${previewRecap.totalTransitions} Reels",
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.Black,
                                        fontFamily = def.typography.heroFontFamily,
                                        color = c.textPrimary
                                    )
                                    Text(
                                        text = previewRecap.reelPersonality,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.secondary
                                    )
                                    Text(
                                        text = "${previewRecap.totalDurationMinutes} min · ${previewRecap.algorithmEvolutionNote}",
                                        fontSize = 12.sp,
                                        color = c.textSecondary
                                    )
                                }
                            }
                        }
                        3 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Text("FLOATING OVER INSTAGRAM REELS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
                                val pillCorner = (overlayStyle.cornerRadiusPx / 2.2f).dp
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(pillCorner))
                                        .background(c.surface)
                                        .border(if (overlayStyle.borderWidthPx > 2) 2.dp else 1.dp, c.primary, RoundedCornerShape(pillCorner))
                                        .padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(c.primary))
                                    Text(
                                        text = "$previewCount Reels · ${previewDurationMs / 60000L}m",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = def.typography.overlayFontFamily,
                                        color = c.textPrimary
                                    )
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(c.success))
                                }
                                Text(def.id.tagline, fontSize = 12.sp, color = c.textSecondary)
                            }
                        }
                        else -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            ThemedCard {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    listOf(
                                        Icons.Default.Home to "Home",
                                        Icons.Default.Analytics to "Insights",
                                        Icons.Default.AutoAwesome to "Wrapped",
                                        Icons.Default.Person to "Profile"
                                    ).forEachIndexed { i, (icon, title) ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Icon(icon, contentDescription = title, tint = if (i == 0) c.primary else c.textSecondary)
                                            Text(title, fontSize = 11.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal, color = if (i == 0) c.primary else c.textSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(s.buttonCornerDp)
                    ) {
                        Text("Cancel", color = c.textPrimary)
                    }
                    Button(
                        onClick = { onApplyTheme(previewThemeId, previewVariant) },
                        modifier = Modifier.weight(1.4f).height(48.dp),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                    ) {
                        Text(targetMode.applyLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = WrappizTheme.colors.textSecondary)
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Black, color = color)
    }
}
