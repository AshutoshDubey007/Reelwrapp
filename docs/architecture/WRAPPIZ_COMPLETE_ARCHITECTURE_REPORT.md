# WrappiZ — Complete Technical Architecture Audit Report

**Audit Date**: 2026-12-15  
**Scope**: Comprehensive read-only technical audit of `D:\Github\Reelwrapp` across Android (`com.reelwrapped.app`), Backend (`backend/`), Supabase SQL (`001..006`), Edge Functions, Web (`web/`), Widgets, Scroll Island, Wrapped, Theme Engine, Comic Onboarding (`scrollverse/`), Security, Privacy, Play Policy, Performance, Testing, and Production Readiness.  
**Rules Observed**: Zero source code, configuration, or schema modifications were made during this audit. Every claim references verified files, symbols, schemas, or measured outputs and is classified as **Verified**, **Partially verified**, **Inferred**, **Untested**, or **Not implemented**.

---

## Index of Detailed Architecture Reports (`docs/architecture/`)

1. [PROJECT_ARCHITECTURE.md](PROJECT_ARCHITECTURE.md)
2. [PROJECT_DIRECTORY_STRUCTURE.md](PROJECT_DIRECTORY_STRUCTURE.md)
3. [ANDROID_ARCHITECTURE.md](ANDROID_ARCHITECTURE.md)
4. [ACCESSIBILITY_SERVICE_ARCHITECTURE.md](ACCESSIBILITY_SERVICE_ARCHITECTURE.md)
5. [REEL_TRACKING_ARCHITECTURE.md](REEL_TRACKING_ARCHITECTURE.md)
6. [DATA_INTEGRITY_AUDIT.md](DATA_INTEGRITY_AUDIT.md)
7. [CLASSIFICATION_ARCHITECTURE.md](CLASSIFICATION_ARCHITECTURE.md)
8. [DATABASE_ARCHITECTURE.md](DATABASE_ARCHITECTURE.md)
9. [API_ARCHITECTURE.md](API_ARCHITECTURE.md)
10. [AUTHENTICATION_ARCHITECTURE.md](AUTHENTICATION_ARCHITECTURE.md)
11. [WIDGET_ARCHITECTURE.md](WIDGET_ARCHITECTURE.md)
12. [WRAPPED_ARCHITECTURE.md](WRAPPED_ARCHITECTURE.md)
13. [ONBOARDING_ARCHITECTURE.md](ONBOARDING_ARCHITECTURE.md)
14. [SECURITY_AUDIT.md](SECURITY_AUDIT.md)
15. [PRIVACY_DATA_FLOW_REPORT.md](PRIVACY_DATA_FLOW_REPORT.md)
16. [GOOGLE_PLAY_COMPLIANCE_REPORT.md](GOOGLE_PLAY_COMPLIANCE_REPORT.md)
17. [PAYMENT_APP_COMPATIBILITY_REPORT.md](PAYMENT_APP_COMPATIBILITY_REPORT.md)
18. [PERFORMANCE_AUDIT.md](PERFORMANCE_AUDIT.md)
19. [TESTING_REPORT.md](TESTING_REPORT.md)
20. [PRODUCTION_READINESS_REPORT.md](PRODUCTION_READINESS_REPORT.md)
21. [RECOMMENDED_ARCHITECTURE.md](RECOMMENDED_ARCHITECTURE.md)
22. [ARCHITECTURE_DIAGRAMS.md](ARCHITECTURE_DIAGRAMS.md)

---

## 1. Executive Summary & Production Verdict

WrappiZ (`com.reelwrapped.app`, `versionName = "1.0.0-wrappiz"`, `versionCode = 2`, `minSdk = 29`, `targetSdk/compileSdk = 36`) is an Android-first, privacy-hardened Instagram Reels analytics platform paired with an optional Node.js/Supabase cloud sync tier and Next.js 15 web portal (`0.5.0`).

**Honest Readiness Verdict**: **Strong offline core implementation (`65/65` Android unit tests, `0` lint errors, `12/12` Backend tests, `13/13` Web routes built), but NOT ready for public Google Play release** due to **5 P0/High blockers**:
1. Unsigned release artifacts (`app-release-unsigned.apk` & stale `app-release.aab`; upload keystore unconfigured).
2. Unresolved Google Play manual Accessibility API review (`android:isAccessibilityTool="false"`).
3. Unresolved IRCTC Rail Connect Appdome `"Accessibility Permission detected"` flag on sideloaded debug builds (`Signed Play Internal Testing` build still **Untested**).
4. Live hardware re-validation of `v1.9.2` scroll-throttle & `+2` double-count fix still pending physical `>=100` Reels ground-truth check on `ZA222V2ZQX`.
5. Supabase remote migrations (`005` & `006`) not pushed, plus web contrast bugs and incomplete full `auth.users` deletion.

