package com.reelwrapped.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reelwrapped.app.analytics.RecapShareCardGenerator
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.overlay.FloatingCounterService
import com.reelwrapped.app.ui.MainViewModel
import com.reelwrapped.app.ui.theme.CharcoalBg
import com.reelwrapped.app.ui.theme.CharcoalElevated
import com.reelwrapped.app.ui.theme.CharcoalSurface
import com.reelwrapped.app.ui.theme.ElectricPurple
import com.reelwrapped.app.ui.theme.MagentaAccent
import com.reelwrapped.app.ui.theme.OrangeHighlight
import com.reelwrapped.app.ui.theme.ReelWrappedTheme
import com.reelwrapped.app.ui.theme.TextMuted
import com.reelwrapped.app.ui.theme.TextPrimary
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ReelWrappedTheme {
                ReelWrappedApp()
            }
        }
    }
}

@Composable
fun ReelWrappedApp(viewModel: MainViewModel = hiltViewModel()) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Re-check real Accessibility, Instagram, Overlay, and Battery status whenever user returns to app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.recordConsent("POST_NOTIFICATIONS", granted)
    }

    Scaffold(
        containerColor = CharcoalBg,
        bottomBar = {
            NavigationBar(containerColor = CharcoalSurface) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Link, contentDescription = "Connect") },
                    label = { Text("Connect") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Wrapped") },
                    label = { Text("Wrapped") }
                )
                if (BuildConfig.DEBUG) {
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.BugReport, contentDescription = "Debug") },
                        label = { Text("Debug") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            when (selectedTab) {
                0 -> InstagramConnectionScreen(
                    viewModel = viewModel,
                    onStartTracking = {
                        viewModel.startTracking()
                        ContextCompat.startForegroundService(
                            context,
                            Intent(context, FloatingCounterService::class.java)
                        )
                    },
                    onStopTracking = {
                        viewModel.stopTracking()
                        context.startService(
                            Intent(context, FloatingCounterService::class.java).setAction(FloatingCounterService.ACTION_STOP)
                        )
                    },
                    onOpenInstagramReels = { openInstagramReels(context) },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
                1 -> LiveDashboardScreen(viewModel)
                2 -> WrappedScreen(viewModel)
                3 -> if (BuildConfig.DEBUG) DebugDiagnosticsScreen(viewModel)
            }
        }
    }
}

