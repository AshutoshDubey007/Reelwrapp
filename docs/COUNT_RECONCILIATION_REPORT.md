# Count Reconciliation Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: 1:1 Consistency across Accessibility Detection -> `TrackingCoordinator` -> Room (`reel_appearances`, `recognized_reels`, `daily_stats`) -> Home Dashboard -> Launcher Widgets -> Insights -> Wrapped -> JSON Export.

---

## 1. Pipeline Audit Findings

1. **Historical Divergence (`1,191` transitions vs `549` exported records)**:
   - `daily_stats.totalTransitions` incremented immediately when a transition fired, while `recognized_reels` + `reel_appearances` only inserted later on the *next* transition (`activeReelStartedAtMs < signal.timestampMs`) or `sessionEnded`.
   - Service disconnects, equal-timestamp rapid events, and bounce transitions left `daily_stats.totalTransitions` higher than persisted `recognized_reels` rows, while `DataExportHelper` exported `recognized_reels` (which collapsed repeats via `appearanceCount++`).
2. **Observable Separated Counters Implemented (`DebugDiagnosticsState`)**:
   - Raw Accessibility events (`rawEventCount`)
   - Candidate transitions (`candidateTransitionsCount`)
   - Confirmed organic transitions / appearances (`acceptedTransitionsCount`, `confirmedOrganicAppearances`)
   - Distinct content fingerprints (`distinctFingerprintsCount`)
   - Rejected duplicate / bounce transitions (`rejectedDuplicatesCount`)
   - Rejected non-Reels (`rejectedNonReelsCount`)
   - Sponsored ads (`adDetectedCount`, `adReconciledCount`)
   - Unresolved candidates (`unresolvedTransitionsCount`)

---

## 2. Authoritative Reconciliation Guarantees

- **Idempotent DB Appearance Ledger (`ReelAppearanceEntity`)**: Added `@Index(value = ["appearanceUuid"], unique = true)` (`MIGRATION_6_7`) and `appearanceDao.insertIdempotent(...)`. Duplicate accessibility/retry signals cannot insert duplicate rows.
- **Atomic Confirmation Transaction**: Inside `TrackingCoordinator.processSignalSequentially`, confirming a new Reel executes `dailyStatDao.upsert(...)` and `appearanceDao.insertIdempotent(...)` in **one single `database.withTransaction`**.
- **Consistent Export Reconciliation (`DataExportHelper.buildExportJson`)**:
  - Exports both `reels` (`recognized_reels`) and `appearances` (`reel_appearances`) alongside `confirmedOrganicAppearances`, `totalTransitions`, `exportedReelRecordsCount`, `distinctContentFingerprints`, `repeatedAppearances`, `classifiedAppearancesCount`, `unclassifiedAppearancesCount`, `classificationCoveragePercent`, `subSecondAppearancesCount`, and `sponsoredAdsCount`.
- **Single Source Across Surfaces**: Home (`dailyStats` / `todayReelsCount`), Widgets (`WidgetDataRepository`), Insights, Wrapped (`WrappedStoryTimeline`), and `DataExportHelper` read from the same transactionally reconciled Room tables (`MainViewModel` exposes `allAppearances` alongside `recentReels`, removing the old truncated export disconnect).

---

## 3. Verification Results

- **Robolectric End-to-End Reconciliation (`TrackingIntegrityAndClassificationTest.rapidScrollStress20to250Reconciles`)**: Across **`20`, `50`, `100`, and `250`** rapid transitions (plus injected `A -> B -> A` repeats and bounce events), **100% matched**:
  `todayReelsCount == reel_appearances.size == sum(daily_stats.totalTransitions) == sum(recognized_reels.appearanceCount) == exportedJson.confirmedOrganicAppearances == exportedJson.appearances.length()`.
- **Pending**: Physical-device manual ground-truth run (`>=100` live Reels) & live JSON export comparison (`adb devices -l` empty).
