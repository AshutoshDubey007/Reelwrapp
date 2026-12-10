package com.reelwrapped.app.tracking

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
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
import com.reelwrapped.app.data.local.TrackingPreferences
import com.reelwrapped.app.data.local.TrackingSessionDao
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.domain.model.MatchClassification
import com.reelwrapped.app.domain.model.ReelMetadataSnapshot
import com.reelwrapped.app.ml.GenreClassifier
import com.reelwrapped.app.recognition.MetadataFingerprintEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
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
    val milestonesEnabled: Boolean = true,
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
    val metaOAuthBusy: Boolean = false,
    val diagnostics: DebugDiagnosticsState = DebugDiagnosticsState()
)

@Singleton
class TrackingCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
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

    private val _liveStatus = MutableStateFlow(LiveTrackingStatus())
    val liveStatus: StateFlow<LiveTrackingStatus> = _liveStatus.asStateFlow()

    // Single authoritative in-memory state owned exclusively by the serialized processor
    private var activeProfileId: String? = null
    private var authoritativeTodayCount: Int = 0
    private var authoritativeTodayDurationMs: Long = 0L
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
            val resolvedProfile = initialPrefs.activeProfileId?.let { id -> profiles.firstOrNull { it.id == id } }
                ?: profiles.firstOrNull { it.isPreferred }

            val restoredStatus = runCatching {
                AccountAttributionStatus.valueOf(initialPrefs.activeAttributionStatus)
            }.getOrDefault(if (resolvedProfile != null) AccountAttributionStatus.MANUALLY_SELECTED else AccountAttributionStatus.UNASSIGNED)

            val restoredAttr = AccountAttributionState(
                activeProfileId = resolvedProfile?.id,
                username = resolvedProfile?.username ?: initialPrefs.lastConfirmedUsername,
                userConfirmedProfileAssociation = resolvedProfile?.let {
                    it.identificationMethod == "USER_CONFIRMED_SELF_PROFILE" || it.lastConfirmedAtMs != null
                } ?: false,
                deviceObservedIdentity = resolvedProfile?.takeIf { it.lastConfirmedAtMs != null }?.username,
                identificationMethod = if (resolvedProfile != null) resolvedProfile.identificationMethod else "UNASSIGNED",
                lastObservedAtMs = resolvedProfile?.lastConfirmedAtMs,
                lastConfirmationAtMs = initialPrefs.lastConfirmationAtMs.takeIf { it > 0L },
                confidence = if (resolvedProfile != null) 0.90f else 0f,
                activeTrackingStatus = if (resolvedProfile != null) "ACTIVE" else "UNASSIGNED",
                trackingConsentGranted = initialPrefs.trackingEnabled,
                accountSwitchAtMs = initialPrefs.accountSwitchAtMs.takeIf { it > 0L },
                status = if (resolvedProfile == null && restoredStatus != AccountAttributionStatus.IDENTITY_UNKNOWN) AccountAttributionStatus.UNASSIGNED else restoredStatus
            )
            attributionMachine.restore(restoredAttr)
            activeProfileId = restoredAttr.activeProfileId

            val accEnabled = isAccessibilityServiceEnabledInSettings() || _liveStatus.value.accessibilityConnected
            val autoEnableTracking = accEnabled && !initialPrefs.userStoppedTracking
            if (autoEnableTracking && !initialPrefs.trackingEnabled) {
                preferences.setTrackingEnabled(true)
            }
            val effectiveTracking = initialPrefs.trackingEnabled || autoEnableTracking

            val today = LocalDate.now().toString()
            val stat = dailyStatDao.getByDateAndProfile(today, activeProfileId)
            if (stat != null) {
                authoritativeTodayCount = stat.totalTransitions
                authoritativeTodayDurationMs = stat.totalDurationMs
            }
            recentReelsCache = reelDao.getRecentReelsForScope(activeProfileId).toMutableList()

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
                todayReelsCount = authoritativeTodayCount,
                todayDurationMs = authoritativeTodayDurationMs,
                todayGapsCount = stat?.trackingGapsCount ?: 0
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
                    googleAuthSignedIn = prefs.supabaseAccessToken.isNotBlank()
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
        val status = when {
            !cur.trackingEnabled -> TrackingServiceStatus.STOPPED
            !cur.accessibilityConnected && !cur.accessibilityEnabledInSettings -> TrackingServiceStatus.WAITING_FOR_ACCESSIBILITY
            cur.isPaused -> TrackingServiceStatus.PAUSED
            else -> TrackingServiceStatus.RUNNING
        }
        _liveStatus.value = cur.copy(serviceStatus = status)
    }

    fun startTracking() {
        scope.launch {
            preferences.setUserStoppedTracking(false)
            preferences.setTrackingEnabled(true)
            stateMachine.setPaused(false, System.currentTimeMillis())
            _liveStatus.value = _liveStatus.value.copy(isPaused = false, trackingEnabled = true)
            recomputeServiceStatus()
        }
    }

    fun stopTracking() {
        val now = System.currentTimeMillis()
        scope.launch {
            preferences.setUserStoppedTracking(true)
            preferences.setTrackingEnabled(false)
            val result = stateMachine.setPaused(true, now)
            if (result.sessionEnded) {
                finalizeCurrentReelAndSession(now, result.previousReelDurationMs)
            }
            _liveStatus.value = _liveStatus.value.copy(
                trackingEnabled = false,
                isPaused = false,
                trackingState = TrackingState.OUTSIDE_INSTAGRAM,
                detectedScreen = InstagramScreen.OUTSIDE_INSTAGRAM,
                currentSessionReelsCount = 0
            )
            recomputeServiceStatus()
        }
    }

    fun togglePause() {
        val nextPaused = !_liveStatus.value.isPaused
        val now = System.currentTimeMillis()
        val result = stateMachine.setPaused(nextPaused, now)
        _liveStatus.value = _liveStatus.value.copy(
            isPaused = nextPaused,
            trackingState = result.state
        )
        recomputeServiceStatus()
        if (result.sessionEnded) {
            scope.launch { finalizeCurrentReelAndSession(now, result.previousReelDurationMs) }
        }
    }

    fun onScreenLocked() {
        val now = System.currentTimeMillis()
        val state = _liveStatus.value.trackingState
        if (state == TrackingState.REEL_ACTIVE || state == TrackingState.REELS_INTERRUPTED) {
            scope.launch {
                val today = LocalDate.now().toString()
                val scopeKey = DailyStatEntity.scopeKey(activeProfileId, today)
                val existing = dailyStatDao.getByScopeKey(scopeKey)
                    ?: DailyStatEntity(scopeKey = scopeKey, profileId = activeProfileId, dateIso = today)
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
                val prefs = preferences.prefsFlow.first()
                if (!prefs.userStoppedTracking && !prefs.trackingEnabled) {
                    preferences.setTrackingEnabled(true)
                    stateMachine.setPaused(false, System.currentTimeMillis())
                    _liveStatus.value = _liveStatus.value.copy(trackingEnabled = true, isPaused = false)
                    recomputeServiceStatus()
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
        scope.launch { preferences.setLocalOnlyMode(localOnly) }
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
                lastVerificationNotice = "Signed out of Google / Supabase cloud session on this device."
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

    fun startMetaUnifiedLoginInBrowser(launcherContext: Context) {
        scope.launch {
            _liveStatus.value = _liveStatus.value.copy(metaOAuthBusy = true)
            val prefs = preferences.prefsFlow.first()
            val url = prefs.supabaseUrl.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_URL }
            val anon = prefs.supabaseAnonKey.ifBlank { com.reelwrapped.app.BuildConfig.SUPABASE_ANON_KEY }
            val deviceKey = preferences.getOrCreateDeviceKey()
            val res = com.reelwrapped.app.auth.MetaUnifiedLoginManager.requestAuthorizeUrl(
                supabaseUrl = url,
                supabaseAnonKey = anon,
                supabaseJwt = prefs.supabaseAccessToken,
                deviceKey = deviceKey
            )
            _liveStatus.value = _liveStatus.value.copy(metaOAuthBusy = false)
            res.onSuccess { authorizeUrl ->
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    com.reelwrapped.app.auth.MetaUnifiedLoginManager.launchSecureBrowser(launcherContext, authorizeUrl)
                }
            }.onFailure { err ->
                _liveStatus.value = _liveStatus.value.copy(
                    lastVerificationNotice = err.message ?: "Unable to start Meta Unified Login."
                )
            }
        }
    }

    fun handleIncomingOAuthUri(uri: android.net.Uri) {
        val supabaseJwt = com.reelwrapped.app.auth.MetaUnifiedLoginManager.extractSupabaseAccessTokenFromUri(uri)
        if (!supabaseJwt.isNullOrBlank()) {
            scope.launch {
                preferences.setSupabaseAccessToken(supabaseJwt)
                _liveStatus.value = _liveStatus.value.copy(
                    googleAuthSignedIn = true,
                    localOnlyMode = false,
                    lastVerificationNotice = "Signed in with Google via Supabase Auth."
                )
                preferences.setLocalOnlyMode(false)
            }
            return
        }

        val callback = com.reelwrapped.app.auth.MetaUnifiedLoginManager.parseMetaCallbackUri(uri) ?: return
        when (callback) {
            is com.reelwrapped.app.auth.MetaCallbackResult.Connected -> {
                val now = System.currentTimeMillis()
                scope.launch {
                    coordinatorMutex.withLock {
                        var firstConnected: InstagramProfileEntity? = null
                        for ((idx, acct) in callback.accounts.withIndex()) {
                            val existing = profileDao.getByIgAccountId(acct.igAccountId)
                                ?: profileDao.getByUsername(acct.username)
                            val entity = if (existing != null) {
                                existing.copy(
                                    username = acct.username,
                                    displayName = existing.displayName.ifBlank { "@${acct.username}" },
                                    identificationMethod = "META_UNIFIED_LOGIN",
                                    igAccountId = acct.igAccountId,
                                    oauthProvider = "META_UNIFIED_LOGIN",
                                    oauthConnectedAtMs = now,
                                    updatedAtMs = now,
                                    lastConfirmedAtMs = now,
                                    archivedAtMs = null
                                )
                            } else {
                                InstagramProfileEntity(
                                    id = acct.remoteProfileId ?: UUID.randomUUID().toString(),
                                    username = acct.username,
                                    displayName = "@${acct.username}",
                                    identificationMethod = "META_UNIFIED_LOGIN",
                                    igAccountId = acct.igAccountId,
                                    oauthProvider = "META_UNIFIED_LOGIN",
                                    oauthConnectedAtMs = now,
                                    isPreferred = idx == 0 && knownProfilesCache.isEmpty(),
                                    createdAtMs = now,
                                    updatedAtMs = now,
                                    lastConfirmedAtMs = now
                                )
                            }
                            profileDao.insert(entity)
                            if (firstConnected == null) firstConnected = entity
                        }
                        preferences.setProfileOnboardingCompleted(true)
                        val updatedList = profileDao.getActiveProfiles()
                        knownProfilesCache = updatedList
                        _liveStatus.value = _liveStatus.value.copy(
                            profiles = updatedList,
                            pendingSelfVerification = false,
                            pendingDetectedAccountForConnect = null
                        )
                        firstConnected?.let { primary ->
                            val decision = attributionMachine.onProfileSelectedManually(primary, now)
                            performAccountSwitchLocked(decision.newState, now)
                        }
                        val names = callback.accounts.joinToString(", ") { "@${it.username}" }
                        _liveStatus.value = _liveStatus.value.copy(
                            lastVerificationNotice = "Connected via Meta Unified Login: $names"
                        )
                    }
                }
            }
            is com.reelwrapped.app.auth.MetaCallbackResult.Empty -> {
                _liveStatus.value = _liveStatus.value.copy(lastVerificationNotice = callback.message)
            }
            is com.reelwrapped.app.auth.MetaCallbackResult.Cancelled -> {
                _liveStatus.value = _liveStatus.value.copy(lastVerificationNotice = callback.message)
            }
            is com.reelwrapped.app.auth.MetaCallbackResult.Error -> {
                _liveStatus.value = _liveStatus.value.copy(
                    lastVerificationNotice = "Meta login error (${callback.code}): ${callback.message}"
                )
            }
        }
    }

    fun disconnectMetaProfile(profileId: String) {
        scope.launch {
            val target = profileDao.getById(profileId) ?: return@launch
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
                deleteData = false
            )
            profileDao.update(
                target.copy(
                    oauthProvider = null,
                    oauthConnectedAtMs = null,
                    identificationMethod = "USER_LINKED",
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            val list = profileDao.getActiveProfiles()
            knownProfilesCache = list
            _liveStatus.value = _liveStatus.value.copy(
                profiles = list,
                lastVerificationNotice = "Disconnected Meta Unified Login for @${target.username}. Local history preserved."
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
                sessionDao.assignSessionToProfile(session.id, targetProfileId, newAttr)
                appearanceDao.reassignSessionAppearances(session.id, targetProfileId)
                val reelIds = appearanceDao.getReelIdsForSession(session.id).distinct()
                if (reelIds.isNotEmpty()) {
                    reelDao.reassignReelsByIds(reelIds, targetProfileId)
                }

                // Shift daily_stats count/duration cleanly without mixing accounts
                val dateIso = java.time.Instant.ofEpochMilli(session.startedAtMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                    .toString()
                val durationMs = ((session.endedAtMs ?: session.startedAtMs) - session.startedAtMs).coerceAtLeast(0L)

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
                val status = _liveStatus.value
                if (!status.trackingEnabled || status.isPaused || status.trackingState != TrackingState.REEL_ACTIVE) {
                    break
                }
                val now = System.currentTimeMillis()
                val activeElapsed = if (activeReelStartedAtMs > 0L) (now - activeReelStartedAtMs).coerceAtLeast(0L) else 0L
                val sessionElapsed = if (activeSessionStartedAtMs > 0L) (now - activeSessionStartedAtMs).coerceAtLeast(0L) else 0L
                _liveStatus.value = status.copy(
                    todayDurationMs = authoritativeTodayDurationMs + activeElapsed,
                    currentSessionDurationMs = sessionElapsed
                )
            }
        }
    }

    fun toggleTestOverlay() {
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
        android.util.Log.d(
            "ReelWrappedAcc",
            "decision screen=${result.screen}(${result.screenConfidence}) state=${result.state} new=${result.isNewReelTransition} dup=${result.isRejectedDuplicate} nonReels=${result.isRejectedNonReels} reason=${result.reason}"
        )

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

        if (result.screen == InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER) {
            lastSwitcherOpenAtMs = signal.timestampMs
        }

        val clickedWhileSwitcherActive = signal.eventType == AccessibilitySignal.EVENT_VIEW_CLICKED &&
            !signal.clickedLabel.isNullOrBlank() &&
            ((signal.timestampMs - lastSwitcherOpenAtMs) < 10_000L ||
                attributionMachine.state.status == AccountAttributionStatus.SWITCH_DETECTED ||
                signal.clickedLabel.contains("chats", ignoreCase = true))

        // Independent ActiveInstagramAccountResolver (never blocks or delays Reel counting)
        if (result.screen == InstagramScreen.INSTAGRAM_PROFILE ||
            result.screen == InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER ||
            clickedWhileSwitcherActive
        ) {
            val resolution = if (result.screen != InstagramScreen.INSTAGRAM_PROFILE &&
                result.screen != InstagramScreen.INSTAGRAM_ACCOUNT_SWITCHER &&
                clickedWhileSwitcherActive
            ) {
                ActiveInstagramAccountResolver.resolveClickedSwitcherLabel(signal.clickedLabel!!)
            } else {
                ActiveInstagramAccountResolver.resolve(
                    screen = result.screen,
                    root = signal.rootNode,
                    clickedLabel = signal.clickedLabel
                )
            }
            when (resolution.screenKind) {
                ResolvedAccountScreenKind.EXTERNAL_PROFILE -> {
                    if (_liveStatus.value.pendingSelfVerification) {
                        _liveStatus.value = _liveStatus.value.copy(
                            lastVerificationNotice = "External profile ignored (Follow button detected). Open your own Profile tab."
                        )
                    }
                }
                ResolvedAccountScreenKind.OWN_PROFILE,
                ResolvedAccountScreenKind.ACCOUNT_SWITCHER -> {
                    val detectedHandle = resolution.detectedUsername
                    val candidate = if (!detectedHandle.isNullOrBlank()) {
                        PendingAccountCandidate(
                            username = detectedHandle,
                            detectedAtMs = signal.timestampMs,
                            source = resolution.source,
                            confidence = resolution.confidence,
                            supportingSignals = resolution.supportingSignals
                        )
                    } else null

                    if (_liveStatus.value.pendingSelfVerification && candidate != null) {
                        _liveStatus.value = _liveStatus.value.copy(
                            pendingSelfVerification = false,
                            pendingDetectedAccountForConnect = candidate,
                            lastVerificationNotice = "Detected on this device: @${candidate.username}. Confirm in ReelWrapped."
                        )
                    }

                    val decision = attributionMachine.onResolutionResult(
                        resolution = resolution,
                        knownProfiles = knownProfilesCache,
                        declinedUsernames = declinedUsernamesCache,
                        nowMs = signal.timestampMs
                    )
                    if (decision.switchTriggered) {
                        performAccountSwitchLocked(decision.newState, signal.timestampMs)
                        val switchedLabel = decision.newState.username?.let { "@$it" } ?: "unassigned"
                        _liveStatus.value = _liveStatus.value.copy(
                            pendingNewAccountCandidate = decision.pendingNewCandidate ?: _liveStatus.value.pendingNewAccountCandidate,
                            lastVerificationNotice = if (decision.newState.activeProfileId != null) {
                                "Automatically detected switch to $switchedLabel"
                            } else {
                                "Account switch suspected / unlinked account — tracking under unassigned"
                            },
                            detectedScreen = result.screen,
                            trackingState = result.state
                        )
                        return
                    } else {
                        if (decision.newState != _liveStatus.value.attribution || decision.pendingNewCandidate != null) {
                            _liveStatus.value = _liveStatus.value.copy(
                                attribution = decision.newState,
                                pendingNewAccountCandidate = decision.pendingNewCandidate ?: _liveStatus.value.pendingNewAccountCandidate
                            )
                            preferences.setActiveAttribution(
                                decision.newState.activeProfileId,
                                decision.newState.status.name,
                                decision.newState.username,
                                decision.newState.lastConfirmationAtMs,
                                decision.newState.accountSwitchAtMs
                            )
                        }
                    }
                }
                ResolvedAccountScreenKind.NON_IDENTITY_SURFACE -> {
                }
            }
        } else if (attributionMachine.state.status == AccountAttributionStatus.SWITCH_DETECTED &&
            signal.packageName == "com.instagram.android" &&
            result.screen != InstagramScreen.INSTAGRAM_UNKNOWN
        ) {
            val decision = attributionMachine.onSwitcherClosedWithoutConfirmation(signal.timestampMs)
            if (decision.switchTriggered) {
                performAccountSwitchLocked(decision.newState, signal.timestampMs)
            } else {
                _liveStatus.value = _liveStatus.value.copy(attribution = decision.newState)
            }
        }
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

        _liveStatus.value = _liveStatus.value.copy(
            detectedScreen = result.screen,
            screenConfidence = result.screenConfidence,
            trackingState = result.state,
            todayDurationMs = authoritativeTodayDurationMs + liveActiveElapsed,
            currentSessionDurationMs = liveSessionElapsed,
            diagnostics = nextDiag
        )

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
                    profileId = activeProfileId,
                    attributionStatus = attributionMachine.state.status.name,
                    dataQualityFlag = "VERIFIED_LIVE",
                    startedAtMs = signal.timestampMs
                )
            )
        }
        val wasFreshEntry = activeReelStartedAtMs == 0L
        if (result.state == TrackingState.REEL_ACTIVE && activeReelStartedAtMs == 0L) {
            activeReelStartedAtMs = signal.timestampMs
        }
        updateSessionTicker(result.state == TrackingState.REEL_ACTIVE && !_liveStatus.value.isPaused)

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

            // Persist atomically to Room (scoped to activeProfileId)
            val today = LocalDate.now().toString()
            val scopeKey = DailyStatEntity.scopeKey(activeProfileId, today)
            val existingDaily = dailyStatDao.getByScopeKey(scopeKey)
                ?: DailyStatEntity(scopeKey = scopeKey, profileId = activeProfileId, dateIso = today)
            dailyStatDao.upsert(
                existingDaily.copy(totalTransitions = authoritativeTodayCount)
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
            authoritativeTodayCount = 0
            authoritativeTodayDurationMs = 0L
            activeSessionReelCount = 0
            recentReelsCache.clear()
            updateSessionTicker(false)
            _liveStatus.value = _liveStatus.value.copy(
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
                    profileId = activeProfileId,
                    attributionStatus = attributionMachine.state.status.name,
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
        updateSessionTicker(false)
        _liveStatus.value = _liveStatus.value.copy(currentSessionReelsCount = 0, currentSessionDurationMs = 0L)
    }

    private suspend fun finalizePendingReel(dwellMs: Long, nowMs: Long) {
        val fingerprint = MetadataFingerprintEngine.buildFingerprint(pendingMetadata)
        val history = recentReelsCache.ifEmpty {
            reelDao.getRecentReels().also { recentReelsCache = it.toMutableList() }
        }
        val match = MetadataFingerprintEngine.matchAgainstHistory(fingerprint, pendingMetadata, history)
        val genres = GenreClassifier.classify(pendingMetadata)
        val primaryGenre = genres.firstOrNull()?.category?.name ?: "UNKNOWN"
        val secondaryGenres = genres.drop(1).joinToString(",") { it.category.name }
        val topConfidence = genres.firstOrNull()?.confidence ?: 0f

        val curDiag = _liveStatus.value.diagnostics
        val hasCreator = !pendingMetadata.creatorUsername.isNullOrBlank()
        val hasCaption = !pendingMetadata.caption.isNullOrBlank()
        val hasAudio = !pendingMetadata.audioTitle.isNullOrBlank()
        val hasGenre = primaryGenre != "UNKNOWN"
        _liveStatus.value = _liveStatus.value.copy(
            diagnostics = curDiag.copy(
                lastDetectionConfidence = topConfidence,
                creatorSuccessCount = curDiag.creatorSuccessCount + if (hasCreator) 1 else 0,
                captionSuccessCount = curDiag.captionSuccessCount + if (hasCaption) 1 else 0,
                audioSuccessCount = curDiag.audioSuccessCount + if (hasAudio) 1 else 0,
                classifiedSuccessCount = curDiag.classifiedSuccessCount + if (hasGenre) 1 else 0,
                unknownMetadataCount = curDiag.unknownMetadataCount + if (!hasCreator && !hasCaption && !hasAudio) 1 else 0
            )
        )

        val audioLabel = listOfNotNull(
            pendingMetadata.audioTitle,
            pendingMetadata.audioArtist
        ).joinToString(" · ").ifBlank { null }

        val today = LocalDate.now().toString()
        val scopeKey = DailyStatEntity.scopeKey(activeProfileId, today)
        val daily = dailyStatDao.getByScopeKey(scopeKey)
            ?: DailyStatEntity(scopeKey = scopeKey, profileId = activeProfileId, dateIso = today)
        authoritativeTodayDurationMs += dwellMs
        _liveStatus.value = _liveStatus.value.copy(todayDurationMs = authoritativeTodayDurationMs)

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
                reelId = insertNewReel(fingerprint.fingerprintHex, primaryGenre, secondaryGenres, topConfidence, audioLabel, dwellMs, nowMs, match.classification)
            }
            dailyStatDao.upsert(
                daily.copy(
                    totalTransitions = authoritativeTodayCount,
                    recognizedVideos = daily.recognizedVideos + 1,
                    repeatedAppearances = daily.repeatedAppearances + 1,
                    totalDurationMs = authoritativeTodayDurationMs
                )
            )
        } else {
            reelId = insertNewReel(fingerprint.fingerprintHex, primaryGenre, secondaryGenres, topConfidence, audioLabel, dwellMs, nowMs, match.classification)
            dailyStatDao.upsert(
                daily.copy(
                    totalTransitions = authoritativeTodayCount,
                    recognizedVideos = daily.recognizedVideos + if (fingerprint.hasSufficientSignal) 1 else 0,
                    totalDurationMs = authoritativeTodayDurationMs
                )
            )
        }

        val sessionId = activeSessionId ?: 0L
        appearanceDao.insert(
            ReelAppearanceEntity(
                sessionId = sessionId,
                recognizedReelId = reelId,
                profileId = activeProfileId,
                appearedAtMs = activeReelStartedAtMs,
                visibleDurationMs = dwellMs,
                matchClassification = match.classification.name
            )
        )
    }

    private suspend fun insertNewReel(
        fingerprintHex: String,
        primaryGenre: String,
        secondaryGenres: String,
        confidence: Float,
        audioLabel: String?,
        dwellMs: Long,
        nowMs: Long,
        classification: MatchClassification
    ): Long {
        val entity = RecognizedReelEntity(
            profileId = activeProfileId,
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
        return ReelMetadataSnapshot(
            creatorUsername = a.creatorUsername ?: b.creatorUsername,
            caption = a.caption ?: b.caption,
            hashtags = (a.hashtags + b.hashtags).distinct(),
            audioTitle = a.audioTitle ?: b.audioTitle,
            audioArtist = a.audioArtist ?: b.audioArtist,
            isOriginalAudio = a.isOriginalAudio || b.isOriginalAudio,
            accessibleDescriptions = (a.accessibleDescriptions + b.accessibleDescriptions).distinct().take(8),
            officialReelId = a.officialReelId ?: b.officialReelId,
            officialReelUrl = a.officialReelUrl ?: b.officialReelUrl,
            detectedLanguage = if (a.detectedLanguage != "UNKNOWN") a.detectedLanguage else b.detectedLanguage
        )
    }
}
