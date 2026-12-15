package com.reelwrapped.app.ui.screens

import android.animation.ValueAnimator
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedPeriodWindow
import com.reelwrapped.app.analytics.WrappedSnapshot
import com.reelwrapped.app.analytics.WrappedStoryCanvasRenderer
import com.reelwrapped.app.analytics.WrappedStorySceneKind
import com.reelwrapped.app.analytics.WrappedStoryTimeline
import com.reelwrapped.app.analytics.WrappedVideoRenderer
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.ui.ImmersiveSystemBarsEffect
import com.reelwrapped.app.ui.theme.RWSpacing
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemedCard
import com.reelwrapped.app.ui.theme.WrappizTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Clean entry destination for Wrapped.
 * Shows Weekly, Monthly, and Yearly entry points and immediately launches
 * [FullScreenWrappedPlayer] edge-to-edge when any period is selected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedLandingScreen(
    reels: List<RecognizedReelEntity>,
    sessions: List<TrackingSessionEntity>,
    dailyStats: List<DailyStatEntity>,
    onLaunchWrapped: (WrappedSnapshot) -> Unit
) {
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes
    val ty = WrappizTheme.typography
    val nf = remember { NumberFormat.getIntegerInstance() }

    val weeklyWindows = remember(dailyStats, reels) {
        WrappedStoryTimeline.availablePeriodWindows(WrappedPeriod.WEEKLY, dailyStats, reels)
    }
    val monthlyWindows = remember(dailyStats, reels) {
        WrappedStoryTimeline.availablePeriodWindows(WrappedPeriod.MONTHLY, dailyStats, reels)
    }
    val yearlyWindows = remember(dailyStats, reels) {
        WrappedStoryTimeline.availablePeriodWindows(WrappedPeriod.YEARLY, dailyStats, reels)
    }

    var historyPeriod by remember { mutableStateOf<WrappedPeriod?>(null) }

    fun openWindow(window: WrappedPeriodWindow) {
        val snapshot = WrappedStoryTimeline.buildSnapshot(
            window = window,
            reels = reels,
            sessions = sessions,
            dailyStats = dailyStats
        )
        onLaunchWrapped(snapshot)
    }

    if (historyPeriod != null) {
        val list = when (historyPeriod!!) {
            WrappedPeriod.WEEKLY -> weeklyWindows
            WrappedPeriod.MONTHLY -> monthlyWindows
            WrappedPeriod.YEARLY -> yearlyWindows
        }
        ModalBottomSheet(
            onDismissRequest = { historyPeriod = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${historyPeriod!!.label} Recaps", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                Text("Select any period to launch full screen.", fontSize = 12.sp, color = c.textSecondary)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(list, key = { it.periodKey }) { w ->
                        ThemedCard(onClick = {
                            historyPeriod = null
                            openWindow(w)
                        }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(w.displayTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = c.textPrimary)
                                    Text(w.rangeLabel, fontSize = 12.sp, color = c.textSecondary)
                                }
                                Text(
                                    text = "${nf.format(w.reelsCount)} Reels",
                                    fontFamily = ty.statisticsFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = c.primary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    val cards = listOf(
        Triple(WrappedPeriod.WEEKLY, "Your week in Reels.", weeklyWindows),
        Triple(WrappedPeriod.MONTHLY, "Your month in moments.", monthlyWindows),
        Triple(WrappedPeriod.YEARLY, "Your year in scrolling.", yearlyWindows)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = RWSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RWSpacing.md)
    ) {
        item {
            Spacer(Modifier.height(RWSpacing.sm))
            Text(
                text = "Wrapped",
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = ty.displayFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = c.textPrimary
            )
            Text(
                text = "Tap a recap to start your animated story.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )
        }

        items(cards, key = { it.first.name }) { (period, headline, windows) ->
            val defaultWindow = windows.firstOrNull { !it.isInProgress && it.hasData }
                ?: windows.firstOrNull { it.hasData }
                ?: windows.first()
            val availabilityLabel = when {
                !defaultWindow.hasData -> "Watch Reels to unlock"
                defaultWindow.isInProgress -> "In progress"
                else -> "Ready"
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(s.cardCornerDp))
                    .clickable { openWindow(defaultWindow) },
                shape = RoundedCornerShape(s.cardCornerDp),
                color = if (period == WrappedPeriod.MONTHLY) c.heroBackground else c.surface,
                border = BorderStroke(s.borderWidthDp, c.border)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.primary.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "${period.label.uppercase()} · $availabilityLabel",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.primary
                                )
                            }
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = ty.displayFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = c.textPrimary
                            )
                            Text(
                                text = defaultWindow.rangeLabel,
                                fontSize = 12.sp,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Canvas(modifier = Modifier.size(64.dp)) {
                            when (period) {
                                WrappedPeriod.WEEKLY -> {
                                    for (i in 0..4) {
                                        val bh = size.height * (0.28f + ((i * 37) % 55) / 100f)
                                        drawRoundRect(
                                            color = if (i == 3) c.primary else c.secondary.copy(alpha = 0.45f),
                                            topLeft = Offset(i * size.width * 0.2f + 2f, size.height - bh),
                                            size = Size(size.width * 0.14f, bh),
                                            cornerRadius = CornerRadius(6f, 6f)
                                        )
                                    }
                                }
                                WrappedPeriod.MONTHLY -> {
                                    drawCircle(c.primary.copy(alpha = 0.24f), radius = size.minDimension * 0.44f, center = Offset(size.width * 0.55f, size.height * 0.52f))
                                    drawCircle(c.primary, radius = size.minDimension * 0.26f, center = Offset(size.width * 0.45f, size.height * 0.46f))
                                }
                                WrappedPeriod.YEARLY -> {
                                    drawCircle(c.accent.copy(alpha = 0.3f), radius = size.minDimension * 0.42f, style = Stroke(width = 7f))
                                    drawCircle(c.primary, radius = size.minDimension * 0.16f)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { openWindow(defaultWindow) },
                            shape = RoundedCornerShape(s.buttonCornerDp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Watch Recap", fontWeight = FontWeight.Bold)
                        }

                        if (windows.size > 1) {
                            TextButton(onClick = { historyPeriod = period }) {
                                Text("Past (${windows.size})", color = c.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(RWSpacing.xl)) }
    }
}

/**
 * Dedicated full-screen edge-to-edge animated Wrapped player destination.
 *
 * Rendered outside bottom navigation / Scaffold chrome, hides Android system bars in
 * immersive mode, follows the user's active WrappiZ theme, and renders through the exact
 * deterministic [WrappedStoryCanvasRenderer] shared with vertical video export.
 */
@Composable
fun FullScreenWrappedPlayer(
    snapshot: WrappedSnapshot,
    themeId: ThemeId,
    isDark: Boolean,
    excludeUsernamesByDefault: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val c = WrappizTheme.colors
    val s = WrappizTheme.shapes

    ImmersiveSystemBarsEffect(enabled = true)
    BackHandler { onClose() }

    val reducedMotion = !WrappizTheme.decorativeAnimations ||
        !runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)

    val scenes = snapshot.scenes
    var currentIndex by remember(snapshot) { mutableIntStateOf(0) }
    var isPlaying by remember(snapshot, reducedMotion) { mutableStateOf(!reducedMotion) }
    var isHoldPaused by remember { mutableStateOf(false) }
    var sceneProgress by remember(snapshot) { mutableFloatStateOf(0f) }
    var globalTimeSec by remember { mutableFloatStateOf(0f) }

    var exportBusy by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    val cancelFlag = remember { AtomicBoolean(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isPlaying, isHoldPaused, currentIndex, snapshot, reducedMotion) {
        if (reducedMotion) {
            sceneProgress = 1f
            return@LaunchedEffect
        }
        val activeScene = scenes.getOrNull(currentIndex) ?: return@LaunchedEffect
        val stepMs = 16L
        val dur = activeScene.durationMs.coerceAtLeast(1000L).toFloat()
        while (isPlaying && !isHoldPaused) {
            delay(stepMs)
            globalTimeSec += stepMs / 1000f
            val next = sceneProgress + (stepMs / dur)
            if (next >= 1f) {
                if (currentIndex < scenes.lastIndex) {
                    currentIndex += 1
                    sceneProgress = 0f
                } else {
                    sceneProgress = 1f
                    isPlaying = false
                }
            } else {
                sceneProgress = next
            }
        }
    }

    fun triggerAutoShareMp4() {
        if (exportBusy) return
        isPlaying = false
        cancelFlag.set(false)
        exportBusy = true
        exportProgress = 0.04f
        scope.launch {
            try {
                val (uri, _) = withContext(Dispatchers.Default) {
                    WrappedVideoRenderer.exportStoryMp4Uri(
                        context = context,
                        snapshot = snapshot,
                        themeId = themeId,
                        isDark = isDark,
                        reducedMotion = reducedMotion,
                        includeCreatorOnFinalCard = !excludeUsernamesByDefault,
                        onProgress = { exportProgress = it },
                        cancelledFlag = cancelFlag
                    )
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share ${snapshot.periodLabel} Wrapped"))
            } catch (_: CancellationException) {
                Toast.makeText(context, "Export cancelled.", Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {
                Toast.makeText(context, "Could not render Wrapped video: ${t.message}", Toast.LENGTH_LONG).show()
            } finally {
                exportBusy = false
                exportProgress = 0f
            }
        }
    }

    val activeScene = scenes.getOrNull(currentIndex) ?: scenes.last()
    val isFinalScene = activeScene.kind == WrappedStorySceneKind.FINAL_CARD ||
        activeScene.kind == WrappedStorySceneKind.SHARE_OUTRO

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(currentIndex, scenes.size, reducedMotion) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var pausedByHold = false
                        val holdJob = launch {
                            delay(220L)
                            pausedByHold = true
                            isHoldPaused = true
                        }
                        val up = waitForUpOrCancellation()
                        holdJob.cancel()
                        if (pausedByHold) {
                            isHoldPaused = false
                        } else if (up != null) {
                            if (down.position.x < size.width * 0.34f) {
                                if (currentIndex > 0) {
                                    currentIndex -= 1
                                    sceneProgress = if (reducedMotion) 1f else 0f
                                }
                            } else {
                                if (currentIndex < scenes.lastIndex) {
                                    currentIndex += 1
                                    sceneProgress = if (reducedMotion) 1f else 0f
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawIntoCanvas { canvas ->
                WrappedStoryCanvasRenderer.renderSceneFrame(
                    context = context,
                    canvas = canvas.nativeCanvas,
                    width = size.width.toInt(),
                    height = size.height.toInt(),
                    snapshot = snapshot,
                    themeId = themeId,
                    isDark = isDark,
                    scene = activeScene,
                    sceneProgress = sceneProgress,
                    globalTimeSec = globalTimeSec,
                    reducedMotion = reducedMotion,
                    includeCreatorOnFinalCard = !excludeUsernamesByDefault
                )
            }
        }

        // Minimal overlay: hairline story progress bars + subtle top-right close button
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                scenes.forEachIndexed { idx, _ ->
                    val segFrac = when {
                        idx < currentIndex -> 1f
                        idx == currentIndex -> sceneProgress.coerceIn(0f, 1f)
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(c.textPrimary.copy(alpha = 0.20f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(segFrac)
                                .background(c.primary)
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(c.surface.copy(alpha = 0.70f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Exit Wrapped",
                        tint = c.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Subtle hold-pause feedback
        AnimatedVisibility(
            visible = isHoldPaused,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = c.surface.copy(alpha = 0.85f)
            ) {
                Text(
                    text = "Paused",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        if (exportBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = c.surface,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Preparing your video...", fontWeight = FontWeight.Bold, color = c.textPrimary)
                        LinearProgressIndicator(progress = { exportProgress }, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = { cancelFlag.set(true) }, shape = RoundedCornerShape(s.buttonCornerDp)) {
                            Text("Cancel", color = c.textPrimary)
                        }
                    }
                }
            }
        }

        // Clean final-scene full-screen actions
        AnimatedVisibility(
            visible = isFinalScene,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { triggerAutoShareMp4() },
                    enabled = !exportBusy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(s.buttonCornerDp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            currentIndex = 0
                            sceneProgress = if (reducedMotion) 1f else 0f
                            isPlaying = !reducedMotion
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = c.surface.copy(alpha = 0.88f),
                            contentColor = c.textPrimary
                        )
                    ) {
                        Text("Replay", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(s.buttonCornerDp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = c.surface.copy(alpha = 0.88f),
                            contentColor = c.textPrimary
                        )
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
