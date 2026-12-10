package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeDefinition
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.WrappizTheme

@Composable
fun ThemeSelectionScreen(
    currentThemeId: String,
    variant: ThemeVariant,
    sampleCount: Int,
    onPreviewFullScreen: (ThemeId) -> Unit,
    onApplyTheme: (ThemeId) -> Unit,
    onSkip: () -> Unit
) {
    var candidateId by remember(currentThemeId) { mutableStateOf(ThemeId.fromKey(currentThemeId)) }
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val systemDark = isSystemInDarkTheme()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .padding(horizontal = RWSpacing.md, vertical = RWSpacing.sm)
    ) {
        Spacer(Modifier.height(RWSpacing.sm))
        Text(
            text = "WRAPPIZ APPEARANCE",
            style = MaterialTheme.typography.labelSmall,
            color = c.primary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Make it yours.",
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            color = c.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "14 styles. One WrappiZ. Choose what feels like you.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary
        )
        Spacer(Modifier.height(RWSpacing.md))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(ThemeRegistry.allThemes, key = { it.id.storageKey }) { def ->
                val isSelected = def.id == candidateId
                MiniThemeHomePreviewCard(
                    def = def,
                    isDark = def.resolveIsDark(variant, systemDark),
                    isSelected = isSelected,
                    sampleCount = if (sampleCount > 0) sampleCount else 42,
                    onSelect = { candidateId = def.id },
                    onPreviewFullScreen = { onPreviewFullScreen(def.id) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSkip,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(s.buttonCornerDp)
            ) {
                Text("Skip for now", color = c.textPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = { onApplyTheme(candidateId) },
                modifier = Modifier.weight(1.25f).height(48.dp),
                shape = RoundedCornerShape(s.buttonCornerDp),
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
            ) {
                Text("Apply ${candidateId.displayName}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Miniature functional representation of the actual WrappiZ Home screen in each theme's colours, shapes & typography.
 */
@Composable
fun MiniThemeHomePreviewCard(
    def: ThemeDefinition,
    isDark: Boolean,
    isSelected: Boolean,
    sampleCount: Int,
    onSelect: () -> Unit,
    onPreviewFullScreen: () -> Unit
) {
    val tc = def.resolveColors(isDark)
    val ts = def.shapes
    val shape = RoundedCornerShape(ts.cardCornerDp.coerceAtMost(18.dp))
    val activeBorderColor = if (isSelected) tc.primary else tc.border
    val borderWidth = if (isSelected) 2.5.dp else ts.borderWidthDp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tc.background)
            .border(borderWidth, activeBorderColor, shape)
            .clickable(onClick = onSelect)
            .padding(10.dp)
            .semantics { contentDescription = "${def.id.displayName} theme ${if (isSelected) "selected" else ""}" },
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "WrappiZ",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = def.typography.brandFontFamily,
                    color = tc.textPrimary
                )
                if (def.id == ThemeId.SUNSET_SOCIAL) {
                    Text(
                        text = "DEFAULT",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = tc.onPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(tc.primary)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPreviewFullScreen,
                    modifier = Modifier.size(22.dp)
                ) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = "Full-screen preview ${def.id.displayName}",
                        tint = tc.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(tc.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = tc.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        // Mini Hero Counter Card (respects Sunset peach heroBackground)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ts.cardCornerDp.coerceAtMost(12.dp)))
                .background(if (def.id == ThemeId.SUNSET_SOCIAL) tc.heroBackground else tc.surface)
                .border(1.dp, tc.border.copy(alpha = 0.7f), RoundedCornerShape(ts.cardCornerDp.coerceAtMost(12.dp)))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "TODAY'S REELS",
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = def.typography.labelFontFamily,
                color = if (def.id == ThemeId.SUNSET_SOCIAL) tc.accentText else tc.primary
            )
            Text(
                text = "$sampleCount",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = def.typography.statisticsFontFamily,
                color = tc.textPrimary
            )
            Text(
                text = "18m · Live",
                fontSize = 9.sp,
                fontFamily = def.typography.bodyFontFamily,
                color = if (def.id == ThemeId.SUNSET_SOCIAL) tc.accentText else tc.secondary
            )
        }

        // Mini 7-day Chart Canvas
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(tc.surface)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            val heights = listOf(0.4f, 0.7f, 0.5f, 0.9f, 0.6f, 0.8f, 1.0f)
            val slot = size.width / heights.size
            val barW = slot * 0.55f
            val corner = def.chartStyle.barCornerDp.toPx().coerceAtMost(6f)
            heights.forEachIndexed { idx, ratio ->
                val bh = size.height * ratio
                drawRoundRect(
                    color = if (idx == heights.lastIndex) tc.primary else tc.secondary.copy(alpha = 0.6f),
                    topLeft = Offset(idx * slot + (slot - barW) / 2f, size.height - bh),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(corner, corner)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = def.id.displayName,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = def.typography.titleFontFamily,
                color = tc.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = def.id.tagline,
                fontSize = 10.sp,
                color = tc.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
