package com.reelwrapped.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.WrappizTheme

@Composable
fun AppearanceScreen(
    status: LiveTrackingStatus,
    onBack: () -> Unit,
    onSelectAppTheme: (ThemeId) -> Unit,
    onSelectVariant: (ThemeVariant) -> Unit,
    onSetDecorativeAnimations: (Boolean) -> Unit,
    onSetScrollIslandInherit: (Boolean) -> Unit,
    onSelectScrollIslandTheme: (ThemeId) -> Unit,
    onSetWrappedExportInherit: (Boolean) -> Unit,
    onSelectWrappedExportTheme: (ThemeId) -> Unit,
    onOpenLivePreview: (ThemeId, PreviewTargetMode) -> Unit,
    onRestoreDefault: () -> Unit,
    onOpenWidgetStudio: () -> Unit = {}
) {
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val activeId = ThemeId.fromKey(status.appThemeId)
    val activeVariant = ThemeVariant.fromKey(status.themeVariant)
    val systemDark = isSystemInDarkTheme()
    var signatureToneFilter by remember { mutableStateOf("ALL") } // "ALL", "LIGHT", "DARK"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.md)
    ) {
        item {
            Spacer(Modifier.height(RWSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                    Column {
                        Text("Appearance & Themes", style = MaterialTheme.typography.headlineMedium)
                        Text("All 14 visual themes unlocked · Offline ready", fontSize = 12.sp, color = c.textSecondary)
                    }
                }
            }
        }

        // Variant & Animations
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("THEME VARIANT & MOTION", style = MaterialTheme.typography.labelSmall, color = c.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeVariant.entries.forEach { v ->
                            val selected = v == activeVariant
                            Text(
                                text = v.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) c.onPrimary else c.textPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(s.chipCornerDp))
                                    .background(if (selected) c.primary else c.background)
                                    .border(1.dp, if (selected) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                                    .clickable { onSelectVariant(v) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Decorative Animations", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text("Respects system reduced motion automatically", fontSize = 11.sp, color = c.textSecondary)
                        }
                        Switch(
                            checked = status.decorativeAnimationsEnabled,
                            onCheckedChange = onSetDecorativeAnimations
                        )
                    }
                    OutlinedButton(
                        onClick = onRestoreDefault,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(s.buttonCornerDp)
                    ) {
                        Text("Restore Default (Sunset Social)", color = c.textPrimary)
                    }
                }
            }
        }

        // 14 Themes Grid with All/Light/Dark Signature Filter (Sunset Social listed first)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ALL 14 THEMES · TAP TO SWITCH INSTANTLY", style = MaterialTheme.typography.labelSmall, color = c.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to "All 14", "LIGHT" to "Light Styles", "DARK" to "Dark Styles").forEach { (key, label) ->
                        val active = signatureToneFilter == key
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.onPrimary else c.textSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(s.chipCornerDp))
                                .background(if (active) c.primary else c.surface)
                                .border(1.dp, if (active) c.primary else c.border, RoundedCornerShape(s.chipCornerDp))
                                .clickable { signatureToneFilter = key }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
        val filteredThemes = ThemeRegistry.allThemes.filter {
            when (signatureToneFilter) {
                "LIGHT" -> !it.signatureIsDark
                "DARK" -> it.signatureIsDark
                else -> true
            }
        }
        val rows = filteredThemes.chunked(2)
        rows.forEach { pair ->
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { def ->
                        Box(modifier = Modifier.weight(1f)) {
                            MiniThemeHomePreviewCard(
                                def = def,
                                isDark = def.resolveIsDark(activeVariant, systemDark),
                                isSelected = def.id == activeId,
                                sampleCount = if (status.todayReelsCount > 0) status.todayReelsCount else 42,
                                onSelect = { onSelectAppTheme(def.id) },
                                onPreviewFullScreen = { onOpenLivePreview(def.id, PreviewTargetMode.APP_THEME) }
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Scroll Island Independent Customization
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SCROLL ISLAND THEME", style = MaterialTheme.typography.labelSmall, color = c.secondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Inherit Application Theme", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text("Updates Scroll Island live without interrupting Reels tracking", fontSize = 11.sp, color = c.textSecondary)
                        }
                        Switch(checked = status.scrollIslandInheritTheme, onCheckedChange = onSetScrollIslandInherit)
                    }
                    if (!status.scrollIslandInheritTheme) {
                        val scrollThemeId = ThemeId.fromKey(status.scrollIslandCustomThemeId)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ThemeRegistry.allThemes.forEach { item ->
                                val selected = item.id == scrollThemeId
                                Text(
                                    text = item.id.displayName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) c.onPrimary else c.textPrimary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(s.chipCornerDp))
                                        .background(if (selected) c.primary else c.background)
                                        .border(1.dp, c.border, RoundedCornerShape(s.chipCornerDp))
                                        .clickable { onSelectScrollIslandTheme(item.id) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { onOpenLivePreview(scrollThemeId, PreviewTargetMode.SCROLL_ISLAND) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(s.buttonCornerDp)
                        ) {
                            Text("Preview Scroll Island", color = c.primary)
                        }
                    }
                }
            }
        }

        // Wrapped Export Independent Customization
        item {
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("WRAPPED PNG & MP4 EXPORT THEME", style = MaterialTheme.typography.labelSmall, color = c.secondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Inherit Application Theme", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text("Or export PNG/MP4 Wrapped in a different style without changing the app", fontSize = 11.sp, color = c.textSecondary)
                        }
                        Switch(checked = status.wrappedExportInheritTheme, onCheckedChange = onSetWrappedExportInherit)
                    }
                    if (!status.wrappedExportInheritTheme) {
                        val exportThemeId = ThemeId.fromKey(status.wrappedExportThemeId)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ThemeRegistry.allThemes.forEach { item ->
                                val selected = item.id == exportThemeId
                                Text(
                                    text = item.id.displayName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) c.onSecondary else c.textPrimary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(s.chipCornerDp))
                                        .background(if (selected) c.secondary else c.background)
                                        .border(1.dp, c.border, RoundedCornerShape(s.chipCornerDp))
                                        .clickable { onSelectWrappedExportTheme(item.id) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Button(
                            onClick = { onOpenLivePreview(exportThemeId, PreviewTargetMode.WRAPPED_EXPORT) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(s.buttonCornerDp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.onSecondary)
                        ) {
                            Text("Preview Wrapped Export Style", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "HOME SCREEN WIDGETS",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.primary
                    )
                    Text(
                        "Customise Android home-screen widgets with any of the 14 themes, custom shapes, privacy mode, and dynamic illustrations.",
                        fontSize = 13.sp,
                        color = c.textSecondary
                    )
                    Button(
                        onClick = onOpenWidgetStudio,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                    ) {
                        Text("Open Widget Studio (8 Types · 14 Themes)", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(RWSpacing.xl))
        }
    }
}
