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
    val relevantEventsCount: Int = 0,
    val recentEventTypes: List<Int> = emptyList(),
    val detectedTransitionsCount: Int = 0,
    val rejectedDuplicatesCount: Int = 0,
    val creatorSuccessCount: Int = 0,
    val captionSuccessCount: Int = 0,
    val audioSuccessCount: Int = 0,
    val classifiedSuccessCount: Int = 0,
    val unknownMetadataCount: Int = 0,
    val rejectedStaleMetadataCount: Int = 0,
    val overlayAttachmentStatus: String = "DETACHED",
    val databaseRecordCount: Int = 0,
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
    val trackingState: TrackingState = TrackingState.IDLE,
    val todayReelsCount: Int = 0,
    val currentSessionReelsCount: Int = 0,
    val todayDurationMs: Long = 0L,
    val todayGapsCount: Int = 0,
    val counterMode: CounterMode = CounterMode.FLOATING_PILL,
    val counterSize: CounterSize = CounterSize.MEDIUM,
    val pillX: Int = 36,
    val pillY: Int = 220,
    val pillMinimized: Boolean = false,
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

    private val _liveStatus = MutableStateFlow(LiveTrackingStatus())
    val liveStatus: StateFlow<LiveTrackingStatus> = _liveStatus.asStateFlow()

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
        observeTodayStats()
        observeDbRecordCount()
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
                    pillX = prefs.pillX,
                    pillY = prefs.pillY,
                    pillMinimized = prefs.pillMinimized
                )
                recomputeServiceStatus()
            }
        }
    }

    private fun observeTodayStats() {
        scope.launch {
            val today = LocalDate.now().toString()
            dailyStatDao.observeByDate(today).collectLatest { stat ->
                if (stat != null) {
                    _liveStatus.value = _liveStatus.value.copy(
                        todayReelsCount = stat.totalTransitions,
                        todayDurationMs = stat.totalDurationMs,
                        todayGapsCount = stat.trackingGapsCount
                    )
                }
            }
        }
    }

    fun refreshSystemStatus() {
        val igInstalled = try {
            context.packageManager.getPackageInfo("com.instagram.android", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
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
                trackingState = TrackingState.IDLE,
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
        if (_liveStatus.value.trackingState == TrackingState.REELS_ACTIVE) {
            scope.launch {
                val today = LocalDate.now().toString()
                val existing = dailyStatDao.getByDate(today) ?: DailyStatEntity(dateIso = today)
                dailyStatDao.upsert(existing.copy(trackingGapsCount = existing.trackingGapsCount + 1))
                finalizeCurrentReelAndSession(now, (now - activeReelStartedAtMs).coerceAtLeast(0L))
            }
        }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _liveStatus.value = _liveStatus.value.copy(
            accessibilityConnected = connected,
            accessibilityEnabledInSettings = connected || isAccessibilityServiceEnabledInSettings()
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

    fun setOverlayAttachmentStatus(status: String) {
        _liveStatus.value = _liveStatus.value.copy(
            diagnostics = _liveStatus.value.diagnostics.copy(overlayAttachmentStatus = status)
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

    fun onAccessibilitySignal(signal: AccessibilitySignal) {
        val cur = _liveStatus.value
        val igInForeground = signal.packageName == "com.instagram.android"
        if (igInForeground) {
            val prev = cur.diagnostics
            _liveStatus.value = cur.copy(
                diagnostics = prev.copy(
                    instagramInForeground = true,
                    relevantEventsCount = prev.relevantEventsCount + 1,
                    recentEventTypes = (listOf(signal.eventType) + prev.recentEventTypes).take(8)
                )
            )
        } else {
            _liveStatus.value = cur.copy(
                diagnostics = cur.diagnostics.copy(instagramInForeground = false)
            )
        }

        if (!cur.trackingEnabled || cur.isPaused) {
            return
        }

        val result = stateMachine.onSignal(signal)

        // Never inspect or extract metadata from DMs or non-Reels screens
        val extracted = if (result.state == TrackingState.REELS_ACTIVE) {
            MetadataExtractor.extract(signal.rootNode)
        } else null

        val prevDiag = _liveStatus.value.diagnostics
        val updatedEvents = (listOf(signal.eventType) + prevDiag.recentEventTypes).take(8)
        val isRejectedDup = !result.isNewReelTransition &&
            result.state == TrackingState.REELS_ACTIVE &&
            result.reason.contains("Duplicate", ignoreCase = true)

        _liveStatus.value = _liveStatus.value.copy(
            trackingState = result.state,
            diagnostics = prevDiag.copy(
                instagramInForeground = igInForeground,
                reelsInterfaceDetected = result.state == TrackingState.REELS_ACTIVE,
                recentEventTypes = updatedEvents,
                detectedTransitionsCount = prevDiag.detectedTransitionsCount + if (result.isNewReelTransition) 1 else 0,
                rejectedDuplicatesCount = prevDiag.rejectedDuplicatesCount + if (isRejectedDup) 1 else 0
            )
        )

        scope.launch {
            if (result.state != TrackingState.DIRECT_MESSAGES &&
                (_liveStatus.value.uiInspectorEnabled || result.isNewReelTransition || result.sessionStarted || result.sessionEnded)
            ) {
                accessibilityLogDao.insert(
                    AccessibilityLogEntity(
                        timestampMs = signal.timestampMs,
                        eventType = signal.eventType,
                        stateAfter = result.state.name,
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

                // Reject stale creator if Instagram hasn't updated clips_author_username yet (< 450ms)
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
                activeSessionReelCount++

                val today = LocalDate.now().toString()
                val existingDaily = dailyStatDao.getByDate(today) ?: DailyStatEntity(dateIso = today)
                val updatedDaily = existingDaily.copy(
                    totalTransitions = existingDaily.totalTransitions + 1
                )
                dailyStatDao.upsert(updatedDaily)

                val summary = "Reel #${updatedDaily.totalTransitions} · ${pendingMetadata.creatorUsername?.let { "@$it" } ?: "Loading..."}"
                _liveStatus.value = _liveStatus.value.copy(
                    todayReelsCount = updatedDaily.totalTransitions,
                    currentSessionReelsCount = activeSessionReelCount,
                    lastDetectedSummary = summary,
                    diagnostics = _liveStatus.value.diagnostics.copy(
                        lastSuccessfulEventSummary = summary,
                        lastSuccessfulEventAtMs = signal.timestampMs,
                        lastMetadataSummary = "creator=${pendingMetadata.creatorUsername ?: "-"}, audio=${pendingMetadata.audioTitle ?: "-"}, tags=${pendingMetadata.hashtags.size}"
                    )
                )
            } else if (extracted != null && result.state == TrackingState.REELS_ACTIVE) {
                // Delayed metadata enrichment for current Reel (never increments counter)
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
                    lastDetectedSummary = "Reel #${_liveStatus.value.todayReelsCount} · ${pendingMetadata.creatorUsername?.let { "@$it" } ?: "Creator unknown"}",
                    diagnostics = _liveStatus.value.diagnostics.copy(
                        lastMetadataSummary = "creator=${pendingMetadata.creatorUsername ?: "-"}, audio=${pendingMetadata.audioTitle ?: "-"}, tags=${pendingMetadata.hashtags.size}"
                    )
                )
            }

            if (result.sessionEnded) {
                finalizeCurrentReelAndSession(signal.timestampMs, result.previousReelDurationMs)
            }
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
            _liveStatus.value = _liveStatus.value.copy(
                todayReelsCount = 0,
                currentSessionReelsCount = 0,
                todayDurationMs = 0L,
                todayGapsCount = 0,
                lastDetectedSummary = "Local data cleared"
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
                    recognizedVideos = daily.recognizedVideos + 1,
                    repeatedAppearances = daily.repeatedAppearances + 1,
                    totalDurationMs = daily.totalDurationMs + dwellMs
                )
            )
        } else {
            reelId = insertNewReel(fingerprint.fingerprintHex, primaryGenre, secondaryGenres, topConfidence, audioLabel, dwellMs, nowMs, match.classification)
            dailyStatDao.upsert(
                daily.copy(
                    recognizedVideos = daily.recognizedVideos + if (fingerprint.hasSufficientSignal) 1 else 0,
                    totalDurationMs = daily.totalDurationMs + dwellMs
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
