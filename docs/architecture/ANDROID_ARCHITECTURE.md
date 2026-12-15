# Android Application Architecture Audit — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified from Kotlin/XML/Gradle source`)

---

## 1. Architectural Pattern & DI Graph

WrappiZ implements a **Single-Activity Jetpack Compose + MVVM + Singleton Coordinator** architecture wired with **Dagger Hilt (`2.56.1`)**:

```mermaid
flowchart LR
    UI["MainActivity + Compose Screens"] --> VM["MainViewModel (@HiltViewModel)"]
    VM --> TC["TrackingCoordinator (@Singleton)"]
    AS["ReelsAccessibilityService (@AndroidEntryPoint)"] --> TC
    FCS["FloatingCounterService (@AndroidEntryPoint)"] --> TC
    BCR["BootCompletedReceiver (@AndroidEntryPoint)"] --> PREFS["TrackingPreferences (@Singleton)"]
    BCR --> DAOS["Room DAOs (DatabaseModule)"]
    TC --> DAOS
    TC --> PREFS
    TC --> SM["ReelsStateMachine"]
    TC --> WM["WorkManager (CloudSyncWorker)"]
    CSW["CloudSyncWorker (Non-Hilt Worker)"] -. "Opens separate RoomDatabase!" .-> SQLITE[("reelwrapped_poc.db")]
    DAOS --> SQLITE
```

### Key Layers Verified
- **DI (`DatabaseModule.kt`)**: Provides `@Singleton` `ReelWrappedDatabase.open(context, "reelwrapped_poc.db")` plus all 7 DAO bindings (`InstagramProfileDao`, `TrackingSessionDao`, `RecognizedReelDao`, `ReelAppearanceDao`, `DailyStatDao`, `ConsentRecordDao`, `AccessibilityLogDao`). `TrackingCoordinator`, `TrackingPreferences`, `MetaUnifiedLoginManager` (Kotlin `object`), and `WidgetRefreshCoordinator` (Kotlin `object`) serve as core state holders.
- **UI & Navigation (`MainActivity.kt`)**: Uses imperative state flags inside `WrappizRootApp` (`selectedTab` 0–3 across `Scaffold` `NavigationBar`, `showOnboarding`, `showAppearanceScreen`, `showThemePickerOnboarding`, `forceReplayScrollverse`, `showWidgetStudio`, `previewRequest`, `activeWrappedSnapshot`) instead of `NavHost` routes, so full-screen overlays (`CinematicIntroScreen`, `FullScreenWrappedPlayer`, `ThemePreviewScreen`) render cleanly outside `Scaffold` bottom-bar chrome.
- **Local State & Reactive Flows**:
  - `TrackingCoordinator.liveStatus` exposes `StateFlow<LiveTrackingStatus>` fed via single-writer `Channel<AccessibilitySignal>(capacity = 512, DROP_OLDEST)` serialized under `coordinatorMutex`.
  - `MainViewModel` turns Room `Flow` queries into hot Compose-scoped `StateFlow`s via `.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ...)`.
- **Media3 & Export Pipelines**: `CinematicIntroScreen` instantiates `ExoPlayer` scoped cleanly to Compose `DisposableEffect` (`exoPlayer.release()`) and pauses on `Lifecycle.Event.ON_PAUSE`/`ON_STOP`. `WrappedVideoRenderer` runs offline `MediaCodec` + `MediaMuxer` encoding off-main-thread.

---

## 2. Structural Weaknesses, Coupling & Bug Audit

