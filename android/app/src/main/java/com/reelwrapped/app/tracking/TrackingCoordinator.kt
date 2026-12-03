package com.reelwrapped.app.tracking

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import com.reelwrapped.app.data.local.AccessibilityLogDao
import com.reelwrapped.app.data.local.AccessibilityLogEntity
import com.reelwrapped.app.data.local.ConsentRecordDao
import com.reelwrapped.app.data.local.ConsentRecordEntity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.DailyStatEntity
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.LocalDate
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
    val diagnostics: DebugDiagnosticsState = DebugDiagnosticsState()
)

@Singleton
class TrackingCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: TrackingPreferences,
    private val sessionDao: TrackingSessionDao,
    private val reelDao: RecognizedReelDao,
    private val appearanceDao: ReelAppearanceDao,
    private val dailyStatDao: DailyStatDao,
    private val consentDao: ConsentRecordDao,
    private val accessibilityLogDao: AccessibilityLogDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMachine = ReelsStateMachine()
    private val signalChannel = Channel<AccessibilitySignal>(Channel.UNLIMITED)

    private val _liveStatus = MutableStateFlow(LiveTrackingStatus())
    val liveStatus: StateFlow<LiveTrackingStatus> = _liveStatus.asStateFlow()

    // Single authoritative in-memory state owned exclusively by the serialized processor
    private var authoritativeTodayCount: Int = 0
    private var authoritativeTodayDurationMs: Long = 0L
    private var activeSessionId: Long? = null
    private var activeSessionStartedAtMs: Long = 0L
    private var activeSessionReelCount: Int = 0
    private var activeReelStartedAtMs: Long = 0L
    private var activeReelTransitionAtMs: Long = 0L
    private var previousReelCreator: String? = null
    private var pendingMetadata: ReelMetadataSnapshot = ReelMetadataSnapshot()

    init {
        refreshSystemStatus()
        observePreferences()
        seedAuthoritativeCountsAndStartProcessor()
        observeDbRecordCount()
    }

    private fun seedAuthoritativeCountsAndStartProcessor() {
        scope.launch {
            reclassifyUnknownFromStoredMetadata()
            val today = LocalDate.now().toString()
            val stat = dailyStatDao.getByDate(today)
            if (stat != null) {
                authoritativeTodayCount = stat.totalTransitions
                authoritativeTodayDurationMs = stat.totalDurationMs
                _liveStatus.value = _liveStatus.value.copy(
                    todayReelsCount = stat.totalTransitions,
                    todayDurationMs = stat.totalDurationMs,
                    todayGapsCount = stat.trackingGapsCount
                )
            }
            for (signal in signalChannel) {
                processSignalSequentially(signal)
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
                    counterMode = prefs.counterMode,
                    counterSize = prefs.counterSize,
                    overlayTheme = prefs.overlayTheme,
                    milestonesEnabled = prefs.milestonesEnabled,
                    overlayHapticsEnabled = prefs.overlayHapticsEnabled,
                    pillX = prefs.pillX,
                    pillY = prefs.pillY,
                    pillMinimized = prefs.pillMinimized,
                    pillOpacityPercent = prefs.pillOpacityPercent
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
        val overlayGranted = Settings.canDrawOverlays(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)

        _liveStatus.value = _liveStatus.value.copy(
            instagramInstalled = igInstalled,
            accessibilityEnabledInSettings = accEnabled,
            overlayPermissionGranted = overlayGranted,
            batteryOptimizationIgnored = batteryIgnored
        )
        recomputeServiceStatus()
    }

    private fun isAccessibilityServiceEnabledInSettings(): Boolean {
        val expected = ComponentName(context, ReelsAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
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
            preferences.setTrackingEnabled(true)
            stateMachine.setPaused(false, System.currentTimeMillis())
            _liveStatus.value = _liveStatus.value.copy(isPaused = false, trackingEnabled = true)
            recomputeServiceStatus()
        }
    }

    fun stopTracking() {
        val now = System.currentTimeMillis()
        scope.launch {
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
        if (_liveStatus.value.trackingState == TrackingState.REEL_ACTIVE) {
            scope.launch {
                val today = LocalDate.now().toString()
                val existing = dailyStatDao.getByDate(today) ?: DailyStatEntity(dateIso = today)
                dailyStatDao.upsert(existing.copy(trackingGapsCount = existing.trackingGapsCount + 1))
                finalizeCurrentReelAndSession(now, (now - activeReelStartedAtMs).coerceAtLeast(0L))
            }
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
    }

    fun setCounterMode(mode: CounterMode) {
        scope.launch { preferences.setCounterMode(mode) }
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

    fun setOverlayAttachmentStatus(status: String, requestedVisible: Boolean = _liveStatus.value.diagnostics.overlayRequestedVisible) {
        _liveStatus.value = _liveStatus.value.copy(
            diagnostics = _liveStatus.value.diagnostics.copy(
                overlayAttachmentStatus = status,
                overlayRequestedVisible = requestedVisible
            )
        )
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

        if (result.sessionStarted && activeSessionId == null) {
            activeSessionReelCount = 0
            activeSessionStartedAtMs = signal.timestampMs
            activeSessionId = sessionDao.insert(
                TrackingSessionEntity(startedAtMs = signal.timestampMs)
            )
        }

        if (result.isNewReelTransition) {
            if (activeReelStartedAtMs > 0L) {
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

            // Persist atomically to Room
            val today = LocalDate.now().toString()
            val existingDaily = dailyStatDao.getByDate(today) ?: DailyStatEntity(dateIso = today)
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
                    startedAtMs = activeSessionStartedAtMs,
                    endedAtMs = nowMs,
                    reelCount = activeSessionReelCount
                )
            )
        }
        activeSessionId = null
        activeReelStartedAtMs = 0L
        _liveStatus.value = _liveStatus.value.copy(currentSessionReelsCount = 0)
    }

    private suspend fun finalizePendingReel(dwellMs: Long, nowMs: Long) {
        val fingerprint = MetadataFingerprintEngine.buildFingerprint(pendingMetadata)
        val history = reelDao.getRecentReels()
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
        val daily = dailyStatDao.getByDate(today) ?: DailyStatEntity(dateIso = today)
        authoritativeTodayDurationMs += dwellMs
        _liveStatus.value = _liveStatus.value.copy(todayDurationMs = authoritativeTodayDurationMs)

        val reelId: Long
        if ((match.classification == MatchClassification.EXACT_REEL_ID_MATCH ||
                match.classification == MatchClassification.PROBABLE_METADATA_MATCH) &&
            match.matchedReelId != null
        ) {
            val existing = history.firstOrNull { it.id == match.matchedReelId }
            if (existing != null) {
                reelDao.update(
                    existing.copy(
                        appearanceCount = existing.appearanceCount + 1,
                        totalVisibleDurationMs = existing.totalVisibleDurationMs + dwellMs,
                        lastSeenMs = nowMs,
                        matchClassification = match.classification.name
                    )
                )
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
        return reelDao.insert(
            RecognizedReelEntity(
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
        )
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
