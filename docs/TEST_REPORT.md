# Test Report — WrappiZ (ReelWrapped)

**Last Verified**: 2026-12-11  
**Scope**: 5-Layer Hybrid On-Device Classification (`2.0-hybrid`), Metadata Extraction (`\p{M}` Devanagari fix), Room `v5` Migration, Bounded Async Lifecycle, Scroll DNA Insights & Wrapped Honesty

## 1. Android Automated Unit Tests, Instrumentation Build, Lint & Release Builds

Executed after final code and test edits via `.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon` (Microsoft OpenJDK `21.0.13.1+2`, Gradle `8.13`, AGP `8.9.1`, `compileSdk 36`, `targetSdk 36`, `minSdk 29`):
- **Result**: `BUILD SUCCESSFUL` in `2m 55s` (`158 actionable tasks: 20 executed, 138 up-to-date`)
- **Unit Tests (`testDebugUnitTest`)**: **31/31 test cases passed across 11 suites, 0 failures, 0 errors, 0 skipped.**
- **Classification Benchmark (`ClassificationBenchmarkTest`)**: Evaluated across **704** held-out EN/HI/Hinglish examples (`27` categories): **`97.16%` acceptable accuracy**, **`0.9768` Macro F1**, **`100.0%` `UNKNOWN` specificity (`0` generic-viral FP)**, **`89.77%` coverage**, **`0.68 ms/Reel`**.
- **Instrumentation Tests (`androidTest/`, `connectedDebugAndroidTest`)**: **3/3 test methods PASSED** on physical `motorola edge 50 fusion - 16` in an earlier session (`0` failures, `0` errors, `0` skipped); re-running `connectedDebugAndroidTest` on the latest `66,466,629`-byte build (`Room v5` migration) is **PENDING ADB reconnection** (`adb devices -l` empty).

| Test Suite | Test Cases | Passed | Failed / Skipped | Notes |
|---|---|---|---|---|
| `com.reelwrapped.app.AccountAttributionTest` | 4 | 4 | 0 / 0 | Legacy state transition & creator-handle exclusion coverage |
| `com.reelwrapped.app.auth.MetaUnifiedLoginTest` | 2 | 2 | 0 / 0 | Meta OAuth retirement, Google OAuth URL construction, JWT `sub` extraction, Google account ownership conflict detection |
| `com.reelwrapped.app.AutonomousTrackingPolicyTest` | 1 | 1 | 0 / 0 | `floatingCounterEnabled` default `false`, `shouldShowScrollIsland` gating |
| `com.reelwrapped.app.ClassificationBenchmarkTest` | 1 | 1 | 0 / 0 | 704-item EN/HI/Hinglish ablation benchmark (`Layer A+B` `0.9683` F1, `Layer C` `0.6106` F1, `Full Hybrid` `0.9768` F1) + Section 5 checks |
| `com.reelwrapped.app.GenreClassifierTest` | 2 | 2 | 0 / 0 | EN/HI/Hinglish + Hindi `#फिटनेस`, all 7 mandatory Section 5 examples, CamelCase/glued `#WorkoutRoutine #machinlearning`, creator history override & assist |
| `com.reelwrapped.app.MetadataExtractorTest` | 2 | 2 | 0 / 0 | NBSP `@username`, middle-dot audio, `... more` cleanup, `0:14 · Follow` audio rejection, Hindi hashtag `#फिटनेस` `\p{M}`, coverage `0.8f` |
| `com.reelwrapped.app.MetadataFingerprintEngineTest` | 1 | 1 | 0 / 0 | Distinguishes `EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, collision avoidance, and `UNIDENTIFIED` |
| `com.reelwrapped.app.ReelsStateMachineTest` | 1 | 1 | 0 / 0 | Reels entry, home feed/DM/loop filtering, null-root & ViewPager2 recovery, cancelled swipe rejection, delayed swap confirmation |
| `com.reelwrapped.app.WrappedAnalyticsEngineTest` | 2 | 2 | 0 / 0 | Scroll DNA, Audio Era, category evolution, documented `% of classified` vs `% of all detected`, sparse-metadata `eraTitle = null` honesty |
| `com.reelwrapped.app.WrappizRegressionSuiteTest` | 9 | 9 | 0 / 0 | Swipes, Room isolation, Scroll Island, ZIP security, `Stop Tracking` `disableSelf()`, XML minimal capabilities, `MIGRATION_4_5` (`4 -> 5`), `userCorrected = true` persistence & `<0.65` creator history exclusion |
| `com.reelwrapped.app.WrappizThemeEngineTest` | 6 | 6 | 0 / 0 | All 14 themes (`SUNSET_SOCIAL` default), 14 typography profiles + Devanagari, DataStore migration, PNG rendering, state continuity |

### Android Instrumentation APK (`WrappizInstrumentedTest` — Compiled for latest build; prior hardware pass on `motorola edge 50 fusion - 16`)
- `databaseMigrationsPreserveLegacyRecordsAsUnassigned`: **Compiled (`MIGRATION_4_5` registered); physical re-run PENDING ADB**
- `stateMachineFiltersHomeFeedAndCountsReelsOnAndroidRuntime`: **Compiled; prior hardware PASS**
- `themeRegistryAndPreferencesWorkAcrossAllFourteenThemes`: **Compiled; prior hardware PASS**

### Android Lint (`lintDebug`)
- **Result**: **0 errors, 45 warnings** (`GradleDependency` 42, `AndroidGradlePluginVersion` 3).

### Android Build Artifacts Verified
- `android/app/build/outputs/apk/debug/app-debug.apk`: **66,466,629 bytes (63.39 MB)** (`sha256: db0369a557591a9374764e2720457073bede8cb3a49f2066c27919413b85154d`)
- `android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`: **4,052,723 bytes (3.86 MB)** (`sha256: c9d90989ebd466bb85180430e0d5860ba93142e6cc9e864516b2a61e0794729c`)
- `android/app/build/outputs/bundle/debug/app-debug.aab`: **19,398,799 bytes (18.50 MB)** (`sha256: 8feb9607bf0e1a700308ea14d816940e71e4c4bf63c5f6d838a950c0855cd4d9`)
- `android/app/build/outputs/apk/release/app-release-unsigned.apk` (R8 minified + resource-shrunk): **6,460,608 bytes (6.16 MB)** (`sha256: b79bc5d6560b61b597ba468a93c0e2eb8cab8c159ed4b1468094be9543064ec6`)
- `android/app/build/outputs/bundle/release/app-release.aab` (R8 minified + resource-shrunk): **7,350,034 bytes (7.01 MB)** (`sha256: 7d5cd8e74274746a1f47b4e0aa05e216c56e7949698f0d6908c941cd92b253f1`)
  *(Verified `49/49` `.ttf` fonts retained, `0` debug `"decision screen="` strings & `0` forbidden APIs in release `classes*.dex`; unsigned because `KEYSTORE_PATH` et al. are unset.)*

---

## 2. Backend Checks (`backend/`, unchanged in Android classification phase; last run 2026-12-10)

- **Build & Unit Tests** (`npm.cmd run build; npm.cmd test`):
  - `tsc`: exited `0`.
  - `node --test dist/tests/*.test.js`: **11/11 passed, 0 failed, 0 skipped** (`1,746.01 ms`), including Sunset Social & 14-theme allowlist/fallback validation.
- **Dependency Security Audit** (`npm.cmd audit --json`): **0 vulnerabilities**.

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