private fun openInstagramReels(context: Context) {
    val reelsDeepLink = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/reels/")).apply {
        setPackage("com.instagram.android")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(reelsDeepLink)
    } catch (_: Throwable) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.instagram.android")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            Toast.makeText(context, "Open the Reels tab in Instagram to begin tracking.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "Instagram (com.instagram.android) is not installed.", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun InstagramConnectionScreen(
    viewModel: MainViewModel,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onOpenInstagramReels: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    val status by viewModel.liveStatus.collectAsState()
    val context = LocalContext.current
    val accessibilityOk = status.accessibilityConnected || status.accessibilityEnabledInSettings

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Instagram Connection", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("Connect AccessibilityService & launch Instagram Reels", fontSize = 13.sp, color = ElectricPurple)
        }

        item {
            SurfaceBlock {
                Text("REAL-TIME CONNECTION STATUS", fontSize = 11.sp, color = TextMuted, letterSpacing = 1.sp)
                Spacer(Modifier.height(8.dp))
                StatusRow("Instagram Installed", if (status.instagramInstalled) "Installed" else "Not Installed", status.instagramInstalled)
                StatusRow("Accessibility Permission", if (accessibilityOk) "Enabled" else "Disabled", accessibilityOk)
                StatusRow("Tracking Service", status.serviceStatus.name, status.trackingEnabled && accessibilityOk)
                StatusRow("Overlay Permission", if (status.overlayPermissionGranted) "Granted" else "Not Granted", status.overlayPermissionGranted)
                StatusRow("Battery Optimization", if (status.batteryOptimizationIgnored) "Unrestricted" else "Restricted (may stop)", status.batteryOptimizationIgnored)
            }
        }

        item {
            SurfaceBlock {
                Text("PROMINENT DISCLOSURE", fontSize = 11.sp, color = OrangeHighlight, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "ReelWrapped uses AccessibilityService strictly on com.instagram.android with your explicit consent. It never uses screen recording, screenshots, audio capture, passwords, or private messages.",
                    fontSize = 12.sp,
                    color = TextMuted
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        viewModel.recordConsent("ACCESSIBILITY_SETTINGS_OPENED", true)
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (accessibilityOk) "Accessibility Settings (Enabled)" else "Enable Accessibility")
                }
            }
        }

        item {
            SurfaceBlock {
                Text("TRACKING CONTROLS", fontSize = 11.sp, color = TextMuted, letterSpacing = 1.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onStartTracking,
                        enabled = !status.trackingEnabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricPurple)
                    ) {
                        Text("Start Tracking")
                    }
                    Button(
                        onClick = { viewModel.togglePause() },
                        enabled = status.trackingEnabled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = OrangeHighlight)
                    ) {
                        Text(if (status.isPaused) "Resume" else "Pause Tracking")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onStopTracking,
                        enabled = status.trackingEnabled,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stop Tracking", color = MagentaAccent)
                    }
                    Button(
                        onClick = onOpenInstagramReels,
                        enabled = status.instagramInstalled,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MagentaAccent)
                    ) {
                        Text("Open Instagram")
                    }
                }
            }
        }

        item {
            SurfaceBlock {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Floating Live Counter", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Text("Shows ● N Reels only while watching Reels", fontSize = 12.sp, color = TextMuted)
                    }
                    Switch(
                        checked = status.counterMode == CounterMode.FLOATING_PILL,
                        onCheckedChange = { enabled ->
                            viewModel.setCounterMode(if (enabled) CounterMode.FLOATING_PILL else CounterMode.NOTIFICATION_ONLY)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CounterSize.entries.forEach { size ->
                        OutlinedButton(onClick = { viewModel.setCounterSize(size) }) {
                            Text(
                                text = size.label,
                                color = if (status.counterSize == size) ElectricPurple else TextMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }) {
                        Text("Overlay Perm")
                    }
                    OutlinedButton(onClick = onRequestNotifications) {
                        Text("Notifications")
                    }
                    OutlinedButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }) {
                        Text("Battery")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = TextMuted)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (ok) ElectricPurple else OrangeHighlight)
    }
}

