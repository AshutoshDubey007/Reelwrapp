# Security & Privacy Audit — WrappiZ

**Audit Date**: 2026-12-10  
**Scope**: Android (`android/`), Backend & Edge Functions (`backend/`), Web (`web/`), and `npm audit` verification.

## 1. Android Data Collection & Permission Minimization
- **No Screen/Audio Capture**: Zero `MediaProjection`, screenshots, `AudioPlaybackCapture`, or microphone permissions exist in `AndroidManifest.xml` or `build.gradle.kts`.
- **No Redundant Overlay Permission**: `SYSTEM_ALERT_WINDOW` is not requested; Scroll Island uses `TYPE_ACCESSIBILITY_OVERLAY` strictly when explicitly enabled by the user (default `false`).
- **Package-Scoped Accessibility & Watchdog**: `accessibility_service_config.xml` restricts events to `android:packageNames="com.instagram.android"`, sets `android:isAccessibilityTool="false"`, and omits `flagRetrieveInteractiveWindows`. `ReelsAccessibilityService` returns before touching `rootInActiveWindow` or `event.source` on any non-Instagram event, and runs a `350ms` foreground-package-only check (`shouldHideOverlayForForegroundPackage`) **only while Scroll Island is attached** so the overlay detaches immediately when switching to GPay/IRCTC/Home even though `packageNames` filters non-Instagram events.
- **DM & Password Exclusion**: `TrackingCoordinator` and `ReelsAccessibilityService` explicitly skip metadata extraction, UI dumps, and accessibility logging whenever `INSTAGRAM_DIRECT_MESSAGES` or `INSTAGRAM_CONVERSATION` is detected.
- **Backup & Data Extraction Protection**: `android:allowBackup="false"`, `android:dataExtractionRules="@xml/data_extraction_rules"`, and `android:fullBackupContent="@xml/backup_rules"` prevent ADB, cloud, and device-transfer backups of local Room databases.

## 2. Backend & Cloud Security (`backend/`)
- **Row Level Security (RLS) & Appearance Sync (`006_appearance_preferences.sql`)**: Enabled on all tables in `001_initial_schema.sql`, `002_instagram_profiles.sql`, and `003_meta_unified_login.sql`. Verified `profiles.id UUID PRIMARY KEY REFERENCES auth.users(id)` and policy `"Users own profiles"` (`auth.uid() = id`); `006_appearance_preferences.sql` adds `profiles.appearance_preferences JSONB` under the same RLS policy.
  - `meta_oauth_states` and `instagram_oauth_connections` have `REVOKE ALL ON TABLE ... FROM anon, authenticated` and zero client RLS policies so OAuth state hashes and encrypted Meta tokens are strictly server-only.
- **Idempotent Nullable `profileId` Constraints (`004_idempotent_sync_constraints.sql`)**: Generated `profile_scope` column (`COALESCE(instagram_profile_id::text, 'UNASSIGNED')`) backs standard `UNIQUE` constraints so repeated syncs of `UNASSIGNED` records update idempotently without creating duplicates or 23505 conflicts.
- **Server-Side Ownership & Error Checking (`server.ts`)**:
  - Verifies Supabase JWT via `supabase.auth.getUser()` and scopes all queries/deletes to `auth.uid()` (`userId`).
  - Validates UUIDs (`isValidUuid`) on `?profileId=` and `DELETE /api/v1/profiles/:id` (plus explicit `UNASSIGNED` handling).
  - Checks all Supabase `.upsert()` / `.delete()` / `.select()` errors instead of returning silent `200 OK`.
  - Does not trust client-supplied `token_status` during `/api/v1/sync`.
- **Meta OAuth Retired (`005_retire_meta_oauth_and_simplify_sync.sql`)**:
  - `meta-oauth-start` returns `410 Gone` and `meta-oauth-callback` redirects with `meta_oauth_retired`; WrappiZ no longer initiates Meta OAuth or collects Instagram tokens.
  - Migration `005` non-destructively scrubs any previously stored ciphertexts (`token_ciphertext = 'REVOKED'`, `token_iv = 'REVOKED'`), sets `revoked_at`, expires unconsumed OAuth states, and clears `oauth_provider` while preserving historical statistics.
  - `meta-oauth-disconnect` remains active solely to revoke/scrub legacy tokens via Meta Graph revocation and DB wipe if requested.
- **Input Validation & Rate Limiting**: `SyncPayloadSchema` (Zod) bounds array sizes and field lengths; `server.ts` caps request bodies at 1 MB and applies 60 req/min per-IP in-memory rate limiting.

## 3. Dependency Security Audit (`npm audit`)
- **`backend/` (`npm audit --json`, 2026-12-10 — RESOLVED)**:
  - Upgraded `zod` from `3.25.76` to `^4.6.7` after verifying TypeScript compilation and all `11/11` backend unit tests pass (including `SyncPayloadSchema` UUID, `AppearancePreferencesSchema` 14-theme allowlist/fallback, oversized array rejection, and combined historical+unassigned aggregation tests).
  - **Current `npm audit --json` result**: **0 vulnerabilities** (`0` critical, `0` high, `0` moderate, `0` low).
- **`web/` (`npm audit --json`, 2026-12-10 — UNRESOLVED TRANSITIVE ADVISORY)**:
  - **Affected Package**: `postcss <=8.5.22` (bundled inside `next@15.5.29` -> `node_modules/next/node_modules/postcss`, 1 high + 1 moderate advisory: `GHSA-6g55-p6wh-862q`, `GHSA-r28c-9q8g-f849`, `GHSA-qx2v-qp2m-jg93`, `GHSA-fxqj-rqcc-2cmp`).
  - **Upgrade Assessment**: `next@15.5.29` is already the latest `15.x` patch; fixing via npm requires a breaking major upgrade to `next@16.5.1`, which was not blindly applied per Phase 3 compatibility rules.
  - **Affected Functionality & Mitigation**: PostCSS runs only at build time (`next build`) on static repository CSS (`web/src/app/globals.css`); no untrusted user-supplied CSS or external `sourceMappingURL` files are processed at runtime.
  - **Release Risk**: Low runtime risk in production Next.js deployment; schedule an isolated Next 15 -> Next 16 migration in a dedicated upgrade PR.

## 4. Known Residual Operational Considerations
1. **In-Memory Rate Limiter**: `server.ts` uses a process-local `Map` (`rateBucket`); multi-instance production deployments should front `/api/*` with reverse-proxy/edge rate limiting.
2. **Unified Google Authentication**: Android and Web both use Google Sign-In via Supabase Auth as the single cloud identity; offline local-only tracking works without sign-in.
