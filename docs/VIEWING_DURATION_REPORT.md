# Viewing Duration Accuracy Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Monotonic clock active-interval timing (`SystemClock.elapsedRealtime()`), suspension across interruptions/screen locks/non-Reels, preservation of genuine sub-second swipes, and transparent labeling.

---

## 1. Root Causes Fixed

1. **Wall-Clock Dependency (`System.currentTimeMillis()`)**: Wall-clock jumps (NTP sync, manual time/timezone changes) could skew durations or trigger negative timestamp deltas inside `TrackingCoordinator` and `ReelsStateMachine`.
2. **Unpaused Interruption Time**: Previously `activeReelStartedAtMs` stayed open continuously while comment sheets, share sheets, or keyboards obscured the Reel viewer, inflating estimated exposure time with comment-reading durations.
3. **Phantom Sub-Second Bounces vs Genuine Quick Swipes**: `ReelsStateMachine`'s previous `elapsed >= 340L` scroll-delta fallback generated false sub-second bounce transitions, while same-millisecond rapid signals skipped `finalizePendingReel`.

---

## 2. Implemented Monotonic Interval Engine

- **Monotonic Source (`TrackingCoordinator.monotonicClockProvider`)**: Uses `android.os.SystemClock.elapsedRealtime()` by default (`monotonicClockProvider` exposed internally for deterministic JVM clock-jump testing).
- **Interval State Transitions (`startFreshMonotonicInterval`, `pauseMonotonicInterval`, `resumeMonotonicInterval`, `closeMonotonicInterval`)**:
  - Starts **only** when a confirmed Reel transition enters `TrackingState.REEL_ACTIVE`.
  - Pauses and accumulates elapsed `>= 0L` immediately when entering `REELS_INTERRUPTED` (comments, share sheet, IME keyboard), `INSTAGRAM_NON_REELS`, `OUTSIDE_INSTAGRAM`, `TRACKING_PAUSED`, `onScreenLocked()`, or `onServiceDisconnected()`.
  - Resumes cleanly when returning to `REEL_ACTIVE` on the same confirmed generation.
  - Persists both `visibleDurationMs` and explicit `monotonicDurationMs` on `ReelAppearanceEntity` (`MIGRATION_6_7`).
- **Backward Clock Protection in `ReelsStateMachine`**: Guards `overlayCoolMs` and `elapsed` when `signal.timestampMs` steps backward so NTP jumps cannot stall transition detection.
- **Preserves Sub-Second Genuine Swipes (`<1,000 ms`)**: Genuine quick swipes (`toIndex` or `identityKey` change) retain their true millisecond duration (e.g., `450 ms`) rather than being silently discarded, while bounce decelerations on unchanged `fromIndex == toIndex` stay `+0`.
- **Honest Labeling**: `InsightsScreen`, `WrappedStoryTimeline`, and exports strictly frame durations as **estimated Reels exposure time** rather than claiming media-player exact watch duration.

---

## 3. Verification

- **`TrackingIntegrityAndClassificationTest.monotonicDurationAndClockSafety` (`PASSED`)**:
  - Verified `4,000 ms` active + `6,000 ms` spent in Comments (excluded) + `3,000 ms` active resumed across a simulated backward wall-clock jump (`110,000 -> 90,000`) -> persisted **`7,000 ms`** (`>= 0`, zero comment inflation).
  - Verified rapid `450 ms` sub-second swipe finalized and persisted accurately (`monotonicDurationMs = 450L`).
- **Pending Hardware**: Physical stopwatch validation on Android (`adb devices -l` empty).
