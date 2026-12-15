# Rapid-Scroll Stress Test & Performance Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Queue congestion elimination, ViewPager bounce suppression, main-thread offloading, bounded backpressure, and `20` / `50` / `100` / `250` consecutive transition stress verification.

---

## 1. Root Causes of Rapid-Scroll Freezes & Event Drops

1. **`Channel.UNLIMITED` Unbounded Metadata Queue (`TrackingCoordinator.kt`)**: Continuous `TYPE_WINDOW_CONTENT_CHANGED` (`2048`) bursts queued arbitrarily deep `AccessibilityNodeSnapshot` trees during fast scrolling.
2. **Deep Accessibility Tree Traversals During Content Bursts (`ReelsAccessibilityService.kt`)**: Repeatedly cloning full Accessibility hierarchies on every `2048` pulse slowed main accessibility callback turnaround.
3. **Equal-Timestamp Drop (`TrackingCoordinator.kt:1610`)**: `activeReelStartedAtMs < signal.timestampMs` skipped `finalizePendingReel` when batched transitions shared a millisecond, losing DB records while still incrementing counters.
4. **Uncoupled Blocking Risk**: Classification, widget refresh scheduling, and cloud sync needed strict separation from the core transition critical path.

---

## 2. Implemented Performance & Backpressure Hardening

- **Bounded Ordered Queue + Observable Backpressure (`TrackingCoordinator.kt`)**: Replaced `Channel.UNLIMITED` with bounded `Channel<AccessibilitySignal>(capacity = 512)`. Saturated excess `EVENT_WINDOW_CONTENT_CHANGED` frames drop cleanly with observable telemetry (`droppedMetadataEventsCount`) instead of blocking the AccessibilityService main thread, while critical `VIEW_SCROLLED` / `WINDOW_STATE_CHANGED` transitions are preserved.
- **Fast-Path Snapshot Capping (`ReelsAccessibilityService.kt`)**: Lowered fast-path burst snapshot caps during active `REEL_ACTIVE` content bursts to `maxDepth = 14`, `maxNodes = 140`, with `280 ms` post-scroll metadata grace and `75 ms` burst throttling.
- **Zero-Wait Counting Path**: Confirmed Reel appearance creation & daily stat updates run directly inside serialized `coordinatorMutex` without awaiting async `GenreClassifier` refinement (`classificationChannel`), `WidgetRefreshCoordinator` (`2s` coalesced), or `CloudSyncWorker`.
- **Same-Millisecond Finalization Safety**: Removed `<`-only timestamp skip so rapid consecutive transitions always finalize outgoing generations reliably.

---

## 3. Stress Test Results (`TrackingIntegrityAndClassificationTest.rapidScrollStress20to250Reconciles`)

| Stress Run | Consecutive Valid Swipes | Injected Bounce Bypasses (`from==to`) | `A -> B -> A` Repeats Preserved | Recorded DB `reel_appearances` | Recorded `daily_stats` | JSON Export `confirmedOrganicAppearances` | Lost / Duplicate Records |
|---|---|---|---|---|---|---|---|
| **20 Transitions** | 20 (`320ms` cadence) | 2 | Included (`idx 2`) | **20** | **20** | **20** | **0 / 0** |
| **50 Transitions** | 50 (`320ms` cadence) | 7 | Included (`idx 2`) | **50** | **50** | **50** | **0 / 0** |
| **100 Transitions** | 100 (`320ms` cadence) | 14 | Included (`idx 2`) | **100** | **100** | **100** | **0 / 0** |
| **250 Transitions** | 250 (`320ms` cadence) | 35 | Included (`idx 2`) | **250** | **250** | **250** | **0 / 0** |

- **Known Platform Constraint**: On physical hardware, if Instagram flicks through `>=2` Reels inside a single inertial fling without emitting distinct `toIndex` updates OR intermediate `AccessibilityNodeInfo` settle frames before the next fling, Android Accessibility APIs do not expose intermediate video metadata; WrappiZ reports those transitions conservatively rather than fabricating missing Reel counts.
- **Pending Hardware**: Live phone rapid-fling stress test (`>=100` consecutive swipes on Instagram `com.instagram.android`, `adb devices -l` empty).
