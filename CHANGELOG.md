# Changelog — ReelWrapped

## [0.9.0-multi-account-wrapped] — 2026-12-04
### Added & Fixed
- **Phase A Tracking, Overlay & Timer Fixes (`ReelsStateMachine`, `ReelsAccessibilityService`, `TrackingCoordinator`)**: Throttled high-frequency `2048` event floods, excluded ReelWrapped's own overlay window from accessibility roots, handled transient null roots and `ViewPager2` loading-frame scrolls, added an in-memory fingerprint cache, fixed Reel #1 premature finalization, debounced overlay detachment, and added a 1s active-Reel session timer ticker.
- **Phase B Schema & Cloud RLS (`ReelEntities`, `ReelWrappedDatabase`, `DatabaseModule`, `002_instagram_profiles.sql`, `backend/`, `web/`)**: Added `InstagramProfileEntity` (UUID PK), nullable `profileId` and `dataQualityFlag` across sessions/reels/appearances/daily stats (`scopeKey`), safe Room `MIGRATION_2_3` preserving legacy data as `UNASSIGNED`/`LEGACY_HISTORICAL` (removed destructive fallback), Supabase SQL migration + RLS + profile delete API, and Google OAuth sign-in via Supabase Auth on web.
- **Phase C–D Attribution State Machine & Smart Detection (`AccountAttribution`, `MetadataExtractor`, `TrackingCoordinator`)**: Implemented explicit attribution states (`UNASSIGNED`, `MANUALLY_SELECTED`, `AUTOMATICALLY_DETECTED`, `SWITCH_SUSPECTED`, `SWITCH_CONFIRMED`, `IDENTITY_UNCERTAIN`), creator-confusion guard, account-switcher sheet detection without double-counting, 8-step clean account switching, and session reassignment (`assignSessionToProfile`).
- **Phase E–F Account UI, Scroll Island & Wrapped (`LinkProfileSheet`, `AccountSwitcherBar`, `ScrollIslandController`, `HomeScreen`, `InsightsScreen`, `WrappedScreen`)**: Separated analytics scope filter (`All Accounts`, per-profile, `Unassigned`) from active tracking profile, added account avatar badges & quick-switcher chips inside Scroll Island, added Monthly/Annual/All-Time Wrapped, and defaulted share cards to hiding usernames.
- **Phase G Optional Data Import (`InstagramExportImporter`)**: Added JSON/ZIP local importer with ZIP traversal & decompression bomb protection, private message exclusion, import preview, deduplication, and deletion.
- **Self-Account Verification vs Someone Else's Profile (`MetadataExtractor`, `ReelsAccessibilityService`, `TrackingCoordinator`, `LinkProfileSheet`, `ProfileScreen`, `HomeScreen`, `AccountSwitcherBar`)**: Added `typeViewClicked` + `isChecked` inspection for Instagram's Account Switcher, strict `Follow`/`Following`/`Requested` rejection so someone else's public profile is never confused with your account, one-tap **Detect / Verify My Account in Instagram**, and explicit `✓ My Account (Verified on device)` vs `Manual only` badges alongside seamless account switching (`@username` Hero label + live counter updates).

### Verified
- Android (`.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`): `BUILD SUCCESSFUL` in 3m 1s (`10/10` unit tests passed across 7 suites; `app-debug.apk` built at 61,662,709 bytes).
- Physical device (`motorola_edge_50_fusion`, `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`): Installed APK cleanly (`adb install -r -t`), bound `ReelsAccessibilityService` (`TYPE_VIEW_CLICKED` + `TYPE_WINDOW_STATE_CHANGED` + `TYPE_WINDOW_CONTENT_CHANGED` + `TYPE_VIEW_SCROLLED`), and verified via `sqlite3` that `MIGRATION_2_3` preserved `294` legacy `recognized_reels` and `105` `tracking_sessions` as `UNASSIGNED`/`LEGACY_HISTORICAL` alongside `@_ashutosh_0.1.0_`.
- Backend (`npm test; npm run build`): `1/1` passed, `tsc` exited 0. Web (`npx tsc --noEmit`): exited 0.

