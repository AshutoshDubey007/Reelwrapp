# Accessibility Service Architecture — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified from code, XML, aapt2, and live dumpsys accessibility`)

---

## 1. Declared Configuration & OS Footprint

| Component / Attribute | Actual Implementation | Verification |
|---|---|---|
| **Component Name** | `com.reelwrapped.app/.tracking.ReelsAccessibilityService` (`exported="false"`, `android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"`) | **Verified** (`AndroidManifest.xml:54-65`) |
| **Config XML** | `@xml/accessibility_service_config` (`android/app/src/main/res/xml/accessibility_service_config.xml`) | **Verified** |
| **Event Types** | `typeWindowStateChanged\|typeWindowContentChanged\|typeViewScrolled` (`0x00001820` — `typeViewClicked` already removed) | **Verified** (`accessibility_service_config.xml:4`, `aapt2`) |
| **Package Filter** | `android:packageNames="com.instagram.android"` | **Verified** (`accessibility_service_config.xml:11`) |
| **Feedback Type** | `feedbackGeneric` | **Verified** (`accessibility_service_config.xml:5`) |
| **Accessibility Flags** | `flagDefault\|flagReportViewIds` (`0x00000011`) | **Verified** (`accessibility_service_config.xml:6`) |
| **Declared Capabilities** | `canRetrieveWindowContent="true"` (`capabilities=1`). Omitted: `canPerformGestures`, `canRequestTouchExplorationMode`, `canRequestFilterKeyEvents`, `flagRetrieveInteractiveWindows` | **Verified** (`accessibility_service_config.xml`, live `dumpsys accessibility`) |
| **`isAccessibilityTool`** | `false` | **Verified** (`accessibility_service_config.xml:9`) |
| **Notification Timeout** | `120` ms (`android:notificationTimeout="120"`) | **Verified** (`accessibility_service_config.xml:10`) |
| **Overlay Capability** | Uses `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` directly via `ReelsAccessibilityService` context (`SYSTEM_ALERT_WINDOW` **not** requested) | **Verified** (`ScrollIslandController.kt:346`, `AndroidManifest.xml`) |

---

## 2. Capabilities vs Actual Runtime Access Boundary

1. **What WrappiZ *Can* Theoretically Access When Bound**: Any `AccessibilityEvent` and `rootInActiveWindow` tree emitted by `com.instagram.android` (since `canRetrieveWindowContent="true"`), **zero** access to `getWindows()` across other apps because `flagRetrieveInteractiveWindows` is omitted, and zero event callbacks from banking/railway/system apps due to `packageNames="com.instagram.android"`.
2. **What WrappiZ *Actually* Reads**:
   - **Pre-IPC Package Gate (`ReelsAccessibilityService`)**: Drops events where `pkg != "com.instagram.android"`. If another package triggers a state check while overlay is visible, Scroll Island is detached immediately (`0ms`).
   - **Pre-IPC Burst Filter (`ReelsEventThrottle`)**: In `REEL_ACTIVE`, skips redundant `TYPE_VIEW_SCROLLED` fling frames on the same `toIndex` (`<260ms`) and mid-scroll `TYPE_WINDOW_CONTENT_CHANGED` frames (`<85ms` post-scroll / `<180ms` sustained) before calling `rootInActiveWindow`.
   - **Reverse Z-Order Tree Walk (`toSnapshot`)**: Walks visible containers (capped at depth `14` / `110` nodes in active Reels scroll path, up to `30` / `420` nodes elsewhere) reading `viewIdResourceName`, `className`, `text`, `contentDescription`, `isScrollable`, `isEditable`, `isSelected`, bounds flags.
