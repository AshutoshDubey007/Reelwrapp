package com.reelwrapped.app

import android.Manifest
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.reelwrapped.app.analytics.DataExportHelper
import com.reelwrapped.app.analytics.RecapNotificationHelper
import com.reelwrapped.app.analytics.WrappedSnapshot
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.overlay.FloatingCounterService
import com.reelwrapped.app.ui.MainViewModel
import com.reelwrapped.app.ui.screens.AppearanceScreen
import com.reelwrapped.app.ui.screens.CinematicIntroScreen
import com.reelwrapped.app.ui.screens.FullScreenWrappedPlayer
import com.reelwrapped.app.ui.screens.HomeScreen
import com.reelwrapped.app.ui.screens.InsightsScreen
import com.reelwrapped.app.ui.screens.OnboardingContent
import com.reelwrapped.app.ui.screens.PreviewTargetMode
import com.reelwrapped.app.ui.screens.ProfileScreen
import com.reelwrapped.app.ui.screens.ScrollversePalette
import com.reelwrapped.app.ui.screens.ThemePreviewScreen
import com.reelwrapped.app.ui.screens.ThemeSelectionScreen
import com.reelwrapped.app.ui.screens.WidgetStudioScreen
import com.reelwrapped.app.ui.screens.WrappedLandingScreen
import com.reelwrapped.app.widget.WidgetStatsSnapshot
import com.reelwrapped.app.widget.WrappizWidgetRenderer
import com.reelwrapped.app.ui.theme.NavigationStyle
import com.reelwrapped.app.ui.theme.ThemeId
import com.reelwrapped.app.ui.theme.ThemeVariant
import com.reelwrapped.app.ui.theme.ThemedBackgroundCanvas
import com.reelwrapped.app.ui.theme.WrappizTheme
import dagger.hilt.android.AndroidEntryPoint

