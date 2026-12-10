# Changelog — WrappiZ (ReelWrapped)

## [1.4.0-hybrid-classification-scroll-dna] — 2026-12-11
### Added & Improved
- **5-Layer Hybrid Multilingual Classifier (`GenreClassifier`, `TextNormalizer`, `SemanticTextClassifier`, `GenreCategory.PROGRAMMING`)**: Upgraded classification across all 27 categories (EN/HI/Hinglish) with Unicode NFC normalization + Devanagari combining mark (`\p{M}`) preservation, CamelCase & compound hashtag splitting, generic viral filler rejection (`#viral`, `#trending`, `#explore`, `#reels`, `#fyp`), strong-vs-weak domain rules, pure-Kotlin TF-IDF + char-4gram cosine semantic scoring (`0 KB` native ML libs), safe local creator priors (`>=4` high-confidence observations, never overrides strong current text), and calibrated confidence scoring.
- **Metadata Extraction, Bounded Async Lifecycle & Room `v4 -> v5` (`MetadataExtractor`, `TrackingCoordinator`, `ReelWrappedDatabase.MIGRATION_4_5`, `RecognizedReelDao`)**: Stripped `... more`/`See more` truncation noise, rejected timestamp/Follow audio strings, preserved raw hashtags for normalization, decoupled classification onto a bounded `Channel(16, DROP_OLDEST)` cancelled on `STANDBY`/`PAUSED`/`STOPPED`, added local `userCorrected` override protection (`correctReelCategory`), and preserved all historical Room rows non-destructively.
- **Insights Local Corrections & Honest Wrapped Scroll DNA (`WrappedAnalyticsEngine`, `InsightsScreen`, `WrappedScreen`)**: Added dual documented denominators (`% of classified` vs `% of all detected`), observed detected/classified/unclassified banner, optional in-app Reel category correction dialog, and sparse-data Era/personality guards (`eraTitle` requires reliable classification volume).
- **Verified**: `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon` passed (`31/31` unit tests across `11` suites, `0` lint errors / `45` warnings; 704-item EN/HI/Hinglish benchmark **`97.16%`** accuracy / **`0.9768`** Macro F1 / **`100%`** `UNKNOWN` specificity / **`0.68 ms/Reel`**; `app-debug.apk` `66,466,629` bytes, `app-release-unsigned.apk` `6,460,608` bytes [`49/49` `.ttf` fonts preserved], `app-release.aab` `7,350,034` bytes). Reports: `docs/CATEGORY_CLASSIFICATION_REPORT.md`, `docs/METADATA_EXTRACTION_REPORT.md`, `docs/PERFORMANCE_REPORT.md`.

## [1.3.3-lifecycle-standby-release-hardening] — 2026-12-11
### Added & Changed
- **Dormant Standby & Automatic Tracking Lifecycle (`TrackingCoordinator`, `ReelsAccessibilityService`, `ScrollIslandController`, `HomeScreen`, `ProfileScreen`, `MainActivity`)**: Added `TrackingServiceStatus.STANDBY` so WrappiZ finalizes sessions, cancels UI animators, stops session tickers, detaches Scroll Island, and skips redundant outside-Instagram channel events when dormant, while automatically resuming `RUNNING` on Reels re-entry with restored daily totals. Added clear Home & Profile controls separating temporary `Pause / Resume Tracking` from explicit `Stop Tracking` (`AccessibilityService.disableSelf()`).
- **Production Release Hardening (`app/build.gradle.kts`, `proguard-rules.pro`, `docs/RELEASE_READINESS_REPORT.md`)**: Enforced `isDebuggable = false`, `isJniDebuggable = false`, gitignored `android/keystore.properties` + env-var signing support, ProGuard `Log.d`/`Log.v` stripping, and `BuildConfig.DEBUG` gates on `toggleTestOverlay()`, `setUiInspectorEnabled()`, and decision debug logs (verified `0` debug log strings and `49/49` TTF fonts retained in `app-release-unsigned.apk`).
- **Verified**: `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon` passed (`26/26` unit tests across 10 suites, `0` lint errors / `45` warnings; `app-debug.apk` `66,426,621` bytes, `app-release-unsigned.apk` `6,395,072` bytes, `app-release.aab` `7,278,990` bytes).

