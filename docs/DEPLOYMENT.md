# Deployment, Supabase & Release Signing Guide — WrappiZ

## 1. Environment Variables
Copy `.env.example` to `.env` (or configure in Supabase Secrets / Vercel / GitHub Secrets):
- `SUPABASE_URL` — Supabase project URL: `https://dpcemlgmpbfnrbcwrpro.supabase.co`
- `SUPABASE_ANON_KEY` — Supabase publishable anon key
- `SUPABASE_SERVICE_ROLE_KEY` — Supabase service role key (server/Edge Functions only)
- `NEXT_PUBLIC_SUPABASE_URL` — Same Supabase URL for Next.js client
- `NEXT_PUBLIC_SUPABASE_ANON_KEY` — Same anon key for Next.js client
- `NEXT_PUBLIC_APP_URL` — Deployed web origin (used for `robots.txt`, `sitemap.xml`, and OpenGraph metadata)
- `NEXT_PUBLIC_BACKEND_URL` — Deployed `backend/` URL (required for web `/account/delete` cloud deletion button)
- `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` — Android release signing (never commit to Git)

> **Meta OAuth Retired**: `META_APP_ID`, `META_APP_SECRET`, `META_LOGIN_CONFIG_ID`, `META_REDIRECT_URI`, and `OAUTH_TOKEN_ENCRYPTION_KEY` are **no longer required** for deployment. Google Sign-In via Supabase Auth is the primary authentication method.

## 2. Supabase Database Inspection & Safe Migration Procedure
Target project ref: `dpcemlgmpbfnrbcwrpro`.
1. Authenticate locally (owner terminal):
   ```powershell
   npx supabase login
   cd backend
   npx supabase link --project-ref dpcemlgmpbfnrbcwrpro
   ```
2. **Inspect remote migration state & legacy Meta tokens BEFORE applying `005`** (do not blindly re-run historical migrations):
   ```powershell
   npx supabase migration list
   ```
   Check whether any active unrevoked Meta OAuth tokens exist in Postgres before scrubbing them:
   ```sql
   SELECT COUNT(*) AS total_rows,
          COUNT(*) FILTER (WHERE revoked_at IS NULL AND token_ciphertext <> 'REVOKED') AS active_legacy_tokens
   FROM instagram_oauth_connections;
   ```
   If `active_legacy_tokens > 0`, revoke each legacy token at Meta via `meta-oauth-disconnect` **before** running migration `005`, so ciphertexts are not scrubbed prior to provider revocation.
   Verify which of `001_initial_schema.sql` through `006_appearance_preferences.sql` are already applied remotely. Schema verified: `profiles.id` references `auth.users(id)` (`001_initial_schema.sql` RLS `"Users own profiles"` enforces `auth.uid() = id`). Migration `005` is strictly non-destructive (preserves historical stats while revoking/scrubbing legacy Meta OAuth tokens and creating `user_combined_daily_stats`), and `006_appearance_preferences.sql` adds `profiles.appearance_preferences JSONB` (`SUNSET_SOCIAL` default + 14-theme allowlist).
3. Apply only pending migrations after owner approval:
   ```powershell
   npx supabase db push --dry-run
   npx supabase db push
   ```
4. *(Optional Legacy Edge Function Retirement)* If the legacy Meta OAuth Edge Functions were previously deployed, deploy the retired `410` stubs for `meta-oauth-start` / `meta-oauth-callback` and keep `meta-oauth-disconnect` for legacy revocation/cleanup:
   ```bash
   npx supabase functions deploy meta-oauth-start
   npx supabase functions deploy meta-oauth-callback
   npx supabase functions deploy meta-oauth-disconnect
   ```
5. Register **Supabase Auth (`URL Configuration -> Redirect URLs`)** for Google OAuth:
   - `wrappiz://oauth/supabase/callback`
   - `https://<your-web-domain>/dashboard`
   - `http://localhost:3000/dashboard`

## 3. Release Signing & Google Play Internal Testing Preparation
1. Generate a private upload keystore outside the repository (never commit `.jks`/`.keystore` files or passwords):
   ```powershell
   keytool -genkeypair -v -keystore C:\secure\wrappiz-upload.jks -alias wrappiz-upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Export signing environment variables and build the minified signed Release APK & AAB (`applicationId` remains `com.reelwrapped.app`):
   ```powershell
   $env:KEYSTORE_PATH = "C:\secure\wrappiz-upload.jks"
   $env:KEYSTORE_PASSWORD = "<upload-store-password>"
   $env:KEY_ALIAS = "wrappiz-upload"
   $env:KEY_PASSWORD = "<upload-key-password>"
   cd android
   .\gradlew.bat assembleRelease bundleRelease --no-daemon
   ```
   Verify signatures with `apksigner verify --print-certs android\app\build\outputs\apk\release\app-release.apk`.
3. **Google OAuth Signing Certificate Check**:
   - WrappiZ Android uses browser-based Supabase Google OAuth (`wrappiz://oauth/supabase/callback` custom scheme redirect) rather than native Google Play Services Credential Manager, so OAuth does not depend directly on SHA-1 APK signing — **however**, if you later enable Android App Links (`https://...`) or native Google Sign-In / Play Integrity, register **both** your upload key SHA-1/SHA-256 and **Google Play App Signing certificate SHA-1/SHA-256** (found in Play Console -> *Setup -> App signing*) in Google Cloud Console and `.well-known/assetlinks.json`.
4. **Google Play Internal Testing Track** (Do NOT publish to Production):
   - Upload `android/app/build/outputs/bundle/release/app-release.aab` to **Testing -> Internal testing** in Google Play Console.
   - Complete the AccessibilityService Permissions Declaration + upload the prominent disclosure demo video (`docs/PLAY_COMPLIANCE.md`) if prompted during review.
   - Install from the Play Internal Testing opt-in URL on the physical test device to benchmark Google Pay / IRCTC / PhonePe / Paytm / banking apps against Play-installed BrainPal (`docs/PAYMENT_APP_COMPATIBILITY.md`).

## 4. Backend & Web Commands
```powershell
cd backend; npm.cmd ci; npm.cmd run build; npm.cmd test
cd ..\web; npm.cmd ci; npx.cmd tsc --noEmit; npm.cmd run build
```
