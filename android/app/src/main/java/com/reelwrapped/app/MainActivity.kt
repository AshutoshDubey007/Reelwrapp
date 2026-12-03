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
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reelwrapped.app.analytics.DataExportHelper
import com.reelwrapped.app.analytics.RecapMp4Generator
import com.reelwrapped.app.analytics.RecapShareCardGenerator
import com.reelwrapped.app.overlay.FloatingCounterService
import com.reelwrapped.app.ui.MainViewModel
import com.reelwrapped.app.ui.screens.HomeScreen
import com.reelwrapped.app.ui.screens.InsightsScreen
import com.reelwrapped.app.ui.screens.OnboardingContent
import com.reelwrapped.app.ui.screens.ProfileScreen
import com.reelwrapped.app.ui.screens.WrappedScreen
import com.reelwrapped.app.ui.theme.RWColors
import com.reelwrapped.app.ui.theme.ReelWrappedTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0D0D10")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#17171C"))
        )
        super.onCreate(savedInstanceState)
        setContent {
            ReelWrappedTheme {
                ReelWrappedApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelWrappedApp(viewModel: MainViewModel = hiltViewModel()) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showOnboarding by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val status by viewModel.liveStatus.collectAsState()
    val dailyStats by viewModel.dailyStats.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val recentReels by viewModel.recentReels.collectAsState()
    val topCreators by viewModel.topCreators.collectAsState()
    val topAudio by viewModel.topAudio.collectAsState()
    val topGenres by viewModel.topGenres.collectAsState()
    val logs by viewModel.accessibilityLogs.collectAsState()
    val recap by viewModel.wrappedRecap.collectAsState()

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

    val startTrackingAndCounter: () -> Unit = {
        viewModel.startTracking()
        ContextCompat.startForegroundService(
            context,
            Intent(context, FloatingCounterService::class.java)
        )
    }

    val stopTrackingAndCounter: () -> Unit = {
        viewModel.stopTracking()
        context.startService(
            Intent(context, FloatingCounterService::class.java).setAction(FloatingCounterService.ACTION_STOP)
        )
    }

    val exportJsonAction = {
        val uri = DataExportHelper.exportReelsToJsonUri(context, recentReels, recap)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Export ReelWrapped JSON"))
    }

    if (showOnboarding) {
        ModalBottomSheet(
            onDismissRequest = { showOnboarding = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = RWColors.Surface
        ) {
            OnboardingContent(
                status = status,
                onOpenAccessibilitySettings = {
                    viewModel.recordConsent("ACCESSIBILITY_SETTINGS_OPENED", true)
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onStartTracking = startTrackingAndCounter,
                onOpenInstagram = { openInstagramReels(context) },
                onDone = { showOnboarding = false }
            )
        }
    }

    Scaffold(
        containerColor = RWColors.Background,
        bottomBar = {
            NavigationBar(
                containerColor = RWColors.Surface,
                tonalElevation = 0.dp
            ) {
                val itemColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = RWColors.Primary,
                    selectedTextColor = RWColors.Primary,
                    indicatorColor = Color(0xFF231F35),
                    unselectedIconColor = RWColors.TextSecondary,
                    unselectedTextColor = RWColors.TextSecondary
                )
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                    label = { Text("Home") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Analytics, contentDescription = "Insights") },
                    label = { Text("Insights") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Wrapped") },
                    label = { Text("Wrapped") },
                    colors = itemColors
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                    label = { Text("Profile") },
                    colors = itemColors
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> HomeScreen(
                    status = status,
                    dailyStats = dailyStats,
                    sessions = sessions,
                    recap = recap,
                    onOpenInstagram = { openInstagramReels(context) },
                    onStartTracking = startTrackingAndCounter,
                    onTogglePause = { viewModel.togglePause() },
                    onOpenOnboarding = { showOnboarding = true },
                    onOpenWrapped = { selectedTab = 2 },
                    onOpenProfile = { selectedTab = 3 }
                )
                1 -> InsightsScreen(
                    dailyStats = dailyStats,
                    sessions = sessions,
                    recentReels = recentReels,
                    topCreators = topCreators,
                    topAudio = topAudio,
                    topGenres = topGenres,
                    recap = recap
                )
                2 -> WrappedScreen(
                    recap = recap,
                    onSharePng = { includeCreator ->
                        val uri = RecapShareCardGenerator.generatePngUri(context, recap, includeCreator)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share ReelWrapped Card"))
                    },
                    onShareMp4 = { includeCreator ->
                        try {
                            val uri = RecapMp4Generator.generateMp4Uri(context, recap, includeCreator)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "video/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share ReelWrapped Story"))
                        } catch (t: Throwable) {
                            Toast.makeText(context, "MP4 export error: ${t.message}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onExportJson = exportJsonAction
                )
                3 -> ProfileScreen(
                    status = status,
                    logs = logs,
                    onOpenOnboarding = { showOnboarding = true },
                    onOpenAccessibilitySettings = {
                        viewModel.recordConsent("ACCESSIBILITY_SETTINGS_OPENED", true)
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenOverlaySettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    },
                    onRequestNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onOpenBatterySettings = {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    },
                    onStartTracking = startTrackingAndCounter,
                    onStopTracking = stopTrackingAndCounter,
                    onTogglePause = { viewModel.togglePause() },
                    onSetCounterMode = { viewModel.setCounterMode(it) },
                    onSetCounterSize = { viewModel.setCounterSize(it) },
                    onSetPillOpacity = { viewModel.setPillOpacity(it) },
                    onSetOverlayTheme = { viewModel.setOverlayTheme(it) },
                    onSetMilestonesEnabled = { viewModel.setMilestonesEnabled(it) },
                    onSetOverlayHapticsEnabled = { viewModel.setOverlayHapticsEnabled(it) },
                    onExportJson = exportJsonAction,
                    onResetStats = { viewModel.clearLocalData() },
                    onSetUiInspector = { viewModel.setUiInspectorEnabled(it) },
                    onToggleTestOverlay = { viewModel.toggleTestOverlay() }
                )
            }
        }
    }
}

private fun openInstagramReels(context: Context) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage("com.instagram.android")
    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        Toast.makeText(context, "Open the Reels tab in Instagram to begin tracking.", Toast.LENGTH_SHORT).show()
    } else {
        Toast.makeText(context, "Instagram (com.instagram.android) is not installed.", Toast.LENGTH_LONG).show()
    }
}
