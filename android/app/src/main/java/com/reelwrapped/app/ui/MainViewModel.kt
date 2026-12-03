package com.reelwrapped.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reelwrapped.app.analytics.WrappedAnalyticsEngine
import com.reelwrapped.app.analytics.WrappedRecapSummary
import com.reelwrapped.app.data.local.AccessibilityLogDao
import com.reelwrapped.app.data.local.AccessibilityLogEntity
import com.reelwrapped.app.data.local.CounterSize
import com.reelwrapped.app.data.local.DailyStatDao
import com.reelwrapped.app.data.local.DailyStatEntity
import com.reelwrapped.app.data.local.NameCountTuple
import com.reelwrapped.app.data.local.OverlayTheme
import com.reelwrapped.app.data.local.RecognizedReelDao
import com.reelwrapped.app.data.local.RecognizedReelEntity
import com.reelwrapped.app.data.local.TrackingSessionDao
import com.reelwrapped.app.data.local.TrackingSessionEntity
import com.reelwrapped.app.domain.model.CounterMode
import com.reelwrapped.app.tracking.LiveTrackingStatus
import com.reelwrapped.app.tracking.TrackingCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val coordinator: TrackingCoordinator,
    reelDao: RecognizedReelDao,
    sessionDao: TrackingSessionDao,
    dailyStatDao: DailyStatDao,
    logDao: AccessibilityLogDao
) : ViewModel() {

    val liveStatus: StateFlow<LiveTrackingStatus> = coordinator.liveStatus

    val recentReels: StateFlow<List<RecognizedReelEntity>> = reelDao.observeRecentReels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<TrackingSessionEntity>> = sessionDao.observeRecentSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyStats: StateFlow<List<DailyStatEntity>> = dailyStatDao.observeRecentDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topCreators: StateFlow<List<NameCountTuple>> = reelDao.observeTopCreators()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topAudio: StateFlow<List<NameCountTuple>> = reelDao.observeTopAudio()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val topGenres: StateFlow<List<NameCountTuple>> = reelDao.observeTopGenres()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accessibilityLogs: StateFlow<List<AccessibilityLogEntity>> = logDao.observeLatestLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val wrappedRecap: StateFlow<WrappedRecapSummary> = combine(
        reelDao.observeRecentReels(),
        sessionDao.observeRecentSessions(),
        dailyStatDao.observeRecentDays()
    ) { reels, sessions, days ->
        WrappedAnalyticsEngine.buildRecap(reels, sessions, days)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        WrappedAnalyticsEngine.buildRecap(emptyList(), emptyList(), emptyList())
    )

    fun refreshSystemStatus() = coordinator.refreshSystemStatus()
    fun startTracking() = coordinator.startTracking()
    fun stopTracking() = coordinator.stopTracking()
    fun togglePause() = coordinator.togglePause()
    fun setCounterMode(mode: CounterMode) = coordinator.setCounterMode(mode)
    fun setCounterSize(size: CounterSize) = coordinator.setCounterSize(size)
    fun setPillOpacity(percent: Int) = coordinator.setPillOpacity(percent)
    fun setOverlayTheme(theme: OverlayTheme) = coordinator.setOverlayTheme(theme)
    fun setMilestonesEnabled(enabled: Boolean) = coordinator.setMilestonesEnabled(enabled)
    fun setOverlayHapticsEnabled(enabled: Boolean) = coordinator.setOverlayHapticsEnabled(enabled)
    fun toggleTestOverlay() = coordinator.toggleTestOverlay()
    fun setUiInspectorEnabled(enabled: Boolean) = coordinator.setUiInspectorEnabled(enabled)
    fun recordConsent(type: String, granted: Boolean) = coordinator.recordConsent(type, granted)
    fun clearLocalData() = coordinator.clearAllLocalData()
}