---

## 2. System Topology & Trust Boundaries

- **On-Device Trust Boundary (Primary Authority)**: `com.instagram.android` AccessibilityEvents -> `ReelsEventThrottle` (pre-IPC filter) -> `ReelsAccessibilityService` (`toSnapshot`, `MAX_DEPTH 14..30`, `MAX_NODES 110..420`) -> bounded `Channel(512)` -> `TrackingCoordinator` (`coordinatorMutex`) -> `ReelsStateMachine` + `SponsoredContentDetector` + `MetadataExtractor` -> Room SQLite `v7` (`reelwrapped_poc.db`) -> Compose UI / Widgets / Scroll Island / 9:16 MediaCodec Wrapped.
- **Cloud Boundary (Strictly Opt-In Google Sign-In)**: Chrome Custom Tabs Google OAuth -> Supabase GoTrue JWT -> `CloudSyncWorker` posts either to Node.js `POST /api/v1/sync` (when configured) or directly to Supabase PostgREST (`/rest/v1/devices,daily_stats,recognized_reels,profiles`) protected by `auth.uid()` RLS. Captions, hashtags, DMs, screenshots, and audio are **never** uploaded.

---

## 3. Core Subsystem Findings (Verified Details)

### 3.1 Android Core, Accessibility & Scroll Island (`Sections 4, 5, 6, 15`)
- **Android Core**: Single-Activity Jetpack Compose + Material 3 + Hilt (`2.56.1`) + Room (`2.7.1`) + DataStore (`1.1.4`) + WorkManager (`2.10.1`) + Media3 (`1.5.1`). Key defects found:
  - `CloudSyncWorker` opens/closes a raw `ReelWrappedDatabase.open()` handle outside Hilt's singleton pool (**High**).
  - `FloatingCounterService.onDestroy()` skips `scope.cancel()` and recreates `NotificationChannel` on high-frequency `rawEventCount` emissions (**Medium**).
  - `MainViewModel.recentReels`, `topCreators`, `topAudio`, and `topGenres` read `observeAllReels()` without filtering `contentType != "SPONSORED_AD"`, leaking ad rows into Insights views even though `WrappedAnalyticsEngine` filters them (**High**).
  - `BootCompletedReceiver` still passes legacy `prefs.activeProfileId` for `trackingGapsCount` (**Medium**).
- **Accessibility Configuration (`accessibility_service_config.xml`)**: Declares `typeWindowStateChanged|typeWindowContentChanged|typeViewScrolled`, `flagDefault|flagReportViewIds`, `canRetrieveWindowContent="true"` (`capabilities=1`), `packageNames="com.instagram.android"`, `notificationTimeout="120"`, `isAccessibilityTool="false"`. Zero `canPerformGestures`, zero `flagRetrieveInteractiveWindows`, zero `SYSTEM_ALERT_WINDOW`, `allowAudioPlaybackCapture="false"`. States map cleanly to `STOPPED`, `STANDBY` (outside Reels, Accessibility stays ON), `RUNNING`, and `PAUSED`; only explicit **Stop Tracking** calls `AccessibilityService.disableSelf()`.
- **Scroll Island (`ScrollIslandController.kt`)**: Uses `TYPE_ACCESSIBILITY_OVERLAY` (default `false`), supports Compact / Bubble / Expanded panels + edge-snap drag, inherits/overrides 14 themes, detaches at `0 ms` when leaving Instagram or entering DMs/conversations or screen lock, and uses a `350 ms` foreground watchdog strictly while attached. Updated in `v1.9.2` with view-diff guards and reusable `GradientDrawable` to eliminate 60Hz overlay relayout churn.
- **Reel Tracking Pipeline (`ReelsStateMachine` + `ReelsEventThrottle`)**: Handles Home feed, Explore, Search, Profile grids, DM-linked Reels, comments/share-sheet sticky suspension, delayed ad reconciliation (`300ms`), and generation-isolated `PoisonSignature` carryover stripping. Fixed in `v1.9.2`: `ReelsEventThrottle` blocks same-index fling Binder IPC floods (`<260ms`) and mid-scroll content floods (`<85ms`/`<180ms`), while `isStaleOutgoingEcho` + `isRedundantFlingIndexEcho` eliminate the `+2` double-counting vector reproduced cleanly in `TrackingIntegrityAndClassificationTest`.

