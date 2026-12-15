# Backend & API Architecture — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified in backend/src/*.ts and backend/supabase/functions/*`)

---

## 1. Node.js REST API (`backend/src/server.ts`, Port `4000`)

| Method & Route | Auth | Validation / Rate Limit | Database Operations & Purpose |
|---|---|---|---|
| `GET /health` | None | `60 req/min` per IP (`rateBucket`) | Returns `{ status: "ok", supabaseConfigured: boolean }`. Zero DB access. |
| `POST /api/v1/sync` | Supabase Bearer JWT (`supabase.auth.getUser()`) | `1 MiB` body cap + `SyncPayloadSchema` (`Zod`: max 50 profiles, 500 reels, 365 daily stats) | Upserts `devices`, `instagram_profiles`, `recognized_reels`, `daily_stats`, optional `profiles.appearance_preferences`, returns `aggregateRecapFromRecords` summary. |
| `GET /api/v1/preferences` | Supabase Bearer JWT | Rate limited | Queries `profiles.appearance_preferences` for `auth.uid()`. |
| `PUT /api/v1/preferences` | Supabase Bearer JWT | `AppearancePreferencesSchema` (maps unknown themes -> `SUNSET_SOCIAL`) | Upserts validated 14-theme `appearance_preferences` JSONB into `profiles`. |
| `GET /api/v1/export` | Supabase Bearer JWT | Optional `?profileId=` (`"UNASSIGNED"` or strict `isValidUuid()`) | Returns `profiles`, `reels`, `dailyStats`, `sessions` JSON owned by user (`RLS` scoped). |
| `DELETE /api/v1/profiles/:id` | Supabase Bearer JWT | `isValidUuid(profileId)` | Clears `recognized_reels`, `daily_stats`, `tracking_sessions`, recaps, `public_recap_shares`, and `instagram_profiles` matching `profileId`. Best-effort delete on legacy locked OAuth tables. |
| `DELETE /api/v1/account` | Supabase Bearer JWT | Rate limited | Deletes user rows in 9 domain tables. **Does NOT delete `profiles` row or `auth.users` auth record** (`auth.admin.deleteUser` not called). |
| `GET /api/v1/summary` | Supabase Bearer JWT | Rate limited | Queries `recognized_reels` (`limit 500`) and `daily_stats` (`limit 365`) -> returns `aggregateRecapFromRecords`. |

### Dual-Path Sync Architecture (`CloudSyncWorker.kt`)
Notice `CloudSyncWorker` actually prefers `KEY_BACKEND_URL` (`/api/v1/sync`) **only if set**; otherwise it calls **Supabase PostgREST directly** (`/rest/v1/devices`, `/rest/v1/daily_stats`, `/rest/v1/recognized_reels`, `/rest/v1/profiles`) with `apikey: supabaseAnonKey` + `Authorization: Bearer <jwt>`. In the Android app (`TrackingCoordinator` + `build.gradle.kts`), `backendUrl` is typically empty (`BuildConfig` only declares `SUPABASE_URL` & `SUPABASE_ANON_KEY`), meaning production mobile sync targets Supabase PostgREST directly unless custom backend URL is provided!

---

## 2. Supabase Edge Functions (`backend/supabase/functions/`)

| Function | Status | Implementation (`Verified`) |
|---|---|---|
| `meta-oauth-start` | **Retired (`410 Gone`)** | Returns `410` JSON `{ code: "meta_oauth_retired" }` (`verify_jwt = false`). |
| `meta-oauth-callback` | **Retired (`302 Redirect`)** | Redirects to `wrappiz://oauth/meta/callback?status=error&error_code=meta_oauth_retired`. |
| `meta-oauth-disconnect` | **Active Cleanup Helper** | Authenticates Bearer JWT (or `>=24` char `deviceKey`), decrypts residual AES-256-GCM tokens with `OAUTH_TOKEN_ENCRYPTION_KEY`, calls Meta Graph `DELETE /{id}/permissions` (`revokeMetaTokenPermissions`), scrubs `token_ciphertext = 'REVOKED'`. |

---

## 3. API Security & Quality Observations (**Verified**)

1. **Missing CORS Headers on `backend/src/server.ts`**: `sendJson` sets `X-Content-Type-Options: nosniff` and `Content-Type: application/json`, **but emits no `Access-Control-Allow-Origin` or `OPTIONS` handler**. Consequently, cross-origin browser requests from `web/src/app/account/delete/page.tsx` (`NEXT_PUBLIC_BACKEND_URL`) to `:4000` fail browser CORS preflight!
2. **Error Handling Detail Leak**: Catch block (`server.ts:365-367`) returns raw `err.message` in `500` responses; raw `JSON.parse(raw)` inside `POST /api/v1/sync` throws a `500` instead of `400` on malformed JSON (unlike `PUT /api/v1/preferences` which catches `JSON.parse` explicitly!).
3. **In-Memory Rate Limiter Limits**: `rateBucket` (`Map<string, ...>`, `60 req/min` on `req.socket.remoteAddress`) is single-process only, unbounded in key count (no periodic eviction), and trusts `remoteAddress` without reverse-proxy `X-Forwarded-For` awareness if behind Load Balancer/Nginx.
4. **`summary` Content-Type Omission**: `GET /api/v1/summary` (`server.ts:333-349`) omits `contentType` when mapping `recognized_reels` rows because Supabase `recognized_reels` has no `content_type` column.
5. **Unused Code**: `backend/src/metaUnifiedLogin.ts` & its tests remain intact despite Meta OAuth retirement. **Zero** real credentials are hardcoded (`0` backend npm vulnerabilities).
