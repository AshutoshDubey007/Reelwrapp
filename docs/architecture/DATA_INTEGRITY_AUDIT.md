# Data Integrity Audit — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified in Room v7 schema, TrackingCoordinator, WrappedAnalyticsEngine, DataExportHelper, MainViewModel, and Backend`)

---

## 1. Investigation of Dec 12–14 Export Discrepancy

Earlier user testing (Dec 12–14, 2026) reported an export with:
- **`1,191`** recorded transitions vs **`549`** exported Reel records (`526` distinct fingerprints, `23` repeats)
- **`344` / `549` (`62.7%`)** `UNKNOWN` categories
- **`136`** records with durations under `1` second

*(Fixture status: The literal hardware JSON file from Dec 12–14 was absent on disk; conclusions below combine reported metrics with verified code inspection.)*

### Root-Cause Classification: Bug vs Legitimate Concept (**Verified**)

| Metric Pair | Legitimate Distinction vs Data Integrity Defect | Verified Code Root Cause & Current Fix (`v1.8.0` -> `v1.9.2`) |
|---|---|---|
| **`1,191` transitions vs `549` exported Reel records** | **Mixed (~45% Data Loss Bug + Repeated-Reel Grouping)**: Historically a major integrity bug caused lost `recognized_reels` rows; additionally, `recognized_reels` deduplicates repeats via `appearanceCount`. | **Pre-`v1.8.0` defect (`Verified`)**: `daily_stats.totalTransitions` incremented immediately at transition confirmation, while `recognized_reels` was only written at finalization (`finalizePendingReel`), dropping in-flight rows on same-ms switches (`activeReelStartedAtMs < signal.timestampMs`), `onServiceDisconnected`, or process kills. **Fix**: Atomic `ReelAppearanceEntity` (`unique appearanceUuid`, `transitionGenerationId`) + `DailyStatEntity` transaction on confirmation; `DataExportHelper.buildExportJson` now exports both `recognized_reels` and individual `appearances` rows. |
| **`526` distinct fingerprints vs `549` Reel records** | **Legitimate Concept** (with weak-signal caveat): Multiple appearances matching the same fingerprint increment `appearanceCount`, OR two unidentified (`unidentified:<hash8>`) stubs could previously diverge/collide. | `MetadataFingerprintEngine` merges `EXACT_REEL_ID_MATCH` and `PROBABLE_METADATA_MATCH` (`Jaccard >= 0.45`, `score >= 0.72`) onto one `RecognizedReelEntity` while adding individual rows in `reel_appearances`. |
| **`344` (`62.7%`) `UNKNOWN` categories** | **Classifier & Extraction Defect (Historical)**: Background audio, missed creator handles, Devanagari `\p{M}` truncation, and conservative rules suppressed coverage to `37.3%`. | Upgraded to 5-layer `v2.0-hybrid` classifier + `\p{M}` fix + creator handle scoring (`89.77%` benchmark coverage on 704 test cases; **live hardware caption coverage still Untested**). |
| **`136` records under `1` second** | **Mixed (Bounce Bug + Valid Quick Skips)**: `ViewPager2` deceleration bounce events previously created phantom `<1s` transitions, whereas genuine quick `<1s` swipes also happen legitimately. | Bounce events blocked (`fromIndex == toIndex` + fling settle cooldowns); genuine quick swipes remain preserved via monotonic duration (`>=0ms`) without artificial floor deletion. |
| **Systematic `+2` per Reel (`1.9.2` report)** | **Genuine State Machine Defect (`Verified`)**: Re-reproduced in `TrackingIntegrityAndClassificationTest` (`expected: 2, but was: 3`). | Fixed `isStaleOutgoingEcho` + `!currentReelNeedsIdentityCapture && elapsed >= rapidMinMs` + `isRedundantFlingIndexEcho`. **Pending live IG device re-check**. |

---

## 2. Authoritative Sources of Truth & Counter Drift Audit

