# Changelog — ReelWrapped

## [0.5.0-phase2-intelligence] — 2026-12-03
### Added
- **Live Instagram `457.0.0.55.73` Calibration**: Observed real `clips_author_username` (with trailing `\u00A0`), `clips_caption_component`, UFI count labels, and `"Artist · Song"` audio button `contentDescription`s on physical device.
- **Creator, Caption & Audio Extraction**: Updated `MetadataExtractor` and `ReelsSignatureConfig` to normalize NBSP, parse middle-dot audio labels, extract captions/hashtags/emojis/Hindi/Hinglish, and ignore UFI count noise.
- **Delayed Enrichment & Stale Rejection**: `TrackingCoordinator` enriches pending Reel metadata on delayed `TYPE_WINDOW_CONTENT_CHANGED` events without double-counting, and rejects stale previous-Reel creators within 450ms of transition.
- **Collision Protection & Coverage**: `MetadataFingerprintEngine` requires text/hashtag overlap (`jaccard >= 0.45`) before merging probable matches; `WrappedAnalyticsEngine` computes real Creator/Caption/Audio/Genre coverage percentages.
- **Phase 2 Diagnostics**: `Debug` tab reports creator/caption/audio/genre extraction counts, unknown count, and rejected stale metadata events.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 60,987,521 bytes installed and cold-launched on `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`).

## [0.4.0-tracking-fix] — 2026-12-03
### Fixed
- **Deep Accessibility Tree & Event Forwarding**: Increased `ReelsAccessibilityService` traversal from depth 10 to depth 26 (`MAX_NODES = 280`) and forwarded `fromIndex`, `toIndex`, and `scrollY` from `AccessibilityEvent`.
- **False Overlay/Profile Blocking**: Removed `"comments"` and `"follow"` from `ReelsSignatureConfig` overlay/profile triggers so Reels with `"123 comments"` or `"Follow"` buttons are not misclassified as `OVERLAY_COMMENTS` or `CREATOR_PROFILE`.
- **Creator & Scroll Transition Detection**: `MetadataExtractor` now extracts handles without `@` prefix and `"Reel by <user>"` / `"Profile picture of <user>"` descriptions; `ReelsStateMachine` detects `ViewPager` index transitions (`toIndex`) even on captionless Reels.
- **Accessibility Overlay Counter**: Added `TYPE_ACCESSIBILITY_OVERLAY` draggable floating pill (`● N Reels · Xm`, tap to minimize, `⏸` to pause) directly in `ReelsAccessibilityService` so it attaches over Instagram without requiring `SYSTEM_ALERT_WINDOW` or ReelWrapped in the foreground.
- **Debug Diagnostics**: Expanded `Debug` tab with Accessibility permission, service connection, tracking enabled, Instagram foreground, Reels detection, relevant event count, transitions, rejected duplicates, overlay attachment status, DB record count, metadata summary, confidence, and runtime errors.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` built at 61,012,021 bytes).

## [0.3.0-connection] — 2026-12-03
### Added
- **Instagram Connection Screen**: Real `PackageManager` Instagram installation check (`<queries>`), real `Settings.Secure` Accessibility permission check on `ON_RESUME`, Battery Optimization status, Enable Accessibility, Start/Pause/Stop Tracking, Open Instagram (Reels deep link + fallback), and Floating Counter toggle/size controls.
- **Context-Aware Floating Live Counter**: `FloatingCounterService` now displays `● N Reels` ONLY during active Instagram Reels context and hides when leaving Instagram; supports drag-and-drop position persistence, Small/Medium/Large sizes, tap-to-minimize, and Notification-only mode.
- **Persistence & Lifecycle**: Added `TrackingPreferences` (DataStore), `BootCompletedReceiver` (`RECEIVE_BOOT_COMPLETED`), and `ACTION_SCREEN_OFF` handling to close sessions cleanly on screen lock and track gaps honestly.
- **Debug Diagnostics Screen (`BuildConfig.DEBUG`)**: Live telemetry for Accessibility connection, Instagram foreground, Reels detection, event types, transitions vs rejected duplicates, metadata fields, confidence, and UI Tree Inspector (DMs excluded).

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` built at 60,794,318 bytes).

## [0.2.0-metadata] — 2026-12-03
### Changed
- Removed all `MediaProjection`, screen capture, screenshot, OCR, `AudioPlaybackCapture`, and microphone permissions/services/dependencies.

## [0.1.0-poc] — 2026-12-03
### Added
- Initialized Git repository, shared documentation, and initial Phase 0 Android PoC.