## [1.3.2-rea-brainpal-hardware-audit] — 2026-12-10
### Added & Fixed
- **REA Artifact Audit & Overlay/Service Hardening (`REA_ANALYSIS_REPORT.md`, `ReelsAccessibilityService`, `FloatingCounterService`, `ScrollIslandController`)**: Executed REA (`inspect_apk_signature`, `inspect_artifact`, `inspect_analysis_view`, `audit_release_exposure`, `list_frida_devices`) alongside Android SDK `aapt2` and DEX scans on `app-debug.apk` and `app-release-unsigned.apk` (with external `REA_JADX_MCP_JAR`, `REA_ADB_PATH`, `REA_APKTOOL_COMMAND`, and `REA_JEB_MCP_URL` setup steps documented). Added `ReelsAccessibilityService.shouldDetachOverlayImmediately()` (`0ms` detach on `INSTAGRAM_DIRECT_MESSAGES` and `INSTAGRAM_CONVERSATION`), gated per-event `Log.d` behind `BuildConfig.DEBUG`, updated `ACTION_SCREEN_OFF` receivers to `ContextCompat.RECEIVER_NOT_EXPORTED`, and removed unused `onSwitchProfile` callback.
- **Same-Device BrainPal vs WrappiZ & Alternative API Feasibility (`BRAINPAL_COMPARISON_REPORT.md`, `ALTERNATIVE_TRACKING_FEASIBILITY.md`, `ACCESSIBILITY_COMPATIBILITY_REPORT.md`)**: Observed isolated live launches on `motorola_edge_50_fusion` (Android 16) comparing Play-installed BrainPal (`com.brainrot.android` `25.0.718`, `capabilities=33`) against sideloaded debug WrappiZ (`capabilities=1`): IRCTC (`4.3.23`) exempted BrainPal while listing only `"WrappiZ"`, whereas Google Pay, UTS, and CRIS SwaRail opened without accessibility blocks (`PhonePe` and `Paytm` not installed).
- **Verified**: Android `26/26` unit tests passed across 10 suites + **`3/3` hardware instrumentation tests (`connectedDebugAndroidTest`) PASSED** on `motorola edge 50 fusion - 16` + `0` lint errors (`45` warnings); updated `app-debug.apk` (`65,565,282` bytes) reinstalled cleanly onto the device.

## [1.3.1-accessibility-compat-mitigation] — 2026-12-10
### Added & Fixed
- **P0 Accessibility Compatibility Audit & Compiled APK Inspection (`accessibility_service_config.xml`, `AndroidManifest.xml`, `ACCESSIBILITY_COMPATIBILITY_REPORT.md`)**: Investigated live **IRCTC Rail Connect (`4.3.23`)** `"Accessibility Permission detected"` Appdome dialog on physical Motorola Edge 50 Fusion (Android 16) alongside Google Pay (`360.1.1`) and UTS (`com.cris.utsmobile`), and verified compiled debug/release APK manifests, permissions, XML flags (`0x00001820` / `0x00000011`), native `.so` libraries, and release DEX strings via Android SDK `aapt2`. Removed unused `typeViewClicked` event type and explicitly set `android:allowAudioPlaybackCapture="false"` in `AndroidManifest.xml`.
- **User-Controlled Stop Tracking & Overlay Hardening (`ReelsAccessibilityService`, `FloatingCounterService`, `ScrollIslandController`, `TrackingCoordinator`, `HomeScreen`, `ProfileScreen`)**: Wired explicit **Stop Tracking** action to save the active Reels session + dwell to Room, preserve 100% of historical data, detach Scroll Island immediately, disable `ReelsAccessibilityService` cleanly via Android's official `AccessibilityService.disableSelf()` API, added `shouldDetachOverlayImmediately()` (`0ms` detach on `INSTAGRAM_DIRECT_MESSAGES` & `INSTAGRAM_CONVERSATION`), gated per-event `Log.d` strictly behind `BuildConfig.DEBUG`, hardened `ACTION_SCREEN_OFF` receivers with `ContextCompat.RECEIVER_NOT_EXPORTED`, and removed leftover dead `onSwitchProfile` callback.
- **Verified**: `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`: `BUILD SUCCESSFUL` (`26/26` unit tests passed across 10 suites; `0` lint errors / `45` warnings; `app-debug.apk` `65,565,282` bytes; `app-release-unsigned.apk` `6,395,072` bytes; `app-release.aab` `7,282,497` bytes).

