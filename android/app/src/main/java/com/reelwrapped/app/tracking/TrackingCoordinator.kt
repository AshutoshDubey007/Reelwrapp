package com.reelwrapped.app.tracking

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.room.withTransaction
import com.reelwrapped.app.data.local.AccessibilityLogDao
import com.reelwrapped.app.data.local.AccessibilityLogEntity
import com.reelwrapped.app.data.local.ConsentRecordDao
import com.reelwrapped.app.data.local.ConsentRecordEntity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.InstagramProfileDao
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.data.local.OverlayTheme
import com.reelwrapped.app.data.local.RecognizedReelDao
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelAppearanceDao
import com.reelwrapped.app.data.local.ReelAppearanceEntity
import com.reelwrapped.app.data.local.ReelWrappedDatabase
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.data.local.TrackingSessionDao
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.ClassificationSource
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.domain.model.GenreCategory
import com.reelwrapped.app.domain.model.MatchClassification
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.ml.GenreClassifier
import com.reelwrapped.app.recognition.MetadataFingerprintEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class TrackingServiceStatus {
    STOPPED,
    WAITING_FOR_ACCESSIBILITY,
    STANDBY,
    RUNNING,
    PAUSED
}

data class DebugDiagnosticsState(
    val instagramInForeground: Boolean = false,
    val reelsInterfaceDetected: Boolean = false,
    val rawEventCount: Int = 0,
    val candidateTransitionsCount: Int = 0,
    val acceptedTransitionsCount: Int = 0,
    val rejectedDuplicatesCount: Int = 0,
    val rejectedNonReelsCount: Int = 0,
    val recentEventTypes: List<Int> = emptyList(),
    val creatorSuccessCount: Int = 0,
    val captionSuccessCount: Int = 0,
    val audioSuccessCount: Int = 0,
    val classifiedSuccessCount: Int = 0,
    val unknownMetadataCount: Int = 0,
    val rejectedStaleMetadataCount: Int = 0,
    val overlayRequestedVisible: Boolean = false,
    val overlayAttachmentStatus: String = "DETACHED",
    val databaseRecordCount: Int = 0,
    val activeServiceInstanceCount: Int = 0,
    val lastDetectionToCounterLatencyMs: Long = 0L,
    val lastClassificationLatencyMs: Long = 0L,
    val classificationQueueDroppedCount: Int = 0,
    val lastRejectionReason: String = "None",
    val lastMetadataSummary: String = "None",
    val lastDetectionConfidence: Float = 0f,
    val lastSuccessfulEventSummary: String = "None",
    val lastSuccessfulEventAtMs: Long = 0L,
    val lastRuntimeError: String = "None"
)

data class LiveTrackingStatus(
    val instagramInstalled: Boolean = false,
    val accessibilityEnabledInSettings: Boolean = false,
    val accessibilityConnected: Boolean = false,
    val overlayPermissionGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val trackingEnabled: Boolean = false,
    val floatingCounterEnabled: Boolean = false,
    val isPaused: Boolean = false,
    val serviceStatus: TrackingServiceStatus = TrackingServiceStatus.STOPPED,
    val detectedScreen: InstagramScreen = InstagramScreen.OUTSIDE_INSTAGRAM,
    val screenConfidence: Float = 0f,
    val trackingState: TrackingState = TrackingState.OUTSIDE_INSTAGRAM,
    val testOverlayEnabled: Boolean = false,
    val todayReelsCount: Int = 0,
    val currentSessionReelsCount: Int = 0,
    val currentSessionDurationMs: Long = 0L,
    val todayDurationMs: Long = 0L,
    val todayGapsCount: Int = 0,
    val counterMode: CounterMode = CounterMode.FLOATING_PILL,
    val counterSize: CounterSize = CounterSize.MEDIUM,
    val overlayTheme: OverlayTheme = OverlayTheme.MIDNIGHT_PURPLE,
    val milestonesEnabled: Boolean = false,
    val overlayHapticsEnabled: Boolean = false,
    val pillX: Int = 36,
    val pillY: Int = 220,
    val pillMinimized: Boolean = false,
    val pillOpacityPercent: Int = 92,
    val uiInspectorEnabled: Boolean = false,
    val latestUiDump: String = "Enable Accessibility UI Tree Inspector and open Instagram Reels to observe real node trees.",
    val lastDetectedSummary: String = "Waiting for Instagram Reels...",
    val profiles: List<InstagramProfileEntity> = emptyList(),
    val attribution: AccountAttributionState = AccountAttributionState(),
    val pendingSelfVerification: Boolean = false,
    val pendingDetectedAccountForConnect: PendingAccountCandidate? = null,
    val pendingNewAccountCandidate: PendingAccountCandidate? = null,
    val lastVerificationNotice: String? = null,
    val profileOnboardingCompleted: Boolean = false,
    val localOnlyMode: Boolean = true,
    val excludeUsernamesOnShare: Boolean = true,
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val googleAuthSignedIn: Boolean = false,
    val googleOwnerConflict: Boolean = false,
    val metaOAuthBusy: Boolean = false,
    val appThemeId: String = "SUNSET_SOCIAL",
    val themeVariant: String = "SIGNATURE",
    val decorativeAnimationsEnabled: Boolean = true,
    val scrollIslandInheritTheme: Boolean = true,
    val scrollIslandCustomThemeId: String = "SUNSET_SOCIAL",
    val wrappedExportInheritTheme: Boolean = true,
    val wrappedExportThemeId: String = "SUNSET_SOCIAL",
    val hasCompletedThemeOnboarding: Boolean = false,
    val diagnostics: DebugDiagnosticsState = DebugDiagnosticsState()
)