| Finding | Classification | Exact Location | Technical Analysis & Impact |
|---|---|---|---|
| **1. Dual `RoomDatabase` Instances (`CloudSyncWorker` vs Hilt)** | **Verified (High)** | `CloudSyncWorker.kt:46,130` vs `DatabaseModule.kt:25-26` | `CloudSyncWorker` is a standard `CoroutineWorker` (not `@HiltWorker`) that calls `ReelWrappedDatabase.open(...)` independently and calls `db.close()` in `finally`. Creating/closing a second Room handle concurrently with `TrackingCoordinator`'s singleton DB risks SQLite lock contention or premature close under parallel sync/tracking. |
| **2. Uncancelled Service `CoroutineScope` (`FloatingCounterService`)** | **Verified (Medium)** | `FloatingCounterService.kt:44,137-144` | Declares `private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`. `onDestroy()` only calls `collectorJob?.cancel()` without `scope.cancel()`, leaving the `SupervisorJob` open across service restarts. Also recreates `NotificationChannel` on every `buildNotification()` triggered by `liveStatus` changes (including `rawEventCount` ticks!). |
| **3. Non-Hilt / Legacy Uncancelled `CoroutineScope`s** | **Verified (Medium)** | `BootCompletedReceiver.kt:35`, `WrappizWidgetProviders.kt:50` | `BootCompletedReceiver` spawns `CoroutineScope(Dispatchers.IO).launch`; `WidgetRefreshCoordinator` keeps a static process-wide `SupervisorJob` `CoroutineScope`. Safe while process lives, though less testable/cancellable than injected dispatchers. |
| **4. Ads Leaking into `MainViewModel.recentReels` / `topCreators` / `topGenres`** | **Verified (High)** | `MainViewModel.kt:72,112,150-177` | Unlike `RecognizedReelDao.observeTopCreators()`/`observeRecentReels()` (which check `WHERE contentType != 'SPONSORED_AD'`), `MainViewModel` derives `recentReels`, `topCreators`, `topAudio`, and `topGenres` directly from `observeAllReels()` **without filtering `contentType != "SPONSORED_AD"`**. `WrappedAnalyticsEngine` does filter ads internally, but `InsightsScreen` receives unfiltered `recentReels`, `topCreators`, `topAudio`, `topGenres`. |
| **5. `BootCompletedReceiver` Still Reads `prefs.activeProfileId`** | **Verified (Medium)** | `BootCompletedReceiver.kt:40-41` | Simplified tracking logs everything under `profileId = null` (`UNASSIGNED`), yet `BootCompletedReceiver` still passes `prefs.activeProfileId` into `DailyStatEntity.scopeKey`, potentially writing `trackingGapsCount` to an archived profile bucket after reboot. |
| **6. Retired Meta OAuth & Multi-Account Dead Weight** | **Verified (Low/Medium)** | `MainViewModel.kt:42-46,245-250`, `MetaUnifiedLoginManager.kt`, `AccountSwitcherBar.kt`, `LinkProfileSheet.kt`, `AccountAttribution.kt`, `ActiveInstagramAccountResolver.kt` | Dead multi-account profile switcher & Meta OAuth methods/composables remain compiled inside `app` APK despite UI retirement. |
| **7. Race-Prone `curDiag` Snapshot Read Inside `_liveStatus.update`** | **Verified (Low)** | `TrackingCoordinator.kt:2216-2233` | Captures `val curDiag = _liveStatus.value.diagnostics` outside `_liveStatus.update { latest -> ... }` and computes increments from `curDiag` instead of `latest.diagnostics`. |
| **8. Over-Coupled Monolithic Coordinator (`2,652` lines)** | **Verified (Medium)** | `TrackingCoordinator.kt` (2,652 lines) | Combines Room persistence, state machine mediation, WorkManager sync scheduling, Google/Meta OAuth URI handling, `PoisonSignature` isolation, classification queue, preference mirroring, and debug dumps in one class. |
| **9. Async Unknown Reclassification Ignores `userCorrected` & Provenance** | **Verified (Medium)** | `TrackingCoordinator.kt:361-383` | `reclassifyUnknownFromStoredMetadata()` runs on startup without checking `!reel.userCorrected` and calls `GenreClassifier.classify` instead of `classifyDetailed`, omitting `classifierVersion` & `classificationSource` updates. |