## [0.8.7-autonomous-background-counter] — 2026-12-04
### Changed
- **One-Time Permission Setup (`TrackingCoordinator`, `AndroidManifest.xml`, `HomeScreen`, `ProfileScreen`, `OnboardingSheet`)**: Removed unused `SYSTEM_ALERT_WINDOW` permission/prompt (`Scroll Island` uses `TYPE_ACCESSIBILITY_OVERLAY`), checked both `AccessibilityManager` and short/full `ComponentName` strings in `ENABLED_ACCESSIBILITY_SERVICES`, hid setup banners/prompts once Accessibility is enabled, and remembered explicit user stop (`userStoppedTracking`) separately from one-time permission grant.
- **Floating Counter OFF by Default (`TrackingPreferences`, `ReelsAccessibilityService`, `HomeScreen`, `ProfileScreen`)**: Added `floatingCounterEnabled` (default `false`) so `Scroll Island` only appears over Instagram Reels when the user enables the **Floating Counter** toggle on `HomeScreen` or `ProfileScreen`, while Reel counting, dwell tracking, and metadata classification continue silently in the background.
- **Autonomous Direct-to-Instagram Tracking (`TrackingCoordinator`, `ReelsAccessibilityService`, `BootCompletedReceiver`)**: `TrackingCoordinator` now loads `TrackingPreferences` and today's Room count before processing queued accessibility signals, auto-enables background tracking upon `onServiceConnected()` unless explicitly stopped by the user, and registers `ACTION_SCREEN_OFF` inside `ReelsAccessibilityService` so opening Instagram works without opening ReelWrapped first.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` in 2m 19s (6/6 unit tests passed including `AutonomousTrackingPolicyTest`; `app-debug.apk` built at 61,203,945 bytes). Live device verification pending ADB reconnection (`adb devices -l` returned empty).

