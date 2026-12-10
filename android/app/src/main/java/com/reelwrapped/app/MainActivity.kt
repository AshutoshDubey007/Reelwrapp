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
import com.reelwrapped.app.analytics.RecapMp4Generator
import com.reelwrapped.app.analytics.RecapShareCardGenerator
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.overlay.FloatingCounterService
import com.reelwrapped.app.ui.MainViewModel
import com.reelwrapped.app.ui.screens.AppearanceScreen
import com.reelwrapped.app.ui.screens.HomeScreen
import com.reelwrapped.app.ui.screens.InsightsScreen
import com.reelwrapped.app.ui.screens.OnboardingContent
import com.reelwrapped.app.ui.screens.PreviewTargetMode
import com.reelwrapped.app.ui.screens.ProfileScreen
import com.reelwrapped.app.ui.screens.ThemePreviewScreen
import com.reelwrapped.app.ui.screens.ThemeSelectionScreen
import com.reelwrapped.app.ui.screens.WrappedScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingOAuthUri.value = intent?.data
        setContent {
            val incomingUri by pendingOAuthUri.collectAsState()
            WrappizRootApp(
                activity = this,
                incomingOAuthUri = incomingUri,
                onConsumeOAuthUri = { pendingOAuthUri.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { pendingOAuthUri.value = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappizRootApp(
    activity: ComponentActivity,
    incomingOAuthUri: android.net.Uri? = null,
    onConsumeOAuthUri: () -> Unit = {},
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

        SideEffect {
            val bgArgb = c.background.toArgb()
            val surfaceArgb = c.surface.toArgb()
            activity.enableEdgeToEdge(
                statusBarStyle = if (isDark) SystemBarStyle.dark(bgArgb) else SystemBarStyle.light(bgArgb, bgArgb),
                navigationBarStyle = if (isDark) SystemBarStyle.dark(surfaceArgb) else SystemBarStyle.light(surfaceArgb, surfaceArgb)
            )
        }

        var selectedTab by rememberSaveable { mutableIntStateOf(0) }
        var showOnboarding by remember { mutableStateOf(false) }
        var showAppearanceScreen by rememberSaveable { mutableStateOf(false) }
        var showThemePickerOnboarding by rememberSaveable { mutableStateOf(false) }
        var previewRequest by remember { mutableStateOf<ThemePreviewRequest?>(null) }

        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current

        val wrappedPeriod by viewModel.wrappedPeriod.collectAsState()
        val importPreview by viewModel.importPreview.collectAsState()
        val importStatusMessage by viewModel.importStatusMessage.collectAsState()
        val dailyStats by viewModel.activeProfileDailyStats.collectAsState()
        val sessions by viewModel.activeProfileSessions.collectAsState()
        val recentReels by viewModel.recentReels.collectAsState()
        val topCreators by viewModel.topCreators.collectAsState()
        val topAudio by viewModel.topAudio.collectAsState()
        val topGenres by viewModel.topGenres.collectAsState()
        val logs by viewModel.accessibilityLogs.collectAsState()
        val recap by viewModel.wrappedRecap.collectAsState()
        val homeRecap by viewModel.activeProfileRecap.collectAsState()

        val resolvedExportThemeId = if (status.wrappedExportInheritTheme) {
            activeThemeId
        } else {
            ThemeId.fromKey(status.wrappedExportThemeId)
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
                recap = recap,
                accountScopeLabel = viewModel.currentScopeLabel(status.profiles)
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
                        onRestoreDefault = { viewModel.restoreAppearanceDefaults() }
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
                            onOpenProfile = { selectedTab = 3 }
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
                        2 -> WrappedScreen(
                            wrappedPeriod = wrappedPeriod,
                            onSelectWrappedPeriod = { viewModel.setWrappedPeriod(it) },
                            excludeUsernamesByDefault = status.excludeUsernamesOnShare,
                            recap = recap,
                            exportThemeId = resolvedExportThemeId,
                            onCustomizeExportTheme = {
                                previewRequest = ThemePreviewRequest(resolvedExportThemeId, PreviewTargetMode.WRAPPED_EXPORT)
                            },
                            onSharePng = { includeCreator ->
                                val uri = RecapShareCardGenerator.generatePngUri(
                                    context = context,
                                    recap = recap,
                                    includeCreatorHandle = includeCreator,
                                    includeAccountUsername = false,
                                    exportThemeId = resolvedExportThemeId,
                                    isDarkVariant = null,
                                    aspectNineSixteen = false
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share WrappiZ Card"))
                            },
                            onShareStoryPng = { includeCreator ->
                                val uri = RecapShareCardGenerator.generatePngUri(
                                    context = context,
                                    recap = recap,
                                    includeCreatorHandle = includeCreator,
                                    includeAccountUsername = false,
                                    exportThemeId = resolvedExportThemeId,
                                    isDarkVariant = null,
                                    aspectNineSixteen = true
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share WrappiZ 9:16 Story"))
                            },
                            onShareMp4 = { includeCreator ->
                                try {
                                    val uri = RecapMp4Generator.generateMp4Uri(
                                        context = context,
                                        recap = recap,
                                        includeCreatorHandle = includeCreator,
                                        includeAccountUsername = false,
                                        exportThemeId = resolvedExportThemeId,
                                        isDarkVariant = null
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share WrappiZ Story"))
                                } catch (t: Throwable) {
                                    Toast.makeText(context, "MP4 export error: ${t.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onExportJson = exportJsonAction,
                            onCloseWrapped = { selectedTab = 0 }
                        )
                        3 -> ProfileScreen(
                            status = status,
                            logs = logs,
                            importStatusMessage = importStatusMessage,
                            onOpenOnboarding = { showOnboarding = true },
                            onOpenAppearance = { showAppearanceScreen = true },
                            onSelectAppTheme = { id ->
                                viewModel.setAppTheme(id.storageKey)
                                viewModel.setThemeOnboardingCompleted(true)
                            },
                            onSaveSupabaseConfig = { url, anon -> viewModel.setSupabaseConfig(url, anon) },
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
                            onResetStats = { viewModel.clearLocalData() },
                            onSetUiInspector = { viewModel.setUiInspectorEnabled(it) },
                            onToggleTestOverlay = { viewModel.toggleTestOverlay() }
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
