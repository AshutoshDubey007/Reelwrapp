package com.reelwrapped.app.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reelwrapped.app.analytics.ImportPreviewSummary
import com.reelwrapped.app.analytics.InstagramExportImporter
import com.reelwrapped.app.analytics.WrappedAnalyticsEngine
import com.reelwrapped.app.analytics.WrappedPeriod
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.AccessibilityLogDao
import com.reelwrapped.app.data.local.AccessibilityLogEntity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.InstagramProfileEntity
import com.reelwrapped.app.data.local.NameCountTuple
import com.reelwrapped.app.data.local.OverlayTheme
import com.reelwrapped.app.data.local.RecognizedReelDao
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.ReelAppearanceDao
import com.reelwrapped.app.data.local.ReelAppearanceEntity
import com.reelwrapped.app.data.local.TrackingSessionDao
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.TrackingCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AnalyticsScope {
    data object AllAccounts : AnalyticsScope()
    data object UnassignedOnly : AnalyticsScope()
    data class Profile(val profileId: String) : AnalyticsScope()
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val coordinator: TrackingCoordinator,
    private val reelDao: RecognizedReelDao,
    appearanceDao: ReelAppearanceDao,
    sessionDao: TrackingSessionDao,
    private val dailyStatDao: DailyStatDao,
    logDao: AccessibilityLogDao
) : ViewModel() {

    val liveStatus: StateFlow<LiveTrackingStatus> = coordinator.liveStatus

    private val _analyticsScope = MutableStateFlow<AnalyticsScope>(AnalyticsScope.AllAccounts)
    val analyticsScope: StateFlow<AnalyticsScope> = _analyticsScope.asStateFlow()

    private val _wrappedPeriod = MutableStateFlow(WrappedPeriod.MONTHLY)
    val wrappedPeriod: StateFlow<WrappedPeriod> = _wrappedPeriod.asStateFlow()

    private val _importPreview = MutableStateFlow<ImportPreviewSummary?>(null)
    val importPreview: StateFlow<ImportPreviewSummary?> = _importPreview.asStateFlow()

    private val _importStatusMessage = MutableStateFlow<String?>(null)
    val importStatusMessage: StateFlow<String?> = _importStatusMessage.asStateFlow()

    private val allReelsFlow = reelDao.observeAllReels()
    val allAppearances: StateFlow<List<ReelAppearanceEntity>> = appearanceDao.observeAllAppearances()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val allSessionsFlow = sessionDao.observeAllSessions()
    private val allDailyStatsFlow = dailyStatDao.observeRecentDays()
    private val activeProfileIdFlow = liveStatus.map { it.attribution.activeProfileId }.distinctUntilChanged()

    val activeProfileDailyStats: StateFlow<List<DailyStatEntity>> = allDailyStatsFlow.map { list ->
        list.groupBy { it.dateIso }
            .map { (dateIso, rows) ->
                DailyStatEntity(
                    scopeKey = "COMBINED|$dateIso",
                    profileId = null,
                    dateIso = dateIso,
                    totalTransitions = rows.sumOf { it.totalTransitions },
                    recognizedVideos = rows.sumOf { it.recognizedVideos },
                    repeatedAppearances = rows.sumOf { it.repeatedAppearances },
                    totalDurationMs = rows.sumOf { it.totalDurationMs },
                    trackingGapsCount = rows.sumOf { it.trackingGapsCount },
                    dataQualityFlag = if (rows.any { it.dataQualityFlag == "LEGACY_HISTORICAL" }) "LEGACY_HISTORICAL" else rows.first().dataQualityFlag
                )
            }
            .sortedByDescending { it.dateIso }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeProfileSessions: StateFlow<List<TrackingSessionEntity>> = allSessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeProfileRecap: StateFlow<WrappedRecapSummary> = combine(
        allReelsFlow,
        activeProfileSessions,
        activeProfileDailyStats
    ) { reels, sess, days ->
        WrappedAnalyticsEngine.buildRecap(reels, sess, days, accountLabel = "Combined WrappiZ Activity")
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WrappedAnalyticsEngine.buildRecap(emptyList(), emptyList(), emptyList())
    )

    val recentReels: StateFlow<List<RecognizedReelEntity>> = combine(allReelsFlow, _analyticsScope) { list, scope ->
        filterReelsByScope(list, scope)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<TrackingSessionEntity>> = combine(allSessionsFlow, _analyticsScope) { list, scope ->
        when (scope) {
            is AnalyticsScope.AllAccounts -> list
            is AnalyticsScope.UnassignedOnly -> list.filter { it.profileId == null }
            is AnalyticsScope.Profile -> list.filter { it.profileId == scope.profileId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSessions: StateFlow<List<TrackingSessionEntity>> = allSessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyStats: StateFlow<List<DailyStatEntity>> = combine(allDailyStatsFlow, _analyticsScope) { list, scope ->
        when (scope) {
            is AnalyticsScope.AllAccounts -> list
                .groupBy { it.dateIso }
                .map { (dateIso, rows) ->
                    DailyStatEntity(
                        scopeKey = "ALL|$dateIso",
                        profileId = null,
                        dateIso = dateIso,
                        totalTransitions = rows.sumOf { it.totalTransitions },
                        recognizedVideos = rows.sumOf { it.recognizedVideos },
                        repeatedAppearances = rows.sumOf { it.repeatedAppearances },
                        totalDurationMs = rows.sumOf { it.totalDurationMs },
                        trackingGapsCount = rows.sumOf { it.trackingGapsCount },
                        dataQualityFlag = if (rows.any { it.dataQualityFlag == "LEGACY_HISTORICAL" }) "LEGACY_HISTORICAL" else rows.first().dataQualityFlag
                    )
                }
                .sortedByDescending { it.dateIso }
            is AnalyticsScope.UnassignedOnly -> list.filter { it.profileId == null }
            is AnalyticsScope.Profile -> list.filter { it.profileId == scope.profileId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topCreators: StateFlow<List<NameCountTuple>> = recentReels.combine(_analyticsScope) { reels, _ ->
        reels.filter { !it.creatorUsername.isNullOrBlank() }
            .groupBy { it.creatorUsername!! }
            .map { (name, items) ->
                NameCountTuple(name, items.sumOf { it.appearanceCount }, items.sumOf { it.totalVisibleDurationMs })
            }
            .sortedByDescending { it.count }
            .take(10)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topAudio: StateFlow<List<NameCountTuple>> = recentReels.combine(_analyticsScope) { reels, _ ->
        reels.filter { !it.audioLabel.isNullOrBlank() }
            .groupBy { it.audioLabel!! }
            .map { (name, items) ->
                NameCountTuple(name, items.sumOf { it.appearanceCount }, items.sumOf { it.totalVisibleDurationMs })
            }
            .sortedByDescending { it.count }
            .take(10)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topGenres: StateFlow<List<NameCountTuple>> = recentReels.combine(_analyticsScope) { reels, _ ->
        reels.groupBy { it.primaryGenre }
            .map { (name, items) ->
                NameCountTuple(name, items.sumOf { it.appearanceCount }, items.sumOf { it.totalVisibleDurationMs })
            }
            .sortedByDescending { it.count }
            .take(10)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accessibilityLogs: StateFlow<List<AccessibilityLogEntity>> = logDao.observeLatestLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val wrappedRecap: StateFlow<WrappedRecapSummary> = combine(
        recentReels,
        sessions,
        dailyStats,
        _wrappedPeriod,
        combine(liveStatus, _analyticsScope) { s, scope -> s.profiles to scope }
    ) { reels, sess, days, period, (profiles, scope) ->
        val (fReels, fSess, fDays) = WrappedAnalyticsEngine.filterByPeriod(reels, sess, days, period)
        val label = when (scope) {
            is AnalyticsScope.AllAccounts -> "All Accounts"
            is AnalyticsScope.UnassignedOnly -> "Unassigned Activity"
            is AnalyticsScope.Profile -> profiles.firstOrNull { it.id == scope.profileId }?.let { "@${it.username}" } ?: "Profile"
        }
        WrappedAnalyticsEngine.buildRecap(fReels, fSess, fDays, accountLabel = label)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WrappedAnalyticsEngine.buildRecap(emptyList(), emptyList(), emptyList())
    )

    private fun filterReelsByScope(list: List<RecognizedReelEntity>, scope: AnalyticsScope): List<RecognizedReelEntity> {
        return when (scope) {
            is AnalyticsScope.AllAccounts -> list
            is AnalyticsScope.UnassignedOnly -> list.filter { it.profileId == null }
            is AnalyticsScope.Profile -> list.filter { it.profileId == scope.profileId }
        }
    }

    fun currentScopeLabel(@Suppress("UNUSED_PARAMETER") profiles: List<InstagramProfileEntity>): String = "Combined Activity"

    fun setAnalyticsScope(scope: AnalyticsScope) { _analyticsScope.value = scope }
    fun setWrappedPeriod(period: WrappedPeriod) { _wrappedPeriod.value = period }

    fun refreshSystemStatus() = coordinator.refreshSystemStatus()
    fun startTracking() = coordinator.startTracking()
    fun stopTracking() = coordinator.stopTracking()
    fun togglePause() = coordinator.togglePause()
    fun setCounterMode(mode: CounterMode) = coordinator.setCounterMode(mode)
    fun setFloatingCounterEnabled(enabled: Boolean) = coordinator.setFloatingCounterEnabled(enabled)
    fun setCounterSize(size: CounterSize) = coordinator.setCounterSize(size)
    fun setPillOpacity(percent: Int) = coordinator.setPillOpacity(percent)
    fun setOverlayTheme(theme: OverlayTheme) = coordinator.setOverlayTheme(theme)
    fun setAppTheme(themeId: String) = coordinator.setAppTheme(themeId)
    fun setThemeVariant(variant: String) = coordinator.setThemeVariant(variant)
    fun setDecorativeAnimationsEnabled(enabled: Boolean) = coordinator.setDecorativeAnimationsEnabled(enabled)
    fun setScrollIslandInheritTheme(inherit: Boolean) = coordinator.setScrollIslandInheritTheme(inherit)
    fun setScrollIslandCustomTheme(themeId: String) = coordinator.setScrollIslandCustomTheme(themeId)
    fun setWrappedExportInheritTheme(inherit: Boolean) = coordinator.setWrappedExportInheritTheme(inherit)
    fun setWrappedExportTheme(themeId: String) = coordinator.setWrappedExportTheme(themeId)
    fun setThemeOnboardingCompleted(completed: Boolean) = coordinator.setThemeOnboardingCompleted(completed)
    fun setHasSeenScrollverseIntro(seen: Boolean) = coordinator.setHasSeenScrollverseIntro(seen)
    fun setUserDisplayName(name: String) = coordinator.setUserDisplayName(name)
    fun restoreAppearanceDefaults() = coordinator.restoreAppearanceDefaults()
    fun setMilestonesEnabled(enabled: Boolean) = coordinator.setMilestonesEnabled(enabled)
    fun setOverlayHapticsEnabled(enabled: Boolean) = coordinator.setOverlayHapticsEnabled(enabled)
    fun toggleTestOverlay() = coordinator.toggleTestOverlay()
    fun setUiInspectorEnabled(enabled: Boolean) = coordinator.setUiInspectorEnabled(enabled)
    fun recordConsent(type: String, granted: Boolean) = coordinator.recordConsent(type, granted)
    fun clearLocalData() = coordinator.clearAllLocalData()

    fun selectTrackingProfile(profileId: String?) = coordinator.selectTrackingProfile(profileId)
    fun signOutGoogleSession() = coordinator.signOutGoogleSession()
    fun startGoogleOAuthInBrowser(context: Context) = coordinator.startGoogleOAuthInBrowser(context)
    fun startMetaUnifiedLoginInBrowser(context: Context) = coordinator.startMetaUnifiedLoginInBrowser(context)
    fun handleIncomingOAuthUri(uri: Uri) = coordinator.handleIncomingOAuthUri(uri)
    fun disconnectMetaProfile(profileId: String) = coordinator.disconnectMetaProfile(profileId)
    fun beginDetectMyAccountInInstagram() = coordinator.beginDetectMyAccountInInstagram()
    fun confirmDetectedAccountAsMine(
        candidate: com.reelwrapped.app.tracking.PendingAccountCandidate,
        customLabel: String,
        avatarColourHex: String,
        makePreferred: Boolean
    ) = coordinator.confirmDetectedAccountAsMine(candidate, customLabel, avatarColourHex, makePreferred)
    fun rejectDetectedAccountAsNotMine() = coordinator.rejectDetectedAccountAsNotMine()
    fun declineTrackingForDetectedAccount(username: String) = coordinator.declineTrackingForDetectedAccount(username)
    fun clearVerificationNotice() = coordinator.clearVerificationNotice()
    fun createAndLinkProfile(username: String, displayName: String, avatarColourHex: String, makePreferred: Boolean) =
        coordinator.createAndLinkProfile(username, displayName, avatarColourHex, makePreferred, selectForTracking = true)
    fun updateProfile(id: String, username: String, displayName: String, avatarColourHex: String, makePreferred: Boolean) =
        coordinator.updateProfile(id, username, displayName, avatarColourHex, makePreferred)
    fun removeProfile(id: String, deleteData: Boolean) = coordinator.removeProfile(id, deleteData)
    fun deleteProfileDataOnly(profileId: String) = coordinator.deleteProfileDataOnly(profileId)
    fun assignSessionToProfile(session: TrackingSessionEntity, targetProfileId: String?) =
        coordinator.assignSessionToProfile(session, targetProfileId)
    fun setProfileOnboardingCompleted(completed: Boolean) = coordinator.setProfileOnboardingCompleted(completed)
    fun setLocalOnlyMode(localOnly: Boolean) = coordinator.setLocalOnlyMode(localOnly)
    fun setExcludeUsernamesOnShare(exclude: Boolean) = coordinator.setExcludeUsernamesOnShare(exclude)
    fun deleteImportedData() = coordinator.deleteImportedData()
    fun correctReelCategory(reelId: Long, category: com.reelwrapped.app.domain.model.GenreCategory) =
        coordinator.correctReelCategory(reelId, category)

    fun inspectImportUri(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _importPreview.value = InstagramExportImporter.inspectExportUri(context, uri)
                _importStatusMessage.value = null
            } catch (t: Throwable) {
                _importPreview.value = null
                _importStatusMessage.value = "Import rejected: ${t.message}"
            }
        }
    }

    fun confirmImport(targetProfileId: String?) {
        val preview = _importPreview.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val inserted = InstagramExportImporter.commitImport(preview, targetProfileId, reelDao, dailyStatDao)
            _importPreview.value = null
            _importStatusMessage.value = "Imported $inserted unique records (tagged IMPORTED_HISTORY)."
        }
    }

    fun dismissImportPreview() {
        _importPreview.value = null
    }
}
