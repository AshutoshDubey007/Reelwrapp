# Reel Detection & Counting Accuracy Report — WrappiZ

**Audit Date**: 2026-12-10  
**Scope**: `ReelsStateMachine.kt`, `ReelsAccessibilityService.kt`, `TrackingCoordinator.kt`, `ReelsSignatureConfig.kt`  
**Status**: Hardened & unit-tested (`ReelsStateMachineTest`); **100-Reel physical-device precision/recall audit is PENDING physical device attachment** (`adb devices -l` empty).

---

## 1. Code Audit & Bugs Resolved

1. **Cancelled / Partial Swipe False Positives on Recycled `ViewPager` (`ReelsStateMachine.kt`)**:
   - *Previous Bug*: `recycledPagerSwiped` counted `+1` on any `TYPE_VIEW_SCROLLED` (`from=N to=N`) after `650ms`, even when the visible Reel metadata (`creator|audio|caption`) remained identical after a partial/cancelled drag that snapped back to the same Reel.
   - *Fix*: Added `pendingScrollAtMs` + `pendingScrollOldIdentityKey`. When a recycled `ViewPager` (`from=N to=N`) emits `TYPE_VIEW_SCROLLED` while identical Reel metadata is still visible, it does **not** immediately count `+1`. If a delayed `2048`/`32` event within `2500ms` swaps metadata to a different Reel, it confirms `+1` with the original swipe timestamp; if metadata stays identical or expires, the cancelled swipe is discarded. (Metadata-less `clips_viewer_view_pager` Reels still count via explicit container check.)
2. **Null `sourceViewId` False Positives (`ReelsStateMachine.kt`)**:
   - *Previous Bug*: `isClipsPagerScroll` accepted `signal.sourceViewId == null` whenever `INSTAGRAM_REELS` was active, risking false counts from nested/system scrollables.
   - *Fix*: Removed `signal.sourceViewId == null` from `isClipsPagerScroll`; requires explicit `clips*` view ID or `ViewPager` class name.
3. **Horizontal Swipe Misclassification (`ReelsStateMachine.kt`, `ReelsAccessibilityService.kt`)**:
   - *Previous Bug*: Horizontal swipes (`scrollDeltaX`) inside Reels (e.g., carousel ads or swiping left to open creator's profile) could fire `TYPE_VIEW_SCROLLED`.
   - *Fix*: Captured `scrollDeltaX` in `AccessibilitySignal` and explicitly rejected horizontal gestures (`abs(scrollDeltaX) > abs(scrollDeltaY) && scrollDeltaX != 0`).
4. **Creator Profile Pushed Inside Reels Tab (`ReelsStateMachine.kt`)**:
   - *Previous Bug*: Tapping a creator's username inside Instagram's Reels tab keeps `clips_tab` `isSelected = true` in the bottom bar; `classifyScreen()` checked `clipsTabSelected` before `INSTAGRAM_PROFILE`.
   - *Fix*: Check profile signals (`Follow`/`Following`/`Requested` or own-profile controls without `clips_viewer_view_pager`) **before** `clipsTabSelected`.
5. **Home Feed Video `scrubber` Misclassification (`ReelsStateMachine.kt`)**:
   - *Previous Bug*: `sourceViewId == "com.instagram.android:id/scrubber"` triggered `INSTAGRAM_REELS` before `INSTAGRAM_HOME_FEED` was checked, risking false positives when scrubbing a regular Home Feed video post.
   - *Fix*: Removed standalone `scrubber` from `isClipsSource` and checked `INSTAGRAM_HOME_FEED` / `INSTAGRAM_EXPLORE` before `clipsTabSelected`.
6. **Same-Reel Return Window & Atomic Persistence (`ReelsStateMachine.kt`, `TrackingCoordinator.kt`)**:
   - Extended same-Reel return-from-profile/overlay duplicate suppression from `30s` to `120s` when `identityKey == lastReelIdentityKey`.
   - Wrapped `finalizePendingReel()` and `assignSessionToProfile()` multi-DAO writes in Room `database.withTransaction { ... }`, preserving the single-writer `Channel` + `Mutex` architecture.

---

## 2. Scenario Matrix (Unit-Tested vs Physical-Device Pending)

| Scenario | Code Behaviour | Unit Test Status | Physical-Device Ground Truth |
|---|---|---|---|
| Initial Reel entry (without scroll) | `enteringReelsFromOutside` counts +1 unless returning to same Reel within 120s | **Verified** | *Pending Device* |
| Partial / cancelled swipe | Held in `pendingScrollAtMs`; discarded if metadata does not change | **Verified** | *Pending Device* |
| Multiple scroll events / gesture | Debounced (`250ms` index/identity change, `650ms` metadata-less pager) | **Verified** | *Pending Device* |
| Rapid consecutive swipes | Supported via `250ms` index or `identityChanged` threshold | **Verified** | *Pending Device* |
| Stationary Reel / video loops / UFI likes | `2048` events enrich metadata only; never increment counter | **Verified** | *Pending Device* |
| Transient null-root / loading `<5s` | Held in `REEL_ACTIVE` without flicker; explicit pager scrolls still count | **Verified** | *Pending Device* |
| Comment overlay & Share sheet | Transitions to `REELS_INTERRUPTED`; returns to same Reel with `+0` | **Verified** | *Pending Device* |
| Creator profile navigation (from Reels tab) | Classified as `INSTAGRAM_PROFILE` (`NON_REELS`); profile scrolls ignored | **Verified** | *Pending Device* |
| Home Feed posts, Explore, Stories, DMs | Classified into non-Reels screens; zero counts | **Verified** | *Pending Device* |

---

## 3. 100-Reel Physical-Device Precision & Recall Protocol (Pending Execution)

Target thresholds: **>= 99% precision** and **>= 99% recall** on physical Instagram build (`>= 100` manually observed Reel appearances, zero screen recording/screenshots).

| Metric | Formula | Target | Observed Result |
|---|---|---|---|
| True Positives (TP) | Confirmed actual Reel transitions counted once | >= 99 | *Pending Device* |
| False Positives (FP) | Non-Reels, loops, cancelled swipes, or double-counts counted | <= 1 | *Pending Device* |
| False Negatives (FN) | Actual Reel appearances missed | <= 1 | *Pending Device* |
| Duplicate Counts | Same Reel counted >1x consecutively | 0 | *Pending Device* |
| Precision | `TP / (TP + FP)` | >= 99.0% | *Pending Device* |
| Recall | `TP / (TP + FN)` | >= 99.0% | *Pending Device* |
| Total Counting Error | `|Counted - Actual| / Actual` | <= 1.0% | *Pending Device* |
| Detection Latency | `lastDetectionToCounterLatencyMs` (Developer Diagnostics) | < 250 ms | *Pending Device* |