private data class ThemePreviewRequest(
    val themeId: ThemeId,
    val targetMode: PreviewTargetMode
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val pendingOAuthUri = kotlinx.coroutines.flow.MutableStateFlow<android.net.Uri?>(null)
    private val pendingWidgetDest = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingOAuthUri.value = intent?.data
        pendingWidgetDest.value = intent?.getStringExtra(WrappizWidgetRenderer.EXTRA_WIDGET_DESTINATION)
        setContent {
            val incomingUri by pendingOAuthUri.collectAsState()
            val incomingWidgetDest by pendingWidgetDest.collectAsState()
            WrappizRootApp(
                activity = this,
                incomingOAuthUri = incomingUri,
                onConsumeOAuthUri = { pendingOAuthUri.value = null },
                incomingWidgetDestination = incomingWidgetDest,
                onConsumeWidgetDestination = { pendingWidgetDest.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { pendingOAuthUri.value = it }
        intent.getStringExtra(WrappizWidgetRenderer.EXTRA_WIDGET_DESTINATION)?.let {
            pendingWidgetDest.value = it
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappizRootApp(
    activity: ComponentActivity,
    incomingOAuthUri: android.net.Uri? = null,
    onConsumeOAuthUri: () -> Unit = {},
    incomingWidgetDestination: String? = null,
    onConsumeWidgetDestination: () -> Unit = {},
    viewModel: MainViewModel = hiltViewModel()
) {
    val status by viewModel.liveStatus.collectAsState()
    val activeThemeId = ThemeId.fromKey(status.appThemeId)
    val activeVariant = ThemeVariant.fromKey(status.themeVariant)

    WrappizTheme(
        themeId = activeThemeId,
        variant = activeVariant,
        decorativeAnimations = status.decorativeAnimationsEnabled
    ) {
        val c = WrappizTheme.colors
        val isDark = WrappizTheme.isDark

        var selectedTab by rememberSaveable { mutableIntStateOf(0) }
        var showOnboarding by remember { mutableStateOf(false) }
        var showAppearanceScreen by rememberSaveable { mutableStateOf(false) }
        var showThemePickerOnboarding by rememberSaveable { mutableStateOf(false) }
        var forceReplayScrollverse by rememberSaveable { mutableStateOf(false) }
        var showWidgetStudio by rememberSaveable { mutableStateOf(false) }
        var previewRequest by remember { mutableStateOf<ThemePreviewRequest?>(null) }
        var activeWrappedSnapshot by remember { mutableStateOf<WrappedSnapshot?>(null) }

        val showIntroRoute = forceReplayScrollverse || (status.hasLoadedInitialPrefs && !status.hasSeenScrollverseIntro)
        val isFullScreenImmersiveRoute = showIntroRoute || activeWrappedSnapshot != null || previewRequest != null

        SideEffect {
            if (!isFullScreenImmersiveRoute) {
                val bgArgb = c.background.toArgb()
                val surfaceArgb = c.surface.toArgb()
                activity.enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(bgArgb) else SystemBarStyle.light(bgArgb, bgArgb),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(surfaceArgb) else SystemBarStyle.light(surfaceArgb, surfaceArgb)
                )
            }
        }

        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current

        val wrappedPeriod by viewModel.wrappedPeriod.collectAsState()
        val importPreview by viewModel.importPreview.collectAsState()
        val importStatusMessage by viewModel.importStatusMessage.collectAsState()
        val dailyStats by viewModel.activeProfileDailyStats.collectAsState()
        val sessions by viewModel.activeProfileSessions.collectAsState()
        val recentReels by viewModel.recentReels.collectAsState()
        val allAppearances by viewModel.allAppearances.collectAsState()
        val topCreators by viewModel.topCreators.collectAsState()
        val topAudio by viewModel.topAudio.collectAsState()
        val topGenres by viewModel.topGenres.collectAsState()
        val recap by viewModel.wrappedRecap.collectAsState()
        val homeRecap by viewModel.activeProfileRecap.collectAsState()

        val lifetimeReelsCount = dailyStats.sumOf { it.totalTransitions }
        val lifetimeDurationMinutes = (dailyStats.sumOf { it.totalDurationMs } / 60000L).toInt()

        androidx.compose.runtime.LaunchedEffect(dailyStats) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                RecapNotificationHelper.checkAndNotifyIfDue(context, dailyStats)
            }
        }

        val importPickerLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                viewModel.inspectImportUri(context, uri)
            }
        }

        androidx.compose.runtime.LaunchedEffect(incomingOAuthUri) {
            if (incomingOAuthUri != null) {
                viewModel.handleIncomingOAuthUri(incomingOAuthUri)
                onConsumeOAuthUri()
            }
        }

        androidx.compose.runtime.LaunchedEffect(incomingWidgetDestination) {
            when (incomingWidgetDestination) {
                WrappizWidgetRenderer.DEST_HOME -> {
                    selectedTab = 0
                    showAppearanceScreen = false
                    showWidgetStudio = false
                }
                WrappizWidgetRenderer.DEST_INSIGHTS,
                WrappizWidgetRenderer.DEST_CATEGORIES -> {
                    selectedTab = 1
                    showAppearanceScreen = false
                    showWidgetStudio = false
                }
                WrappizWidgetRenderer.DEST_WRAPPED -> {
                    selectedTab = 2
                    showAppearanceScreen = false
                    showWidgetStudio = false
                }
                WrappizWidgetRenderer.DEST_TRACKING_SETTINGS -> {
                    selectedTab = 3
                    showAppearanceScreen = false
                    showWidgetStudio = false
                }
            }
            if (incomingWidgetDestination != null) {
                onConsumeWidgetDestination()
            }
        }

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
            if (status.counterMode == CounterMode.NOTIFICATION_ONLY) {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, FloatingCounterService::class.java)
                )
            }
        }

        val stopTrackingAndCounter: () -> Unit = {
            viewModel.stopTracking()
            context.startService(
                Intent(context, FloatingCounterService::class.java).setAction(FloatingCounterService.ACTION_STOP)
            )
        }

        val exportJsonAction = {
            val uri = DataExportHelper.exportReelsToJsonUri(
                context = context,
                reels = recentReels,
                recap = homeRecap,
                accountScopeLabel = viewModel.currentScopeLabel(status.profiles),
                appearances = allAppearances
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Export WrappiZ JSON"))
        }

        if (importPreview != null) {
            val preview = importPreview!!
            AlertDialog(
                onDismissRequest = { viewModel.dismissImportPreview() },
                containerColor = c.surface,
                title = { Text("Import Preview · ${preview.fileName}", color = c.textPrimary) },
                text = {
                    Column {
                        Text(preview.note, color = c.textSecondary)
                        if (preview.skippedSensitiveFilesCount > 0) {
                            Text("Skipped ${preview.skippedSensitiveFilesCount} private/sensitive entries.", color = c.accent)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = { viewModel.confirmImport(null) },
                        enabled = preview.candidateItems.isNotEmpty()
                    ) {
                        Text("Import (${preview.candidateItems.size})", color = c.primary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissImportPreview() }) {
                        Text("Cancel", color = c.textPrimary)
                    }
                }
            )
        }

        if (showOnboarding) {
            ModalBottomSheet(
                onDismissRequest = { showOnboarding = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = c.surface
            ) {
                OnboardingContent(
                    status = status,
                    onSignInWithGoogle = { viewModel.startGoogleOAuthInBrowser(context) },
                    onAcceptPrivacyDisclosure = { viewModel.recordConsent("TRACKING_PRIVACY_DISCLOSURE", true) },
                    onOpenAccessibilitySettings = {
                        viewModel.recordConsent("ACCESSIBILITY_SETTINGS_OPENED", true)
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onSetFloatingCounter = { viewModel.setFloatingCounterEnabled(it) },
                    onOpenThemePicker = { showThemePickerOnboarding = true },
                    onStartTracking = startTrackingAndCounter,
                    onOpenInstagram = { openInstagramReels(context) },
                    onDone = { showOnboarding = false }
                )
            }
        }

        // Full-Screen Live Theme Preview overlay (does not mutate Room DB until Apply)
        val activePreview = previewRequest
        if (activePreview != null) {
            ThemePreviewScreen(
                initialThemeId = activePreview.themeId,
                initialVariant = activeVariant,
                decorativeAnimations = status.decorativeAnimationsEnabled,
                liveStatus = status,
                realDailyStats = dailyStats,
                realRecap = homeRecap,
                targetMode = activePreview.targetMode,
                onApplyTheme = { chosenId, chosenVariant ->
                    when (activePreview.targetMode) {
                        PreviewTargetMode.APP_THEME -> {
                            viewModel.setAppTheme(chosenId.storageKey)
                            viewModel.setThemeVariant(chosenVariant.storageKey)
                            viewModel.setThemeOnboardingCompleted(true)
                        }
                        PreviewTargetMode.SCROLL_ISLAND -> {
                            viewModel.setScrollIslandInheritTheme(false)
                            viewModel.setScrollIslandCustomTheme(chosenId.storageKey)
                        }
                        PreviewTargetMode.WRAPPED_EXPORT -> {
                            viewModel.setWrappedExportInheritTheme(false)
                            viewModel.setWrappedExportTheme(chosenId.storageKey)
                        }
                    }
                    previewRequest = null
                },
                onClose = { previewRequest = null }
            )
            return@WrappizTheme
        }

        // Prevent flashing Home behind cinematic onboarding during initial datastore/marker load
        if (!status.hasLoadedInitialPrefs) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(ScrollversePalette.CREAM))
            )
            return@WrappizTheme
        }

        // Dedicated Full-Screen Edge-to-Edge Wrapped Player (no Scaffold / bottom navigation)
        val launchedWrapped = activeWrappedSnapshot
        if (launchedWrapped != null) {
            FullScreenWrappedPlayer(
                snapshot = launchedWrapped,
                themeId = activeThemeId,
                isDark = isDark,
                excludeUsernamesByDefault = status.excludeUsernamesOnShare,
                onClose = { activeWrappedSnapshot = null }
            )
            return@WrappizTheme
        }

        // Dedicated Full-Screen Comic Book x Sticker First-Launch / Replay Intro
        if (showIntroRoute) {
            val isReplay = forceReplayScrollverse && status.hasSeenScrollverseIntro
            val finishIntro: (openOnboardingSheet: Boolean, launchSignIn: Boolean) -> Unit = { openSheet, signIn ->
                forceReplayScrollverse = false
                if (!status.hasSeenScrollverseIntro) {
                    viewModel.setHasSeenScrollverseIntro(true)
                }
                if (signIn) {
                    viewModel.startGoogleOAuthInBrowser(context)
                }
                if (openSheet && (!isReplay || !status.accessibilityEnabledInSettings)) {
                    showOnboarding = true
                }
            }
            CinematicIntroScreen(
                isReplay = isReplay,
                onGetStarted = { finishIntro(true, false) },
                onSignIn = { finishIntro(true, true) },
                onSkip = {
                    val shouldOpenSetup = !isReplay && !status.accessibilityEnabledInSettings && !status.profileOnboardingCompleted
                    finishIntro(shouldOpenSetup, false)
                }
            )
            return@WrappizTheme
        }

        // Optional Onboarding Theme Picker ("Make it yours.")
        if (showThemePickerOnboarding) {
            ThemeSelectionScreen(
                currentThemeId = status.appThemeId,
                variant = activeVariant,
                sampleCount = status.todayReelsCount,
                onPreviewFullScreen = { id ->
                    previewRequest = ThemePreviewRequest(id, PreviewTargetMode.APP_THEME)
                },
                onApplyTheme = { chosenId ->
                    viewModel.setAppTheme(chosenId.storageKey)
                    viewModel.setThemeOnboardingCompleted(true)
                    showThemePickerOnboarding = false
                },
                onSkip = {
                    viewModel.setThemeOnboardingCompleted(true)
                    showThemePickerOnboarding = false
                }
            )
            return@WrappizTheme
        }

        Box(modifier = Modifier.fillMaxSize()) {
            ThemedBackgroundCanvas()

            if (showWidgetStudio) {
                Box(modifier = Modifier.fillMaxSize().padding(top = 12.dp, bottom = 12.dp)) {
                    val studioSnapshot = WidgetStatsSnapshot(
                        todayReelsCount = status.todayReelsCount,
                        todayDurationMinutes = (status.todayDurationMs / 60000L).toInt(),
                        todaySessionsCount = sessions.count {
                            java.time.Instant.ofEpochMilli(it.startedAtMs)
                                .atZone(java.time.ZoneId.systemDefault())
                                .toLocalDate() == java.time.LocalDate.now()
                        },
                        weeklyBars = (6L downTo 0L).map { d ->
                            val date = java.time.LocalDate.now().minusDays(d)
                            date.dayOfWeek.name.take(2) to dailyStats.filter { it.dateIso == date.toString() }.sumOf { it.totalTransitions }
                        },
                        weeklyTotalCount = dailyStats.take(7).sumOf { it.totalTransitions },
                        topCategoryKey = recap.topGenre,
                        topCategoryLabel = recap.topGenre?.takeIf { it != "UNKNOWN" }?.let {
                            com.reelwrapped.app.domain.model.GenreCategory.fromStorageKey(it).displayName
                        },
                        topCategories = recap.topCategoriesBreakdown.take(4).map { it.displayLabel to it.percentOfClassified },
                        metadataCoveragePercent = recap.coverage.genreCoveragePercent,
                        monthlyReelsCount = recap.totalTransitions,
                        monthlyDurationMinutes = recap.totalDurationMinutes,
                        peakHour24 = recap.scrollDna.peakHour24,
                        todaySponsoredCount = status.todaySponsoredCount,
                        monthlySponsoredCount = recap.sponsoredAppearancesCount,
                        trackingStatus = status.serviceStatus,
                        trackingEnabled = status.trackingEnabled,
                        appThemeId = activeThemeId,
                        isIllustrative = false
                    )
                    WidgetStudioScreen(
                        appThemeId = activeThemeId,
                        realStatsSnapshot = studioSnapshot,
                        onBack = { showWidgetStudio = false }
                    )
                }
                return@Box
            }

            if (showAppearanceScreen) {
                Box(modifier = Modifier.fillMaxSize().padding(top = 12.dp, bottom = 12.dp)) {
                    AppearanceScreen(
                        status = status,
                        onBack = { showAppearanceScreen = false },
                        onSelectAppTheme = { id ->
                            viewModel.setAppTheme(id.storageKey)
                            viewModel.setThemeOnboardingCompleted(true)
                        },
                        onSelectVariant = { v -> viewModel.setThemeVariant(v.storageKey) },
                        onSetDecorativeAnimations = { viewModel.setDecorativeAnimationsEnabled(it) },
                        onSetScrollIslandInherit = { viewModel.setScrollIslandInheritTheme(it) },
                        onSelectScrollIslandTheme = { id -> viewModel.setScrollIslandCustomTheme(id.storageKey) },
                        onSetWrappedExportInherit = { viewModel.setWrappedExportInheritTheme(it) },
                        onSelectWrappedExportTheme = { id -> viewModel.setWrappedExportTheme(id.storageKey) },
                        onOpenLivePreview = { id, mode ->
                            previewRequest = ThemePreviewRequest(id, mode)
                        },
                        onRestoreDefault = { viewModel.restoreAppearanceDefaults() },
                        onOpenWidgetStudio = {
                            showAppearanceScreen = false
                            showWidgetStudio = true
                        }
                    )
                }
                return@Box
            }

            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    val navMod = when (WrappizTheme.definition.navigationStyle) {
                        NavigationStyle.SHARP_RULED -> Modifier.border(1.dp, c.border)
                        NavigationStyle.FLOATING_BORDERED -> Modifier.border(1.dp, c.primary.copy(alpha = 0.4f))
                        else -> Modifier
                    }
                    NavigationBar(
                        modifier = navMod,
                        containerColor = c.surface,
                        tonalElevation = 0.dp
                    ) {
                        val itemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = c.primary,
                            selectedTextColor = c.primary,
                            indicatorColor = c.primary.copy(alpha = 0.16f),
                            unselectedIconColor = c.textSecondary,
                            unselectedTextColor = c.textSecondary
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
                            recap = homeRecap,
                            onOpenInstagram = { openInstagramReels(context) },
                            onStartTracking = startTrackingAndCounter,
                            onTogglePause = { viewModel.togglePause() },
                            onSetFloatingCounter = { viewModel.setFloatingCounterEnabled(it) },
                            onOpenOnboarding = { showOnboarding = true },
                            onOpenThemePicker = { showThemePickerOnboarding = true },
                            onOpenWrapped = { selectedTab = 2 },
                            onOpenProfile = { selectedTab = 3 },
                            onOpenWidgetStudio = { showWidgetStudio = true }
                        )
                        1 -> InsightsScreen(
                            dailyStats = dailyStats,
                            sessions = sessions,
                            recentReels = recentReels,
                            topCreators = topCreators,
                            topAudio = topAudio,
                            topGenres = topGenres,
                            recap = recap,
                            onCorrectReelCategory = { reelId, category ->
                                viewModel.correctReelCategory(reelId, category)
                            }
                        )
                        2 -> WrappedLandingScreen(
                            reels = recentReels,
                            sessions = sessions,
                            dailyStats = dailyStats,
                            onLaunchWrapped = { snapshot -> activeWrappedSnapshot = snapshot }
                        )
                        3 -> ProfileScreen(
                            status = status,
                            lifetimeReelsCount = lifetimeReelsCount,
                            lifetimeDurationMinutes = lifetimeDurationMinutes,
                            importStatusMessage = importStatusMessage,
                            onSetDisplayName = { viewModel.setUserDisplayName(it) },
                            onOpenOnboarding = { showOnboarding = true },
                            onOpenAppearance = { showAppearanceScreen = true },
                            onOpenWidgetStudio = { showWidgetStudio = true },
                            onReplayScrollverseIntro = { forceReplayScrollverse = true },
                            onSelectAppTheme = { id ->
                                viewModel.setAppTheme(id.storageKey)
                                viewModel.setThemeOnboardingCompleted(true)
                            },
                            onSignInWithGoogle = { viewModel.startGoogleOAuthInBrowser(context) },
                            onSignOutGoogle = { viewModel.signOutGoogleSession() },
                            onPickInstagramExport = {
                                importPickerLauncher.launch(arrayOf("application/zip", "application/json", "*/*"))
                            },
                            onDeleteImportedData = { viewModel.deleteImportedData() },
                            onSetLocalOnlyMode = { viewModel.setLocalOnlyMode(it) },
                            onSetExcludeUsernamesOnShare = { viewModel.setExcludeUsernamesOnShare(it) },
                            onOpenAccessibilitySettings = {
                                viewModel.recordConsent("ACCESSIBILITY_SETTINGS_OPENED", true)
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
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
                            onTogglePause = { viewModel.togglePause() },
                            onStopTracking = stopTrackingAndCounter,
                            onSetFloatingCounter = { viewModel.setFloatingCounterEnabled(it) },
                            onSetCounterMode = { mode ->
                                viewModel.setCounterMode(mode)
                                if (mode == CounterMode.NOTIFICATION_ONLY && status.trackingEnabled) {
                                    ContextCompat.startForegroundService(
                                        context,
                                        Intent(context, FloatingCounterService::class.java)
                                    )
                                } else {
                                    context.startService(
                                        Intent(context, FloatingCounterService::class.java).setAction(FloatingCounterService.ACTION_STOP)
                                    )
                                }
                            },
                            onSetCounterSize = { viewModel.setCounterSize(it) },
                            onSetPillOpacity = { viewModel.setPillOpacity(it) },
                            onSetMilestonesEnabled = { viewModel.setMilestonesEnabled(it) },
                            onSetOverlayHapticsEnabled = { viewModel.setOverlayHapticsEnabled(it) },
                            onExportJson = exportJsonAction,
                            onResetStats = { viewModel.clearLocalData() }
                        )
                    }
                }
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
