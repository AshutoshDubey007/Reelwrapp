# Test Report — WrappiZ (ReelWrapped)

**Last Verified**: 2026-12-15  
**Scope**: Scroll-Time Accessibility Burst Throttling (`ReelsEventThrottle`), Overlay Render Diffing (`ScrollIslandController`), `+2` Fling-Settle Double-Count Fix (`ReelsStateMachine`), 1-Tap Widget Permission Toggle, and Tracking Integrity (`MIGRATION_6_7` + `appearanceUuid`)

## 1. Android Automated Unit Tests, Instrumentation Suite, Lint & Release Builds

Executed after final code and test edits via `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --no-daemon` and `.\gradlew.bat assembleRelease --no-daemon` (JDK `21.0.13.1+2`, Gradle `8.13`, AGP `8.9.1`, `compileSdk 36`, `targetSdk 36`, `minSdk 29`):
- **Result (`testDebugUnitTest lintDebug assembleDebug` + `assembleRelease`)**: `BUILD SUCCESSFUL` (`3m 19s` + `3m 27s`), **0 compiler errors** (2026-12-15).
- **Unit Tests (`testDebugUnitTest`)**: **65/65 test cases passed across 17 suites, 0 failures, 0 errors, 0 skipped** (including 3 new regression tests for `ViewPager2` fling-settle `+2` prevention, delayed index catch-up deduplication, and `ReelsEventThrottle` burst filtering).
- **Classification Benchmark (`ClassificationBenchmarkTest`)**: Evaluated across **704** held-out EN/HI/Hinglish examples (`27` categories): **`97.16%` acceptable accuracy**, **`0.9768` Macro F1**, **`0.9844` Macro Precision**, **`100.0%` `UNKNOWN` specificity (`0` generic-viral FP)**, **`89.77%` coverage**, **`1.19 ms/Reel`**.
- **Instrumentation Tests (`androidTest/`, `connectedDebugAndroidTest`)**: **5/5 PASSED** on `Medium_Phone_API_37.0(AVD) - 17` on the pre-toggle widget build (`WrappizInstrumentedTest` `3/3`, `WidgetRuntimeInstrumentationTest` `2/2`); `WidgetRuntimeInstrumentationTest` was subsequently extended for `ACTION_TOGGLE_TRACKING` + `widget_toggle_pill` and compiled cleanly during the build (`androidTest` re-run on emulator pending next emulator session). Updated `app-debug.apk` installed onto `ZA222V2ZQX` (`motorola_edge_50_fusion`).

