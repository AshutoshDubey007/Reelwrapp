# Reel Tracking Pipeline & Accuracy Architecture — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified across ReelsAccessibilityService, ReelsEventThrottle, ReelsStateMachine, TrackingCoordinator, SponsoredContentDetector, MetadataExtractor`)

---

## 1. End-to-End Tracking Pipeline

```text
com.instagram.android AccessibilityEvent (State / Content / Scroll)
  └─> [1] ReelsAccessibilityService.onAccessibilityEvent()
        ├─ Package != com.instagram.android -> Return; 0ms detach Scroll Island
        ├─ ReelsEventThrottle.shouldSkipHotEvent() -> Drop <260ms same-index ViewPager flings & <85ms/180ms content bursts BEFORE Binder IPC
        └─ rootInActiveWindow -> toSnapshot(maxDepth=14..30, maxNodes=110..420, reverse child walk)
  └─> [2] TrackingCoordinator.onAccessibilitySignal()
        └─ Bounded Channel<AccessibilitySignal>(capacity=512, DROP_OLDEST on overflow) -> Single-writer coordinatorMutex loop
  └─> [3] ReelsStateMachine.onSignal()
        ├─ classifyScreen() -> DM/Conv (immediate stop), Account Switcher, Share Sheet, Comments (sticky interruption), Profile, Home Feed, Search/Explore, Stories, REELS, UNKNOWN (5s hysteresis)
        ├─ Content evaluation -> SponsoredContentDetector.classify()
        └─ Transition decision -> Initial entry / pagerIndexChanged / immediateRecycledSwipe / pendingAnchorAt (with isRedundantFlingIndexEcho & isStaleOutgoingEcho + settle cooldown guards)
  └─> [4] TrackingCoordinator.processSignalSequentially() (when isNewReelTransition == true)
        ├─ Close monotonic dwell interval (SystemClock.elapsedRealtime) & finalize prior generation into Room
        ├─ Build outgoing PoisonSignature -> advance activeTransitionGenerationId -> reset transient state -> new appearanceUuid
        ├─ Room database.withTransaction -> insert ReelAppearanceEntity + increment DailyStatEntity
        ├─ If SPONSORED_AD -> increment todaySponsoredCount only (todayReelsCount += 0)
        ├─ Wait/capture settled metadata intra-generation (sanitizeIncomingMetadataForGeneration strips poison residue)
        └─ Enqueue bounded classificationChannel(capacity=16, DROP_OLDEST) -> GenreClassifier -> Room updateClassification(expectedGenerationId)
  └─> [5] Downstream Projections
        ├─ ScrollIslandController (diffed UI render if overlay enabled & in Reels)
        ├─ FloatingCounterService notification
        ├─ WidgetRefreshCoordinator.scheduleRefresh(coalesceMs=2000) -> 10 AppWidgets
        ├─ WrappedAnalyticsEngine / FullScreenWrappedPlayer (reads authoritative Room tables)
        └─ CloudSyncWorker (periodic/session-end WorkManager sync when Google-signed-in)
```

---

## 2. Critical Counting Mechanisms & Edge-Case Handling (**Verified**)

| Scenario | Implementation Mechanism | Verified Behavior |
|---|---|---|
| **First Reel Detection** | `enteringReelsFromOutside` in `ReelsStateMachine.handleReelsScreen()` (`lines 490-548`) | Increments `+1` on confirmed entry into Reels surface; if returning `<120s` with matching `identityKey`, suppresses false re-count (`"Returned to same Reel"`). |
| **Normal & Rapid Scrolling** | `pagerIndexChanged` (`toIndex != lastPagerIndex`, `elapsed >= rapidMinMs = 220ms`) & `immediateRecycledSwipe` + `pendingScrollAtMs` fallback (`<= 2,500ms`) | Counts every individual swipe cleanly down to `220ms` interval (`rapidScrollStress20to250Reconciles` verified 20/50/100/250 reels 1:1). |
| **Fling-Settle `+2` Bug Fix (`1.9.2`)** | `isStaleOutgoingEcho` (`lines 807-819`), `!currentReelNeedsIdentityCapture && elapsed >= rapidMinMs` (`line 771`), `isRedundantFlingIndexEcho` (`lines 703-727`) | Prevents ViewPager2 deceleration events (`from=N, to=N`) and delayed index catch-ups (`0->1` after metadata already promoted) from double-counting single swipes (`+2` -> strictly `+1`). Verified in `TrackingIntegrityAndClassificationTest`. |
| **Partial / Cancelled Swipes** | `sameStartAndEndIndex` (`fromIndex == toIndex`) with unchanged `identityKey` | Records `pendingScrollAtMs`, awaits metadata change; if metadata stays identical -> **+0**. |
| **Comment Section Interactions** | `classifyScreen` Step 3 (`commentResourceIdIndicators`, `commentSheetIndicators`, sticky `COMMENTS_OPEN` scroll lock, editable composer exclusion) + `snapshotInterruptionContext()` | Suspends monotonic timer (`REELS_INTERRUPTED`), ignores comment scrolling/typing/replies/sorting/dismissal, restores `savedPreInterruptionAppearanceId` -> **+0**. |
| **Share Sheet & Captions** | Share indicators (`direct_share_sheet`, `copy link`) -> `REELS_INTERRUPTED`; `clips_caption_component` in `isExcludedScrollContainer` | **+0** on share sheet open/close or caption scroll/expand. |
| **Advertisement Exclusion & Late Reconciliation** | `SponsoredContentDetector` (`clips_ad_*`, `Sponsored` exact/badge `<=42` chars, excludes captions/paid partnerships) + `TrackingCoordinator` delayed badge upgrade (`lines 1850-1912`) | Immediate ad -> `sponsoredCount += 1`, organic `+0`. Delayed `"Sponsored"` badge renders `300ms` later -> atomically decrements `authoritativeTodayCount` (`2 -> 1`), marks `ReelAppearanceEntity` & `RecognizedReelEntity` as `SPONSORED_AD`. Idempotent on repeated updates. |
| **Home Feed, Explore, Profile & DM Links** | Reverse Z-order `toSnapshot()` finds foreground `clips_viewer` overlay even when background `feed_tab`/`row_feed_*` are mounted; `sameOrExpandedReel` dedups inline->fullscreen expansion | Home-opened Reels count `+1`, inline->fullscreen expansion deduplicates (`+0`), ordinary feed photo/carousel posts stay `INSTAGRAM_HOME_FEED` (`+0`). |
| **Session & Duration Estimation** | `TrackingSessionEntity` opened on Reels entry, closed on leaving IG (`OUTSIDE_INSTAGRAM`), screen lock (`ACTION_SCREEN_OFF`), Pause, or `disableSelf()`. Dwell tracks active `SystemClock.elapsedRealtime()` only. | Excludes comment/share/keyboard/background wall time; guards backward NTP clock changes; preserves legitimate `<1s` quick swipes cleanly. |
| **Metadata Generation Isolation** | `PoisonSignature` snapshots outgoing creator/caption/hashtags/audio on transition; `sanitizeIncomingMetadataForGeneration` strips exact stale carryover while keeping truly new data; `expectedGenerationId` guards async DB updates. | Eliminates cross-Reel metadata contamination (**Verified** in `TrackingIntegrityAndClassificationTest`). |

