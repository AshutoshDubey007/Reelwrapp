# Recommended Architecture & Remediation Roadmap — WrappiZ

**Audit Date**: 2026-12-15 (`Recommendation-only; no code modified during this audit`)

---

## Phase 1 — Immediate Release & Data Integrity Fixes (Before Play Internal Testing)

1. **Provision Signing Keystore & Clean Release AAB Pipeline** (`android/app/build.gradle.kts`, `.github/workflows/ci.yml`):
   - Generate Play App Signing upload keystore outside git; configure GitHub Secrets (`KEYSTORE_PATH` / base64, `KEY_ALIAS`, passwords) + CI `lintDebug` + signed `bundleRelease`.
2. **Fix Ad Leakage in `MainViewModel` & Boot Profile Scope (`BootCompletedReceiver`, `MainViewModel`)**:
   - Filter `contentType != "SPONSORED_AD"` (or reuse `reelDao.observeRecentReels()`/`observeTopCreators()`) in `MainViewModel.recentReels`, `topCreators`, `topAudio`, and `topGenres` (`MainViewModel.kt:72,112,150-177`).
   - Hardcode `profileId = null` (`UNASSIGNED`) inside `BootCompletedReceiver.kt:40` cleanly matching simplified tracking, and check `!reel.userCorrected` + use `classifyDetailed` inside `TrackingCoordinator.reclassifyUnknownFromStoredMetadata()`.
3. **Eliminate Dual Room Instance & Per-Event Notification Churn**:
   - Convert `CloudSyncWorker` to `@HiltWorker` (`HiltWorkerFactory`) injecting `@Singleton ReelWrappedDatabase` instead of opening/closing raw `ReelWrappedDatabase.open()` (`CloudSyncWorker.kt:46,130`).
   - Add `.distinctUntilChangedBy { Triple(it.todayReelsCount, it.todayDurationMs / 60000L, Pair(it.isPaused, it.counterMode)) }` + `scope.cancel()` in `FloatingCounterService.kt`.
4. **Fix Web Readability Contrast Bugs Across Auth/Legal/Wrapped Subpages (`web/src/app/**`)**:
   - Replace hardcoded `bg-[#16161E]` / `text-white` / `text-zinc-400` in `/auth`, `/account/delete`, `/recaps`, `/wrapped`, `/share/[id]`, `/privacy`, `/terms` with `ThemeProvider` CSS variables (`var(--wz-surface)`, `var(--wz-text)`, `var(--wz-muted)`, `var(--wz-border)`) and expand `NO_FLASH_BOOTSTRAP` in `layout.tsx` to cover all 14 themes.
5. **Fix Backend CORS, Error Handling & Complete `auth.users` Deletion (`backend/src/server.ts`)**:
   - Add `OPTIONS` preflight + allowlisted `Access-Control-Allow-Origin`, return `400` safely on malformed JSON in `/api/v1/sync`, scrub raw SQL/internal error strings from `500` responses, and call `auth.admin.deleteUser(userId)` inside `DELETE /api/v1/account` + add `DELETE` user row from `profiles` via verified admin Edge Function or backend service client.

---

## Phase 2 — Authentication, Sync & Schema Improvements (Post-Internal Alpha)

1. **Upgrade Android Google OAuth to PKCE / Credential Manager + Encrypted Storage**:
   - Replace implicit redirect `access_token` capture (`MetaUnifiedLoginManager.kt`) with Google Credential Manager ID Token (`supabase.auth.signInWithIdToken`) or OAuth PKCE returning refresh tokens, persisted inside Android Keystore-backed `EncryptedSharedPreferences`.
2. **Bidirectional Restore & Supabase Schema Parity (`007_*.sql` + Room Indexes + `exportSchema = true`)**:
   - Enable `exportSchema = true` with exported Room JSONs in git, add indices on `recognized_reels(contentFingerprint, creatorUsername)` and `reel_appearances(dateIso)`, and compute `WrappedStoryTimeline` per-window category/creator breakdowns directly from `reel_appearances` joined with `recognized_reels` rather than `lastSeenMs`.
   - Add `content_type`, `sponsored_count`, `sponsored_duration_ms` to Supabase `007` and implement `pullFromCloud()` on fresh login so historical stats restore cleanly onto new phones.
3. **Fix `recapAggregator.ts` Numerator (`backend/src/recapAggregator.ts:76-87`) & Upgrade Next.js (`web`)**:
   - Filter `organicReels` (instead of `reels`) inside `creatorCoveragePercent`, `audioCoveragePercent`, and `genreCoveragePercent`, and upgrade `next` -> `16.5.1+` once verified against React 19 + Recharts to resolve `postcss` advisories.

---

## Phase 3 — Structural Maintainability Cleanup

1. **Split `TrackingCoordinator.kt` (`2,652` lines)** into cohesive components (`TrackingSessionManager`, `TrackingSyncScheduler`, `AppearanceRepository`, `MetadataIsolator`).
2. **Remove Retired Legacy Code**: Archive/delete unused `AccountSwitcherBar.kt`, `LinkProfileSheet.kt`, `AccountAttribution.kt`, `ActiveInstagramAccountResolver.kt`, dead Meta methods in `MetaUnifiedLoginManager.kt` / `MainViewModel.kt`, and `backend/src/metaUnifiedLogin.ts` once backward migrations are finalized.
3. **Expand Automated Verification**: Add CI enforcement for `lintDebug`, signed/unsigned `bundleRelease`, emulator `connectedDebugAndroidTest` on `API 37`, and Playwright contrast/E2E smoke tests for `web/`.