## [1.3.0-sunset-social-typography] — 2026-12-10
### Added & Changed
- **Sunset Social Default Identity (`ThemeModels`, `ThemeRegistry`, `ThemedComponents`, `HomeScreen`)**: Added `SUNSET_SOCIAL` (`#FFF8F3` background, `#FFDCC8` peach hero, `#E96649` primary, `#30201D` text, `#B74C35` accent text, `#F8EBCB` Wrapped yellow, `#D18D36` Wrapped accent; stays light under system dark mode) as the 14th theme and official WrappiZ default, preserving all existing 13 optional themes.
- **Bundled Offline Typography & Brand Wordmark (`FontRegistry`, `res/font/`, `web/public/fonts/`, `docs/FONT_LICENSES.md`)**: Bundled `49` SIL OFL 1.1 `.ttf` fonts (`6.51 MB`) for Android and `49` `.woff2` fonts (`1.52 MB`) for Web—including **Bricolage Grotesque** (800 WrappiZ wordmark + display + stats), 14 distinct theme font pairings, and **Noto Sans Devanagari** Hindi/Hinglish fallback across Compose, Scroll Island, 4:5 PNG, 9:16 PNG, and 9:16 MP4 Canvas exports.
- **Safe Preference Migration & Hardening (`TrackingPreferences`, `strings.xml`)**: Added explicit-selection migration so implicit/new users get `SUNSET_SOCIAL` while explicit `SOFT_MINIMALISM`/custom users retain their selection, unknown IDs resolve safely to `SUNSET_SOCIAL`, milestone celebrations default to `false`, and resolved the `PluralsCandidate` lint warning (`46 -> 45`).
- **Home, Insights, Wrapped & Web (`HomeScreen`, `InsightsScreen`, `WrappedScreen`, `web/`)**: Added signature Peach hero with layered sunset vector art and tabular Bricolage numerals, tap-to-inspect `Weekly Rhythm` (`Reels`/`Est. min` toggle), 28-day heatmap + line + hourly distribution charts, 11-slide adaptive Wrapped storytelling + 9:16 PNG export, and Web Sunset Social showcase with zero-flash script and per-Google-user cache isolation.
- **Verified**:
  - Android (`.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`): `BUILD SUCCESSFUL` in `8m 12s` (`25/25` unit tests passed across 10 suites; `3` instrumentation tests compiled; `0` lint errors / `45` warnings; `app-debug.apk` `65,616,305` bytes / `62.58 MB`; `app-release-unsigned.apk` `6,411,420` bytes / `6.11 MB`; `app-release.aab` `7,284,735` bytes / `6.95 MB`).
  - Backend (`npm.cmd run build; npm.cmd test`, `npm.cmd audit --json`): `tsc` exited `0`, `11/11` tests passed, `0` audit vulnerabilities.
  - Web (`npx.cmd tsc --noEmit; npm.cmd run build`, `npm.cmd audit --json`): `tsc` exited `0`, `13/13` Next.js routes built cleanly, `2` upstream bundled `next/postcss` build-time advisories (`1 moderate, 1 high`).