### 3.2 Data Integrity & Classification (`Sections 7, 9`)
- **Historical `1,191` vs `549` Discrepancy**: Caused pre-`v1.8.0` by immediate `totalTransitions` increments paired with delayed `finalizePendingReel` inserts lost on same-ms switches/disconnects/process kills, plus `ViewPager2` deceleration bounce transitions (`136` sub-1s spikes). Resolved cleanly via atomic `ReelAppearanceEntity` (`unique appearanceUuid`) transactions, monotonic dwell timers (`SystemClock.elapsedRealtime`), and `DataExportHelper` reconciling both `reels` and `appearances`. Residual gap: `WrappedAnalyticsEngine` period breakdowns sum `recognized_reels.appearanceCount` by `lastSeenMs`, which can mis-bucket cross-month repeat views vs `daily_stats.dateIso`.
- **Hybrid Classification (`v2.0-hybrid`, 27 Categories)**: 5 pure-Kotlin layers (Unicode NFC + Devanagari `\p{M}` normalization + filler-tag stripping -> EN/HI/Hinglish weighted lexicon skipping `MUSIC` on background audio -> TF-IDF cosine word+4gram similarity -> flirt/gym-comedy/AI-parody negative guards -> bounded Creator History `>=4` obs & `>=55%` dominance) with `0` external AI APIs. Achieves **`97.16%`** accuracy / **`0.9768`** F1 / **`100%`** `UNKNOWN` specificity on `704` benchmark cases (`1.19 ms/Reel`).

### 3.3 Databases, Backend API, Auth & Web (`Sections 10, 11, 12, 13`)
- **Room `v7` & Supabase `001..006`**: `7` Room entities without SQLite `FOREIGN KEY` DDL or secondary indexes on `contentFingerprint`/`dateIso` (`exportSchema = false`). Supabase isolates every user table via `auth.uid()` RLS (`profile_scope` generated column in `004`, `user_combined_daily_stats` view in `005`, `profiles.appearance_preferences` in `006`, retired Meta tables scrubbed/locked via `REVOKE ALL`). Missing cloud parity for `SPONSORED_AD` counts/types and bidirectional device restore.
- **Backend (`backend/src/server.ts`, `:4000`)**: Exposes `GET /health`, `POST /api/v1/sync`, `GET|PUT /api/v1/preferences`, `GET /api/v1/export`, `DELETE /api/v1/profiles/:id`, `DELETE /api/v1/account`, `GET /api/v1/summary`; plus Deno Edge Functions (`meta-oauth-start` `410`, `meta-oauth-callback` `302`, `meta-oauth-disconnect`). Weaknesses: no CORS headers (blocking Web `/account/delete` cross-origin calls), raw `err.message` leaks, `DELETE /api/v1/account` misses `profiles` + `auth.users` deletion, and `recapAggregator.ts` coverage numerator mismatches `organicReels` denominator.
- **Authentication**: Local-first guest mode + Google Sign-In via Supabase implicit browser flow. **Critical gaps**: Android stores JWT plaintext in DataStore without refresh token capture (`~1h` expiry forces manual re-auth). Meta/IG credentials and cookies are **100% absent**.
- **Web App (`web/`, Next.js `15.5.29`, 13 routes)**: Hosts Sunset Social showcase, Dashboard (`Recharts`), `/recaps`, `/wrapped`, `/share/[id]`, `/auth`, `/privacy`, `/terms`, `/account/delete`. **Discrepancies vs Android**: Web `/auth`, `/account/delete`, `/recaps`, `/wrapped`, `/share/[id]`, `/privacy`, `/terms` still hardcode dark `bg-[#16161E]`/`text-white` styles onto light `--wz-bg` (`#FFF8F3`), `NO_FLASH_BOOTSTRAP` only pre-hydrates 5/14 themes, Web Wrapped only renders 3 text slides vs Android's 9-scene animated story, and `web` has 2 transitive `next`/`postcss` advisories.