| Test Suite | Test Cases | Passed | Failed / Skipped | Notes |
|---|---|---|---|---|
| `com.reelwrapped.app.AccountAttributionTest` | 4 | 4 | 0 / 0 | Legacy state transition & creator-handle exclusion coverage |
| `com.reelwrapped.app.AnimatedShareAndWidgetTest` | 6 | 6 | 0 / 0 | Native Skia rendering across 14 themes × 3 aspects, Hindi/zero/huge counts, `pruneOldExports`, MP4 `CancellationException`, independent `WidgetConfigStore`, 17 dynamic theme illustrations, 8 widget `RemoteViews`, privacy mode & deep links |
| `com.reelwrapped.app.auth.MetaUnifiedLoginTest` | 2 | 2 | 0 / 0 | Meta OAuth retirement, Google OAuth URL construction, JWT `sub` extraction, Google account ownership conflict detection |
| `com.reelwrapped.app.AutonomousTrackingPolicyTest` | 1 | 1 | 0 / 0 | `floatingCounterEnabled` default `false`, `shouldShowScrollIsland` gating |
| `com.reelwrapped.app.ClassificationBenchmarkTest` | 1 | 1 | 0 / 0 | 704-item EN/HI/Hinglish ablation benchmark (`Layer A+B` `0.9683` F1, `Layer C` `0.6106` F1, `Full Hybrid` `0.9768` F1) + Section 5 checks |
| `com.reelwrapped.app.FullscreenIntroAndWrappedTest` | 2 | 2 | 0 / 0 | `InstallIntroStore` (`noBackupFilesDir` + `firstInstallTime` fresh install, restart, auth independence, APK update migration, backup restore guard, uninstall/reinstall, clear data), clean `FINAL_CARD` without technical/creator leaks across 3 periods × 14 themes |
| `com.reelwrapped.app.GenreClassifierTest` | 2 | 2 | 0 / 0 | EN/HI/Hinglish + Hindi `#फिटनेस`, all 7 mandatory Section 5 examples, CamelCase/glued `#WorkoutRoutine #machinlearning`, creator history override & assist |
| `com.reelwrapped.app.MetadataExtractorTest` | 2 | 2 | 0 / 0 | NBSP `@username`, middle-dot audio, `... more` cleanup, `0:14 · Follow` audio rejection, Hindi hashtag `#फिटनेस` `\p{M}`, coverage `0.8f` |
| `com.reelwrapped.app.MetadataFingerprintEngineTest` | 1 | 1 | 0 / 0 | Distinguishes `EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, collision avoidance, and `UNIDENTIFIED` |
| `com.reelwrapped.app.P0ReelAccuracyAndAdMatrixTest` | 8 | 8 | 0 / 0 | All Section 19 comment/share/caption/Reel A-B-A/ad sequences, paid partnership vs inserted ad separation, end-to-end `TrackingCoordinator` delayed-ad idempotent reconciliation (`2 -> 1`), Room `MIGRATION_5_6`, and `WrappedAnalyticsEngine` ad exclusion |
| `com.reelwrapped.app.Phase13RegressionTest` | 4 | 4 | 0 / 0 | Dashboard/Home/Inline-dedup/DM-link Reel transitions + false-positive immunity, compact widget formatting (`1.25K`/`125.5K`/`2h 45m`) & 4 layout sizes across all 8 types, Profile display-name DataStore persistence, 3-period Wrapped timeline (`WEEKLY`/`MONTHLY`/`YEARLY`), leap-year Feb 29, adaptive scene omission, 14-theme Skia Canvas renders, MP4 cache invalidation & pruning, lightweight recap notifier |
| `com.reelwrapped.app.ReelsStateMachineTest` | 1 | 1 | 0 / 0 | Reels entry, home feed/DM/loop filtering, null-root & ViewPager2 recovery, cancelled swipe rejection, delayed swap confirmation |
| `com.reelwrapped.app.ScrollverseIntroTest` | 5 | 5 | 0 / 0 | 6-scene `32,000 ms` continuous timeline, timestamp boundary scrubbing, Finale CTA visibility threshold (`28,500 ms` / Deck index 5), Reduced-Motion & decoder-error fallback flags, `40/25/20/15%` DNA unity sum, DataStore `hasSeenScrollverseIntro` persistence |
| `com.reelwrapped.app.TrackingIntegrityAndClassificationTest` | 8 | 8 | 0 / 0 | Generation-isolated `ViewPager2` residue stripping & missing metadata, monotonic active-interval suspension across Comments + backward wall clock safety + `<1s` preservation, `20`/`50`/`100`/`250` rapid-scroll DB & JSON export 1:1 reconciliation, flirt/gym-comedy/background-music/AI-comedy traps & Scroll DNA `"Your Scroll DNA is still taking shape."`, idempotent `appearanceUuid` + `MIGRATION_6_7` & `.bak` upgrade, `ViewPager2` fling-settle `+2` prevention, delayed index catch-up dedup, `ReelsEventThrottle` burst suppression |
| `com.reelwrapped.app.WrappedAnalyticsEngineTest` | 3 | 3 | 0 / 0 | Scroll DNA, Audio Era, category evolution, documented `% of classified` vs `% of all detected`, sparse-metadata `eraTitle = null` honesty |
| `com.reelwrapped.app.WrappizRegressionSuiteTest` | 9 | 9 | 0 / 0 | Swipes, Room isolation, Scroll Island, ZIP security, `Stop Tracking` `disableSelf()`, XML minimal capabilities, `MIGRATION_4_5` (`4 -> 5`), `userCorrected = true` persistence & `<0.65` creator history exclusion |
| `com.reelwrapped.app.WrappizThemeEngineTest` | 6 | 6 | 0 / 0 | All 14 themes (`SUNSET_SOCIAL` default), 14 typography profiles + Devanagari, DataStore migration, PNG rendering, state continuity |

### Android Instrumentation APK (`connectedDebugAndroidTest` — `5/5` Passed on `Medium_Phone_API_37.0(AVD) - 17`)
- `WrappizInstrumentedTest.databaseMigrationsPreserveLegacyRecordsAsUnassigned`: **PASS**
- `WrappizInstrumentedTest.stateMachineFiltersHomeFeedAndCountsReelsOnAndroidRuntime`: **PASS**
- `WrappizInstrumentedTest.themeRegistryAndPreferencesWorkAcrossAllFourteenThemes`: **PASS**
- `WidgetRuntimeInstrumentationTest.allTenWidgetProvidersRegisteredAndInflateAcrossSixSizesOnDevice`: **PASS** (`10` providers × `6` sizes × `6` background styles + `SizeF` mapping)
- `WidgetRuntimeInstrumentationTest.roomSnapshotAndConfigStoreVerifyZeroStateLargeCountsStreaksAndRolloverOnDevice`: **PASS** (`0` empty state, `125,450` -> `125.5K` + TalkBack exact `"125,450"`, `29` filtered ads, `3d` streak, `WidgetDateChangeReceiver` `ACTION_DATE_CHANGED`)

### Android Lint (`lintDebug`)
- **Result (`2026-12-15`)**: **0 errors, 75 warnings** (`0` lint errors introduced).

### Android Build Artifacts Verified (`2026-12-15`)
- `android/app/build/outputs/apk/debug/app-debug.apk`: **78,654,103 bytes (75.01 MB)** (`sha256: cafa06d2a9748c887a282b1f5bc9c919e3fd3669739dff1907c004060974308c`)
- `android/app/build/outputs/apk/release/app-release-unsigned.apk` (R8 minified + resource-shrunk): **12,499,600 bytes (11.92 MB)** (`sha256: cc1866c271c415d879749a13d5f0798e90995b226030ec162e0cf21ae6e1e511`)
- `android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`, `app-debug.aab`, `app-release.aab`: built in prior `2026-12-11` pass (not re-invoked in this `2026-12-14` run).

---

## 2. Backend Checks (`backend/`, re-verified 2026-12-11)

- **Build & Unit Tests** (`npm.cmd run build; npm.cmd test`):
  - `tsc`: exited `0`.
  - `node --test dist/tests/*.test.js`: **12/12 passed, 0 failed, 0 skipped** (`326.95 ms`), including optional `contentType` validation and `SPONSORED_AD` exclusion in `aggregateRecapFromRecords`.
- **Dependency Security Audit** (`2026-12-11` prior `npm.cmd audit --json`, unchanged): **0 vulnerabilities**.

---

## 3. Web Checks (`web/`, 2026-12-10)

- **TypeScript & Production Build** (`npx.cmd tsc --noEmit; npm.cmd run build` with `BypassSandbox: true` after sandbox `mkdir .next\server\app\... EPERM`):
  - `tsc --noEmit`: exited `0`.
  - `next build` (Next.js `15.5.29`): **13/13 routes built cleanly** (self-hosted WOFF2 fonts, Sunset Social default showcase, 14-theme switcher, account-switch cache isolation).
- **Dependency Security Audit** (`npm.cmd audit --json`):
  - **2 advisories** (`1` moderate `next`, `1` high bundled `postcss <=8.5.22`: `GHSA-qx2v-qp2m-jg93`, `GHSA-6g55-p6wh-862q`, `GHSA-fxqj-rqcc-2cmp`, `GHSA-r28c-9q8g-f849`); fix requires breaking major `next@16.5.1`; PostCSS only runs at build time on static repo CSS ([SECURITY_AUDIT.md](SECURITY_AUDIT.md)).

---

## 4. Hardware & External Status

- **Physical Device (`motorola edge 50 fusion`, Android 16, `2026-12-10`)**: Verified **IRCTC Rail Connect (`4.3.23`)** `"Accessibility Permission detected"` bottom sheet listing `"WrappiZ"` while `ReelsAccessibilityService` was enabled, confirmed clearing of `"WrappiZ"` when disabled (`enabled_accessibility_services = null`), and observed Google Pay (`360.1.1`) & UTS opening cleanly (`task-1482`, `task-1492`, `task-1497`, `task-1501` in [ACCESSIBILITY_COMPATIBILITY_REPORT.md](ACCESSIBILITY_COMPATIBILITY_REPORT.md)). Wireless ADB later disconnected (`adb devices -l` now empty), so `connectedDebugAndroidTest` and post-fix APK testing remain **PENDING**.
- **Supabase CLI**: Pending owner login & approval before applying `005` and `006` to `dpcemlgmpbfnrbcwrpro`.
- **Signing Keystore**: `KEYSTORE_PATH` unset (`False`).