## [1.2.0-13-themes-wrappiz] — 2026-12-10
### Added & Changed
- **13 Customisable Visual Themes (`ui/theme/`, `ui/screens/`, `overlay/`, `analytics/`, `web/`)**: Implemented all 13 complete free visual themes (`SOFT_MINIMALISM` initial default `#F0F3F8`/`#6189E8`, `ELECTRIC_LIME`, `RETRO_EDITORIAL`, `NEO_BRUTALISM`, `NOTHING_OS`, `Y2K_DIGITAL_POP`, `SWISS_TYPOGRAPHY`, `AURORA_GLASS`, `PIXEL_ARCADE`, `LIQUID_CHROME`, `JAPANESE_ZEN`, `URBAN_STREETWEAR`, and `FLUID_GRADIENT`) via `WrappizTheme` + `CompositionLocal` tokens without duplicating ViewModels, Room, or Accessibility tracking.
- **Onboarding, Appearance & Live Preview**: Added **ThemeSelectionScreen** ("Make it yours. / 13 styles. One WrappiZ. Choose what feels like you."), **AppearanceScreen** (`Profile -> Appearance -> Themes`) with Light/Dark/Signature/Follow System variants, decorative animations toggle, `Restore Soft Minimalism`, independent Scroll Island and Wrapped export theme pickers, and **ThemePreviewScreen** (live Home/Insights/Wrapped/Scroll Island/Nav Bar preview using real stats or illustrative sample preview data).
- **Cross-Cutting Presentation & Cloud Appearance Sync**: Added DataStore persistence + cross-device Supabase sync (`006_appearance_preferences.sql`, `CloudSyncWorker`, `TrackingCoordinator`, `backend/` `/api/v1/preferences` + `/api/v1/sync` `appearance`), updated `ScrollIslandController`, `RecapShareCardGenerator` (PNG), `RecapMp4Generator` (MP4), and `FloatingCounterService` notification accent colors, and integrated the matching 13-theme CSS-variable switcher across `web/` landing page and authenticated dashboard (`docs/THEME_IMPLEMENTATION_REPORT.md`).
- **Verified**:
  - Android (`.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`): `BUILD SUCCESSFUL` (`23/23` unit tests passed across 10 suites including `WrappizThemeEngineTest`; `3` instrumentation tests compiled in `app-debug-androidTest.apk`; `0` lint errors / `46` warnings; `app-debug.apk` `62,697,915` bytes / `59.79 MB`; `app-release-unsigned.apk` `3,255,002` bytes / `3.10 MB`; `app-release.aab` `4,096,221` bytes / `3.91 MB`).
  - Backend (`npm.cmd run build; npm.cmd test`, `npm.cmd audit --json`): `tsc` exited `0`, `11/11` tests passed (`455.28ms`), `0` dependency vulnerabilities.
  - Web (`npx.cmd tsc --noEmit; npm.cmd run build`, `npm.cmd audit --json`): `tsc` exited `0`, `13/13` Next.js routes built cleanly, `2` non-critical bundled `next/postcss` build-time advisories (`1 moderate, 1 high`).

## [1.1.0-simplified-wrappiz] — 2026-12-10
### Added & Changed
- **Removed Instagram Authentication & Meta Unified Login**: Retired user-facing Instagram Login, Meta Unified Login, Instagram profile linking (`LinkProfileSheet`, `ActiveInstagramAccountResolver` on the live path), multi-account switchers, and `wrappiz://oauth/meta/callback` across Android, Backend (`meta-oauth-start` `410`, `meta-oauth-callback` retired redirect, `005_retire_meta_oauth_and_simplify_sync.sql` non-destructive token scrubbing), and Web (`/auth`, `/dashboard`, `/recaps`, `/wrapped`, `/privacy`, `/page.tsx`). **Google Sign-In via Supabase Auth** remains the sole cloud authentication method while offline local-only tracking continues working without sign-in.
- **Combined Reel Counting Without Account Resets (`TrackingCoordinator`, `ReelDaos`, `MainViewModel`)**: Removed Instagram account resolution from the critical Reel counting path so switching Instagram accounts counts seamlessly under the WrappiZ user without session resets. Added `DailyStatDao.getAllByDate()` so historical `profileId` rows and combined `null`-scope rows sum accurately without double-counting.
- **Scroll Island & Simplified UI (`ScrollIslandController`, `OnboardingSheet`, `HomeScreen`, `InsightsScreen`, `WrappedScreen`, `ProfileScreen`)**: Kept Scroll Island live counter, 1s timer, 6 themes, drag/snap, and milestones while removing Instagram avatars and account-switcher chips; streamlined Onboarding into 4 clear steps; enriched `WrappedAnalyticsEngine` with `averageDailyReels`, `activeDaysCount`, `consistencyPercent`, `uniqueCategoriesCount`, and `monthOverMonthNote`.
- **Backend Summary Endpoint (`backend/src/server.ts`)**: Added `GET /api/v1/summary` aggregating combined user stats and cleaned up legacy OAuth rows on `DELETE /api/v1/account`.

- **Cloud Sync Scheduling, Google Account Ownership & Watchdog Power Check (`CloudSyncWorker`, `TrackingCoordinator`, `TrackingPreferences`, `MetaUnifiedLoginManager`, `ReelsAccessibilityService`)**: Wired `WorkManager` scheduling (`NetworkType.CONNECTED` + exponential backoff) with direct Supabase PostgREST RLS upsert support in `CloudSyncWorker`; added JWT `sub` claim tracking (`GOOGLE_OWNER_USER_ID`) to prevent uploading a previous Google user's local Room records if another Google account signs in on the same device; added `PowerManager.isInteractive` check inside the `350ms` overlay foreground watchdog.
- **Verified**:
  - Android (`.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`): `BUILD SUCCESSFUL` in `4m 43s` (`19/19` unit tests passed across 9 suites; `2` instrumentation tests compiled in `app-debug-androidTest.apk`; `0` lint errors / `46` warnings; `app-debug.apk` 62,492,043 bytes; `app-release-unsigned.apk` 3,107,546 bytes; `app-release.aab` 3,873,737 bytes).
  - Backend (`npm.cmd run build; npm.cmd test`, `npm.cmd audit --json`): `tsc` exited `0`, `10/10` tests passed (`436.72ms`), `0` dependency vulnerabilities (`zod@^4.6.7`).
  - Web (`npx.cmd tsc --noEmit; npm.cmd run build`): `tsc` exited `0`, `13/13` Next.js routes built cleanly.

