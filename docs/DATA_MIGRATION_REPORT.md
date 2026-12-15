# Data Preservation & Migration Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Non-destructive Room upgrade `v6 -> v7` (`MIGRATION_6_7`), safety SQLite backup before schema upgrade, unique appearance deduplication index, and legacy history preservation.

---

## 1. Schema Upgrade (`ReelWrappedDatabase` `version = 7`)

- **Pre-Upgrade File Backup (`ReelWrappedDatabase.createBackupBeforeUpgradeIfNeeded`)**: Copies existing `reelwrapped_poc.db` to `Context.filesDir/backups/reelwrapped_poc.db_pre_v7.bak` before Room executes schema migrations whenever an existing database file is present.
- **Unified Migration Registry (`ReelWrappedDatabase.open` / `ALL_MIGRATIONS`)**: Consolidated `DatabaseModule`, `CloudSyncWorker`, `WidgetStudioScreen`, `WrappizWidgetProviders`, and `WrappizInstrumentedTest` onto `ALL_MIGRATIONS` (`MIGRATION_2_3`..`MIGRATION_6_7`) to eliminate mismatched DB builder risks.
- **`MIGRATION_6_7` Changes (Zero Row Deletions / Zero Rewrites)**:
  - `recognized_reels`: Added `transitionGenerationId INTEGER NOT NULL DEFAULT 0`, `metadataCompleteness TEXT NOT NULL DEFAULT 'LEGACY_UNSCORED'`, and `reelDetectionConfidence REAL NOT NULL DEFAULT 0.0`.
  - `reel_appearances`: Added `appearanceUuid TEXT`, `transitionGenerationId INTEGER NOT NULL DEFAULT 0`, `monotonicDurationMs INTEGER NOT NULL DEFAULT 0`, `dateIso TEXT NOT NULL DEFAULT ''`, `contentFingerprint TEXT NOT NULL DEFAULT ''`, `isFinalized INTEGER NOT NULL DEFAULT 0`, `metadataCompleteness TEXT NOT NULL DEFAULT 'LEGACY_UNSCORED'`, and unique index `index_reel_appearances_appearanceUuid ON reel_appearances(appearanceUuid)`.

---

## 2. Historical Record Integrity Rules

- **Non-Destructive Upgrade**: All existing `recognized_reels`, `reel_appearances`, `tracking_sessions`, `daily_stats`, `instagram_profiles`, and `consent_records` remain intact.
- **Explicit Legacy Provenance**: Pre-v7 records retain `metadataCompleteness = 'LEGACY_UNSCORED'` alongside existing `dataQualityFlag` (`LEGACY_HISTORICAL` vs `VERIFIED_LIVE`), never fabricating categories, durations, or synthetic appearances.
- **Dec 12–14 Baseline Fixture Status**: The literal `wrappiz_export.json` file from the Dec 12–14 run was not present on local disk; no user history was modified or deleted.

---

## 3. Verification

- **`TrackingIntegrityAndClassificationTest.idempotentUuidAndMigration5to7` (`PASSED`)**:
  - Verified duplicate `appearanceDao.insertIdempotent` with identical `appearanceUuid` inserts once and returns `-1L` on retry.
  - Verified `MIGRATION_6_7` + pre-upgrade `.bak` file creation preserves existing legacy rows intact with `metadataCompleteness == "LEGACY_UNSCORED"`.
- **`P0ReelAccuracyAndAdMatrixTest` (`migration 5 to 6` updated to `MIGRATION_5_6 + MIGRATION_6_7`, `PASSED`)**: Legacy stats preserved (`totalTransitions = 42`).
