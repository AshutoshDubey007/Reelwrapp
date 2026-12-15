# WrappiZ — P0 Comment Section & Temporary Interruption Fix Report

**Date**: 2026-12-11  
**Severity**: P0  
**Status**: Fixed in code & verified across automated unit/database regression suites; physical-device hardware validation pending ADB reconnection.

---

## 1. Root Cause Analysis

Auditing the full pipeline (`ReelsAccessibilityService.kt` -> `ReelsStateMachine.kt` -> `MetadataExtractor.kt` -> `TrackingCoordinator.kt` -> Room / Scroll Island) uncovered **five interacting defects** behind the reported "+1 Reel when opening/using comments" bug:

1. **Narrow Comment-Sheet Recognition (`ReelsStateMachine.classifyScreen`)**:
   - Previously checked only `(it.isEditable && txt.contains("comment"))` plus 4 static English phrases (`"add a comment"`, `"no comments yet"`, `"comments are turned off"`, `"be the first to comment"`).
   - Once the user tapped the comment box and typed characters (e.g., `"Haha nice!"`), `node.text` replaced the `"Add a comment..."` placeholder, dropping the `"comment"` substring. `classifyScreen` fell through to the underlying `clips_viewer_view_pager` (`isVisibleToUser = true` behind the half-sheet) and misclassified comments as active `INSTAGRAM_REELS`.
   - Comment headers (`"Comments"`, `"Top comments"`, `"Most recent"`), reply threads (`"View replies"`, `"Hide replies"`), localized labels, and comment sheet RecyclerViews (`comment_list`, `comments_sheet`, `row_comment`) were not recognized explicitly.
2. **Comment List & Expanded Caption Scrolls Misinterpreted as Reels Swipes (`isClipsPagerScroll`)**:
   - `ReelsStateMachine.kt` previously matched `(sourceViewId.contains("clips") && !contains("comment")) || sourceClassName?.contains("ViewPager")` — allowing caption scrolls (`clips_caption_component`) and generic `RecyclerView` scrolls during half-sheet drags or comment scrolling to enter the transition path.
3. **Unconditional `+1` on Interruption Return (`enteringReelsFromOutside`)**:
   - Returning from **`Reel -> Comments -> Profile -> Return`**, returning after >120s reading comments/profile, or returning on a frame whose caption/creator nodes had not yet settled (`identityKey == null`) caused `enteringReelsFromOutside` to fall through to `isNewReelTransition = true` (`+1`).
4. **Transient `null root` / `INSTAGRAM_UNKNOWN` Increments**:
   - Bottom-sheet open/close/keyboard animations momentarily emitted `root == null` or transient unknown windows; scrolls inside those windows were permitted to increment without interruption gating.
5. **Comment Subtree Leakage into `MetadataExtractor.kt`**:
   - Comment author `@handles` or comment text outside `"comment"` leaf IDs could alter `identityKey`, causing `returnedFromOverlay` to see a mismatched identity key and count closing comments as a new Reel.

---

## 2. Implemented Fixes

### Relevant Files Modified
- `android/app/src/main/java/com/reelwrapped/app/domain/model/RecognitionModels.kt`: Added `InterruptionType` (`NONE`, `COMMENTS_OPEN`, `SHARE_SHEET_OPEN`, `PROFILE_OPEN`, `CAPTION_EXPANDED`, `KEYBOARD_VISIBLE`, `AUDIO_PAGE_OPEN`, `SPONSORED_CONTENT`, `ACCOUNT_SWITCHER_OPEN`).
- `android/app/src/main/java/com/reelwrapped/app/tracking/ReelsSignatureConfig.kt`: Expanded `commentSheetIndicators`, `commentResourceIdIndicators`, and `audioPageIndicators`.
- `android/app/src/main/java/com/reelwrapped/app/tracking/ReelsStateMachine.kt`:
  - Added persistent confirmed Reel context (`confirmedAppearanceId`, `confirmedContentType`, `savedPreInterruptionIdentityKey`, `savedPreInterruptionPagerIndex`, `savedPreInterruptionAppearanceId`, `savedNavigatedAwayFromReels`, `lastOverlayClosedAtMs`).
  - Added IME (`InputMethod`) handling, exhaustive comment-sheet ID/header/composer/sticky-scroll detection (`INSTAGRAM_COMMENTS`), share-sheet/account-switcher/audio-page/profile continuity (`snapshotInterruptionContext`), `sameOrExpandedReel()` prefix comparison, exclusion of `comment`/`caption`/`sheet`/`recycler` from `isClipsPagerScroll`, and blocking of `null root` & post-overlay jitter transitions.
- `android/app/src/main/java/com/reelwrapped/app/tracking/MetadataExtractor.kt`: Added `flattenNonCommentVisibleNodes()` subtree pruning so comment-sheet usernames and comments are never extracted or inspected.
- `android/app/src/main/java/com/reelwrapped/app/tracking/ReelsAccessibilityService.kt`: Reduced `2048` debounce from `320ms` to `180ms` for faster overlay transition detection.
- `android/app/src/main/java/com/reelwrapped/app/tracking/TrackingCoordinator.kt`: Restricted `MetadataExtractor.extract()` strictly to `result.screen == InstagramScreen.INSTAGRAM_REELS && result.state == TrackingState.REEL_ACTIVE`.

---

## 3. Reproduction & Automated Verification Results

Executed via `P0ReelAccuracyAndAdMatrixTest` (`.\gradlew.bat testDebugUnitTest --no-daemon`, **all 36/36 unit tests passed**):

| Scenario | Expected Organic Count | Automated Observed Result |
|---|---:|---|
| Open Reel -> Open comments -> Close comments | 1 | **1 (PASS)** |
| Open Reel -> Scroll 50 comments (`comment_list` & `RecyclerView`) -> Expand replies -> Sort -> Back | 1 | **1 (PASS)** |
| Open Reel -> Open comments 10 times + type `"Haha nice!"` replacing hint + keyboard open/close | 1 | **1 (PASS)** |
| Open Reel -> Comments -> Profile -> Return (including blank first return frame) -> Next Reel | 2 | **2 (PASS)** |
| Comment text leak check in `MetadataExtractor.extract()` | Never extracted | **Null caption, comment string excluded (PASS)** |

---

## 4. Physical-Device Status & Limitations

- **Physical-device status**: **PENDING** (`adb devices -l` returned zero attached devices during this session). Real hardware test protocol requires 20 comment open/close cycles and 50 comment-list scroll interactions on Instagram Reels.
- **Limitation**: Android accessibility trees vary slightly across localized Instagram UI strings; if an untested language lacks English/Hindi keywords and uses an unrecognized resource ID, non-editable custom comment sheets rely on sticky state transitions once `comment_composer` / `comments_sheet` is initially observed.