## [0.8.6-scroll-island] — 2026-12-03
### Added
- **Scroll Island Floating Overlay (`ScrollIslandController`, `ScrollIslandSymbolView`)**: Replaced the bare floating pill `TextView` in `ReelsAccessibilityService` with a Dynamic Island-inspired `TYPE_ACCESSIBILITY_OVERLAY` capsule supporting Compact mode (custom loop-play vector symbol, rolling-digit count transition, `+1` badge on genuine accepted transitions, live session duration timer, tracking status dot), Bubble mode, and Expanded control panel (Pause/Resume, Bubble toggle, Open ReelWrapped, Collapse).
- **Milestone Celebrations & Animations**: Added milestone pulse/ring/sparkle celebrations for genuine daily milestones (`10`, `25`, `50`, `100`, `250`, `500`), magnetic left/right edge snapping, screen-boundary clamping, and `ValueAnimator.areAnimatorsEnabled()` checks.
- **Scroll Island Preferences & Profile Preview (`TrackingPreferences`, `TrackingCoordinator`, `MainViewModel`, `ProfileScreen`, `MainActivity`)**: Added 6 overlay themes (`MIDNIGHT_PURPLE`, `AMOLED`, `CYBER`, `SUNSET`, `ARCADE`, `MINIMAL`), live capsule preview + horizontal theme chips, milestone celebration toggle (default `true`), and optional counter haptics toggle (default `false`).

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` in 1m 40s (5/5 existing unit tests passed: `GenreClassifierTest`, `MetadataExtractorTest`, `MetadataFingerprintEngineTest`, `ReelsStateMachineTest`, `WrappedAnalyticsEngineTest`; `app-debug.apk` built at 61,475,648 bytes).
- **Pending physical-device ADB verification**: `adb devices -l` and `adb mdns services` showed no attached Android device at verification time; live on-device `TYPE_ACCESSIBILITY_OVERLAY` attachment, compact/expanded/bubble gestures, and milestone rendering remain to be verified once the phone is reconnected.

## [0.8.5-chart-fix] — 2026-12-03
### Fixed
- **7-Day Chart Layout (`HomeScreen`)**: Fixed single-day bar stretching full-width by always rendering a 7-day calendar window (`LocalDate.now().minusDays(6)..today`) with capped `28dp` bar width, value labels above active days, and baseline ticks for empty days.
- **Live Session Count (`HomeScreen`)**: Shows `maxOf(latest.reelCount, status.currentSessionReelsCount)` while a session is open instead of `0 Reels`.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; installed and cold-launched on `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`).

## [0.8.4-genre-and-vertical-crop-fix] — 2026-12-03
### Fixed
- **Vertical ViewPager Off-Screen Bleed (`ReelsAccessibilityService`, `MetadataExtractor`)**: Added vertical bounds pruning (`rect.bottom <= -10 || rect.top >= screenH + 10`) and `isVisibleToUser` filtering so adjacent vertical Reels inside `clips_viewer_view_pager` no longer bleed audio/hashtags into the active Reel.
- **Genre Classifier Threshold & Real-World Vocabulary (`GenreClassifier`)**: Lowered minimum weighted hit threshold from `1.2f` to `0.8f` so valid single-keyword captions (`education`, `prank`, etc.) classify instead of defaulting to `UNKNOWN`, and added real-world keywords/emojis (`😂`, `🤣`, `prank`, `education`, `skincare`, `spotify`, `anime`, Hinglish terms).
- **Stored Metadata Backfill (`TrackingCoordinator`)**: Added `reclassifyUnknownFromStoredMetadata()` on startup to re-evaluate existing `UNKNOWN` rows against their real saved metadata.

### Verified
- Physical phone Room DB after backfill: `24` classified Reels (`MUSIC: 13`, `MOVIES: 4`, `MEMES: 3`, `COMEDY: 3`, `LIFESTYLE: 1`, `UNKNOWN: 55`) — unlocking **Algorithm Evolution**.
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed).

## [0.8.3-1by1-stability-fix] — 2026-12-03
### Fixed
- **Delayed Metadata Double-Count (`ReelsStateMachine`)**: Live Logcat showed a swipe (`type=4096`) counting `+1` at `18:57:11.536` followed by a delayed creator-load `2048` event counting the same Reel again (`+1` at `18:57:14.444`). Restricted in-Reels transitions to `TYPE_VIEW_SCROLLED` (`4096`) on `clips_viewer_view_pager`; `2048` events now enrich metadata only.
- **Transient Unknown Pill Flicker (`ReelsStateMachine`)**: Added `scrubber` and `clips_ufi_component` to `hasReelsContainer`, and added a 5-second grace hold on `INSTAGRAM_UNKNOWN` inside `REEL_ACTIVE` so buffering/loading frames no longer hide the floating pill or trigger false re-entry counts.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 61,269,232 bytes installed on `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`, Accessibility bound on `PID 19825`).

## [0.8.2-direct-share-fix] — 2026-12-03
### Fixed
- **Live Logcat Root Cause (`ReelsStateMachine`)**: Physical-device `ReelWrappedAcc` logs showed `src=com.instagram.android:id/scrubber` while watching a Reel was misclassified as `INSTAGRAM_DIRECT_MESSAGES(0.95)` because `it.contains("direct_")` matched Instagram's Share button `com.instagram.android:id/direct_share_button`. Scoped DM ID matching to `direct_inbox`, `direct_thread`, `direct_recycler`, `message_thread`, and `row_thread`.
- **Motorola Deep-Link Interception (`MainActivity`)**: Switched `openInstagramReels` to `getLaunchIntentForPackage("com.instagram.android")` so `PhishingDetectionActivity` does not intercept HTTPS deep links.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 61,266,540 bytes installed on `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`).

## [0.8.1-regression-fix] — 2026-12-03
### Fixed
- **Subtree Pruning Regression (`ReelsAccessibilityService`)**: Removed aggressive `!node.isVisibleToUser` / vertical-bounds pruning that truncated Instagram Reels trees from ~249 nodes down to 63 nodes; now skips only horizontally off-screen tab pages (`swipeable_tab_view_pager` siblings) with `MAX_NODES = 320`.
- **Recycled ViewPager Scroll Regression (`ReelsStateMachine`)**: Live Logcat on Instagram `457.0.0.55.73` showed `clips_viewer_view_pager` emitting `TYPE_VIEW_SCROLLED` with `from=2 to=2`. Added metadata-independent `clips_viewer_view_pager` scroll detection (`elapsed >= 750ms`) plus `sourceViewId` and `clips_tab` `isSelected` signals in `classifyScreen()`.
- **Overlay Decoupling & Test Overlay**: Clamped overlay coordinates to screen bounds, enforced `50..100%` opacity, reported `overlayRequestedVisible` and `screenConfidence`, and added a debug-only **Test Overlay** toggle in `ProfileScreen`.

### Verified
- `.\gradlew.bat clean testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 61,089,289 bytes installed and cold-launched on `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`, `PID=29498`).

