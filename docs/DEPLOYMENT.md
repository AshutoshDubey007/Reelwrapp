# Deployment & Setup Guide — ReelWrapped

## 1. Environment Variables
Copy `.env.example` to `.env` (or configure in Supabase Secrets / Vercel / GitHub Secrets):
- `SUPABASE_URL` — Supabase project URL (`https://<YOUR_PROJECT_REF>.supabase.co`)
- `SUPABASE_ANON_KEY` — Supabase anon/public key
- `SUPABASE_SERVICE_ROLE_KEY` — Supabase service role key (server/Edge Functions only)
- `META_APP_ID` — Meta Developer App ID for **WrappiZ**
- `META_APP_SECRET` — Meta Developer App Secret (server/Edge Functions only — NEVER put in Android/Web clients)
- `META_LOGIN_CONFIG_ID` — Configuration ID from Meta App Dashboard (`Use cases -> Manage messaging & content on Instagram -> Customize -> API setup with Unified login`)
- `META_GRAPH_VERSION` — Meta Graph API version (default `v25.0`)
- `META_REDIRECT_URI` — Exact HTTPS callback URL: `https://<YOUR_PROJECT_REF>.supabase.co/functions/v1/meta-oauth-callback`
- `TOKEN_ENCRYPTION_KEY` — 32-byte random base64 or 64-char hex secret used for server-side AES-256-GCM encryption of OAuth tokens
- `ALLOWED_APP_REDIRECT_URIS` — Comma-separated app return URIs (defaults include `wrappiz://oauth/meta/callback`)
- `NEXT_PUBLIC_SUPABASE_URL` — Same URL for Next.js client
- `NEXT_PUBLIC_SUPABASE_ANON_KEY` — Same anon key for Next.js client
- `NEXT_PUBLIC_BACKEND_URL` — Deployed `backend/` URL (optional)
- `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` — Android release signing (optional)

## 2. Supabase Database & Edge Functions Setup
1. Create or open your Supabase project at https://supabase.com.
2. Apply migrations in order (`001_initial_schema.sql`, `002_instagram_profiles.sql`, `003_meta_unified_login.sql`).
3. Set Edge Function secrets:
   ```bash
   supabase secrets set META_APP_ID=... META_APP_SECRET=... META_LOGIN_CONFIG_ID=... META_GRAPH_VERSION=v25.0 META_REDIRECT_URI=https://<PROJECT_REF>.supabase.co/functions/v1/meta-oauth-callback TOKEN_ENCRYPTION_KEY=... ALLOWED_APP_REDIRECT_URIS=wrappiz://oauth/meta/callback
   ```
4. Deploy the three Edge Functions from `backend/`:
   ```bash
   supabase functions deploy meta-oauth-start --no-verify-jwt
   supabase functions deploy meta-oauth-callback --no-verify-jwt
   supabase functions deploy meta-oauth-disconnect --no-verify-jwt
   ```

## 3. Backend (`backend/`)
```bash
cd backend
npm install
npm run build
npm test
npm start
```

## 4. Website (`web/` — Vercel Free Tier)
```bash
cd web
npm install
npm run build
npm start
```

## 5. Android APK / AAB (`android/`)
```powershell
cd android
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
.\gradlew.bat testDebugUnitTest assembleDebug bundleDebug --no-daemon
```
For signed release AAB (`app-release.aab`), set `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` and run `.\gradlew.bat bundleRelease`.