### 3.4 Widgets, Wrapped, Onboarding & Theme Engine (`Sections 14, 16, 17, 18`)
- **Widgets**: 10 `AppWidgetProvider`s (`WrappizWidgetProviders.kt`) using classic `RemoteViews`, 6 grid XML layouts (`1×1`..`4×3`), API 31+ `SizeF` mapping, Sunset `previewLayout`, 6 background styles, `LruCache(28)` 22 illustrations, midnight rollover, and `v1.9.1` 1-tap `Turn Off`/`Turn On` permission toggle pill (`WidgetEnableAccessibilityActivity`). Old oversized empty counter bug is fully resolved; re-running `WidgetRuntimeInstrumentationTest` after `1.9.1` awaits emulator pass.
- **Wrapped**: Weekly / Monthly / Yearly cards launch root-level edge-to-edge `FullScreenWrappedPlayer`, sharing `WrappedStoryCanvasRenderer` 1:1 with `MediaCodec` `1080×1920` (fallback `720×1280`) 30 FPS H.264 MP4 export (`WrappedVideoRenderer`, max 3 cached MP4s, `48h` TTL).
- **Onboarding ("Lost in the Scrollverse")**: `32.0s` prerecorded Blender+Pillow+FFmpeg portrait MP4 (`3.90 MiB`) paired with real-time `12` alpha WebP Compose stickers (`92.55 KiB`), `ExoPlayer`, tap-reveal controls, and Reduced-Motion interactive deck fallback, scoped per install cleanly inside `context.noBackupFilesDir` (`InstallIntroStore`).
- **Themes & Design**: 14 free visual themes led by **Sunset Social** (`#FFF8F3` bg, `#E96649` primary, `#FFDCC8` hero, `#7D5F53` WCAG-adjusted muted text, `followSystemForcesLight = true`), `49` bundled SIL OFL 1.1 `.ttf` fonts (`6.51 MiB` Android) and `49` `.woff2` fonts (`1.52 MiB` Web).

### 3.5 Compatibility, Play Compliance, Security, Performance & Testing (`Sections 19–25`)
- **IRCTC & Banking Compatibility**: Live Moto Edge 50 Fusion (`Android 16`) tests proved IRCTC (`4.3.23`, Appdome) flags sideloaded debug WrappiZ (`"WrappiZ"`) in active/standby states while **exempting Play-installed BrainPal (`com.brainrot.android`, `capabilities=33`)**. Google Pay (`360.1.1`) & UTS launched cleanly under both (`PhonePe`/`Paytm` not installed; Signed Release / Play Internal Testing remains **Untested**). `UsageStatsManager` cannot detect per-Reel transitions without fake estimation.
- **Verification Summary (Executed `2026-12-15`)**:
  - Android Unit Tests: **`65/65` passed (`17` suites, `0` failed, `0` skipped)**.
  - Android Lint: **`0` errors, `75` warnings**.
  - APKs Built: Debug `78,654,103` B (`v2` signed, installed on `ZA222V2ZQX`); Release `12,499,600` B (R8 shrunk, **unsigned**).
  - Backend: **`tsc` OK, `12/12` tests passed, `0` npm vulnerabilities**.
  - Web: **`tsc` OK, `13/13` routes built, `2` transitive npm advisories (`next`/`postcss`)**.
  - Instrumentation (`connectedDebugAndroidTest`): Pre-toggle `5/5` on API 37 emulator (**stale**; post-`1.9.1`/`1.9.2` re-run & live 100-Reel `v1.9.2` device pass pending).

---

## 4. Top Priority Execution Order (Before Release)

1. Configure release keystore + CI lint/signed `bundleRelease` (`build.gradle.kts`, `.github/workflows/ci.yml`).
2. Validate `v1.9.2` live on `ZA222V2ZQX` (`>=100` Reels ground-truth + smooth scrolling) & re-run `connectedDebugAndroidTest` (`API 37` AVD).
3. Test signed Play Internal Testing build (Dev Options OFF) against IRCTC, Google Pay UPI, PhonePe, Paytm, and submit Google Play Accessibility Declaration + Demo Video.
4. Fix `MainViewModel` ad filter, `CloudSyncWorker` `@HiltWorker`, `BootCompletedReceiver` `profileId=null`, Web subpage contrast CSS tokens, Backend CORS + full `auth.users` deletion, and Android Keystore JWT / PKCE auth before public release.