---

## 3. Sequence Flows (Normal, Rapid, Interrupted)

```mermaid
sequenceDiagram
    participant IG as Instagram Reels
    participant AS as ReelsAccessibilityService + Throttle
    participant SM as ReelsStateMachine
    participant TC as TrackingCoordinator + Room

    Note over IG,TC: Normal Scroll with Delayed Metadata Bind
    IG->>AS: TYPE_VIEW_SCROLLED (0->1, outgoing Reel A)
    AS->>SM: onSignal (unthrottled new index=1)
    SM-->>TC: isNewReelTransition=true (needsIdentity=true)
    TC->>TC: Close Reel A dwell, Poison(A), insert Appearance(uuid, gen+1)
    IG->>AS: TYPE_VIEW_SCROLLED (1->1 fling @ +60ms)
    AS--xIG: Skipped by ReelsEventThrottle (<260ms same index)
    IG->>AS: TYPE_WINDOW_CONTENT_CHANGED (Reel B metadata @ +250ms)
    AS->>SM: onSignal
    SM-->>TC: Capture B identity (isNewReelTransition=false, +0)
    TC->>TC: Merge settled metadata B -> enqueue classificationChannel

    Note over IG,TC: Comment & Sponsored Interruption
    IG->>AS: WINDOW_STATE_CHANGED (comments_sheet)
    AS->>SM: classifyScreen -> INSTAGRAM_COMMENTS
    SM-->>TC: State=REELS_INTERRUPTED (pauseMonotonicInterval, save context)
    IG->>AS: TYPE_VIEW_SCROLLED (comment_list 0..20)
    SM-->>TC: Sticky COMMENTS_OPEN -> +0 (zero metadata read)
    IG->>AS: WINDOW_STATE_CHANGED (back to Reel B)
    SM-->>TC: Restore saved context -> +0, resumeMonotonicInterval
```

---

## 4. Queue Congestion & Freeze Risk Analysis (**Verified**)

1. **Before `1.9.2` Fix (Real Freeze Root Cause Found & Fixed)**: Unthrottled `TYPE_VIEW_SCROLLED` + `TYPE_WINDOW_CONTENT_CHANGED` events ran `rootInActiveWindow` + up to `420` synchronous `AccessibilityNodeInfo` Binder IPC calls per animation tick (blocking Instagram's own UI thread) while `ScrollIslandController` re-allocated `GradientDrawable`s on every raw event tick.
2. **Remaining Bounded Risk Points (`Verified`)**:
   - `signalChannel` (`Channel(512, DROP_OLDEST)`) never blocks the Accessibility main thread **except** at `TrackingCoordinator.kt:1530` when `!trySend.isSuccess` and `eventType != CONTENT_CHANGED`: it launches `scope.launch { signalChannel.send(signal) }`, preserving important scroll/state transitions cleanly.
   - `TrackingCoordinator` executes multiple sequential Room `database.withTransaction` calls inside `coordinatorMutex.withLock`. Heavy rapid 250-Reel bursts take ~`9.3s` in Robolectric SQLite tests (`TrackingIntegrityAndClassificationTest.rapidScrollStress20to250Reconciles`), which stays asynchronous off Android's UI/Accessibility main thread, **though** extreme sustained bursts (`>512` transitions queued faster than SQLite commits) could trigger `DROP_OLDEST` backpressure on `signalChannel`.
