# Advertisement Detection & Promo Isolation Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Separating inserted Instagram Sponsored ads (`ContentType.SPONSORED_AD`) from organic Reels (`ORGANIC_REEL`), paid creator partnerships, brand reviews/mentions (`Spotify`, `Lenskart`), and atomic late-ad reconciliation.

---

## 1. Root Cause Found & Fixed

1. **`"sponsored by "` in `ReelsSignatureConfig.adDisclosurePhrases`**: Previously line `95` of `ReelsSignatureConfig.kt` matched `"sponsored by "` and line `99` matched `"paid promotion"`, which could classify creator organic sponsor shoutouts (`"Sponsored by Lenskart..."`) as inserted Instagram advertisements if rendered outside `"caption"` resource IDs.
2. **Unbounded Sponsored Substring Length**: `SponsoredContentDetector` checked `candidate.length <= 64`, making short organic review sentences mentioning `"sponsored"` more vulnerable.
3. **Delayed Reconciliation Ledger Sync**: `TrackingCoordinator`'s late `SPONSORED_AD` reconciliation previously updated `daily_stats` while waiting until finalization to write `reel_appearances`, allowing stale in-flight appearance state if interrupted.

---

## 2. Implemented Improvements

- **Cleaned UI-Only Ad Signals (`ReelsSignatureConfig.kt`, `SponsoredContentDetector.kt`)**:
  - Removed `"sponsored by "` and `"paid promotion"` from `adDisclosurePhrases`.
  - Restricted standalone sponsored label detection to compact UI headers (`length <= 42` chars, `<= 5` words) and negated `"not sponsored"`, `"un-sponsored"`, and `"sponsored by "`.
  - Brand mentions (`Spotify`, `Lenskart`), product reviews, and creator `"Paid partnership"` labels without an inserted Instagram `Sponsored` ad badge stay **`ContentType.ORGANIC_REEL`**.
- **Atomic Delayed Reconciliation Across Ledger (`TrackingCoordinator.kt`, `ReelDaos.kt`)**:
  - Added `appearanceDao.markAsSponsoredAdById(appearanceId)` executed inside the exact same `database.withTransaction` as `dailyStatDao.upsert(...)` and `authoritativeTodayCount` decrement whenever a late `Sponsored` badge appears on the active Reel generation.
  - Confirmed ads remain excluded from organic Reel counts, category distributions, creators, and audio rankings.

---

## 3. Verification Status

- **Automated Tests (`P0ReelAccuracyAndAdMatrixTest` `8/8`, `TrackingIntegrityAndClassificationTest`)**: Verified immediate ads, delayed `Sponsored` badge idempotent reconciliation (`2 -> 1`), `"Paid partnership with StyleCo"` (`ORGANIC_REEL`), and `"Sponsored by Lenskart review while streaming on Spotify"` (`ORGANIC_REEL`).
- **Physical Device Validation**: Pending live Instagram feed testing across `>=20` inserted ads (`adb devices -l` empty).
