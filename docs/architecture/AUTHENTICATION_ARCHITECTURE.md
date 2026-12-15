# Authentication & Session Architecture — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified across Android, Web, Backend, and Supabase SQL`)

---

## 1. Active Authentication Flows (**Verified**)

### 1.1 Offline Guest Mode (Android)
- WrappiZ operates **100% locally without sign-in** (`localOnlyMode = true` default in `TrackingPreferences.kt:60`).
- Local data keys strictly under `profileId = null` (`scopeKey = "UNASSIGNED|YYYY-MM-DD"`).

### 1.2 Google OAuth via Supabase Auth
- **Android Flow**:
  1. `OnboardingContent` or `ProfileScreen` calls `viewModel.startGoogleOAuthInBrowser(context)`.
  2. `MetaUnifiedLoginManager.buildGoogleAuthorizeUrl(supabaseUrl)` constructs `$base/auth/v1/authorize?provider=google&redirect_to=wrappiz%3A%2F%2Foauth%2Fsupabase%2Fcallback` and launches Chrome Custom Tab (`Intent.ACTION_VIEW`).
  3. On redirect back to `wrappiz://oauth/supabase/callback` (`MainActivity` `singleTask` `intent-filter`), `MetaUnifiedLoginManager.extractSupabaseAccessTokenFromUri()` extracts `access_token` from URL query parameters **or** URL `#fragment` (`implicit` flow).
  4. `MetaUnifiedLoginManager.extractJwtSubjectClaim(jwt)` Base64URL-decodes the JWT payload (`parts[1]`) locally (without signature verification on client; Supabase/Backend verify signature server-side) to extract `sub` (UUID).
  5. **Account Ownership Conflict Protection**: Compares new `sub` against `googleOwnerUserId` persisted in DataStore (`MetaUnifiedLoginManager.hasGoogleAccountOwnershipConflict`). If a *different* Google account signs in over existing local stats, cloud sync halts until conflict resolution / local reset (`MainViewModel` -> `ProfileScreen`).
- **Web Flow (`web/src/app/auth/page.tsx`)**:
  - Uses `@supabase/supabase-js` `supabase.auth.signInWithOAuth({ provider: "google", options: { redirectTo: "${origin}/dashboard" } })`, persisted automatically by Supabase JS browser storage, and scoped per user inside `ThemeProvider.tsx` (`OWNER_KEY`).

---

## 2. Token Handling, Refresh & Sign-Out Gaps (**Verified Weaknesses**)

| Area | Actual Implementation | Verified Risk / Gap |
|---|---|---|
| **Android Token Storage** | Stored verbatim in **plaintext Jetpack DataStore** (`TrackingPreferences.kt:108,263-267`, `Keys.SUPABASE_ACCESS_TOKEN`) instead of Android Keystore / `EncryptedSharedPreferences`. Protected only by app sandbox (`allowBackup="false"`). | **Medium Risk** on rooted devices; plaintext file in `files/datastore/`. |
| **Token Refresh / Expiry (Android)** | **Not implemented** on Android. Uses implicit-flow `access_token` extracted from redirect URL (`?access_token=` / `#access_token=`); **no `refresh_token` is captured or refreshed**, so once the short-lived Supabase JWT expires (typically `1 hour`), `CloudSyncWorker` fails with HTTP `401` (`Result.failure()`) until the user manually signs in with Google again! | **High UX/Reliability Defect** (**Verified**). |
| **Sign-Out (`Android` vs `Web`)** | Android `signOutGoogleSession()` clears local token; Web calls `supabase.auth.signOut()` and clears `OWNER_KEY`. | Local tracking continues safely in offline mode. |
| **Account Deletion** | Android Profile offers local **"Reset All Local Statistics"** (`clearAllLocalData()`); Web `/account/delete` calls `DELETE /api/v1/account` -> deletes 9 data tables, **leaving `profiles` & `auth.users` intact**. | **Partial Compliance Gap** for self-serve full auth identity deletion. |

---

## 3. Meta / Instagram OAuth Removal Verification (**Verified**)

- **Active Instagram Login / Password / Cookie Collection**: **0 instances (`Verified Absent`)**.
- **Retired Legacy Artifacts Remaining in Repo**:
  - Android: `MetaUnifiedLoginManager.kt` (still named after Meta; retains `buildStartEndpointUrl`, `decodeAccountsPayload`, `APP_META_CALLBACK_URI`), `MainViewModel.startMetaUnifiedLoginInBrowser()` / `disconnectMetaProfile()`, unused `AccountSwitcherBar.kt` & `LinkProfileSheet.kt`. `AndroidManifest.xml` **no longer declares** `wrappiz://oauth/meta/callback` (only `wrappiz://oauth/supabase/callback`).
  - Backend/Supabase: `meta-oauth-start` (`410`), `meta-oauth-callback` (`302 error`), `meta-oauth-disconnect` (revocation cleanup), `005_retire_meta_oauth_and_simplify_sync.sql`, `backend/src/metaUnifiedLogin.ts` + tests.