@Singleton
class TrackingCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: ReelWrappedDatabase,
    private val preferences: TrackingPreferences,
    private val profileDao: InstagramProfileDao,
    private val sessionDao: TrackingSessionDao,
    private val reelDao: RecognizedReelDao,
    private val appearanceDao: ReelAppearanceDao,
    private val dailyStatDao: DailyStatDao,
    private val consentDao: ConsentRecordDao,
    private val accessibilityLogDao: AccessibilityLogDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val coordinatorMutex = Mutex()
    private val stateMachine = ReelsStateMachine()
    private val attributionMachine = AccountAttributionStateMachine()
    private val signalChannel = Channel<AccessibilitySignal>(Channel.UNLIMITED)
    private data class ClassificationTask(val reelId: Long, val snapshot: ReelMetadataSnapshot)
    private var classificationChannel = Channel<ClassificationTask>(capacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private var classificationWorkerJob: Job? = null
    private val creatorHistoryCache = mutableMapOf<String, Map<GenreCategory, Int>>()

    private val _liveStatus = MutableStateFlow(LiveTrackingStatus())
    val liveStatus: StateFlow<LiveTrackingStatus> = _liveStatus.asStateFlow()

    // Single authoritative in-memory state owned exclusively by the serialized processor
    private var activeProfileId: String? = null
    private var authoritativeTodayCount: Int = 0
    private var authoritativeTodayDurationMs: Long = 0L
    private var historicalOtherProfilesTodayCount: Int = 0
    private var historicalOtherProfilesTodayDurationMs: Long = 0L
    private var activeSessionId: Long? = null
    private var activeSessionStartedAtMs: Long = 0L
    private var activeSessionReelCount: Int = 0
    private var activeReelStartedAtMs: Long = 0L
    private var activeReelTransitionAtMs: Long = 0L
    private var previousReelCreator: String? = null
    private var pendingMetadata: ReelMetadataSnapshot = ReelMetadataSnapshot()
    private var recentReelsCache: MutableList<RecognizedReelEntity> = mutableListOf()
    private var knownProfilesCache: List<InstagramProfileEntity> = emptyList()
    private val declinedUsernamesCache: MutableSet<String> = mutableSetOf()
    private var lastDebugDumpLoggedAtMs: Long = 0L
    private var lastSwitcherOpenAtMs: Long = 0L
    private var sessionTickerJob: Job? = null

    init {
        refreshSystemStatus()
        observePreferences()
        observeActiveProfiles()
        seedAuthoritativeCountsAndStartProcessor()
        observeDbRecordCount()
    }

    private fun observeActiveProfiles() {
        scope.launch {
            profileDao.observeActiveProfiles().collectLatest { list ->
                knownProfilesCache = list
                _liveStatus.value = _liveStatus.value.copy(profiles = list)
            }
        }
    }

    private fun seedAuthoritativeCountsAndStartProcessor() {
        scope.launch {
            val initialPrefs = preferences.prefsFlow.first()
            val profiles = profileDao.getActiveProfiles()
            knownProfilesCache = profiles

            // Simplified product direction: track combined activity under the WrappiZ user without Instagram profile linking.
            activeProfileId = null
            val restoredAttr = AccountAttributionState(
                activeProfileId = null,
                username = null,
                userConfirmedProfileAssociation = false,
                deviceObservedIdentity = null,
                identificationMethod = "COMBINED",
                confidence = 1.0f,
                activeTrackingStatus = if (initialPrefs.trackingEnabled) "ACTIVE" else "COMBINED",
                trackingConsentGranted = initialPrefs.trackingEnabled,
                status = AccountAttributionStatus.UNASSIGNED
            )
            attributionMachine.restore(restoredAttr)

            val accEnabled = isAccessibilityServiceEnabledInSettings() || _liveStatus.value.accessibilityConnected
            val autoEnableTracking = accEnabled && !initialPrefs.userStoppedTracking
            if (autoEnableTracking && !initialPrefs.trackingEnabled) {
                preferences.setTrackingEnabled(true)
            }
            val effectiveTracking = initialPrefs.trackingEnabled || autoEnableTracking

            val today = LocalDate.now().toString()
            val todayStats = dailyStatDao.getAllByDate(today)
            historicalOtherProfilesTodayCount = todayStats.filter { it.profileId != null }.sumOf { it.totalTransitions }
            historicalOtherProfilesTodayDurationMs = todayStats.filter { it.profileId != null }.sumOf { it.totalDurationMs }
            val unassignedStat = todayStats.firstOrNull { it.profileId == null }
            authoritativeTodayCount = historicalOtherProfilesTodayCount + (unassignedStat?.totalTransitions ?: 0)
            authoritativeTodayDurationMs = historicalOtherProfilesTodayDurationMs + (unassignedStat?.totalDurationMs ?: 0L)
            recentReelsCache = reelDao.getRecentReels().toMutableList()

            _liveStatus.value = _liveStatus.value.copy(
                accessibilityEnabledInSettings = accEnabled,
                trackingEnabled = effectiveTracking,
                floatingCounterEnabled = initialPrefs.floatingCounterEnabled,
                counterMode = initialPrefs.counterMode,
                counterSize = initialPrefs.counterSize,
                overlayTheme = initialPrefs.overlayTheme,
                milestonesEnabled = initialPrefs.milestonesEnabled,
                overlayHapticsEnabled = initialPrefs.overlayHapticsEnabled,
                pillX = initialPrefs.pillX,
                pillY = initialPrefs.pillY,
                pillMinimized = initialPrefs.pillMinimized,
                pillOpacityPercent = initialPrefs.pillOpacityPercent,
                profiles = profiles,
                attribution = restoredAttr,
                profileOnboardingCompleted = initialPrefs.profileOnboardingCompleted,
                localOnlyMode = initialPrefs.localOnlyMode,
                excludeUsernamesOnShare = initialPrefs.excludeUsernamesOnShare,
                supabaseUrl = initialPrefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL },
                supabaseAnonKey = initialPrefs.supabaseAnonKey.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_ANON_KEY },
                googleAuthSignedIn = initialPrefs.supabaseAccessToken.isNotBlank(),
                googleOwnerConflict = com.reelwrapped.app.auth.MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict(
                    initialPrefs.googleOwnerUserId,
                    com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractJwtSubjectClaim(initialPrefs.supabaseAccessToken)
                ),
                appThemeId = initialPrefs.appThemeId,
                themeVariant = initialPrefs.themeVariant,
                decorativeAnimationsEnabled = initialPrefs.decorativeAnimationsEnabled,
                scrollIslandInheritTheme = initialPrefs.scrollIslandInheritTheme,
                scrollIslandCustomThemeId = initialPrefs.scrollIslandCustomThemeId,
                wrappedExportInheritTheme = initialPrefs.wrappedExportInheritTheme,
                wrappedExportThemeId = initialPrefs.wrappedExportThemeId,
                hasCompletedThemeOnboarding = initialPrefs.hasCompletedThemeOnboarding,
                todayReelsCount = authoritativeTodayCount,
                todayDurationMs = authoritativeTodayDurationMs,
                todayGapsCount = todayStats.sumOf { it.trackingGapsCount }
            )
            recomputeServiceStatus()

            // Reclassify stored UNKNOWN reels asynchronously without delaying live Reel signals
            launch { reclassifyUnknownFromStoredMetadata() }

            for (signal in signalChannel) {
                coordinatorMutex.withLock {
                    processSignalSequentially(signal)
                }
            }
        }
    }

    private suspend fun reclassifyUnknownFromStoredMetadata() {
        val recent = reelDao.getRecentReels()
        for (reel in recent) {
            if (reel.primaryGenre != "UNKNOWN") continue
            val snap = ReelMetadataSnapshot(
                creatorUsername = reel.creatorUsername,
                caption = reel.captionSnippet,
                hashtags = reel.hashtagsCsv.split(",").filter { it.isNotBlank() },
                audioTitle = reel.audioLabel
            )
            val preds = GenreClassifier.classify(snap)
            val top = preds.firstOrNull()
            if (top != null && top.category.name != "UNKNOWN") {
                reelDao.update(
                    reel.copy(
                        primaryGenre = top.category.name,
                        secondaryGenresCsv = preds.drop(1).joinToString(",") { it.category.name },
                        detectionConfidence = top.confidence
                    )
                )
            }
        }
    }

    private fun observeDbRecordCount() {
        scope.launch {
            reelDao.observeRecentReels().collectLatest { list ->
                _liveStatus.value = _liveStatus.value.copy(
                    diagnostics = _liveStatus.value.diagnostics.copy(databaseRecordCount = list.size)
                )
            }
        }
    }

    private fun observePreferences() {
        scope.launch {
            preferences.prefsFlow.collectLatest { prefs ->
                _liveStatus.value = _liveStatus.value.copy(
                    trackingEnabled = prefs.trackingEnabled,
                    floatingCounterEnabled = prefs.floatingCounterEnabled,
                    counterMode = prefs.counterMode,
                    counterSize = prefs.counterSize,
                    overlayTheme = prefs.overlayTheme,
                    milestonesEnabled = prefs.milestonesEnabled,
                    overlayHapticsEnabled = prefs.overlayHapticsEnabled,
                    pillX = prefs.pillX,
                    pillY = prefs.pillY,
                    pillMinimized = prefs.pillMinimized,
                    pillOpacityPercent = prefs.pillOpacityPercent,
                    profileOnboardingCompleted = prefs.profileOnboardingCompleted,
                    localOnlyMode = prefs.localOnlyMode,
                    excludeUsernamesOnShare = prefs.excludeUsernamesOnShare,
                    supabaseUrl = prefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL },
                    supabaseAnonKey = prefs.supabaseAnonKey.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_ANON_KEY },
                    googleAuthSignedIn = prefs.supabaseAccessToken.isNotBlank(),
                    googleOwnerConflict = com.reelwrapped.app.auth.MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict(
                        prefs.googleOwnerUserId,
                        com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractJwtSubjectClaim(prefs.supabaseAccessToken)
                    ),
                    appThemeId = prefs.appThemeId,
                    themeVariant = prefs.themeVariant,
                    decorativeAnimationsEnabled = prefs.decorativeAnimationsEnabled,
                    scrollIslandInheritTheme = prefs.scrollIslandInheritTheme,
                    scrollIslandCustomThemeId = prefs.scrollIslandCustomThemeId,
                    wrappedExportInheritTheme = prefs.wrappedExportInheritTheme,
                    wrappedExportThemeId = prefs.wrappedExportThemeId,
                    hasCompletedThemeOnboarding = prefs.hasCompletedThemeOnboarding
                )
                recomputeServiceStatus()
            }
        }
    }

    fun refreshSystemStatus() {
        val igInstalled = try {
            context.packageManager.getPackageInfo("com.instagram.android", 0)
            true
        } catch (_: Throwable) {
            false
        }

        val accEnabled = isAccessibilityServiceEnabledInSettings()
        if (!accEnabled) {
            updateClassificationWorker(false)
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)

        _liveStatus.value = _liveStatus.value.copy(
            instagramInstalled = igInstalled,
            accessibilityEnabledInSettings = accEnabled,
            overlayPermissionGranted = accEnabled || _liveStatus.value.accessibilityConnected,
            batteryOptimizationIgnored = batteryIgnored
        )
        recomputeServiceStatus()

        if (accEnabled && !_liveStatus.value.trackingEnabled) {
            scope.launch {
                val prefs = preferences.prefsFlow.first()
                if (!prefs.userStoppedTracking && !prefs.trackingEnabled) {
                    preferences.setTrackingEnabled(true)
                    _liveStatus.value = _liveStatus.value.copy(trackingEnabled = true, isPaused = false)
                    recomputeServiceStatus()
                }
            }
        }
    }

    private fun isAccessibilityServiceEnabledInSettings(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val boundList = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        if (boundList?.any {
                val si = it.resolveInfo?.serviceInfo
                si?.packageName == context.packageName && si.name == ReelsAccessibilityService::class.java.name
            } == true
        ) {
            return true
        }
        val comp = ComponentName(context, ReelsAccessibilityService::class.java)
        val full = comp.flattenToString()
        val short = comp.flattenToShortString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any {
            it.equals(full, ignoreCase = true) || it.equals(short, ignoreCase = true)
        }
    }

    private fun recomputeServiceStatus() {
        val cur = _liveStatus.value
        _liveStatus.value = cur.copy(serviceStatus = computeServiceStatus(cur))
    }

    companion object {
        @JvmStatic
        fun computeServiceStatus(cur: LiveTrackingStatus): TrackingServiceStatus {
            return when {
                !cur.trackingEnabled -> TrackingServiceStatus.STOPPED
                !cur.accessibilityConnected && !cur.accessibilityEnabledInSettings -> TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY
                cur.isPaused -> TrackingServiceStatus.PAUSED
                cur.trackingState == TrackingState.REEL_ACTIVE ||
                    cur.trackingState == TrackingState.REELS_INTERRUPTED ||
                    cur.trackingState == TrackingState.REELS_CANDIDATE -> TrackingServiceStatus.RUNNING
                else -> TrackingServiceStatus.STANDBY
            }
        }
    }

    fun startTracking() {
        scope.launch {
            coordinatorMutex.withLock {
                preferences.setUserStoppedTracking(false)
                preferences.setTrackingEnabled(true)
                stateMachine.setPaused(false, System.currentTimeMillis())
                val accEnabled = isAccessibilityServiceEnabledInSettings()
                _liveStatus.update {
                    it.copy(
                        isPaused = false,
                        trackingEnabled = true,
                        accessibilityEnabledInSettings = accEnabled,
                        lastVerificationNotice = if (accEnabled) {
                            "Reels tracking is active."
                        } else {
                            "Tracking ready. Enable WrappiZ in Android Accessibility Settings to begin counting Reels."
                        }
                    )
                }
                recomputeServiceStatus()
            }
        }
    }

    fun stopTracking() {
        val now = System.currentTimeMillis()
        scope.launch {
            coordinatorMutex.withLock {
                preferences.setUserStoppedTracking(true)
                preferences.setTrackingEnabled(false)
                val result = stateMachine.setPaused(true, now)
                if (result.sessionEnded || activeSessionId != null || activeReelStartedAtMs > 0L) {
                    finalizeCurrentReelAndSession(now, result.previousReelDurationMs)
                }
                val disabled = ReelsAccessibilityService.requestDisableSelf()
                updateClassificationWorker(false)
                val accRemaining = isAccessibilityServiceEnabledInSettings() && !disabled
                _liveStatus.update {
                    it.copy(
                        trackingEnabled = false,
                        isPaused = false,
                        accessibilityConnected = false,
                        accessibilityEnabledInSettings = accRemaining,
                        overlayPermissionGranted = accRemaining,
                        trackingState = TrackingState.OUTSIDE_INSTAGRAM,
                        detectedScreen = InstagramScreen.OUTSIDE_INSTAGRAM,
                        currentSessionReelsCount = 0,
                        currentSessionDurationMs = 0L,
                        lastVerificationNotice = "Reel tracking stopped, active session saved, Scroll Island removed, and Accessibility Service disabled. Payment & IRCTC apps can now run normally."
                    )
                }
                recomputeServiceStatus()
            }
        }
    }

    fun togglePause() {
        val now = System.currentTimeMillis()
        scope.launch {
            coordinatorMutex.withLock {
                val nextPaused = !_liveStatus.value.isPaused
                val result = stateMachine.setPaused(nextPaused, now)
                _liveStatus.update {
                    it.copy(
                        isPaused = nextPaused,
                        trackingState = result.state
                    )
                }
                recomputeServiceStatus()
                if (nextPaused) {
                    updateClassificationWorker(false)
                }
                if (result.sessionEnded) {
                    finalizeCurrentReelAndSession(now, result.previousReelDurationMs)
                }
            }
        }
    }

    fun onScreenLocked() {
        val now = System.currentTimeMillis()
        val state = _liveStatus.value.trackingState
        if (state == TrackingState.REEL_ACTIVE || state == TrackingState.REELS_INTERRUPTED) {
            scope.launch {
                val today = LocalDate.now().toString()
                val scopeKey = DailyStatEntity.scopeKey(null, today)
                val existing = dailyStatDao.getByScopeKey(scopeKey)
                    ?: DailyStatEntity(scopeKey = scopeKey, profileId = null, dateIso = today)
                dailyStatDao.upsert(existing.copy(trackingGapsCount = existing.trackingGapsCount + 1))
            }
            onAccessibilitySignal(
                AccessibilitySignal(
                    packageName = null,
                    eventType = AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED,
                    timestampMs = now
                )
            )
        }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        val prevCount = _liveStatus.value.diagnostics.activeServiceInstanceCount
        val nextCount = if (connected) (prevCount + 1).coerceAtMost(1) else 0
        _liveStatus.value = _liveStatus.value.copy(
            accessibilityConnected = connected,
            accessibilityEnabledInSettings = connected || isAccessibilityServiceEnabledInSettings(),
            diagnostics = _liveStatus.value.diagnostics.copy(activeServiceInstanceCount = nextCount)
        )
        recomputeServiceStatus()
        if (connected) {
            refreshSystemStatus()
            scope.launch {
                coordinatorMutex.withLock {
                    val prefs = preferences.prefsFlow.first()
                    if (!prefs.userStoppedTracking && !prefs.trackingEnabled) {
                        preferences.setTrackingEnabled(true)
                        stateMachine.setPaused(false, System.currentTimeMillis())
                        _liveStatus.update { it.copy(trackingEnabled = true, isPaused = false) }
                        recomputeServiceStatus()
                    }
                }
            }
        }
    }

    fun setFloatingCounterEnabled(enabled: Boolean) {
        val prevMode = _liveStatus.value.counterMode
        val nextMode = if (enabled) CounterMode.FLOATING_PILL else prevMode
        _liveStatus.value = _liveStatus.value.copy(
            floatingCounterEnabled = enabled,
            counterMode = nextMode
        )
        scope.launch {
            preferences.setFloatingCounterEnabled(enabled)
            if (nextMode != prevMode) {
                preferences.setCounterMode(nextMode)
            }
        }
    }

    fun toggleFloatingCounter() {
        setFloatingCounterEnabled(!_liveStatus.value.floatingCounterEnabled)
    }

    fun setCounterMode(mode: CounterMode) {
        val showFloat = mode == CounterMode.FLOATING_PILL
        _liveStatus.value = _liveStatus.value.copy(
            counterMode = mode,
            floatingCounterEnabled = showFloat
        )
        scope.launch {
            preferences.setCounterMode(mode)
            preferences.setFloatingCounterEnabled(showFloat)
        }
    }

    fun setCounterSize(size: CounterSize) {
        scope.launch { preferences.setCounterSize(size) }
    }

    fun savePillPosition(x: Int, y: Int) {
        scope.launch { preferences.setPillPosition(x, y) }
    }

    fun togglePillMinimized() {
        scope.launch { preferences.setPillMinimized(!_liveStatus.value.pillMinimized) }
    }

    fun setPillOpacity(percent: Int) {
        scope.launch { preferences.setPillOpacity(percent) }
    }

    fun setOverlayTheme(theme: OverlayTheme) {
        scope.launch { preferences.setOverlayTheme(theme) }
    }

    fun setAppTheme(themeId: String) {
        scope.launch {
            preferences.setAppThemeId(themeId)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setThemeVariant(variant: String) {
        scope.launch {
            preferences.setThemeVariant(variant)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setDecorativeAnimationsEnabled(enabled: Boolean) {
        scope.launch {
            preferences.setDecorativeAnimationsEnabled(enabled)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setScrollIslandInheritTheme(inherit: Boolean) {
        scope.launch {
            preferences.setScrollIslandInheritTheme(inherit)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setScrollIslandCustomTheme(themeId: String) {
        scope.launch {
            preferences.setScrollIslandCustomThemeId(themeId)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setWrappedExportInheritTheme(inherit: Boolean) {
        scope.launch {
            preferences.setWrappedExportInheritTheme(inherit)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setWrappedExportTheme(themeId: String) {
        scope.launch {
            preferences.setWrappedExportThemeId(themeId)
            scheduleCloudSyncIfEligible()
        }
    }

    fun setThemeOnboardingCompleted(completed: Boolean) {
        scope.launch { preferences.setThemeOnboardingCompleted(completed) }
    }

    fun restoreAppearanceDefaults() {
        scope.launch {
            preferences.restoreAppearanceDefaults()
            scheduleCloudSyncIfEligible()
        }
    }

    fun setMilestonesEnabled(enabled: Boolean) {
        scope.launch { preferences.setMilestonesEnabled(enabled) }
    }

    fun setOverlayHapticsEnabled(enabled: Boolean) {
        scope.launch { preferences.setOverlayHapticsEnabled(enabled) }
    }

    fun setProfileOnboardingCompleted(completed: Boolean) {
        scope.launch { preferences.setProfileOnboardingCompleted(completed) }
    }

    fun setLocalOnlyMode(localOnly: Boolean) {
        scope.launch {
            if (!localOnly && _liveStatus.value.googleOwnerConflict) {
                preferences.setLocalOnlyMode(true)
                _liveStatus.value = _liveStatus.value.copy(
                    localOnlyMode = true,
                    lastVerificationNotice = "Local records belong to a previous Google account. Reset local data or sign back into the original Google account before enabling Cloud Sync."
                )
                return@launch
            }
            preferences.setLocalOnlyMode(localOnly)
            if (!localOnly) {
                scheduleCloudSyncIfEligible()
            }
        }
    }

    fun setExcludeUsernamesOnShare(exclude: Boolean) {
        scope.launch { preferences.setExcludeUsernamesOnShare(exclude) }
    }

    fun createAndLinkProfile(
        rawUsername: String,
        displayName: String,
        avatarColourHex: String,
        makePreferred: Boolean,
        selectForTracking: Boolean = true
    ) {
        val cleanHandle = rawUsername.trim().removePrefix("@").lowercase()
        if (cleanHandle.isBlank()) return
        val label = displayName.trim().ifBlank { "@$cleanHandle" }
        val now = System.currentTimeMillis()
        scope.launch {
            if (makePreferred) {
                profileDao.clearPreferredFlag()
            }
            val existing = profileDao.getByUsername(cleanHandle)
            val entity = if (existing != null) {
                existing.copy(
                    displayName = label,
                    avatarColourHex = avatarColourHex,
                    isPreferred = makePreferred || existing.isPreferred,
                    updatedAtMs = now,
                    archivedAtMs = null
                )
            } else {
                InstagramProfileEntity(
                    id = UUID.randomUUID().toString(),
                    username = cleanHandle,
                    displayName = label,
                    avatarColourHex = avatarColourHex,
                    identificationMethod = "USER_LINKED",
                    isPreferred = makePreferred,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            }
            profileDao.insert(entity)
            preferences.setProfileOnboardingCompleted(true)
            val updatedList = profileDao.getActiveProfiles()
            knownProfilesCache = updatedList
            _liveStatus.value = _liveStatus.value.copy(profiles = updatedList)
            if (selectForTracking) {
                selectTrackingProfile(entity.id)
            }
        }
    }

    fun updateProfile(
        profileId: String,
        rawUsername: String,
        displayName: String,
        avatarColourHex: String,
        makePreferred: Boolean
    ) {
        val cleanHandle = rawUsername.trim().removePrefix("@").lowercase()
        if (cleanHandle.isBlank()) return
        val label = displayName.trim().ifBlank { "@$cleanHandle" }
        val now = System.currentTimeMillis()
        scope.launch {
            val existing = profileDao.getById(profileId) ?: return@launch
            if (makePreferred) profileDao.clearPreferredFlag()
            val updated = existing.copy(
                username = cleanHandle,
                displayName = label,
                avatarColourHex = avatarColourHex,
                isPreferred = makePreferred,
                updatedAtMs = now
            )
            profileDao.update(updated)
            val list = profileDao.getActiveProfiles()
            knownProfilesCache = list
            _liveStatus.value = _liveStatus.value.copy(profiles = list)
            if (activeProfileId == profileId && attributionMachine.state.username != cleanHandle) {
                val nextAttr = attributionMachine.state.copy(username = cleanHandle)
                attributionMachine.restore(nextAttr)
                _liveStatus.value = _liveStatus.value.copy(attribution = nextAttr)
                preferences.setActiveAttribution(
                    nextAttr.activeProfileId,
                    nextAttr.status.name,
                    nextAttr.lastConfirmedUsername,
                    nextAttr.lastConfirmationAtMs,
                    nextAttr.accountSwitchAtMs
                )
            }
        }
    }

    fun removeProfile(profileId: String, deleteData: Boolean) {
        val now = System.currentTimeMillis()
        scope.launch {
            val target = profileDao.getById(profileId)
            if (target?.oauthProvider == "META_UNIFIED_LOGIN") {
                val prefs = preferences.prefsFlow.first()
                val url = prefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL }
                val anon = prefs.supabaseAnonKey.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_ANON_KEY }
                val deviceKey = preferences.getOrCreateDeviceKey()
                com.reelwrapped.app.auth.MetaUnifiedLoginManager.requestDisconnect(
                    supabaseUrl = url,
                    supabaseAnonKey = anon,
                    supabaseJwt = prefs.supabaseAccessToken,
                    deviceKey = deviceKey,
                    profileId = profileId,
                    igAccountId = target.igAccountId,
                    deleteData = deleteData
                )
            }
            if (deleteData) {
                appearanceDao.deleteByProfile(profileId)
                reelDao.deleteByProfile(profileId)
                sessionDao.deleteByProfile(profileId)
                dailyStatDao.deleteByProfile(profileId)
                profileDao.deleteById(profileId)
            } else {
                profileDao.archiveProfile(profileId, now)
            }
            val list = profileDao.getActiveProfiles()
            knownProfilesCache = list
            _liveStatus.value = _liveStatus.value.copy(profiles = list)
            if (activeProfileId == profileId) {
                val fallback = list.firstOrNull { it.isPreferred } ?: list.firstOrNull()
                selectTrackingProfile(fallback?.id)
            }
        }
    }

    fun setSupabaseConfig(url: String, anonKey: String) {
        scope.launch {
            preferences.setSupabaseConfig(url, anonKey)
            _liveStatus.value = _liveStatus.value.copy(
                lastVerificationNotice = "Saved WrappiZ Supabase configuration."
            )
        }
    }

    fun signOutGoogleSession() {
        scope.launch {
            preferences.setSupabaseAccessToken("")
            _liveStatus.value = _liveStatus.value.copy(
                googleAuthSignedIn = false,
                googleOwnerConflict = false,
                lastVerificationNotice = "Signed out of Google / Supabase cloud session on this device. Local history preserved."
            )
        }
    }

    fun startGoogleOAuthInBrowser(launcherContext: Context) {
        scope.launch {
            val prefs = preferences.prefsFlow.first()
            val url = prefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL }
            if (url.isBlank() || !url.startsWith("https://")) {
                _liveStatus.value = _liveStatus.value.copy(
                    lastVerificationNotice = "Configure your HTTPS Supabase Project URL in Profile -> WrappiZ Cloud & Auth first."
                )
                return@launch
            }
            val authUrl = com.reelwrapped.app.auth.MetaUnifiedLoginManager.buildGoogleAuthorizeUrl(url)
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                com.reelwrapped.app.auth.MetaUnifiedLoginManager.launchSecureBrowser(launcherContext, authUrl)
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun startMetaUnifiedLoginInBrowser(launcherContext: Context) {
        _liveStatus.value = _liveStatus.value.copy(
            metaOAuthBusy = false,
            lastVerificationNotice = "Instagram connection is no longer needed. Sign in with Google instead."
        )
    }

    fun handleIncomingOAuthUri(uri: android.net.Uri) {
        val supabaseJwt = com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractSupabaseAccessTokenFromUri(uri)
        if (!supabaseJwt.isNullOrBlank()) {
            scope.launch {
                val prefs = preferences.prefsFlow.first()
                val incomingSub = com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractJwtSubjectClaim(supabaseJwt)
                val conflict = com.reelwrapped.app.auth.MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict(
                    prefs.googleOwnerUserId,
                    incomingSub
                )
                preferences.setSupabaseAccessToken(supabaseJwt)
                if (conflict) {
                    preferences.setLocalOnlyMode(true)
                    _liveStatus.value = _liveStatus.value.copy(
                        googleAuthSignedIn = true,
                        googleOwnerConflict = true,
                        localOnlyMode = true,
                        lastVerificationNotice = "Different Google account signed in. Local data belongs to the previous Google account; kept Local-Only to prevent cross-account upload."
                    )
                } else {
                    if (!incomingSub.isNullOrBlank() && prefs.googleOwnerUserId.isBlank()) {
                        preferences.setGoogleOwnerUserId(incomingSub)
                    }
                    preferences.setLocalOnlyMode(false)
                    _liveStatus.value = _liveStatus.value.copy(
                        googleAuthSignedIn = true,
                        googleOwnerConflict = false,
                        localOnlyMode = false,
                        lastVerificationNotice = "Signed in with Google via Supabase Auth."
                    )
                    restoreCloudAppearanceIfNewer()
                    scheduleCloudSyncIfEligible()
                }
            }
        }
    }

    private suspend fun scheduleCloudSyncIfEligible() {
        val prefs = preferences.prefsFlow.first()
        val url = prefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL }.trim()
        val anon = prefs.supabaseAnonKey.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_ANON_KEY }.trim()
        val jwt = prefs.supabaseAccessToken.trim()
        if (prefs.localOnlyMode || jwt.isBlank() || !url.startsWith("https://") || anon.isBlank()) return
        val incomingSub = com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractJwtSubjectClaim(jwt)
        if (com.reelwrapped.app.auth.MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict(prefs.googleOwnerUserId, incomingSub)) {
            return
        }
        val deviceKey = preferences.getOrCreateDeviceKey()
        val appearanceJson = com.reelwrapped.app.sync.CloudSyncWorker.buildAppearancePayloadJson(
            appThemeId = prefs.appThemeId,
            themeVariant = prefs.themeVariant,
            decorativeAnimationsEnabled = prefs.decorativeAnimationsEnabled,
            scrollIslandInheritTheme = prefs.scrollIslandInheritTheme,
            scrollIslandCustomThemeId = prefs.scrollIslandCustomThemeId,
            wrappedExportInheritTheme = prefs.wrappedExportInheritTheme,
            wrappedExportThemeId = prefs.wrappedExportThemeId,
            updatedAtMs = prefs.themeUpdatedAtMs
        ).toString()
        val input = androidx.work.Data.Builder()
            .putString(com.reelwrapped.app.sync.CloudSyncWorker.KEY_SUPABASE_URL, url)
            .putString(com.reelwrapped.app.sync.CloudSyncWorker.KEY_SUPABASE_ANON_KEY, anon)
            .putString(com.reelwrapped.app.sync.CloudSyncWorker.KEY_AUTH_JWT, jwt)
            .putString(com.reelwrapped.app.sync.CloudSyncWorker.KEY_DEVICE_KEY, deviceKey)
            .putString(com.reelwrapped.app.sync.CloudSyncWorker.KEY_OWNER_USER_ID, incomingSub.orEmpty())
            .putString(com.reelwrapped.app.sync.CloudSyncWorker.KEY_APPEARANCE_JSON, appearanceJson)
            .build()
        val constraints = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            .build()
        val request = androidx.work.OneTimeWorkRequestBuilder<com.reelwrapped.app.sync.CloudSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                30L,
                java.util.concurrent.TimeUnit.SECONDS
            )
            .setInputData(input)
            .build()
        runCatching {
            androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
                com.reelwrapped.app.sync.CloudSyncWorker.UNIQUE_SYNC_WORK_NAME,
                androidx.work.ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }

    private suspend fun restoreCloudAppearanceIfNewer() {
        val prefs = preferences.prefsFlow.first()
        val url = prefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL }.trim().trimEnd('/')
        val anon = prefs.supabaseAnonKey.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_ANON_KEY }.trim()
        val jwt = prefs.supabaseAccessToken.trim()
        val userId = com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractJwtSubjectClaim(jwt).orEmpty()
        if (jwt.isBlank() || !url.startsWith("https://") || anon.isBlank() || userId.isBlank()) return

        runCatching {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                val endpoint = "$url/rest/v1/profiles?select=appearance_preferences&id=eq.$userId&limit=1"
                val conn = (java.net.URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("Authorization", "Bearer $jwt")
                    setRequestProperty("apikey", anon)
                }
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else ""
                conn.disconnect()
                if (body.startsWith("[")) {
                    val rows = org.json.JSONArray(body)
                    if (rows.length() > 0) {
                        val row = rows.getJSONObject(0)
                        val pref = row.optJSONObject("appearance_preferences")
                        if (pref != null) {
                            preferences.applyCloudAppearanceIfNewer(
                                appThemeId = pref.optString("appThemeId", "SUNSET_SOCIAL"),
                                themeVariant = pref.optString("themeVariant", "SIGNATURE"),
                                decorativeAnimationsEnabled = pref.optBoolean("decorativeAnimationsEnabled", true),
                                scrollIslandInheritTheme = pref.optBoolean("scrollIslandInheritTheme", true),
                                scrollIslandCustomThemeId = pref.optString("scrollIslandCustomThemeId", "SUNSET_SOCIAL"),
                                wrappedExportInheritTheme = pref.optBoolean("wrappedExportInheritTheme", true),
                                wrappedExportThemeId = pref.optString("wrappedExportThemeId", "SUNSET_SOCIAL"),
                                remoteUpdatedAtMs = pref.optLong("updatedAtMs", 0L)
                            )
                        }
                    }
                }
            }
        }
    }

    fun disconnectMetaProfile(profileId: String) {
        scope.launch {
            val target = profileDao.getById(profileId) ?: return@launch
            profileDao.update(
                target.copy(
                    oauthProvider = null,
                    oauthConnectedAtMs = null,
                    identificationMethod = "HISTORICAL_PRESERVED",
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            val list = profileDao.getActiveProfiles()
            knownProfilesCache = list
            _liveStatus.value = _liveStatus.value.copy(
                profiles = list,
                lastVerificationNotice = "Removed legacy Instagram token reference for @${target.username}. Local history preserved."
            )
        }
    }

    fun deleteProfileDataOnly(profileId: String) {
        scope.launch {
            coordinatorMutex.withLock {
                if (activeProfileId == profileId && activeSessionId != null) {
                    finalizeCurrentReelAndSession(System.currentTimeMillis(), 0L)
                }
                appearanceDao.deleteByProfile(profileId)
                reelDao.deleteByProfile(profileId)
                sessionDao.deleteByProfile(profileId)
                dailyStatDao.deleteByProfile(profileId)
                if (activeProfileId == profileId) {
                    authoritativeTodayCount = 0
                    authoritativeTodayDurationMs = 0L
                    recentReelsCache.clear()
                    _liveStatus.value = _liveStatus.value.copy(
                        todayReelsCount = 0,
                        todayDurationMs = 0L,
                        currentSessionReelsCount = 0,
                        currentSessionDurationMs = 0L
                    )
                }
            }
        }
    }

    fun deleteImportedData() {
        scope.launch {
            coordinatorMutex.withLock {
                reelDao.deleteImportedData()
                dailyStatDao.deleteImportedData()
                recentReelsCache = reelDao.getRecentReelsForScope(activeProfileId).toMutableList()
                val today = LocalDate.now().toString()
                val stat = dailyStatDao.getByDateAndProfile(today, activeProfileId)
                authoritativeTodayCount = stat?.totalTransitions ?: 0
                authoritativeTodayDurationMs = stat?.totalDurationMs ?: 0L
                _liveStatus.value = _liveStatus.value.copy(
                    todayReelsCount = authoritativeTodayCount,
                    todayDurationMs = authoritativeTodayDurationMs
                )
            }
        }
    }

    fun selectTrackingProfile(profileId: String?) {
        val now = System.currentTimeMillis()
        scope.launch {
            coordinatorMutex.withLock {
                val target = profileId?.let { id ->
                    knownProfilesCache.firstOrNull { it.id == id } ?: profileDao.getById(id)
                }
                val decision = attributionMachine.onProfileSelectedManually(target, now)
                performAccountSwitchLocked(decision.newState, now)
            }
        }
    }

    /**
     * Reassigns an unassigned or misattributed viewing session cleanly to a target profile (or null = unassigned).
     */
    fun assignSessionToProfile(session: TrackingSessionEntity, targetProfileId: String?) {
        scope.launch {
            coordinatorMutex.withLock {
                val oldProfileId = session.profileId
                if (oldProfileId == targetProfileId) return@withLock

                val newAttr = if (targetProfileId == null) "UNASSIGNED" else "MANUALLY_SELECTED"
                val dateIso = java.time.Instant.ofEpochMilli(session.startedAtMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                    .toString()
                val durationMs = ((session.endedAtMs ?: session.startedAtMs) - session.startedAtMs).coerceAtLeast(0L)

                database.withTransaction {
                    sessionDao.assignSessionToProfile(session.id, targetProfileId, newAttr)
                    appearanceDao.reassignSessionAppearances(session.id, targetProfileId)
                    val reelIds = appearanceDao.getReelIdsForSession(session.id).distinct()
                    if (reelIds.isNotEmpty()) {
                        reelDao.reassignReelsByIds(reelIds, targetProfileId)
                    }

                    // Shift daily_stats count/duration cleanly without mixing accounts
                    val oldScopeKey = DailyStatEntity.scopeKey(oldProfileId, dateIso)
                    val oldStat = dailyStatDao.getByScopeKey(oldScopeKey)
                    if (oldStat != null) {
                        dailyStatDao.upsert(
                            oldStat.copy(
                                totalTransitions = (oldStat.totalTransitions - session.reelCount).coerceAtLeast(0),
                                totalDurationMs = (oldStat.totalDurationMs - durationMs).coerceAtLeast(0L)
                            )
                        )
                    }

                    val newScopeKey = DailyStatEntity.scopeKey(targetProfileId, dateIso)
                    val newStat = dailyStatDao.getByScopeKey(newScopeKey)
                        ?: DailyStatEntity(scopeKey = newScopeKey, profileId = targetProfileId, dateIso = dateIso)
                    dailyStatDao.upsert(
                        newStat.copy(
                            totalTransitions = newStat.totalTransitions + session.reelCount,
                            totalDurationMs = newStat.totalDurationMs + durationMs
                        )
                    )
                }

                val today = LocalDate.now().toString()
                if (dateIso == today && (oldProfileId == activeProfileId || targetProfileId == activeProfileId)) {
                    val refreshed = dailyStatDao.getByDateAndProfile(today, activeProfileId)
                    authoritativeTodayCount = refreshed?.totalTransitions ?: 0
                    authoritativeTodayDurationMs = refreshed?.totalDurationMs ?: 0L
                    _liveStatus.value = _liveStatus.value.copy(
                        todayReelsCount = authoritativeTodayCount,
                        todayDurationMs = authoritativeTodayDurationMs
                    )
                }
                recentReelsCache = reelDao.getRecentReelsForScope(activeProfileId).toMutableList()
            }
        }
    }

    /**
     * Executes the 8-step clean account switch under coordinatorMutex so zero records mix across accounts.
     */
    private suspend fun performAccountSwitchLocked(nextAttribution: AccountAttributionState, nowMs: Long) {
        // Steps 1 & 2: Finalize previous account's active tracking session & persist elapsed duration
        if (activeSessionId != null || activeReelStartedAtMs > 0L) {
            val dwell = if (activeReelStartedAtMs > 0L) (nowMs - activeReelStartedAtMs).coerceAtLeast(0L) else 0L
            finalizeCurrentReelAndSession(nowMs, dwell)
        }

        // Step 3: Update active account association & persist attribution metadata
        activeProfileId = nextAttribution.activeProfileId
        preferences.setActiveAttribution(
            profileId = nextAttribution.activeProfileId,
            status = nextAttribution.status.name,
            confirmedUsername = nextAttribution.lastConfirmedUsername,
            confirmedAtMs = nextAttribution.lastConfirmationAtMs,
            switchAtMs = nextAttribution.accountSwitchAtMs
        )

        // Step 4: Reset session-specific transition state cleanly
        activeSessionId = null
        activeSessionStartedAtMs = 0L
        activeSessionReelCount = 0
        activeReelStartedAtMs = 0L
        activeReelTransitionAtMs = 0L
        previousReelCreator = null
        pendingMetadata = ReelMetadataSnapshot()
        stateMachine.resetActiveReelOnAccountSwitch()
        updateSessionTicker(false)

        // Step 5: Load newly selected account's statistics & fingerprint cache
        val today = LocalDate.now().toString()
        val stat = dailyStatDao.getByDateAndProfile(today, activeProfileId)
        authoritativeTodayCount = stat?.totalTransitions ?: 0
        authoritativeTodayDurationMs = stat?.totalDurationMs ?: 0L
        recentReelsCache = reelDao.getRecentReelsForScope(activeProfileId).toMutableList()

        // Step 6: Update LiveTrackingStatus & Scroll Island with real statistics (no fake increments)
        val label = nextAttribution.lastConfirmedUsername?.let { "@$it" } ?: "Unassigned"
        _liveStatus.value = _liveStatus.value.copy(
            attribution = nextAttribution,
            todayReelsCount = authoritativeTodayCount,
            todayDurationMs = authoritativeTodayDurationMs,
            todayGapsCount = stat?.trackingGapsCount ?: 0,
            currentSessionReelsCount = 0,
            currentSessionDurationMs = 0L,
            lastDetectedSummary = "Switched tracking to $label"
        )
    }

    fun beginDetectMyAccountInInstagram() {
        _liveStatus.value = _liveStatus.value.copy(
            pendingSelfVerification = true,
            pendingDetectedAccountForConnect = null,
            lastVerificationNotice = "Open Instagram and navigate to your own Profile tab to detect your account."
        )
    }

    fun confirmDetectedAccountAsMine(
        candidate: PendingAccountCandidate,
        customLabel: String,
        avatarColourHex: String,
        makePreferred: Boolean
    ) {
        val cleanHandle = candidate.username.trim().removePrefix("@").lowercase()
        val label = customLabel.trim().ifBlank { "@$cleanHandle" }
        val now = System.currentTimeMillis()
        scope.launch {
            coordinatorMutex.withLock {
                if (makePreferred) profileDao.clearPreferredFlag()
                val existing = profileDao.getByUsername(cleanHandle)
                val entity = if (existing != null) {
                    existing.copy(
                        displayName = label,
                        avatarColourHex = avatarColourHex,
                        identificationMethod = "USER_CONFIRMED_SELF_PROFILE",
                        isPreferred = makePreferred || existing.isPreferred,
                        updatedAtMs = now,
                        lastConfirmedAtMs = candidate.detectedAtMs,
                        archivedAtMs = null
                    )
                } else {
                    InstagramProfileEntity(
                        id = UUID.randomUUID().toString(),
                        username = cleanHandle,
                        displayName = label,
                        avatarColourHex = avatarColourHex,
                        identificationMethod = "USER_CONFIRMED_SELF_PROFILE",
                        isPreferred = makePreferred || knownProfilesCache.isEmpty(),
                        createdAtMs = now,
                        updatedAtMs = now,
                        lastConfirmedAtMs = candidate.detectedAtMs
                    )
                }
                profileDao.insert(entity)
                preferences.setProfileOnboardingCompleted(true)
                declinedUsernamesCache.remove(cleanHandle)
                val refreshed = profileDao.getActiveProfiles()
                knownProfilesCache = refreshed

                val decision = attributionMachine.onUserConfirmedDetectedAccount(
                    profile = entity,
                    observedAtMs = candidate.detectedAtMs,
                    confirmedAtMs = now
                )
                if (decision.switchTriggered) {
                    performAccountSwitchLocked(decision.newState, now)
                } else {
                    _liveStatus.value = _liveStatus.value.copy(attribution = decision.newState)
                    preferences.setActiveAttribution(
                        decision.newState.activeProfileId,
                        decision.newState.status.name,
                        decision.newState.username,
                        decision.newState.lastConfirmationAtMs,
                        decision.newState.accountSwitchAtMs
                    )
                }
                _liveStatus.value = _liveStatus.value.copy(
                    profiles = refreshed,
                    pendingSelfVerification = false,
                    pendingDetectedAccountForConnect = null,
                    pendingNewAccountCandidate = null,
                    lastVerificationNotice = "User-confirmed profile @$cleanHandle is now active."
                )
            }
        }
    }

    fun rejectDetectedAccountAsNotMine() {
        _liveStatus.value = _liveStatus.value.copy(
            pendingDetectedAccountForConnect = null,
            pendingSelfVerification = true,
            lastVerificationNotice = "Rejected detected account. Open your own Instagram Profile tab and tap Detect again."
        )
    }

    fun declineTrackingForDetectedAccount(username: String) {
        val clean = username.trim().removePrefix("@").lowercase()
        declinedUsernamesCache.add(clean)
        _liveStatus.value = _liveStatus.value.copy(
            pendingNewAccountCandidate = null,
            pendingDetectedAccountForConnect = null,
            lastVerificationNotice = "Declined tracking for @$clean. Reels remain unassigned."
        )
    }

    fun dismissNewAccountPrompt() {
        _liveStatus.value = _liveStatus.value.copy(pendingNewAccountCandidate = null)
    }

    fun clearVerificationNotice() {
        _liveStatus.value = _liveStatus.value.copy(lastVerificationNotice = null)
    }

    fun setOverlayAttachmentStatus(status: String, requestedVisible: Boolean = _liveStatus.value.diagnostics.overlayRequestedVisible) {
        val curDiag = _liveStatus.value.diagnostics
        if (curDiag.overlayAttachmentStatus == status && curDiag.overlayRequestedVisible == requestedVisible) {
            return
        }
        _liveStatus.value = _liveStatus.value.copy(
            diagnostics = curDiag.copy(
                overlayAttachmentStatus = status,
                overlayRequestedVisible = requestedVisible
            )
        )
    }

    private fun updateSessionTicker(shouldTick: Boolean) {
        if (!shouldTick) {
            sessionTickerJob?.cancel()
            sessionTickerJob = null
            return
        }
        if (sessionTickerJob?.isActive == true) return
        sessionTickerJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val cur = _liveStatus.value
                val inReelsSession = cur.trackingState == TrackingState.REEL_ACTIVE ||
                    cur.trackingState == TrackingState.REELS_INTERRUPTED
                if (!cur.trackingEnabled || cur.isPaused || !inReelsSession) {
                    break
                }
                val now = System.currentTimeMillis()
                val reelStart = activeReelStartedAtMs
                val sessStart = activeSessionStartedAtMs
                val baseTodayDuration = authoritativeTodayDurationMs
                val activeElapsed = if (reelStart > 0L) (now - reelStart).coerceAtLeast(0L) else 0L
                val sessionElapsed = if (sessStart > 0L) (now - sessStart).coerceAtLeast(0L) else 0L
                _liveStatus.update { latest ->
                    latest.copy(
                        todayDurationMs = baseTodayDuration + activeElapsed,
                        currentSessionDurationMs = sessionElapsed
                    )
                }
            }
        }
    }

    fun toggleTestOverlay() {
        if (!com.reelwrapped.app.BuildConfig.DEBUG) return
        _liveStatus.value = _liveStatus.value.copy(
            testOverlayEnabled = !_liveStatus.value.testOverlayEnabled
        )
    }

    fun recordRuntimeError(error: String) {
        _liveStatus.value = _liveStatus.value.copy(
            diagnostics = _liveStatus.value.diagnostics.copy(lastRuntimeError = error)
        )
    }

    fun setUiInspectorEnabled(enabled: Boolean) {
        if (!com.reelwrapped.app.BuildConfig.DEBUG) return
        _liveStatus.value = _liveStatus.value.copy(uiInspectorEnabled = enabled)
    }

    fun updateUiDump(dump: String) {
        _liveStatus.value = _liveStatus.value.copy(latestUiDump = dump)
    }

    fun recordConsent(permissionType: String, granted: Boolean) {
        scope.launch {
            consentDao.insert(
                ConsentRecordEntity(
                    permissionType = permissionType,
                    granted = granted,
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
    }

    /**
     * Enqueues signal onto single-threaded Channel so transitions, Room writes,
     * and counter increments are strictly serialized with zero race conditions.
     */
    fun onAccessibilitySignal(signal: AccessibilitySignal) {
        signalChannel.trySend(signal)
    }

    private suspend fun processSignalSequentially(signal: AccessibilitySignal) {
        val cur = _liveStatus.value
        val igInForeground = signal.packageName == "com.instagram.android"
        val prevDiag = cur.diagnostics

        val updatedEvents = if (igInForeground) {
            (listOf(signal.eventType) + prevDiag.recentEventTypes).take(8)
        } else prevDiag.recentEventTypes

        if (!cur.trackingEnabled || cur.isPaused) {
            _liveStatus.value = cur.copy(
                diagnostics = prevDiag.copy(
                    instagramInForeground = igInForeground,
                    rawEventCount = prevDiag.rawEventCount + 1,
                    recentEventTypes = updatedEvents
                )
            )
            return
        }

        val result = stateMachine.onSignal(signal)
        if (com.reelwrapped.app.BuildConfig.DEBUG) {
            android.util.Log.d(
                "ReelWrappedAcc",
                "decision screen=${result.screen}(${result.screenConfidence}) state=${result.state} new=${result.isNewReelTransition} dup=${result.isRejectedDuplicate} nonReels=${result.isRejectedNonReels} reason=${result.reason}"
            )
        }

        val dumpThrottleMs = if (result.screen == InstagramScreen.INSTAGRAM_REELS) 350L else 800L
        if (com.reelwrapped.app.BuildConfig.DEBUG &&
            igInForeground &&
            signal.rootNode != null &&
            result.screen != InstagramScreen.INSTAGRAM_DIRECT_MESSAGES &&
            result.screen != InstagramScreen.INSTAGRAM_CONVERSATION &&
            (result.screen == InstagramScreen.INSTAGRAM_PROFILE ||
                result.screen == InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER ||
                result.screen == InstagramScreen.INSTAGRAM_COMMENTS ||
                result.screen == InstagramScreen.INSTAGRAM_SHARE_SHEET ||
                result.screen == InstagramScreen.INSTAGRAM_UNKNOWN ||
                (result.screen == InstagramScreen.INSTAGRAM_REELS &&
                    (signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED || signal.eventType == AccessibilitySignal.EVENT_WINDOW_STATE_CHANGED)) ||
                signal.eventType == AccessibilitySignal.EVENT_VIEW_CLICKED) &&
            (signal.timestampMs - lastDebugDumpLoggedAtMs) >= dumpThrottleMs
        ) {
            lastDebugDumpLoggedAtMs = signal.timestampMs
            val meaningful = signal.rootNode.flatten()
                .filter { !it.isEditable && it.isVisibleToUser }
                .mapNotNull { n ->
                    val id = n.viewIdResourceName?.substringAfter(":id/").orEmpty()
                    val txt = n.text?.replace("\n", " ")?.take(36).orEmpty()
                    val desc = n.contentDescription?.replace("\n", " ")?.take(36).orEmpty()
                    val flags = buildString {
                        if (n.isSelected) append("SEL")
                        if (n.isChecked) append(if (isNotEmpty()) ",CHK" else "CHK")
                    }
                    val boundsTag = if (n.viewportHeight > 0 &&
                        (id.contains("clips") || id.contains("comment") || id.contains("pager") || id.contains("recycler"))
                    ) {
                        " b=[${n.boundsTop}..${n.boundsBottom}/${n.viewportHeight}]"
                    } else ""
                    if (id.isBlank() && txt.isBlank() && desc.isBlank() && flags.isBlank()) null
                    else "${n.className?.substringAfterLast('.') ?: "?"}#$id[$flags]$boundsTag t=\"$txt\" d=\"$desc\""
                }
                .take(45)
                .toList()
            meaningful.chunked(15).forEachIndexed { idx, chunk ->
                android.util.Log.d("ReelWrappedAcc", "DUMP[${result.screen} #$idx]: ${chunk.joinToString(" | ")}")
            }
        }

        // Account resolution removed from critical Reel counting path; combined activity tracks under WrappiZ user.
        val isCandidate = result.screen == InstagramScreen.INSTAGRAM_REELS &&
            (signal.eventType == AccessibilitySignal.EVENT_VIEW_SCROLLED || result.isNewReelTransition)

        val extracted = if (result.screen == InstagramScreen.INSTAGRAM_REELS) {
            MetadataExtractor.extract(signal.rootNode)
        } else null

        val nextDiag = prevDiag.copy(
            instagramInForeground = igInForeground,
            reelsInterfaceDetected = result.screen == InstagramScreen.INSTAGRAM_REELS,
            rawEventCount = prevDiag.rawEventCount + 1,
            candidateTransitionsCount = prevDiag.candidateTransitionsCount + if (isCandidate) 1 else 0,
            acceptedTransitionsCount = prevDiag.acceptedTransitionsCount + if (result.isNewReelTransition) 1 else 0,
            rejectedDuplicatesCount = prevDiag.rejectedDuplicatesCount + if (result.isRejectedDuplicate) 1 else 0,
            rejectedNonReelsCount = prevDiag.rejectedNonReelsCount + if (result.isRejectedNonReels) 1 else 0,
            lastRejectionReason = if (!result.isNewReelTransition && (result.isRejectedDuplicate || result.isRejectedNonReels)) {
                result.reason
            } else prevDiag.lastRejectionReason,
            recentEventTypes = updatedEvents
        )

        // Emit live elapsed duration while actively watching a Reel (zero double counting)
        val liveActiveElapsed = if (activeReelStartedAtMs > 0L && result.screen == InstagramScreen.INSTAGRAM_REELS) {
            (signal.timestampMs - activeReelStartedAtMs).coerceAtLeast(0L)
        } else 0L
        val liveSessionElapsed = if (activeSessionStartedAtMs > 0L && result.screen == InstagramScreen.INSTAGRAM_REELS) {
            (signal.timestampMs - activeSessionStartedAtMs).coerceAtLeast(0L)
        } else 0L

        val updatedStatus = _liveStatus.value.copy(
            detectedScreen = result.screen,
            screenConfidence = result.screenConfidence,
            trackingState = result.state,
            todayDurationMs = authoritativeTodayDurationMs + liveActiveElapsed,
            currentSessionDurationMs = liveSessionElapsed,
            diagnostics = nextDiag
        )
        val nextLifecycle = computeServiceStatus(updatedStatus)
        _liveStatus.value = updatedStatus.copy(serviceStatus = nextLifecycle)
        updateClassificationWorker(nextLifecycle == TrackingServiceStatus.RUNNING)

        // Never log DMs or private conversations
        if (result.screen != InstagramScreen.INSTAGRAM_DIRECT_MESSAGES &&
            result.screen != InstagramScreen.INSTAGRAM_CONVERSATION &&
            (_liveStatus.value.uiInspectorEnabled || result.isNewReelTransition || result.sessionStarted || result.sessionEnded)
        ) {
            accessibilityLogDao.insert(
                AccessibilityLogEntity(
                    timestampMs = signal.timestampMs,
                    eventType = signal.eventType,
                    stateAfter = "${result.screen.name} -> ${result.state.name}",
                    summary = "${result.reason} | creator=${extracted?.creatorUsername ?: "-"}"
                )
            )
        }

        if (result.screen == InstagramScreen.INSTAGRAM_REELS && activeSessionId == null) {
            activeSessionReelCount = 0
            activeSessionStartedAtMs = signal.timestampMs
            activeSessionId = sessionDao.insert(
                TrackingSessionEntity(
                    profileId = null,
                    attributionStatus = "COMBINED",
                    dataQualityFlag = "VERIFIED_LIVE",
                    startedAtMs = signal.timestampMs
                )
            )
        }
        val wasFreshEntry = activeReelStartedAtMs == 0L
        if (result.state == TrackingState.REEL_ACTIVE && activeReelStartedAtMs == 0L) {
            activeReelStartedAtMs = signal.timestampMs
        }
        updateSessionTicker(
            (result.state == TrackingState.REEL_ACTIVE || result.state == TrackingState.REELS_INTERRUPTED) &&
                !_liveStatus.value.isPaused
        )

        if (result.isNewReelTransition) {
            if (!wasFreshEntry && activeReelStartedAtMs > 0L && activeReelStartedAtMs < signal.timestampMs) {
                previousReelCreator = pendingMetadata.creatorUsername
                finalizePendingReel(result.previousReelDurationMs, signal.timestampMs)
            }
            activeReelStartedAtMs = signal.timestampMs
            activeReelTransitionAtMs = signal.timestampMs

            val cleanExtracted = extracted?.let { ext ->
                if (ext.creatorUsername != null &&
                    ext.creatorUsername == previousReelCreator &&
                    (signal.timestampMs - activeReelTransitionAtMs) < 450L
                ) {
                    _liveStatus.value = _liveStatus.value.copy(
                        diagnostics = _liveStatus.value.diagnostics.copy(
                            rejectedStaleMetadataCount = _liveStatus.value.diagnostics.rejectedStaleMetadataCount + 1
                        )
                    )
                    ext.copy(creatorUsername = null)
                } else ext
            }
            pendingMetadata = cleanExtracted ?: ReelMetadataSnapshot()

            // Strictly +1 atomic increment on the single authoritative counter
            authoritativeTodayCount += 1
            activeSessionReelCount += 1

            val latencyMs = (System.currentTimeMillis() - signal.timestampMs).coerceAtLeast(0L)
            val summary = "Reel #$authoritativeTodayCount · ${pendingMetadata.creatorUsername?.let { "@$it" } ?: "Creator unknown"}"

            // Emit immediately to Floating Counter & Dashboard StateFlow
            _liveStatus.value = _liveStatus.value.copy(
                todayReelsCount = authoritativeTodayCount,
                currentSessionReelsCount = activeSessionReelCount,
                lastDetectedSummary = summary,
                diagnostics = _liveStatus.value.diagnostics.copy(
                    lastDetectionToCounterLatencyMs = latencyMs,
                    lastSuccessfulEventSummary = summary,
                    lastSuccessfulEventAtMs = signal.timestampMs,
                    lastMetadataSummary = "creator=${pendingMetadata.creatorUsername ?: "-"}, audio=${pendingMetadata.audioTitle ?: "-"}, tags=${pendingMetadata.hashtags.size}"
                )
            )

            // Persist atomically to Room combined scope (never double-counting historical profile rows)
            val today = LocalDate.now().toString()
            val scopeKey = DailyStatEntity.scopeKey(null, today)
            val combinedUnassignedCount = (authoritativeTodayCount - historicalOtherProfilesTodayCount).coerceAtLeast(0)
            val existingDaily = dailyStatDao.getByScopeKey(scopeKey)
                ?: DailyStatEntity(scopeKey = scopeKey, profileId = null, dateIso = today)
            dailyStatDao.upsert(
                existingDaily.copy(totalTransitions = combinedUnassignedCount)
            )
        } else if (extracted != null && result.screen == InstagramScreen.INSTAGRAM_REELS) {
            val withinStaleWindow = (signal.timestampMs - activeReelTransitionAtMs) < 450L
            val safeExtracted = if (withinStaleWindow &&
                extracted.creatorUsername != null &&
                extracted.creatorUsername == previousReelCreator
            ) {
                _liveStatus.value = _liveStatus.value.copy(
                    diagnostics = _liveStatus.value.diagnostics.copy(
                        rejectedStaleMetadataCount = _liveStatus.value.diagnostics.rejectedStaleMetadataCount + 1
                    )
                )
                extracted.copy(creatorUsername = null)
            } else extracted
            pendingMetadata = mergeMetadata(pendingMetadata, safeExtracted)
            _liveStatus.value = _liveStatus.value.copy(
                lastDetectedSummary = "Reel #$authoritativeTodayCount · ${pendingMetadata.creatorUsername?.let { "@$it" } ?: "Creator unknown"}",
                diagnostics = _liveStatus.value.diagnostics.copy(
                    lastMetadataSummary = "creator=${pendingMetadata.creatorUsername ?: "-"}, audio=${pendingMetadata.audioTitle ?: "-"}, tags=${pendingMetadata.hashtags.size}"
                )
            )
        }

        if (result.sessionEnded) {
            finalizeCurrentReelAndSession(signal.timestampMs, result.previousReelDurationMs)
        }
    }

    fun clearAllLocalData() {
        scope.launch {
            appearanceDao.deleteAll()
            reelDao.deleteAll()
            sessionDao.deleteAll()
            dailyStatDao.deleteAll()
            consentDao.deleteAll()
            accessibilityLogDao.deleteAll()
            val prefs = preferences.prefsFlow.first()
            val currentSub = com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractJwtSubjectClaim(prefs.supabaseAccessToken).orEmpty()
            preferences.setGoogleOwnerUserId(currentSub)
            authoritativeTodayCount = 0
            authoritativeTodayDurationMs = 0L
            historicalOtherProfilesTodayCount = 0
            historicalOtherProfilesTodayDurationMs = 0L
            activeSessionReelCount = 0
            recentReelsCache.clear()
            updateSessionTicker(false)
            _liveStatus.value = _liveStatus.value.copy(
                googleOwnerConflict = false,
                todayReelsCount = 0,
                currentSessionReelsCount = 0,
                todayDurationMs = 0L,
                todayGapsCount = 0,
                lastDetectedSummary = "Tracking statistics reset",
                diagnostics = DebugDiagnosticsState(
                    activeServiceInstanceCount = _liveStatus.value.diagnostics.activeServiceInstanceCount,
                    overlayAttachmentStatus = _liveStatus.value.diagnostics.overlayAttachmentStatus
                )
            )
        }
    }

    private suspend fun finalizeCurrentReelAndSession(nowMs: Long, lastDwellMs: Long) {
        if (activeReelStartedAtMs > 0L) {
            finalizePendingReel(lastDwellMs, nowMs)
        }
        val sessionId = activeSessionId
        if (sessionId != null) {
            sessionDao.update(
                TrackingSessionEntity(
                    id = sessionId,
                    profileId = null,
                    attributionStatus = "COMBINED",
                    dataQualityFlag = "VERIFIED_LIVE",
                    startedAtMs = activeSessionStartedAtMs,
                    endedAtMs = nowMs,
                    reelCount = activeSessionReelCount
                )
            )
        }
        activeSessionId = null
        activeSessionStartedAtMs = 0L
        activeReelStartedAtMs = 0L
        activeReelTransitionAtMs = 0L
        previousReelCreator = null
        pendingMetadata = ReelMetadataSnapshot()
        updateSessionTicker(false)
        updateClassificationWorker(false)
        _liveStatus.update { cur ->
            val next = cur.copy(currentSessionReelsCount = 0, currentSessionDurationMs = 0L)
            next.copy(serviceStatus = computeServiceStatus(next))
        }
        scheduleCloudSyncIfEligible()
    }

    private fun updateClassificationWorker(active: Boolean) {
        if (!active) {
            classificationWorkerJob?.cancel()
            classificationWorkerJob = null
            // Drain stale pending tasks when entering STANDBY / PAUSED / STOPPED
            while (classificationChannel.tryReceive().isSuccess) {
                // dropped intentionally on lifecycle suspend
            }
            return
        }
        if (classificationWorkerJob?.isActive == true) return
        classificationWorkerJob = scope.launch(Dispatchers.Default) {
            for (task in classificationChannel) {
                if (!isActive) break
                val statusNow = _liveStatus.value.serviceStatus
                if (statusNow == TrackingServiceStatus.PAUSED || statusNow == TrackingServiceStatus.STOPPED) {
                    continue
                }
                val t0 = System.nanoTime()
                val existing = reelDao.getById(task.reelId) ?: continue
                if (existing.userCorrected) continue

                val creator = task.snapshot.creatorUsername?.lowercase()
                val historyMap = if (!creator.isNullOrBlank()) {
                    creatorHistoryCache[creator] ?: run {
                        val rows = reelDao.getHighConfidenceGenresForCreator(creator)
                        val mapped = rows.mapNotNull { row ->
                            val cat = GenreCategory.fromStorageKey(row.name)
                            if (cat == GenreCategory.UNKNOWN) null else cat to row.count
                        }.toMap()
                        if (creatorHistoryCache.size > 150) creatorHistoryCache.clear()
                        creatorHistoryCache[creator] = mapped
                        mapped
                    }
                } else emptyMap()

                val classified = GenreClassifier.classifyDetailed(task.snapshot, historyMap)
                val secCsv = classified.secondaryCategories.joinToString(",") { it.name }
                reelDao.updateClassification(
                    reelId = task.reelId,
                    primaryGenre = classified.primaryCategory.name,
                    secondaryGenresCsv = secCsv,
                    confidence = classified.confidence,
                    metadataCoverage = classified.metadataCoverage,
                    classifierVersion = classified.classifierVersion,
                    classificationSource = classified.source.name,
                    userCorrected = false
                )
                val latMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                _liveStatus.update { cur ->
                    cur.copy(
                        diagnostics = cur.diagnostics.copy(
                            lastClassificationLatencyMs = latMs,
                            lastDetectionConfidence = classified.confidence
                        )
                    )
                }
            }
        }
    }

    fun correctReelCategory(reelId: Long, category: GenreCategory) {
        scope.launch {
            coordinatorMutex.withLock {
                val target = reelDao.getById(reelId) ?: return@withLock
                val conf = if (category == GenreCategory.UNKNOWN) 0f else 1.0f
                val source = ClassificationSource.USER_CORRECTED.name
                reelDao.updateClassification(
                    reelId = reelId,
                    primaryGenre = category.name,
                    secondaryGenresCsv = "",
                    confidence = conf,
                    metadataCoverage = target.metadataCoverage,
                    classifierVersion = GenreClassifier.CLASSIFIER_VERSION,
                    classificationSource = source,
                    userCorrected = true
                )
                val updatedEntity = target.copy(
                    primaryGenre = category.name,
                    secondaryGenresCsv = "",
                    detectionConfidence = conf,
                    classificationSource = source,
                    classifierVersion = GenreClassifier.CLASSIFIER_VERSION,
                    userCorrected = true
                )
                recentReelsCache.replaceAll { if (it.id == reelId) updatedEntity else it }
                target.creatorUsername?.lowercase()?.let { creatorHistoryCache.remove(it) }
            }
        }
    }

    private suspend fun finalizePendingReel(dwellMs: Long, nowMs: Long) {
        val snapshot = pendingMetadata
        val fingerprint = MetadataFingerprintEngine.buildFingerprint(snapshot)
        val history = recentReelsCache.ifEmpty {
            reelDao.getRecentReels().also { recentReelsCache = it.toMutableList() }
        }
        val match = MetadataFingerprintEngine.matchAgainstHistory(fingerprint, snapshot, history)
        val cachedCreatorHist = snapshot.creatorUsername?.lowercase()?.let { creatorHistoryCache[it] }.orEmpty()
        val quickClass = GenreClassifier.classifyDetailed(snapshot, cachedCreatorHist)
        val primaryGenre = quickClass.primaryCategory.name
        val secondaryGenres = quickClass.secondaryCategories.joinToString(",") { it.name }
        val topConfidence = quickClass.confidence

        val curDiag = _liveStatus.value.diagnostics
        val hasCreator = !snapshot.creatorUsername.isNullOrBlank()
        val hasCaption = !snapshot.caption.isNullOrBlank()
        val hasAudio = !snapshot.audioTitle.isNullOrBlank()
        val hasGenre = primaryGenre != "UNKNOWN"
        _liveStatus.update { latest ->
            latest.copy(
                diagnostics = latest.diagnostics.copy(
                    lastDetectionConfidence = topConfidence,
                    creatorSuccessCount = curDiag.creatorSuccessCount + if (hasCreator) 1 else 0,
                    captionSuccessCount = curDiag.captionSuccessCount + if (hasCaption) 1 else 0,
                    audioSuccessCount = curDiag.audioSuccessCount + if (hasAudio) 1 else 0,
                    classifiedSuccessCount = curDiag.classifiedSuccessCount + if (hasGenre) 1 else 0,
                    unknownMetadataCount = curDiag.unknownMetadataCount + if (!hasCreator && !hasCaption && !hasAudio) 1 else 0
                )
            )
        }

        val audioLabel = listOfNotNull(
            snapshot.audioTitle,
            snapshot.audioArtist
        ).joinToString(" · ").ifBlank { null }

        val today = LocalDate.now().toString()
        val scopeKey = DailyStatEntity.scopeKey(null, today)
        authoritativeTodayDurationMs += dwellMs
        _liveStatus.update { it.copy(todayDurationMs = authoritativeTodayDurationMs) }
        val combinedUnassignedCount = (authoritativeTodayCount - historicalOtherProfilesTodayCount).coerceAtLeast(0)
        val combinedUnassignedDurationMs = (authoritativeTodayDurationMs - historicalOtherProfilesTodayDurationMs).coerceAtLeast(0L)

        var insertedOrUpdatedReelId = 0L
        var needsAsyncCreatorRefinement = false
        database.withTransaction {
            val daily = dailyStatDao.getByScopeKey(scopeKey)
                ?: DailyStatEntity(scopeKey = scopeKey, profileId = null, dateIso = today)

            val reelId: Long
            if ((match.classification == MatchClassification.EXACT_REEL_ID_MATCH ||
                    match.classification == MatchClassification.PROBABLE_METADATA_MATCH) &&
                match.matchedReelId != null
            ) {
                val existing = history.firstOrNull { it.id == match.matchedReelId }
                if (existing != null) {
                    val updated = existing.copy(
                        appearanceCount = existing.appearanceCount + 1,
                        totalVisibleDurationMs = existing.totalVisibleDurationMs + dwellMs,
                        lastSeenMs = nowMs,
                        matchClassification = match.classification.name
                    )
                    reelDao.update(updated)
                    recentReelsCache.removeAll { it.id == existing.id }
                    recentReelsCache.add(0, updated)
                    reelId = existing.id
                } else {
                    reelId = insertNewReel(
                        fingerprint.fingerprintHex,
                        primaryGenre,
                        secondaryGenres,
                        topConfidence,
                        quickClass.metadataCoverage,
                        quickClass.classifierVersion,
                        quickClass.source.name,
                        audioLabel,
                        dwellMs,
                        nowMs,
                        match.classification
                    )
                    needsAsyncCreatorRefinement = hasCreator && !hasGenre && _liveStatus.value.serviceStatus == TrackingServiceStatus.RUNNING
                }
                dailyStatDao.upsert(
                    daily.copy(
                        totalTransitions = combinedUnassignedCount,
                        recognizedVideos = daily.recognizedVideos + 1,
                        repeatedAppearances = daily.repeatedAppearances + 1,
                        totalDurationMs = combinedUnassignedDurationMs
                    )
                )
            } else {
                reelId = insertNewReel(
                    fingerprint.fingerprintHex,
                    primaryGenre,
                    secondaryGenres,
                    topConfidence,
                    quickClass.metadataCoverage,
                    quickClass.classifierVersion,
                    quickClass.source.name,
                    audioLabel,
                    dwellMs,
                    nowMs,
                    match.classification
                )
                needsAsyncCreatorRefinement = hasCreator && !hasGenre && _liveStatus.value.serviceStatus == TrackingServiceStatus.RUNNING
                dailyStatDao.upsert(
                    daily.copy(
                        totalTransitions = combinedUnassignedCount,
                        recognizedVideos = daily.recognizedVideos + if (fingerprint.hasSufficientSignal) 1 else 0,
                        totalDurationMs = combinedUnassignedDurationMs
                    )
                )
            }
            insertedOrUpdatedReelId = reelId

            val sessionId = activeSessionId ?: 0L
            appearanceDao.insert(
                ReelAppearanceEntity(
                    sessionId = sessionId,
                    recognizedReelId = reelId,
                    profileId = null,
                    appearedAtMs = activeReelStartedAtMs,
                    visibleDurationMs = dwellMs,
                    matchClassification = match.classification.name
                )
            )
        }

        if (needsAsyncCreatorRefinement && insertedOrUpdatedReelId > 0L) {
            updateClassificationWorker(true)
            val sendRes = classificationChannel.trySend(ClassificationTask(insertedOrUpdatedReelId, snapshot))
            if (!sendRes.isSuccess) {
                _liveStatus.update { cur ->
                    cur.copy(
                        diagnostics = cur.diagnostics.copy(
                            classificationQueueDroppedCount = cur.diagnostics.classificationQueueDroppedCount + 1
                        )
                    )
                }
            }
        }
        snapshot.creatorUsername?.lowercase()?.let { creator ->
            if (hasGenre && topConfidence >= 0.65f) {
                val updatedHist = creatorHistoryCache[creator].orEmpty().toMutableMap()
                updatedHist[quickClass.primaryCategory] = (updatedHist[quickClass.primaryCategory] ?: 0) + 1
                creatorHistoryCache[creator] = updatedHist
            }
        }
    }

    private suspend fun insertNewReel(
        fingerprintHex: String,
        primaryGenre: String,
        secondaryGenres: String,
        confidence: Float,
        metadataCoverage: Float,
        classifierVersion: String,
        classificationSource: String,
        audioLabel: String?,
        dwellMs: Long,
        nowMs: Long,
        classification: MatchClassification
    ): Long {
        val entity = RecognizedReelEntity(
            profileId = null,
            dataQualityFlag = "VERIFIED_LIVE",
            contentFingerprint = fingerprintHex,
            officialReelId = pendingMetadata.officialReelId,
            officialReelUrl = pendingMetadata.officialReelUrl,
            creatorUsername = pendingMetadata.creatorUsername,
            captionSnippet = pendingMetadata.caption,
            hashtagsCsv = pendingMetadata.hashtags.joinToString(","),
            audioLabel = audioLabel,
            isOriginalAudio = pendingMetadata.isOriginalAudio,
            detectedLanguage = pendingMetadata.detectedLanguage,
            primaryGenre = primaryGenre,
            secondaryGenresCsv = secondaryGenres,
            detectionConfidence = confidence,
            matchClassification = classification.name,
            metadataCoverage = metadataCoverage,
            classifierVersion = classifierVersion,
            classificationSource = classificationSource,
            userCorrected = false,
            appearanceCount = 1,
            totalVisibleDurationMs = dwellMs,
            firstSeenMs = activeReelStartedAtMs.takeIf { it > 0L } ?: nowMs,
            lastSeenMs = nowMs
        )
        val id = reelDao.insert(entity)
        recentReelsCache.add(0, entity.copy(id = id))
        if (recentReelsCache.size > 120) {
            recentReelsCache = recentReelsCache.take(100).toMutableList()
        }
        return id
    }

    private fun mergeMetadata(a: ReelMetadataSnapshot, b: ReelMetadataSnapshot): ReelMetadataSnapshot {
        val merged = ReelMetadataSnapshot(
            creatorUsername = a.creatorUsername ?: b.creatorUsername,
            caption = a.caption ?: b.caption,
            hashtags = (a.hashtags + b.hashtags).distinct(),
            audioTitle = a.audioTitle ?: b.audioTitle,
            audioArtist = a.audioArtist ?: b.audioArtist,
            isOriginalAudio = a.isOriginalAudio || b.isOriginalAudio,
            accessibleDescriptions = (a.accessibleDescriptions + b.accessibleDescriptions).distinct().take(8),
            officialReelId = a.officialReelId ?: b.officialReelId,
            officialReelUrl = a.officialReelUrl ?: b.officialReelUrl,
            detectedLanguage = if (a.detectedLanguage != "UNKNOWN") a.detectedLanguage else b.detectedLanguage,
            rawHashtags = (a.rawHashtags + b.rawHashtags).distinct()
        )
        return merged.copy(metadataCoverage = MetadataExtractor.computeCoverage(merged))
    }
}
