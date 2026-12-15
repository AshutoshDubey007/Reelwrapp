# Database Architecture (Room Local & Supabase Cloud) — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified against ReelEntities.kt, ReelDaos.kt, ReelWrappedDatabase.kt, migrations 001..006`)

---

## 1. Local Android Room Schema (`reelwrapped_poc.db`, `version = 7`, `exportSchema = false`)

| Table (`Entity`) | Primary Key | Unique / Indexes | Columns & Integrity Purpose | Retention / Deletion |
|---|---|---|---|---|
| `instagram_profiles` | `id: String` | None declared | Legacy multi-account profile table (`username`, `oauthProvider`, `archivedAtMs`) preserved non-destructively | Retained; wiped on `clearAllLocalData()` |
| `tracking_sessions` | `id: Long` (`autoGenerate`) | None declared | Viewing windows (`startedAtMs`, `endedAtMs`, `reelCount`, `attributionStatus = "COMBINED"`, `dataQualityFlag`) | Wiped on reset |
| `recognized_reels` | `id: Long` (`autoGenerate`) | None declared (no index on `contentFingerprint` or `creatorUsername`!) | Deduplicated Reel summaries (`contentFingerprint`, `creatorUsername`, `captionSnippet`, `hashtagsCsv`, `audioLabel`, `primaryGenre`, `contentType`, `transitionGenerationId`, `appearanceCount`, `totalVisibleDurationMs`, `userCorrected`) | Updated/merged; `deleteImportedData()` or `deleteAll()` |
| `reel_appearances` | `id: Long` (`autoGenerate`) | **`UNIQUE(appearanceUuid)`** (`index_reel_appearances_appearanceUuid`) | Authoritative per-appearance ledger (`sessionId`, `recognizedReelId`, `appearedAtMs`, `visibleDurationMs`, `monotonicDurationMs`, `contentType`, `dateIso`, `isFinalized`, `metadataCompleteness`) | Wiped on reset |
| `daily_stats` | `scopeKey: String` (`"${profileId ?: "UNASSIGNED"}\|$dateIso"`) | PK `scopeKey` | Daily rollup counters (`totalTransitions`, `recognizedVideos`, `repeatedAppearances`, `totalDurationMs`, `trackingGapsCount`, `sponsoredCount`, `sponsoredDurationMs`, `unclassifiedDurationMs`) | Wiped on reset / import delete |
| `consent_records` | `id: Long` (`autoGenerate`) | None | Local consent audit trail (`permissionType`, `granted`, `timestampMs`, `disclosureVersion = "2.0-metadata"`) | Wiped on reset |
| `accessibility_logs` | `id: Long` (`autoGenerate`) | None | Diagnostic state-machine logs (`timestampMs`, `eventType`, `stateAfter`, `summary`); **DMs excluded** | Latest 40 queried; wiped on reset |

### Room ER Diagram (**Verified**)
```mermaid
erDiagram
    instagram_profiles ||--o{ tracking_sessions : "nullable profileId"
    instagram_profiles ||--o{ recognized_reels : "nullable profileId"
    instagram_profiles ||--o{ daily_stats : "nullable profileId"
    tracking_sessions ||--o{ reel_appearances : "logical sessionId"
    recognized_reels ||--o{ reel_appearances : "logical recognizedReelId"
    consent_records {
        long id PK
        string permissionType
        boolean granted
    }
    accessibility_logs {
        long id PK
        long timestampMs
        string stateAfter
    }
```
*(Notice: Room declares **zero SQL `FOREIGN KEY` constraints**, relying purely on application-level coordinator transactions inside `database.withTransaction {}`.)*

