package com.reelwrapped.app.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.tracking.TrackingServiceStatus
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeRegistry
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.WrappizTheme
import com.reelwrapped.app.ui.theme.WrappizWordmark
import com.reelwrapped.app.widget.WidgetBackgroundStyle
import com.reelwrapped.app.widget.WidgetConfig
import com.reelwrapped.app.widget.WidgetConfigStore
import com.reelwrapped.app.widget.WidgetDataRepository
import com.reelwrapped.app.widget.WidgetDensity
import com.reelwrapped.app.widget.WidgetIllustrationMode
import com.reelwrapped.app.widget.WidgetIllustrationPosition
import com.reelwrapped.app.widget.WidgetIllustrationRegistry
import com.reelwrapped.app.widget.WidgetRefreshCoordinator
import com.reelwrapped.app.widget.WidgetShape
import com.reelwrapped.app.widget.WidgetStatsSnapshot
import com.reelwrapped.app.widget.WrappizWidgetRenderer
import com.reelwrapped.app.widget.WrappizWidgetType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import kotlin.math.roundToInt

private data class PinnedWidgetEntry(
    val appWidgetId: Int,
    val type: WrappizWidgetType
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WidgetStudioScreen(
    appThemeId: ThemeId,
    realStatsSnapshot: WidgetStatsSnapshot?,
    initialAppWidgetId: Int? = null,
    initialWidgetType: WrappizWidgetType? = null,
    isConfigureActivity: Boolean = false,
    onConfigurationSaved: ((WidgetConfig) -> Unit)? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = WrappizTheme.colors
    val ty = WrappizTheme.typography

    val pinnedWidgets = remember(context) { discoverPinnedWidgets(context) }

    var editingWidgetId by remember {
        mutableIntStateOf(
            initialAppWidgetId
                ?: pinnedWidgets.firstOrNull()?.appWidgetId
                ?: AppWidgetManager.INVALID_APPWIDGET_ID
        )
    }

    var config by remember(editingWidgetId, initialWidgetType) {
        mutableStateOf(
            if (editingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                WidgetConfigStore.getConfig(
                    context,
                    editingWidgetId,
                    initialWidgetType
                        ?: pinnedWidgets.firstOrNull { it.appWidgetId == editingWidgetId }?.type
                        ?: WrappizWidgetType.DAILY_COUNTER
                )
            } else {
                WidgetConfig(
                    appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID,
                    widgetType = initialWidgetType ?: WrappizWidgetType.DAILY_COUNTER,
                    inheritAppTheme = false,
                    themeId = appThemeId
                )
            }
        )
    }

    var loadedRealStats by remember(realStatsSnapshot) { mutableStateOf(realStatsSnapshot) }
    LaunchedEffect(realStatsSnapshot) {
        if (realStatsSnapshot == null) {
            loadedRealStats = withContext(Dispatchers.IO) {
                runCatching {
                    val db = com.reelwrapped.app.data.local.ReelWrappedDatabase.open(context, "reelwrapped_poc.db")
                    try {
                        WidgetDataRepository.loadSnapshot(
                            context = context,
                            db = db,
                            preferences = TrackingPreferences(context)
                        )
                    } finally {
                        db.close()
                    }
                }.getOrNull()
            }
        }
    }

    val effectiveRealStats = loadedRealStats ?: WidgetStatsSnapshot(appThemeId = appThemeId)
    val hasRealData = effectiveRealStats.todayReelsCount > 0 ||
        effectiveRealStats.weeklyTotalCount > 0 ||
        effectiveRealStats.monthlyReelsCount > 0

    var useIllustrativePreview by remember(hasRealData) { mutableStateOf(!hasRealData) }
    val previewStats = if (useIllustrativePreview) {
        WidgetDataRepository.illustrativePreviewSnapshot(appThemeId)
    } else {
        effectiveRealStats
    }

    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    var previewGridOverride by remember(config.widgetType) { mutableStateOf(config.widgetType.preferredGrid) }
    var wallpaperMode by remember { mutableStateOf("Theme") }

    val resolvedPreviewThemeId = if (config.inheritAppTheme) appThemeId else config.themeId
    val resolvedPreviewDef = ThemeRegistry.get(resolvedPreviewThemeId)
    val accentChoices = remember {
        listOf(null to "Theme Default", "#E96649" to "Coral", "#D4FF3F" to "Lime", "#3448FF" to "Cobalt", "#81E9E1" to "Aurora", "#F5C84C" to "Gold")
    }

    Scaffold(
        containerColor = c.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = c.background,
                    titleContentColor = c.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text(
                            if (isConfigureActivity) "Configure Widget" else "Widget Studio",
                            fontFamily = ty.displayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = c.textPrimary
                        )
                        Text(
                            "14 themes · Custom illustrations · Zero extra dependencies",
                            fontFamily = ty.bodyFontFamily,
                            fontSize = 11.sp,
                            color = c.textSecondary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        WidgetRefreshCoordinator.refreshNowAsync(context)
                        feedbackBanner = "Refreshed all pinned WrappiZ widgets from local database."
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh pinned widgets", tint = c.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!feedbackBanner.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.heroBackground,
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = feedbackBanner!!,
                        modifier = Modifier.padding(12.dp),
                        fontFamily = ty.bodyFontFamily,
                        fontSize = 12.sp,
                        color = c.textPrimary
                    )
                }
            }

            if (pinnedWidgets.isNotEmpty() && !isConfigureActivity) {
                ThemedCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Pinned Home Screen Widgets (${pinnedWidgets.size})",
                            fontFamily = ty.headlineFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = c.textPrimary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = editingWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID,
                                onClick = {
                                    editingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                                    config = config.copy(appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID)
                                },
                                label = { Text("+ New Widget") }
                            )
                            pinnedWidgets.forEach { entry ->
                                FilterChip(
                                    selected = editingWidgetId == entry.appWidgetId,
                                    onClick = {
                                        editingWidgetId = entry.appWidgetId
                                        config = WidgetConfigStore.getConfig(context, entry.appWidgetId, entry.type)
                                    },
                                    label = { Text("${entry.type.displayName} #${entry.appWidgetId}") }
                                )
                            }
                        }
                    }
                }
            }

            // Live Interactive Widget Preview
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "Live Widget Preview",
                                fontFamily = ty.headlineFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = c.textPrimary
                            )
                            Text(
                                "${config.widgetType.displayName} · $previewGridOverride · ${resolvedPreviewDef.id.displayName}",
                                fontFamily = ty.bodyFontFamily,
                                fontSize = 12.sp,
                                color = c.textSecondary
                            )
                        }
                        FilterChip(
                            selected = useIllustrativePreview,
                            onClick = { useIllustrativePreview = !useIllustrativePreview },
                            label = { Text(if (useIllustrativePreview) "Sample data" else "Your data") }
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("1×1", "2×1", "2×2", "4×1", "4×2", "4×3").forEach { grid ->
                            FilterChip(
                                selected = previewGridOverride == grid,
                                onClick = { previewGridOverride = grid },
                                label = { Text(grid, fontSize = 11.sp) }
                            )
                        }
                    }

                    val wallpaperBrush = when (wallpaperMode) {
                        "Dark" -> Brush.linearGradient(listOf(Color(0xFF0E1118), Color(0xFF1F2636)))
                        "Bright" -> Brush.linearGradient(listOf(Color(0xFFFDFBF7), Color(0xFFE7EFF9)))
                        "Sunset" -> Brush.linearGradient(listOf(Color(0xFFE96649), Color(0xFF63327A), Color(0xFFF5C84C)))
                        else -> Brush.linearGradient(listOf(c.background, c.heroBackground.copy(alpha = 0.45f)))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(wallpaperBrush)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiveWidgetPreviewSurface(
                            config = config.copy(themeId = resolvedPreviewThemeId),
                            stats = previewStats,
                            previewGrid = previewGridOverride
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("BG:", fontFamily = ty.bodyFontFamily, fontSize = 11.sp, color = c.textSecondary)
                        listOf("Theme", "Dark", "Bright", "Sunset").forEach { wp ->
                            FilterChip(
                                selected = wallpaperMode == wp,
                                onClick = { wallpaperMode = wp },
                                label = { Text(wp, fontSize = 11.sp) }
                            )
                        }
                    }

                    if (useIllustrativePreview) {
                        Text(
                            "Illustrative preview only — pinned home screen widgets always render your actual local stats (starting at 0).",
                            fontFamily = ty.bodyFontFamily,
                            fontSize = 11.sp,
                            color = c.textSecondary
                        )
                    }
                }
            }

            // Widget Type selector (all 8)
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "1. Widget Type",
                        fontFamily = ty.headlineFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WrappizWidgetType.entries.forEach { wType ->
                            FilterChip(
                                selected = config.widgetType == wType,
                                onClick = { config = config.copy(widgetType = wType) },
                                label = { Text("${wType.displayName} (${wType.preferredGrid})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = c.primary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                    Text(
                        config.widgetType.description,
                        fontFamily = ty.bodyFontFamily,
                        fontSize = 12.sp,
                        color = c.textSecondary
                    )
                }
            }

            // Widget Theme & Accent & Shape & Opacity
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "2. Theme, Shape & Opacity",
                        fontFamily = ty.headlineFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Follow main app theme", fontFamily = ty.bodyFontFamily, fontWeight = FontWeight.Medium, color = c.textPrimary)
                            Text("Syncs automatically when you change WrappiZ's theme", fontFamily = ty.bodyFontFamily, fontSize = 11.sp, color = c.textSecondary)
                        }
                        Switch(
                            checked = config.inheritAppTheme,
                            onCheckedChange = { config = config.copy(inheritAppTheme = it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.primary)
                        )
                    }

                    if (!config.inheritAppTheme) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeRegistry.allThemes.forEach { def ->
                                val selected = config.themeId == def.id
                                val tc = def.resolveColors(def.signatureIsDark)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = tc.background,
                                    border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) c.primary else tc.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { config = config.copy(themeId = def.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(tc.primary)
                                        )
                                        Text(
                                            def.id.displayName,
                                            fontFamily = ty.bodyFontFamily,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = tc.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text("Background Style", fontFamily = ty.bodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.textPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WidgetBackgroundStyle.entries.forEach { bgStyle ->
                            FilterChip(
                                selected = config.backgroundStyle == bgStyle,
                                onClick = { config = config.copy(backgroundStyle = bgStyle) },
                                label = { Text(bgStyle.label) }
                            )
                        }
                    }

                    Text("Corner Shape", fontFamily = ty.bodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WidgetShape.entries.forEach { sh ->
                            FilterChip(
                                selected = config.shape == sh,
                                onClick = { config = config.copy(shape = sh) },
                                label = { Text(sh.label) }
                            )
                        }
                    }

                    Text(
                        "Background Opacity: ${config.backgroundOpacityPercent}%",
                        fontFamily = ty.bodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = c.textPrimary
                    )
                    Slider(
                        value = config.backgroundOpacityPercent.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(30, 100)
                            config = config.copy(backgroundOpacityPercent = snapped)
                        },
                        valueRange = 30f..100f,
                        steps = 13,
                        colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary)
                    )

                    Text("Accent Override", fontFamily = ty.bodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.textPrimary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        accentChoices.forEach { (hex, label) ->
                            val isSelected = config.accentHexOverride == hex
                            FilterChip(
                                selected = isSelected,
                                onClick = { config = config.copy(accentHexOverride = hex) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // Theme-Specific Illustrations
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "3. Theme-Specific Illustration",
                        fontFamily = ty.headlineFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WidgetIllustrationMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.illustrationMode == mode,
                                onClick = { config = config.copy(illustrationMode = mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    if (config.illustrationMode != WidgetIllustrationMode.NONE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WidgetIllustrationPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = config.illustrationPosition == pos,
                                    onClick = { config = config.copy(illustrationPosition = pos) },
                                    label = { Text(pos.label) }
                                )
                            }
                        }

                        Text(
                            "Illustration Scale: ${config.illustrationScalePercent}%",
                            fontFamily = ty.bodyFontFamily,
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                        Slider(
                            value = config.illustrationScalePercent.toFloat(),
                            onValueChange = { raw ->
                                config = config.copy(illustrationScalePercent = raw.roundToInt().coerceIn(70, 120))
                            },
                            valueRange = 70f..120f,
                            colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary)
                        )
                    }
                }
            }

            // Content & Privacy Options
            ThemedCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "4. Visibility & Privacy Controls",
                        fontFamily = ty.headlineFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = c.textPrimary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WidgetDensity.entries.forEach { d ->
                            FilterChip(
                                selected = config.density == d,
                                onClick = { config = config.copy(density = d) },
                                label = { Text(d.label) }
                            )
                        }
                    }

                    WidgetToggleRow("Show estimated scroll duration", config.showDuration) {
                        config = config.copy(showDuration = it)
                    }
                    WidgetToggleRow("Show comparison vs yesterday", config.showComparison) {
                        config = config.copy(showComparison = it)
                    }
                    WidgetToggleRow("Show tracking status badge", config.showTrackingStatus) {
                        config = config.copy(showTrackingStatus = it)
                    }
                    WidgetToggleRow(
                        title = "Show quick tracking ON/OFF button",
                        subtitle = "Turn off Accessibility permission in 1 tap before opening IRCTC/payment apps, or jump to settings to turn it back on",
                        checked = config.showQuickToggle
                    ) {
                        config = config.copy(showQuickToggle = it)
                    }
                    WidgetToggleRow(
                        title = "Privacy mode (hide personal stats)",
                        subtitle = "Masks Reel counts, time & categories on your home screen",
                        checked = config.privacyMode
                    ) {
                        config = config.copy(privacyMode = it)
                    }
                }
            }

            // Action Buttons
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (editingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID || isConfigureActivity) {
                    Button(
                        onClick = {
                            val finalCfg = config.copy(
                                appWidgetId = editingWidgetId,
                                themeId = if (config.inheritAppTheme) appThemeId else config.themeId
                            )
                            WidgetConfigStore.saveConfig(context, finalCfg)
                            WidgetRefreshCoordinator.refreshNowAsync(context)
                            onConfigurationSaved?.invoke(finalCfg)
                            feedbackBanner = "Saved widget #$editingWidgetId configuration and updated home screen."
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save Widget Configuration", fontWeight = FontWeight.Bold)
                    }
                }

                if (!isConfigureActivity) {
                    Button(
                        onClick = {
                            val pinCfg = config.copy(
                                themeId = if (config.inheritAppTheme) appThemeId else config.themeId
                            )
                            val accepted = WidgetRefreshCoordinator.requestPinWidget(context, pinCfg)
                            feedbackBanner = if (accepted) {
                                "Your launcher should now prompt you to place ${config.widgetType.displayName} on your home screen."
                            } else {
                                "Direct launcher pinning isn't supported on this launcher. Long-press your home screen -> Widgets -> WrappiZ -> drag ${config.widgetType.displayName} onto your screen."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add to Home Screen (${config.widgetType.preferredGrid})", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("WrappiZ Widget Config", WidgetConfigStore.encodeConfig(config)))
                        Toast.makeText(context, "Widget configuration copied", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = c.textPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Copy Widget Config JSON", color = c.textPrimary)
                }

                Spacer(Modifier.height(12.dp))
                WrappizWordmark(fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun WidgetToggleRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = WrappizTheme.colors
    val ty = WrappizTheme.typography
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontFamily = ty.bodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = c.textPrimary)
            if (subtitle != null) {
                Text(subtitle, fontFamily = ty.bodyFontFamily, fontSize = 11.sp, color = c.textSecondary)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.primary)
        )
    }
}

@Composable
private fun LiveWidgetPreviewSurface(
    config: WidgetConfig,
    stats: WidgetStatsSnapshot,
    previewGrid: String = config.widgetType.preferredGrid
) {
    val def = ThemeRegistry.get(config.themeId)
    val surfacePalette = remember(def, config.backgroundStyle, config.backgroundOpacityPercent, config.accentHexOverride) {
        WrappizWidgetRenderer.resolveSurfacePalette(
            def = def,
            style = config.backgroundStyle,
            opacityPercent = config.backgroundOpacityPercent,
            accentHexOverride = config.accentHexOverride
        )
    }
    val statFont = def.typography.statisticsFontFamily
    val bodyFont = def.typography.bodyFontFamily

    val primaryColor = Color(surfacePalette.primaryInt)
    val inkColor = Color(surfacePalette.inkInt)
    val mutedColor = Color(surfacePalette.mutedInt)
    val bgStartColor = Color(surfacePalette.bgStartInt).copy(alpha = surfacePalette.bgAlpha / 255f)
    val bgEndColor = Color(surfacePalette.bgEndInt).copy(alpha = surfacePalette.bgAlpha / 255f)
    val borderColor = Color(surfacePalette.borderInt).copy(alpha = (surfacePalette.bgAlpha / 255f).coerceAtLeast(0.55f))
    val corner = config.shape.cornerDp.dp
    val subject = remember(config, stats) { WidgetIllustrationRegistry.resolveSubject(config, stats) }

    val (eyebrow, bigValue, secondary, footer) = remember(config, stats) {
        if (config.privacyMode) {
            listOf("WRAPPIZ · PRIVATE", "WrappiZ.", "Stats hidden in privacy mode", "Tap to open WrappiZ")
        } else {
            val statusStr = when (stats.trackingStatus) {
                TrackingServiceStatus.RUNNING, TrackingServiceStatus.STANDBY -> "● Standby"
                TrackingServiceStatus.PAUSED -> "❚❚ Paused"
                TrackingServiceStatus.STOPPED -> "Tracking off"
                TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY -> "Enable Access."
            }
            when (config.widgetType) {
                WrappizWidgetType.DAILY_COUNTER -> {
                    val delta = stats.todayReelsCount - stats.yesterdayReelsCount
                    val deltaText = when {
                        !config.showComparison -> "Reels today"
                        stats.yesterdayReelsCount == 0 -> "${stats.todaySessionsCount} sessions today"
                        delta >= 0 -> "+$delta vs yest"
                        else -> "$delta vs yest"
                    }
                    val dur = if (config.showDuration) "${formatDur(stats.todayDurationMinutes)} · " else ""
                    listOf("REELS TODAY", WrappizWidgetRenderer.formatCompactCount(stats.todayReelsCount), "$dur$deltaText", if (config.showTrackingStatus) statusStr else "")
                }
                WrappizWidgetType.DAILY_SCROLL_TIME -> listOf(
                    "SCROLL DURATION",
                    formatDur(stats.todayDurationMinutes),
                    "${WrappizWidgetRenderer.formatCompactCount(stats.todayReelsCount)} organic Reels",
                    "${stats.todaySessionsCount} sessions · $statusStr"
                )
                WrappizWidgetType.DAILY_OVERVIEW -> {
                    val timeLabel = if (config.showDuration) " · ${formatDur(stats.todayDurationMinutes)}" else ""
                    listOf("TODAY'S OVERVIEW", WrappizWidgetRenderer.formatCompactCount(stats.todayReelsCount), "Today$timeLabel", statusStr)
                }
                WrappizWidgetType.WEEKLY_ACTIVITY -> listOf(
                    "WEEKLY RHYTHM",
                    WrappizWidgetRenderer.formatCompactCount(stats.weeklyTotalCount),
                    "Last 7 days organic total",
                    "Peak: ${stats.weeklyBars.maxByOrNull { it.second }?.first ?: "—"}"
                )
                WrappizWidgetType.SCROLL_DNA -> {
                    val cats = stats.topCategories.take(3).joinToString(" · ") { "${it.first} ${it.second}%" }
                        .ifBlank { "Observing Scroll DNA…" }
                    listOf("SCROLL DNA", stats.topCategoryLabel ?: "Observing", cats, "Classified: ${stats.metadataCoveragePercent}%")
                }
                WrappizWidgetType.MONTHLY_WRAPPED -> listOf(
                    "MONTHLY WRAPPED",
                    WrappizWidgetRenderer.formatCompactCount(stats.monthlyReelsCount),
                    "Reels · ${formatDur(stats.monthlyDurationMinutes)} est.",
                    "Tap to view Recap"
                )
                WrappizWidgetType.MINIMAL_COUNTER -> listOf(
                    "REELS",
                    WrappizWidgetRenderer.formatCompactCount(stats.todayReelsCount),
                    if (config.showDuration) "Today · ${formatDur(stats.todayDurationMinutes)}" else "Today",
                    ""
                )
                WrappizWidgetType.AD_EXPOSURE -> listOf(
                    "AD FILTER",
                    "${WrappizWidgetRenderer.formatCompactCount(stats.todaySponsoredCount)} ads",
                    "Excluded from organic",
                    "Month filtered: ${WrappizWidgetRenderer.formatCompactCount(stats.monthlySponsoredCount)}"
                )
                WrappizWidgetType.DAILY_STREAK -> listOf(
                    "ACTIVE STREAK",
                    "${stats.currentStreakDays} days",
                    "Best ${stats.bestStreakDays}d · ${WrappizWidgetRenderer.formatCompactCount(stats.todayReelsCount)} today",
                    statusStr
                )
                WrappizWidgetType.QUICK_INSIGHTS -> listOf(
                    "QUICK INSIGHTS",
                    WrappizWidgetRenderer.formatCompactCount(stats.todayReelsCount),
                    "${formatDur(stats.todayDurationMinutes)} · ${stats.currentStreakDays}d streak",
                    "Peak: ${stats.weeklyBars.maxByOrNull { it.second }?.first ?: "—"} · ${stats.topCategoryLabel ?: "Observing"}"
                )
            }
        }
    }

    val previewMod = when (previewGrid) {
        "1×1" -> Modifier.width(96.dp).height(96.dp)
        "2×1" -> Modifier.width(184.dp).height(88.dp)
        "4×1" -> Modifier.fillMaxWidth().height(90.dp)
        "4×2" -> Modifier.fillMaxWidth().height(166.dp)
        "4×3" -> Modifier.fillMaxWidth().height(232.dp)
        else -> Modifier.width(186.dp).height(178.dp)
    }

    val isMicro = previewGrid == "1×1"
    val showChartPreview = !config.privacyMode && (previewGrid == "4×2" || previewGrid == "4×3" || (previewGrid == "2×2" && config.widgetType == WrappizWidgetType.WEEKLY_ACTIVITY))

    Box(
        modifier = previewMod
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(bgStartColor, bgEndColor)))
            .border(1.5.dp, borderColor, RoundedCornerShape(corner))
            .padding(if (isMicro) 9.dp else if (config.density == WidgetDensity.COMPACT) 12.dp else 15.dp)
            .semantics { contentDescription = "Live preview of ${config.widgetType.displayName} at $previewGrid" }
    ) {
        if (subject != null && !isMicro) {
            val scale = config.illustrationScalePercent / 100f
            val align = when {
                previewGrid == "4×1" -> Alignment.CenterStart
                config.illustrationPosition == WidgetIllustrationPosition.BOTTOM_END -> Alignment.BottomEnd
                config.illustrationPosition == WidgetIllustrationPosition.LEFT_SIDE -> Alignment.CenterStart
                else -> Alignment.TopEnd
            }
            Canvas(
                modifier = Modifier
                    .align(align)
                    .size(((if (previewGrid == "2×1" || previewGrid == "4×1") 42 else 54) * scale).dp)
            ) {
                drawIntoCanvas { canvas ->
                    WidgetIllustrationRegistry.renderSubjectOnCanvas(
                        canvas = canvas.nativeCanvas,
                        subject = subject,
                        def = def,
                        accentHexOverride = config.accentHexOverride,
                        width = size.width,
                        height = size.height
                    )
                }
            }
        }

        val leftPad = if (!isMicro && subject != null && (previewGrid == "4×1" || config.illustrationPosition == WidgetIllustrationPosition.LEFT_SIDE)) 54.dp else 0.dp
        val rightPad = if (!isMicro && subject != null && previewGrid != "4×1" && config.illustrationPosition != WidgetIllustrationPosition.LEFT_SIDE) 50.dp else 0.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = leftPad, end = rightPad),
            horizontalAlignment = if (isMicro) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (config.privacyMode) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = primaryColor, modifier = Modifier.size(12.dp))
                }
                Text(
                    eyebrow,
                    fontFamily = bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isMicro) 9.sp else 10.sp,
                    letterSpacing = 0.8.sp,
                    color = primaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showChartPreview) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(if (previewGrid == "4×3") 86.dp else 56.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    val bars = stats.weeklyBars.ifEmpty { listOf("MO" to 0, "TU" to 0, "WE" to 0, "TH" to 0, "FR" to 0, "SA" to 0, "SU" to 0) }
                    val maxVal = (bars.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                    bars.forEach { (day, value) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Canvas(modifier = Modifier.fillMaxWidth().height(if (previewGrid == "4×3") 64.dp else 36.dp)) {
                                val h = ((value.toFloat() / maxVal) * size.height).coerceAtLeast(4f)
                                drawRoundRect(
                                    color = if (value == maxVal && value > 0) primaryColor else primaryColor.copy(alpha = 0.35f),
                                    topLeft = Offset(size.width * 0.16f, size.height - h),
                                    size = Size(size.width * 0.68f, h),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                            Text(day, fontFamily = bodyFont, fontSize = 9.sp, color = mutedColor)
                        }
                    }
                }
            } else {
                Text(
                    bigValue,
                    fontFamily = statFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = when {
                        isMicro -> 24.sp
                        previewGrid == "2×1" || previewGrid == "4×1" -> 26.sp
                        else -> 36.sp
                    },
                    color = inkColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isMicro) {
                Column {
                    Text(
                        secondary,
                        fontFamily = bodyFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = inkColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if ((footer.isNotBlank() || config.showQuickToggle) && previewGrid != "2×1") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                footer,
                                fontFamily = bodyFont,
                                fontSize = 10.sp,
                                color = mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (config.showQuickToggle) {
                                val toggleOn = stats.trackingEnabled &&
                                    stats.trackingStatus != TrackingServiceStatus.STOPPED &&
                                    stats.trackingStatus != TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = inkColor.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        if (toggleOn) "Turn Off" else "Turn On",
                                        fontFamily = bodyFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 9.5.sp,
                                        color = if (toggleOn) primaryColor else inkColor,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDur(minutes: Int): String {
    if (minutes <= 0) return "0m"
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun discoverPinnedWidgets(context: Context): List<PinnedWidgetEntry> {
    val mgr = AppWidgetManager.getInstance(context)
    return WrappizWidgetType.entries.flatMap { type ->
        val cls = WidgetRefreshCoordinator.providerClassFor(type)
        val ids = runCatching { mgr.getAppWidgetIds(ComponentName(context, cls)) }.getOrNull() ?: intArrayOf()
        ids.map { id -> PinnedWidgetEntry(id, type) }
    }.sortedBy { it.appWidgetId }
}