| Statistic | Intended Source of Truth | Secondary / Derived Counters | Drift Risk (**Verified Analysis**) |
|---|---|---|---|
| **Daily Reel Count (`todayReelsCount`)** | `daily_stats.totalTransitions` (summed across legacy + `UNASSIGNED` rows for `dateIso`) | `TrackingCoordinator.authoritativeTodayCount`, `LiveTrackingStatus.todayReelsCount`, `reel_appearances` rows (`contentType != SPONSORED_AD`) | **Low-Medium Risk**: Confirmed organically inside `withTransaction` (`TrackingCoordinator:1818`). `authoritativeTodayCount` is an in-memory mirror reset on process restart from `daily_stats` + `recognized_reels`; if `BootCompletedReceiver` logs gaps to `prefs.activeProfileId` (`BootCompletedReceiver:40`), `trackingGapsCount` can hit a legacy row instead of `UNASSIGNED`. |
| **Total / Weekly / Monthly / Yearly Counts** | `daily_stats.totalTransitions` (filtered by `dateIso`), fallback `recognized_reels.sumOf { appearanceCount }` (`WrappedAnalyticsEngine:140-141`) | `recognized_reels` (`lastSeenMs` window), `reel_appearances` | **Medium Risk (`Verified`)**: `WrappedAnalyticsEngine.filterByPeriod()` filters `daily_stats` by `dateIso` string (`YYYY-MM-DD`) and `recognized_reels` by `lastSeenMs`! Because a recurring Reel re-watched across two different months updates its single `RecognizedReelEntity.lastSeenMs`, `recognized_reels` attributes ALL historical `appearanceCount` views of that repeated Reel to the *latest* month, whereas `daily_stats` splits transitions by actual date (`YYYY-MM-DD`). `WrappedAnalyticsEngine` uses `daily_stats` for `totalTransitions` & `totalDurationMs`, avoiding transition count drift, **but** category/creator breakdowns use `recognized_reels.appearanceCount` rather than summing `reel_appearances` per date window! |
| **Viewing Duration** | Active monotonic intervals (`SystemClock.elapsedRealtime()`) accumulated into `daily_stats.totalDurationMs` & `reel_appearances.monotonicDurationMs` | `TrackingCoordinator.authoritativeTodayDurationMs`, live tick timer | **Low Risk**: Properly paused on comments/shares/DMs/screen lock; backward NTP clock safe (`TrackingIntegrityAndClassificationTest` passed). |
| **Distinct Reels** | `recognized_reels` rows (`contentType != 'SPONSORED_AD'`), distinct `contentFingerprint` | `DebugDiagnosticsState.distinctFingerprintsCount` (only scans cached recent 120 reels!) | **Minor UI/Diag Drift**: Diagnostics distinct count uses `recentReelsCache` (`LIMIT 120`), not full table SQL `COUNT(DISTINCT content_fingerprint)`. |
| **Top Creators / Audio / Categories** | `WrappedAnalyticsEngine` (`filter { contentType != "SPONSORED_AD" }`) & `RecognizedReelDao` SQL queries | **`MainViewModel.recentReels`, `topCreators`, `topAudio`, `topGenres`** | **Verified Bug (`High`)**: `MainViewModel.kt:72,112,150-177` aggregates from `reelDao.observeAllReels()` **without filtering `contentType != "SPONSORED_AD"`**. Consequently, `InsightsScreen` lists (`recentReels`, `topCreators`, `topGenres`) and JSON exports (`mainActivity` passes `recentReels`) can receive `SPONSORED_AD` rows even though `WrappedAnalyticsEngine` excludes them! *(Note: `DataExportHelper` itself filters `reels.filter { it.contentType != "SPONSORED_AD" }`.)* |
| **Scroll DNA** | `WrappedAnalyticsEngine.buildRecap()` (`sessions` hourly dist + classified genres) | Gated behind `>= 8` total, `>= 5` classified, `>= 35%` coverage | **Verified**: Honest `"Your Scroll DNA is still taking shape."` fallback prevents premature labels. |
| **Active Streaks** | `WidgetDataRepository` (Room consecutive `dateIso` days with `totalTransitions > 0`) | Displayed in `DAILY_STREAK` widget (`WidgetRuntimeInstrumentationTest`) | **Verified**: Derived dynamically from Room `daily_stats`; fails gracefully to `0d`. |
| **Backend Coverage `%` Metric** | `backend/src/recapAggregator.ts:76-87` | `creatorCoveragePercent`, `audioCoveragePercent`, `genreCoveragePercent` | **Verified Bug (`Low`)**: Numerator runs on `reels` (which could include ads if called directly) divided by `uniqueMetadataRecords` (`organicReels.length`). |
