# Testing & Verification Architecture Report — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Freshly executed commands today across Android Unit/Lint/Build, Backend, Web, and REA`)

---

## 1. Executed Test Suites & Observed Outputs (`2026-12-15`)

### 1.1 Android Unit Tests (`.\gradlew.bat testDebugUnitTest --no-daemon`)
- **Result**: **`BUILD SUCCESSFUL`** (`65/65` tests passed across `17` suites, `0` failures, `0` skipped).
- **Per-Suite Inventory**:
  - `AccountAttributionTest`: `4/4`
  - `AnimatedShareAndWidgetTest`: `6/6`
  - `AutonomousTrackingPolicyTest`: `1/1`
  - `ClassificationBenchmarkTest`: `1/1` (`704` multilingual cases: `97.16%` acc, `0.9768` Macro F1, `100%` UNK specificity)
  - `FullscreenIntroAndWrappedTest`: `2/2`
  - `GenreClassifierTest`: `2/2`
  - `MetadataExtractorTest`: `2/2`
  - `MetadataFingerprintEngineTest`: `1/1`
  - `MetaUnifiedLoginTest` (`com.reelwrapped.app.auth`): `2/2`
  - `P0ReelAccuracyAndAdMatrixTest`: `8/8` (comment matrix, ad vs paid partnership, delayed-ad idempotent reconciliation, `MIGRATION_5_6`, `280ms` rapid recycled pager stress)
  - `Phase13RegressionTest`: `4/4` (Home/Explore/DM-link Reels, inline dedup, 14-theme Skia PNGs, 3-period Wrapped, leap-year Feb 29)
  - `ReelsStateMachineTest`: `1/1` (`20` Home feed + `10` DM + `20` rapid + null-root + profile/scrubber)
  - `ScrollverseIntroTest`: `5/5` (`32s` timeline, deck fallback, CTA reveal, `hasSeenScrollverseIntro`)
  - `TrackingIntegrityAndClassificationTest`: `8/8` (`PoisonSignature`, monotonic clock, `20/50/100/250` rapid-scroll DB/JSON parity, flirt/gym/AI traps, `MIGRATION_6_7` + `.bak`, **`v1.9.2` fling-settle `+2` regression**, **delayed index catch-up dedup**, **`ReelsEventThrottle` burst filtering**)
  - `WrappedAnalyticsEngineTest`: `3/3`
  - `WrappizRegressionSuiteTest`: `9/9` (`Stop Tracking` `disableSelf()`, XML minimal check, `MIGRATION_4_5`, `userCorrected`)
  - `WrappizThemeEngineTest`: `6/6` (14 themes, 49 TTFs, Devanagari routing, DataStore migration)

### 1.2 Android Lint & Build (`lintDebug`, `assembleDebug`, `assembleRelease`)
- **`lintDebug`**: **`0` Errors**, **`75` Warnings** (`lint-results-debug.xml`).
- **`assembleDebug`**: `BUILD SUCCESSFUL` (`78,654,103` B / `75.01 MiB`, `v2` signed).
- **`assembleRelease`**: `BUILD SUCCESSFUL` (`12,499,600` B / `11.92 MiB`, R8 minified, unsigned).

### 1.3 Backend (`backend/`: `npm.cmd run build; npm.cmd test; npm.cmd audit --json`)
- **`tsc`**: Exited `0`.
- **`node --test dist/tests/*.test.js`**: **`12/12` passed** (`414.84 ms`, `0` failed, `0` skipped) covering `metaUnifiedLogin` (`5`), `recapAggregator` (`3`), `securityAndSync` (`4`).
- **`npm audit`**: **`0` vulnerabilities**.

### 1.4 Web (`web/`: `npx.cmd tsc --noEmit; npm.cmd run build; npm.cmd audit`)
- **`tsc --noEmit` & `next build` (`15.5.29`)**: Exited `0`; **`13/13` routes built** (`/`, `/_not-found`, `/account/delete`, `/auth`, `/dashboard`, `/privacy`, `/recaps`, `/robots.txt`, `/share/[id]`, `/sitemap.xml`, `/terms`, `/wrapped`).
- **`npm audit`**: Exit code `1` — **2 transitive advisories** (`1` moderate `next`, `1` high `postcss <=8.5.22`, requires major `next@16.5.1`). *(Note: `next lint` script was NOT separately run.)*

---

## 2. Historical & Pending / Unexecuted Tests (**Honest Gap Reporting**)

| Suite / Verification | Status Today (`2026-12-15`) | Notes |
|---|---|---|
| **Android Instrumentation (`connectedDebugAndroidTest`)** | **Stale / Not Re-Run Today** | Passed `5/5` on `Medium_Phone_API_37.0` prior to `v1.9.1` & `v1.9.2` edits (`WrappizInstrumentedTest` `3/3` + `WidgetRuntimeInstrumentationTest` `2/2`); `WidgetRuntimeInstrumentationTest` was extended for `ACTION_TOGGLE_TRACKING` (`v1.9.1`) and compiled into `app-debug-androidTest.apk` (`2026-12-14 23:31`), **NOT yet re-executed after `1.9.1` or `1.9.2`**. *(Warning: Never run `WrappizInstrumentedTest` on the owner's personal `ZA222V2ZQX` because it clears/mutates live prefs & DB — use AVD emulator.)* |
| **Live Physical-Device `1.9.2` Scroll Smoothness & `>=100` Reel Counter Audit** | **Pending Owner Re-Test on `ZA222V2ZQX`** | Updated `v1.9.2` `app-debug.apk` installed cleanly via ADB onto `ZA222V2ZQX`, but live human Instagram Reels scrolling ground-truth precision/recall & scroll fluidity check await owner feedback. |
| **PhonePe, Paytm, BHIM, Live UPI PIN, & Signed Play Internal IRCTC Check** | **Untested** | Only IRCTC/GPay/UTS/SwaRail on sideloaded debug build have prior live evidence (`2026-12-10`). |
| **Web E2E / UI Contrast Tests** | **Not Implemented** | `web/` has zero Playwright/Vitest/Jest UI tests. |