3. **What WrappiZ Deliberately Ignores**:
   - **Direct Messages / Conversations**: Immediate return in `ReelsStateMachine` on `direct_inbox` / `direct_thread` / `direct_tab` selected / `row_thread_composer`, `0ms` Scroll Island detach via `shouldDetachOverlayImmediately()`, explicitly skipped by `TrackingCoordinator` `MetadataExtractor` and debug logs.
   - **Comment Subtrees & Editable Composers**: Pruned cleanly inside `MetadataExtractor.flattenNonCommentVisibleNodes()` (`comment_composer`, `comment_list`, `comments_sheet`, etc.) and `SponsoredContentDetector` (`if (isCaptionOrComment) continue`).
   - **Passwords / Financial / Non-IG Content**: `packageNames="com.instagram.android"` blocks non-IG delivery; password/unrelated editable inputs are rejected by `!it.isEditable` debug dumps and non-Reels screen routing.

---

## 3. Service Lifecycle & State Model (`TrackingServiceStatus`)

```mermaid
stateDiagram-v2
    [*] --> STOPPED: Permission OFF or user tapped Stop Tracking (disableSelf)
    STOPPED --> STANDBY: Enabled in Android Settings (outside IG or Feed/DMs)
    STANDBY --> RUNNING: User enters Instagram Reels (REEL_ACTIVE)
    RUNNING --> STANDBY: User exits IG / enters Feed, DMs, Profile, Stories
    RUNNING --> PAUSED: User taps Pause (Overlay / Notification / Profile)
    STANDBY --> PAUSED: User taps Pause
    PAUSED --> RUNNING: User taps Resume while inside Reels
    PAUSED --> STANDBY: User taps Resume outside Reels
    RUNNING --> STOPPED: Explicit user Stop Tracking -> finalize session -> disableSelf()
    STANDBY --> STOPPED: Explicit user Stop Tracking -> disableSelf()
```

### Foreground, Watchdog & Shutdown Details
- **Standby Behavior**: Outside Instagram, Accessibility remains bound in Android (`Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` still contains WrappiZ!), while `TrackingCoordinator` enters dormant `STANDBY`, cancels `classificationChannel` consumer workers, stops session 1s tickers, and detaches `ScrollIslandController`.
- **Foreground Watchdog (`350ms`)**: When `ScrollIslandController` is attached, `ReelsAccessibilityService.ensureOverlayForegroundWatchdog()` polls foreground state every `350ms` because `packageNames="com.instagram.android"` suppresses `WINDOW_STATE_CHANGED` events when the user switches away from Instagram to Launcher or GPay/IRCTC. Verified risk: adds continuous `350ms` wakeups *while Scroll Island is actively shown*, stopping immediately once detached.
- **Explicit Termination (`disableSelf()`)**: Calling **Stop Tracking** (Profile, Settings, or Widget `Turn Off` button via `ACTION_TOGGLE_TRACKING`) finalizes active Room Reel/session records, detaches Scroll Island, stops `FloatingCounterService`, sets `userStoppedTracking = true`, and invokes `AccessibilityService.disableSelf()` (API 24+).

---

## 4. Capability Minimization Assessment

| Can Anything Be Removed Without Breaking Tracking? | Verdict | Reason |
|---|---|---|
| `canRetrieveWindowContent="true"` | **No** | Without window inspection, AccessibilityService cannot verify whether `com.instagram.android` is showing Reels vs Home Feed vs DMs vs Sponsored Ads, nor extract creator/caption/audio metadata. |
| `flagReportViewIds` | **No** | Required to identify structural container signatures (`clips_viewer_view_pager`, `clips_author_username`, `direct_thread`, `comments_sheet`, `feed_tab`). |
| `typeWindowContentChanged` | **Difficult / Lossy** | Removing it breaks delayed Reel caption/creator binding and delayed "Sponsored" badge detection (`300ms` post-scroll reconciliation), harming ad exclusion and classification coverage unless Instagram populates everything synchronously on `TYPE_VIEW_SCROLLED`. |
| **350ms Foreground Watchdog (only when Scroll Island ON)** | **Candidate Optimization** | Watchdog only runs when Scroll Island is enabled (default OFF). Could be further relaxed when `PowerManager.isInteractive == false` (already paired with `ACTION_SCREEN_OFF`). |