### Room Migrations & Schema Weaknesses
- **Migrations (`MIGRATION_2_3` through `MIGRATION_6_7`)**: All additive/non-destructive (`LEGACY_HISTORICAL` preservation, OAuth metadata, classification provenance, `SPONSORED_AD` isolation, `appearanceUuid` ledger). Before opening, `ReelWrappedDatabase.createBackupBeforeUpgradeIfNeeded()` creates `filesDir/backups/reelwrapped_poc.db_pre_v7.bak`.
- **Verified Weaknesses**:
  1. `exportSchema = false` prevents compile-time Room schema JSON versioning/verification.
  2. `MIGRATION_1_2` does not exist (`ALL_MIGRATIONS` starts at `2 -> 3`); missing indices on `recognized_reels(contentFingerprint, creatorUsername)` and `reel_appearances(dateIso)` cause linear scans as history grows.
  3. **Concurrency Hazard**: `CloudSyncWorker` opens a second non-singleton `ReelWrappedDatabase.open()` instance and closes it, bypassing Hilt's singleton pool.
  4. `createBackupBeforeUpgradeIfNeeded` only writes `_pre_v7.bak` once (no rotation/cleanup) and creates an unencrypted file copy inside `filesDir/backups/` (outside Android Auto Backup because `allowBackup="false"`).

---

## 2. Cloud Supabase PostgreSQL Schema (`backend/supabase/migrations/001..006`)

```mermaid
erDiagram
    auth_users ||--|| profiles : "id PK/FK ON DELETE CASCADE"
    auth_users ||--o{ devices : "user_id FK"
    auth_users ||--o{ instagram_profiles : "user_id FK"
    auth_users ||--o{ tracking_sessions : "user_id FK"
    auth_users ||--o{ recognized_reels : "user_id FK"
    auth_users ||--o{ daily_stats : "user_id FK"
    auth_users ||--o{ monthly_recaps : "user_id FK"
    auth_users ||--o{ annual_recaps : "user_id FK"
    auth_users ||--o{ public_recap_shares : "user_id FK"
    auth_users ||--o{ consent_records : "user_id FK"
    instagram_profiles ||--o{ recognized_reels : "ON DELETE SET NULL"
    instagram_profiles ||--o{ daily_stats : "ON DELETE SET NULL"
```

### Key Constraints, Views & Schema Drift Between Room and Supabase
- **Generated Idempotent Conflict Keys (`004`)**: `profile_scope TEXT GENERATED ALWAYS AS (COALESCE(instagram_profile_id::text, 'UNASSIGNED')) STORED` on `recognized_reels`, `daily_stats`, `monthly_recaps`, `annual_recaps` with unique constraints `uq_recognized_reels_sync_scope (user_id, device_key, profile_scope, content_fingerprint)` and `uq_daily_stats_sync_scope (user_id, profile_scope, date_iso)`.
- **RLS Isolation**: Every user table enables RLS (`auth.uid() = user_id` / `id`), **except**:
  - `public_recap_shares`: intentional `FOR SELECT USING (TRUE)` for `/share/[id]` public links.
  - `meta_oauth_states` & `instagram_oauth_connections`: locked down with `REVOKE ALL FROM anon, authenticated`, tokens scrubbed to `'REVOKED'` in `005`.
- **Combined Stats View (`005`)**: `user_combined_daily_stats` (`WITH (security_invoker = true)`) aggregates `daily_stats` per `(user_id, date_iso)` without double-counting historical profiles + `UNASSIGNED`.
- **Appearance Sync (`006`)**: `profiles.appearance_preferences JSONB` (applied pending remote CLI auth/push).
- **Verified Cloud Schema Gaps**:
  1. Supabase lacks Room `v6`/`v7` columns (`content_type`, `sponsored_count`, `sponsored_duration_ms`, `unclassified_duration_ms`, `reel_appearances` ledger, `caption_snippet`, `hashtags_csv`) — so Web cannot display Ad Exposure stats or category reclassifications cleanly.
  2. Sync is **one-way upload + appearance pull**: switching Android devices or clearing local data **cannot** restore `recognized_reels` / `daily_stats` back into Android Room (**Not implemented** — CloudSyncWorker only `POST`s data outward!).