@Composable
private fun LiveDashboardScreen(viewModel: MainViewModel) {
    val status by viewModel.liveStatus.collectAsState()
    val recentReels by viewModel.recentReels.collectAsState()
    val topCreators by viewModel.topCreators.collectAsState()
    val topAudio by viewModel.topAudio.collectAsState()
    val topGenres by viewModel.topGenres.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Live Dashboard", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("Status: ${status.serviceStatus.name} · ${status.trackingState.name}", fontSize = 12.sp, color = ElectricPurple)
        }

        item {
            SurfaceBlock {
                Text("TODAY'S TRACKED ACTIVITY", fontSize = 11.sp, color = TextMuted, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                Text("${status.todayReelsCount} Reels today", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                Text(
                    text = "Current session: ${status.currentSessionReelsCount} Reels · Duration: ${status.todayDurationMs / 60000L}m ${(status.todayDurationMs % 60000L) / 1000L}s",
                    fontSize = 13.sp,
                    color = MagentaAccent
                )
                Text("Last Reel: ${status.lastDetectedSummary}", fontSize = 12.sp, color = TextPrimary)
                Text("Tracking gaps today: ${status.todayGapsCount}", fontSize = 12.sp, color = TextMuted)
            }
        }

        item {
            SurfaceBlock {
                Text("TOP HIGHLIGHTS (ROOM + FLOW)", fontSize = 11.sp, color = TextMuted, letterSpacing = 1.sp)
                Spacer(Modifier.height(6.dp))
                Text("Top Creator: ${topCreators.firstOrNull()?.let { "@${it.name} (${it.count}x)" } ?: "None yet"}", color = TextPrimary, fontSize = 13.sp)
                Text("Top Audio: ${topAudio.firstOrNull()?.let { "${it.name} (${it.count}x)" } ?: "None yet"}", color = TextPrimary, fontSize = 13.sp)
                Text(
                    text = "Top Categories: ${topGenres.take(3).joinToString { "${it.name} (${it.count})" }.ifBlank { "None yet" }}",
                    color = ElectricPurple,
                    fontSize = 13.sp
                )
            }
        }

        item {
            Text("RECENT DETECTED REELS", fontSize = 11.sp, color = TextMuted, letterSpacing = 1.sp)
        }

        if (recentReels.isEmpty()) {
            item {
                SurfaceBlock {
                    Text(
                        text = "No Reels stored yet. Connect AccessibilityService, tap Start Tracking, and scroll Instagram Reels.",
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                }
            }
        } else {
            items(recentReels.take(12), key = { it.id }) { reel ->
                SurfaceBlock {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(reel.creatorUsername?.let { "@$it" } ?: "Creator unavailable", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Text("${reel.primaryGenre} (${(reel.detectionConfidence * 100).toInt()}%)", fontSize = 12.sp, color = ElectricPurple)
                    }
                    if (!reel.audioLabel.isNullOrBlank()) {
                        Text("Audio: ${reel.audioLabel}", fontSize = 12.sp, color = MagentaAccent)
                    }
                    Text("${reel.matchClassification} · Seen ${reel.appearanceCount}x", fontSize = 11.sp, color = TextMuted)
                }
            }
        }
    }
}

@Composable
private fun WrappedScreen(viewModel: MainViewModel) {
    val recap by viewModel.wrappedRecap.collectAsState()
    val context = LocalContext.current
    var includeCreatorInShare by remember { mutableStateOf(true) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Your Wrapped", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("Tracked Range: ${recap.trackedDateRange}", fontSize = 12.sp, color = ElectricPurple)
        }

        item {
            SurfaceBlock {
                Text("REEL PERSONALITY", fontSize = 11.sp, color = MagentaAccent, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(recap.reelPersonality, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    text = "${recap.totalTransitions} transitions · ${recap.uniqueMetadataRecords} unique records · ${recap.repeatedAppearances} repeats",
                    fontSize = 12.sp,
                    color = TextMuted
                )
            }
        }

        item {
            SurfaceBlock {
                Text("SCROLL DNA", fontSize = 11.sp, color = ElectricPurple, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                val peakHourStr = recap.scrollDna.peakHour24?.let { "${it}:00" } ?: "Unavailable"
                Text("Peak Hour: $peakHourStr · Peak Day: ${recap.scrollDna.peakWeekday ?: "Unavailable"}", color = TextPrimary, fontSize = 13.sp)
                Text("Sessions: ${recap.scrollDna.totalSessions} · Avg: ${recap.scrollDna.avgSessionDurationMinutes}m · Repeat: ${recap.scrollDna.repeatRatePercent}%", color = TextMuted, fontSize = 12.sp)
            }
        }

        item {
            SurfaceBlock {
                Text("AUDIO ERA & ALGORITHM EVOLUTION", fontSize = 11.sp, color = OrangeHighlight, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text("Top Audio: ${recap.audioEra.topAudioLabel ?: "No audio metadata yet"}", color = TextPrimary, fontSize = 13.sp)
                Text("Evolution: ${recap.algorithmEvolutionNote}", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Coverage: Creator ${recap.coverage.creatorCoveragePercent}% · Caption ${recap.coverage.captionCoveragePercent}% · Audio ${recap.coverage.audioCoveragePercent}% · Genre ${recap.coverage.genreCoveragePercent}%",
                    color = ElectricPurple,
                    fontSize = 11.sp
                )
            }
        }

        item {
            SurfaceBlock {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include @creator on share card", color = TextPrimary, fontSize = 13.sp)
                    Switch(checked = includeCreatorInShare, onCheckedChange = { includeCreatorInShare = it })
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val uri = RecapShareCardGenerator.generatePngUri(context, recap, includeCreatorInShare)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share ReelWrapped Card"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MagentaAccent)
                ) {
                    Text("Share PNG Recap Card")
                }
            }
        }
    }
}

@Composable
private fun DebugDiagnosticsScreen(viewModel: MainViewModel) {
    val status by viewModel.liveStatus.collectAsState()
    val logs by viewModel.accessibilityLogs.collectAsState()
    val diag = status.diagnostics

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Debug Diagnostics", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text("Debug-only physical device telemetry (DMs excluded)", fontSize = 12.sp, color = TextMuted)
        }

        item {
            SurfaceBlock {
                StatusRow("Accessibility Permission", status.accessibilityEnabledInSettings.toString(), status.accessibilityEnabledInSettings)
                StatusRow("Service Connected", status.accessibilityConnected.toString(), status.accessibilityConnected)
                StatusRow("Tracking Enabled", status.trackingEnabled.toString(), status.trackingEnabled)
                StatusRow("Instagram Foreground", diag.instagramInForeground.toString(), diag.instagramInForeground)
                StatusRow("Reels Interface Detected", diag.reelsInterfaceDetected.toString(), diag.reelsInterfaceDetected)
                StatusRow("Overlay Status", diag.overlayAttachmentStatus, diag.overlayAttachmentStatus.startsWith("ATTACHED"))
                Text("Relevant Events: ${diag.relevantEventsCount} | Transitions: ${diag.detectedTransitionsCount} | Rejected Dups: ${diag.rejectedDuplicatesCount} | Stale: ${diag.rejectedStaleMetadataCount}", fontSize = 12.sp, color = ElectricPurple)
                Text("Extracted: Creator=${diag.creatorSuccessCount}, Caption=${diag.captionSuccessCount}, Audio=${diag.audioSuccessCount}, Genre=${diag.classifiedSuccessCount}, Unknown=${diag.unknownMetadataCount}", fontSize = 12.sp, color = TextPrimary)
                Text("DB Records: ${diag.databaseRecordCount} | Recent Types: ${diag.recentEventTypes.joinToString()}", fontSize = 12.sp, color = TextMuted)
                Text("Metadata: ${diag.lastMetadataSummary}", fontSize = 12.sp, color = TextPrimary)
                Text("Confidence: ${(diag.lastDetectionConfidence * 100).toInt()}% | Last Event: ${diag.lastSuccessfulEventSummary} (${diag.lastSuccessfulEventAtMs})", fontSize = 12.sp, color = MagentaAccent)
                if (diag.lastRuntimeError != "None") {
                    Text("Runtime Error: ${diag.lastRuntimeError}", fontSize = 12.sp, color = OrangeHighlight)
                }
            }
        }

        item {
            SurfaceBlock {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Accessibility UI Tree Inspector", fontWeight = FontWeight.SemiBold, color = TextPrimary)
                        Text("Observe real Instagram node IDs/classes", fontSize = 12.sp, color = TextMuted)
                    }
                    Switch(
                        checked = status.uiInspectorEnabled,
                        onCheckedChange = { viewModel.setUiInspectorEnabled(it) }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = status.latestUiDump,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = ElectricPurple
                )
            }
        }

        item {
            SurfaceBlock {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Clear Local Database", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = { viewModel.clearLocalData() }) {
                        Text("Clear All", color = MagentaAccent)
                    }
                }
            }
        }

        items(logs.take(12), key = { it.id }) { log ->
            SurfaceBlock {
                Text("${log.stateAfter} · ev=${log.eventType}", fontSize = 12.sp, color = ElectricPurple)
                Text(log.summary, fontSize = 11.sp, color = TextPrimary)
            }
        }
    }
}

@Composable
private fun SurfaceBlock(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CharcoalSurface, RoundedCornerShape(16.dp))
            .border(1.dp, CharcoalElevated, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        content()
    }
}
