package com.reelwrapped.app.ui.screens

import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.reelwrapped.app.R
import com.reelwrapped.app.ui.ImmersiveSystemBarsEffect
import com.reelwrapped.app.ui.theme.FontRegistry
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Dedicated full-screen edge-to-edge destination for the "Lost in the Scrollverse"
 * animated introduction.
 *
 * - No navigation bars, top app bars, story progress bars, theme pickers, cards, or
 *   permanent playback toolbars.
 * - Starts muted by default and plays automatically without requiring a Play tap.
 * - Single tap temporarily reveals minimal Sound + Skip controls inside cutout-safe margins,
 *   auto-hiding after 2.8 seconds.
 * - Long-hold pauses playback silently while held.
 * - Transitions smoothly into [onGetStarted] / [onSignIn] (or back to Profile when [isReplay]).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun CinematicIntroScreen(
    isReplay: Boolean = false,
    onGetStarted: () -> Unit,
    onSignIn: () -> Unit,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    ImmersiveSystemBarsEffect(enabled = true)
    BackHandler { onSkip() }

    val animatorScale = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }

    var playerErrorFallback by rememberSaveable { mutableStateOf(false) }
    var isMuted by rememberSaveable { mutableStateOf(true) }
    var isHoldPaused by remember { mutableStateOf(false) }
    var isEnded by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var deckIndex by rememberSaveable { mutableIntStateOf(0) }
    var controlsVisible by remember { mutableStateOf(false) }
    var controlInteractionNonce by remember { mutableIntStateOf(0) }

    val useDeckMode = ScrollverseIntroController.shouldUseReducedMotionDeck(
        animatorDurationScale = animatorScale,
        userStillModeSelected = false,
        playerErrorFallback = playerErrorFallback
    )

    val exoPlayer = remember(context, useDeckMode) {
        if (useDeckMode) {
            null
        } else {
            val rawUri = Uri.parse("android.resource://${context.packageName}/${R.raw.lost_in_the_scrollverse}")
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(rawUri))
                repeatMode = Player.REPEAT_MODE_OFF
                volume = if (isMuted) 0f else 1f
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerErrorFallback = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isEnded = true
                    positionMs = ScrollverseIntroController.TOTAL_DURATION_MS
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        if (exoPlayer == null) return@DisposableEffect onDispose {}
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> if (!isHoldPaused && !isEnded) exoPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    LaunchedEffect(exoPlayer) {
        while (exoPlayer != null) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            delay(50L)
        }
    }

    // Auto-hide transient Skip & Sound controls after 2.8s of inactivity
    LaunchedEffect(controlsVisible, controlInteractionNonce) {
        if (controlsVisible) {
            delay(2_800L)
            controlsVisible = false
        }
    }

    // Auto-transition smoothly once the full video concludes
    LaunchedEffect(isEnded, isReplay) {
        if (isEnded && !useDeckMode) {
            delay(if (isReplay) 350L else 650L)
            if (isReplay) onSkip() else onGetStarted()
        }
    }

    val activeSceneIdx = if (useDeckMode) deckIndex else ScrollverseIntroController.resolveSceneIndex(positionMs)
    val activeScene = ScrollverseIntroController.scenes[activeSceneIdx.coerceIn(0, ScrollverseIntroController.scenes.lastIndex)]
    val showFinaleCta = !isReplay && ScrollverseIntroController.shouldShowFinaleCta(
        positionMs = positionMs,
        usingStaticDeck = useDeckMode,
        currentDeckIndex = deckIndex
    )

    val edgeBg by animateColorAsState(
        targetValue = Color(activeScene.bgHex),
        animationSpec = tween(durationMillis = 320),
        label = "intro_edge_bg"
    )
    val ink = Color(ScrollversePalette.INK_BLACK)
    val cream = Color(ScrollversePalette.CREAM)
    val coral = Color(ScrollversePalette.CORAL_ORANGE)
    val yellow = Color(ScrollversePalette.BUTTER_YELLOW)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (useDeckMode) edgeBg else edgeBg)
            .semantics {
                contentDescription = "Lost in the Scrollverse introduction. Tap anywhere to show Skip and Sound controls."
            }
            .pointerInput(exoPlayer, useDeckMode, isEnded) {
                if (useDeckMode) return@pointerInput
                coroutineScope {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pausedByHold = false
                        val holdJob = launch {
                            delay(240L)
                            if (exoPlayer != null && !isEnded) {
                                pausedByHold = true
                                isHoldPaused = true
                                exoPlayer.pause()
                            }
                        }
                        waitForUpOrCancellation()
                        holdJob.cancel()
                        if (pausedByHold) {
                            isHoldPaused = false
                            if (!isEnded) exoPlayer?.play()
                        } else {
                            controlsVisible = !controlsVisible
                            controlInteractionNonce += 1
                        }
                    }
                }
            }
    ) {
        if (!useDeckMode && exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CinematicReducedMotionDeck(
                scene = activeScene,
                deckIndex = deckIndex,
                totalScenes = ScrollverseIntroController.scenes.size,
                onPrev = { if (deckIndex > 0) deckIndex -= 1 },
                onNext = { if (deckIndex < ScrollverseIntroController.scenes.lastIndex) deckIndex += 1 }
            )
        }

        // Transient minimal Skip & Sound controls (hidden by default; shown on single tap or in static deck)
        AnimatedVisibility(
            visible = controlsVisible || useDeckMode,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!useDeckMode) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(cream.copy(alpha = 0.92f))
                            .border(2.dp, ink, CircleShape)
                            .clickable {
                                isMuted = !isMuted
                                controlInteractionNonce += 1
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute intro audio" else "Mute intro audio",
                            tint = ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(cream.copy(alpha = 0.94f))
                        .border(2.dp, ink, RoundedCornerShape(18.dp))
                        .clickable(onClick = onSkip)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isReplay) "Done" else "Skip",
                        fontFamily = FontRegistry.bricolageGrotesque,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = ink
                    )
                }
            }
        }

        // Clean finale actions on final video beat (first-launch only)
        AnimatedVisibility(
            visible = showFinaleCta,
            enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 2 },
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 24.dp, vertical = 22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onGetStarted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .border(3.dp, ink, RoundedCornerShape(27.dp)),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = coral, contentColor = cream)
                ) {
                    Text(
                        text = "Get Started",
                        fontFamily = FontRegistry.bricolageGrotesque,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp
                    )
                }
                OutlinedButton(
                    onClick = onSignIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(25.dp),
                    border = androidx.compose.foundation.BorderStroke(3.dp, ink),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = cream, contentColor = ink)
                ) {
                    Text(
                        text = "Sign In",
                        fontFamily = FontRegistry.bricolageGrotesque,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }
            }
        }

        if (isReplay && useDeckMode && deckIndex == ScrollverseIntroController.scenes.lastIndex) {
            Button(
                onClick = onSkip,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                    .padding(horizontal = 24.dp, vertical = 22.dp)
                    .height(52.dp)
                    .border(3.dp, ink, RoundedCornerShape(26.dp)),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = yellow, contentColor = ink)
            ) {
                Text(
                    text = "Done",
                    fontFamily = FontRegistry.bricolageGrotesque,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun CinematicReducedMotionDeck(
    scene: ScrollverseSceneSpec,
    deckIndex: Int,
    totalScenes: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val bg = Color(scene.bgHex)
    val accent = Color(scene.accentHex)
    val ink = Color(ScrollversePalette.INK_BLACK)
    val cream = Color(ScrollversePalette.CREAM)
    val yellow = Color(ScrollversePalette.BUTTER_YELLOW)
    val fg = if (scene.isDarkBg) cream else ink

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 28.dp.toPx()
            val dotR = 3.dp.toPx()
            val dotCol = if (scene.isDarkBg) cream.copy(alpha = 0.08f) else ink.copy(alpha = 0.07f)
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) {
                    drawCircle(color = dotCol, radius = dotR, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 24.dp)
                .padding(top = 64.dp, bottom = if (deckIndex == totalScenes - 1) 156.dp else 94.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent)
                    .border(2.dp, ink, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = scene.sfxTag,
                    fontFamily = FontRegistry.bricolageGrotesque,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = if (scene.accentHex == ScrollversePalette.BUTTER_YELLOW) ink else cream
                )
            }

            Spacer(Modifier.height(18.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(scene.stickerResId),
                    contentDescription = scene.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(138.dp)
                )
                Image(
                    painter = painterResource(scene.secondaryStickerResId),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(84.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = scene.headline,
                fontFamily = FontRegistry.bricolageGrotesque,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 30.sp,
                lineHeight = 34.sp,
                color = fg,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = scene.subtitle,
                fontFamily = FontRegistry.bricolageGrotesque,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = fg.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )

            if (scene.index == 3) {
                Spacer(Modifier.height(18.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(4.dp, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(cream)
                        .border(3.dp, ink, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScrollverseIntroController.illustrativeDnaBars.forEach { (label, frac, colorHex) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, fontFamily = FontRegistry.bricolageGrotesque, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = ink)
                            Text("${(frac * 100).roundToInt()}%", fontFamily = FontRegistry.bricolageGrotesque, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = ink)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFFE6DDD6))
                                .border(2.dp, ink, RoundedCornerShape(7.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .background(Color(colorHex))
                            )
                        }
                    }
                }
            }
        }

        if (deckIndex < totalScenes - 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onPrev,
                    enabled = deckIndex > 0,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = androidx.compose.foundation.BorderStroke(2.dp, ink),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = cream, contentColor = ink)
                ) {
                    Text("Previous", fontFamily = FontRegistry.bricolageGrotesque, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onNext,
                    modifier = Modifier.weight(1f).height(48.dp).border(2.dp, ink, RoundedCornerShape(24.dp)),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = yellow, contentColor = ink)
                ) {
                    Text("Next", fontFamily = FontRegistry.bricolageGrotesque, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
