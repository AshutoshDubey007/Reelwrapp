# WrappiZ — P0 Advertisement Detection & Reconciliation Report

**Date**: 2026-12-11  
**Severity**: P0  
**Status**: Implemented end-to-end (Detection + Room `v6` + Atomic Delayed Reconciliation + Insights/Wrapped/Backend Exclusion); live Instagram ad verification pending hardware connection.

---

## 1. Root Cause Analysis

Before this change, `TrackingCoordinator` and `ReelsStateMachine` treated every confirmed pager transition inside `INSTAGRAM_REELS` as an organic Reel. Only `"sponsored"` existed as a single stop-word string inside `MetadataExtractor.uiNoiseExact`. As a result, Instagram-inserted sponsored Reels incremented:
- `authoritativeTodayCount` (`DailyStatEntity.totalTransitions`)
- `activeSessionReelCount`
- Scroll Island's live Reel counter (`+1` animation)
- Organic category, creator, and audio rankings in `RecognizedReelDao` and `WrappedAnalyticsEngine`.

---

## 2. Architecture Implemented

### Content Type Layer (`ContentType` + `SponsoredContentDetector.kt`)
Introduced `ContentType`:
- `ORGANIC_REEL`: Standard Instagram Reels + organic promotional Reels + creator `"Paid partnership"` Reels without Instagram-inserted `"Sponsored"` ad chrome.
- `SPONSORED_AD`: Instagram-inserted sponsored advertisements.
- `NON_REEL_CONTENT`: Non-Reels Instagram screens or outside Instagram.
- `UNKNOWN`: Ambiguous intermediate state (e.g., standalone non-caption CTA button without `"Sponsored"` label or Reels chrome).

**Distinction Rules (`SponsoredContentDetector.kt`)**:
1. **Explicit Instagram Ad Resource IDs**: `sponsored`, `ad_badge`, `ad_label`, `ad_disclosure`, `clips_ad`, `ad_cta` with non-blank text/desc -> **`SPONSORED_AD`**.
2. **Non-Caption Header `"Sponsored"` Labels**: Exact short UI labels (`"sponsored"`, `"प्रायोजित"`, `"publicidad"`, `"sponsorisé"`, `"patrocinado"`, `"anzeige"`, `"sponsorizzato"`) or disclosure phrases (`"why you're seeing this ad"`, `"about this ad"`, `"sponsored ·"`) strictly outside `caption` / `comment` subtrees -> **`SPONSORED_AD`**.
3. **Promo vs. Paid Partnership vs. Inserted Ad**:
   - Generic caption promo words (`"Shop our new winter collection"`, `"buy now"`, `"link in bio"`) NEVER classify as ads alone.
   - Creator `"Paid partnership"` disclosures WITHOUT an Instagram `"Sponsored"` UI badge / ad ID stay **`ORGANIC_REEL`** (preserved in organic count and category analytics).
4. **Conservative `UNKNOWN` Policy**:
   - If a Reel has zero Reels ad markers (even with missing caption metadata), WrappiZ counts it conservatively as organic (`ORGANIC_REEL`) so missing metadata never discards organic Reels.
   - Only when ambiguous non-caption ad CTA buttons appear *without* `"Sponsored"` badge yet does `SponsoredContentDetector` flag `ContentType.UNKNOWN`, enabling delayed `"Sponsored"` badge reconciliation without false exclusions.

### Atomic Delayed Advertisement Reconciliation (`TrackingCoordinator.kt` + Room `v6`)
- **Immediate `SPONSORED_AD` detection**: `authoritativeTodayCount` `+0`, `activeSessionReelCount` `+0`, `authoritativeTodaySponsoredCount` `+1`, Scroll Island suppresses `+1` animation and notes `"Sponsored ad · excluded from organic"`. Ad dwell goes solely to `DailyStatEntity.sponsoredDurationMs`, excluded from `RecognizedReelDao` organic rankings and `creatorHistoryCache`.
- **Delayed `"Sponsored"` badge arrival (`EVENT_WINDOW_CONTENT_CHANGED`)**:
  - Tracked inside `coordinatorMutex` via `activeReelCountedAsOrganic` and `activeReelReconciledAsAd` flags.
  - Atomically decrements `authoritativeTodayCount` (floored to `historicalOtherProfilesTodayCount >= 0`), decrements `activeSessionReelCount` (floored to `0`), increments `authoritativeTodaySponsoredCount`, and updates `DailyStatEntity` in a Room transaction. Repeated events are 100% **idempotent** (`activeReelReconciledAsAd == true` prevents double-decrements).
  - Provided `reconcilePersistedReelAsAd(reelId, dateIso, dwellMs, evidence)` for atomic, idempotent post-finalization correction via `RecognizedReelDao.markAsSponsoredAd()`.
- **Non-Destructive Room Migration (`MIGRATION_5_6`, DB `version = 6`)**:
  - Adds `contentType`, `adEvidenceCsv`, `isAdUncertain` to `recognized_reels`, `contentType` to `reel_appearances`, and `sponsoredCount`, `sponsoredDurationMs`, `unclassifiedDurationMs` to `daily_stats`.
  - Preserves 100% of historical counts cleanly; never guesses which historical rows were ads.
- **DAO, Cloud Sync & Backend Isolation**:
  - `RecognizedReelDao` excludes `contentType = 'SPONSORED_AD'` from `observeRecentReels`, `observeRepeatedReels`, `observeTopCreators`, `observeTopAudio`, `observeTopGenres`, and `getHighConfidenceGenresForCreator`.
  - `CloudSyncWorker` excludes `SPONSORED_AD` records before syncing to Supabase (`recognized_reels`) and includes `MIGRATION_4_5` + `MIGRATION_5_6` (`bug fixed`).
  - `backend/src/validation.ts` and `backend/src/recapAggregator.ts` accept optional `contentType` and exclude `SPONSORED_AD` items from server recap calculations.

---

## 3. Automated Test Verification

Executed via `P0ReelAccuracyAndAdMatrixTest` & `backend/tests/securityAndSync.test.ts`:
- `SponsoredContentDetector`: Separated Section 13 Ex 7 (`SPONSORED_AD`, 0 organic) vs. Ex 8 (`Paid partnership` winter outfits -> `ORGANIC_REEL` + `FASHION`) vs. organic promotional caption (`ORGANIC_REEL`). **PASS**.
- End-to-end `TrackingCoordinator` -> Room DB: Delayed `"Sponsored"` label (300ms after initial frame) atomically reconciled `todayReelsCount` (`2 -> 1`), kept repeated `2048` delivery idempotent (`1`), tracked `sponsoredCount = 2` and `sponsoredDurationMs = 9000`, and excluded ad creators/categories from `RecognizedReelDao` and `WrappedAnalyticsEngine`. **PASS**.
- `MIGRATION_5_6`: Verified non-destructive SQLite upgrade `v5 -> v6` preserving `totalTransitions = 42` (`sponsoredCount = 0`). **PASS**.
- Backend (`12/12` passed): Verified `aggregateRecapFromRecords` excludes `SPONSORED_AD`. **PASS**.

---

## 4. Physical-Device Status & Limitations

- Live Instagram ad accuracy (`>= 20` naturally encountered sponsored Reels) is **PENDING** ADB hardware reconnection.
- Instagram can alter localized ad badge strings or dynamically load sponsored footers; unobserved locales beyond the 7 included exact `"Sponsored"` strings should be added to `ReelsSignatureConfig.sponsoredExactLabels` once observed on hardware.