## [0.8.0-ui-redesign] — 2026-12-03
### Changed
- **Android Design System (`Theme.kt`, `MainActivity.kt`)**: Redesigned with `#0D0D10` background, `#17171C` surface, `#A78BFA` primary, `#EC4899` magenta, `#FB923C` accent, `#4ADE80` success, `enableEdgeToEdge()`, subtle haptic feedback, and 4 compact bottom navigation destinations (`Home`, `Insights`, `Wrapped`, `Profile`).
- **Modular Screens (`ui/screens/`)**: Added `HomeScreen.kt` (hero count, vs-yesterday delta, 7-day Canvas bar chart, Open Instagram, Start/Pause), `InsightsScreen.kt` (Today/7D/30D/1Y filters, ranked bars, honest empty states, coverage %), `WrappedScreen.kt` (immersive 9:16 full-screen story player with 6 distinct Canvas compositions, genre-adaptive themes, tap/play/replay controls, PNG/MP4/JSON sharing), `ProfileScreen.kt` (counter mode/size/opacity slider, privacy/data controls, debug-only Developer Diagnostics), and `OnboardingSheet.kt`.
- **Website Redesign (`web/`)**: Updated `globals.css`, `layout.tsx`, and `page.tsx` with matching `#0D0D10` / `#A78BFA` / `#EC4899` identity, illustrative Android phone preview, Scroll DNA & sharing pillars, and FAQ accordion.

### Verified
- Android: `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon` -> `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 61,183,808 bytes).
- Website: `npm run build` -> Next.js `15.5.29` production build succeeded (11/11 routes).

## [0.7.0-tracking-accuracy-fix] — 2026-12-03
### Fixed
- **Off-Screen Tab Leakage (`ReelsAccessibilityService`)**: Filtered out `!node.isVisibleToUser` and off-screen subtrees inside `swipeable_tab_view_pager` so off-screen Reels tabs never trigger counts while on Home Feed or Direct Messages.
- **Strict Screen Classification (`ReelsStateMachine`)**: Added explicit `InstagramScreen` classification (`OUTSIDE_INSTAGRAM`, `INSTAGRAM_HOME_FEED`, `INSTAGRAM_REELS`, `INSTAGRAM_DIRECT_MESSAGES`, `INSTAGRAM_CONVERSATION`, `INSTAGRAM_EXPLORE`, `INSTAGRAM_PROFILE`, `INSTAGRAM_STORIES`, `INSTAGRAM_COMMENTS`, `INSTAGRAM_SHARE_SHEET`, `INSTAGRAM_SETTINGS`, `INSTAGRAM_UNKNOWN`). Counts ONLY on positively identified `INSTAGRAM_REELS`.
- **Serialized Single Authoritative Counter (`TrackingCoordinator`)**: Replaced parallel `Dispatchers.IO` coroutines with a single-writer `Channel<AccessibilitySignal>` and authoritative counter, eliminating 80 → 90 bulk jumps, UFI animation false counts, and out-of-order Room writes.
- **Reset Confirmation UI**: Added explicit confirmation dialog before clearing contaminated local tracking statistics.

### Verified
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 60,892,681 bytes installed and cold-launched on `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`).

## [0.6.0-full-stack] — 2026-12-03
### Added
- **Phase 3 (`backend/`)**: Supabase PostgreSQL schema & RLS (`001_initial_schema.sql`), Zod validation, Node.js/TypeScript idempotent sync/export/delete API, `CloudSyncWorker` on Android.
- **Phase 4 (`web/` & Android)**: Next.js 15 App Router website (`/`, `/auth`, `/dashboard`, `/recaps`, `/wrapped`, `/share/[id]`, `/privacy`, `/terms`, `/account/delete`), plus Android `RecapMp4Generator` (on-device H.264 MP4 story) and `DataExportHelper` (JSON export).
- **Phase 5**: GitHub Actions CI/CD (`.github/workflows/ci.yml`), `docs/SECURITY_AUDIT.md`, `docs/PLAY_COMPLIANCE.md`, `docs/DEPLOYMENT.md`, `docs/REQUIREMENT_AUDIT.md`, Android release ProGuard/AAB config.

### Verified
- Android: `.\gradlew.bat testDebugUnitTest assembleDebug bundleDebug --no-daemon` -> `BUILD SUCCESSFUL` (5/5 unit tests passed; `app-debug.apk` 60,859,913 bytes; `app-debug.aab` 15,622,536 bytes).
- Backend: `npm run build && npm test` -> 1/1 test passed.
- Website: `npm run build` -> Next.js 15.5.29 production build succeeded (11/11 routes).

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