## [1.0.1-phase3-validation-prep] — 2026-12-10
### Added & Fixed
- **Overlay Foreground Watchdog (`ReelsAccessibilityService`)**: Added a `350ms` lifecycle-scoped foreground polling check active only while `Scroll Island` is visible (`lastOverlayRequestedVisible && !testOverlayEnabled`), using `shouldHideOverlayForForegroundPackage` to detach `Scroll Island` and close the active Reels session immediately when switching away from `com.instagram.android` even under OS-level `android:packageNames="com.instagram.android"` event filtering.
- **Initial-Entry Partial-Swipe Calibration (`ReelsStateMachine`)**: Fixed an edge case where entering Reels via `WINDOW_STATE_CHANGED` (`toIndex = -1`) followed by a `fromIndex == toIndex` partial/cancelled swipe with identical Reel metadata could trigger `pagerIndexChanged`; calibrated `lastPagerIndex` safely without false counting.
- **Security Advisory Resolution (`backend/package.json`)**: Upgraded `zod` from `3.25.76` to `^4.6.7`, eliminating the `GHSA-mrhx-c7xc-m3w5` high advisory (`0` backend npm audit vulnerabilities) and added oversized profile schema regression coverage.
- **Android Lint Cleanup (`ScrollIslandController`, `RecapShareCardGenerator`, `RecapMp4Generator`, `MetaUnifiedLoginManager`, `MainActivity`, `AccountSwitcherBar`, `LinkProfileSheet`, `ProfileScreen`, `strings.xml`, `mipmap-anydpi/`)**: Resolved `UseKtx` (`60 -> 0`), `SetTextI18n` (`7 -> 0`), `MonochromeLauncherIcon` (`2 -> 0`), and `ObsoleteSdkInt` (`1 -> 0`) warnings (`109 -> 46` total lint warnings, `0` errors).
- **Automated Test Expansion**: Added `WrappizRegressionSuiteTest` (`5` unit tests covering partial/cancelled swipes, account switching/unassigned isolation/atomic Room `withTransaction`, overlay lifecycle/permission revocation, >120-item import deduplication + ZIP traversal, and OAuth/sync retry safety), `WrappizInstrumentedTest` (`2` Android instrumentation tests compiled into `app-debug-androidTest.apk`), and testable `CloudSyncWorker` payload/retry helpers.
- **Phase 3 Documentation**: Updated `docs/DEPLOYMENT.md`, `docs/SECURITY_AUDIT.md`, `docs/PAYMENT_APP_COMPATIBILITY.md`, `docs/TEST_REPORT.md`, `docs/PROJECT_STATUS.md`, and `docs/HANDOFF.md` with exact ADB USB/Wireless setup steps, remote Supabase inspection runbook, and Google Play release signing guide.

### Verified
- Android (`.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`): `BUILD SUCCESSFUL` in `4m 28s` (`17/17` unit tests passed across 9 suites; `app-debug-androidTest.apk` built at 4,036,342 bytes; `0` lint errors / `46` warnings; `app-debug.apk` 62,254,651 bytes; `app-debug.aab` 16,006,606 bytes; `app-release-unsigned.apk` 3,189,526 bytes; `app-release.aab` 3,995,413 bytes).
- Backend (`npm.cmd run build; npm.cmd test`, `npm.cmd audit --json`): `tsc` exited `0`, `9/9` tests passed (`924.80ms`), `0` dependency vulnerabilities.
- Web (`npx.cmd tsc --noEmit; npm.cmd run build`, `npm.cmd audit --json`): `13/13` routes built cleanly (`next@15.5.29`), `2` remaining transitive `next`/`postcss` advisories documented as build-time CSS risk.
- Physical device & remote Supabase: `adb devices -l` empty (`0` connected devices); `npx.cmd supabase projects list` requires CLI authentication (`AccessTokenRequiredError`). Live-device and Supabase deployment steps remain pending owner action.

## [1.0.0-wrappiz-hardening] — 2026-12-10
### Added & Fixed
- **P0.1 Payment App Hardening (`accessibility_service_config.xml`, `ReelsAccessibilityService`)**: Removed unused `flagRetrieveInteractiveWindows`, gated `onAccessibilityEvent` before touching `rootInActiveWindow` or `event.source` outside `com.instagram.android`, and forced immediate `0ms` Scroll Island detachment when leaving Instagram or on `ACTION_SCREEN_OFF` (`docs/PAYMENT_APP_COMPATIBILITY.md`).
- **P0.2 Reel Counting Accuracy (`ReelsStateMachine`, `ReelsAccessibilityService`, `TrackingCoordinator`)**: Added pending-swipe confirmation to reject cancelled/partial swipes on recycled `ViewPager`s while confirming delayed metadata swaps, captured `scrollDeltaX` to reject horizontal swipes, fixed creator-profile-in-Reels-tab and Home Feed `scrubber` misclassification, removed `sourceViewId == null` pager matching, and wrapped Room multi-table updates in `database.withTransaction` (`docs/REEL_DETECTION_REPORT.md`).
- **P0.3 Multi-Account Isolation (`TrackingCoordinator`, `MainViewModel`, `MainActivity`, `ReelDaos`, `ReelsAccessibilityService`)**: Fixed `finalizePendingReel()` cross-account fallback (`getRecentReelsForScope(activeProfileId)`), wired `HomeScreen` to active-profile-scoped stats (`activeProfileDailyStats`, `activeProfileSessions`, `activeProfileRecap`), blocked DM click hijacking of account switcher clicks, deepened switcher-row text extraction to depth 4, and added unbounded `observeAllReels()` / `observeAllSessions()` queries (`docs/ACCOUNT_DETECTION_REPORT.md`).
- **P1 Scroll Island, Meta OAuth, Backend & Content (`ScrollIslandController`, `TrackingCoordinator`, `CloudSyncWorker`, `InstagramExportImporter`, `MetadataExtractor`, `GenreClassifier`, `backend/`)**: Fixed overlay duplication on service rebind, converted 1s session ticker to atomic `StateFlow.update` across `REEL_ACTIVE`/`REELS_INTERRUPTED`, fixed milestone handler cancellation and daily reset, added `004_idempotent_sync_constraints.sql` (`profile_scope`) + `server.ts` error/UUID/token_status checks, added `OAUTH_TOKEN_ENCRYPTION_KEY` support and `>= 24`-char `device_key` checks in Edge Functions, added `dailyStats` to `CloudSyncWorker`, fixed `InstagramExportImporter` deduplication beyond 120 rows, and precompiled `GenreClassifier` regexes.
- **P2 Branding, SDK 36, Web & Compliance**: Rebranded user-facing Android UI/notifications/exports, Web portal, and docs to **WrappiZ** (preserving `applicationId`, DB name, and `wrappiz://` URIs), added custom adaptive launcher icon, upgraded `compileSdk = 36` / `targetSdk = 36` (`minSdk = 29`), added `data_extraction_rules.xml`, `proguard-rules.pro`, Web `robots.ts` & `sitemap.ts`, account-filtered Web Dashboard/Recaps/Wrapped, and updated `SECURITY_AUDIT.md`, `PLAY_COMPLIANCE.md`, `DEPLOYMENT.md`, `ARCHITECTURE.md`, and `README.md`.

### Verified
- Android (`.\gradlew.bat testDebugUnitTest assembleDebug bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`): `BUILD SUCCESSFUL` (`12/12` unit tests passed across 8 suites; `0` lint errors / `109` warnings; `app-debug.apk` 62,249,595 bytes; `app-release-unsigned.apk` 3,187,410 bytes; `app-release.aab` 3,992,639 bytes).
- Backend (`npm run build && npm test`): `8/8` tests passed, `tsc` exited 0 (`npm audit`: 1 high `zod` advisory mitigated by 1 MB payload cap).
- Web (`npx tsc --noEmit && npm run build`): `13/13` routes built cleanly (`npm audit`: 2 transitive `postcss` advisories via `next`).
- Physical device: `adb devices -l` empty in current session; live device matrix documented in `docs/HANDOFF.md`.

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
