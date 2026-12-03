# Deployment & Setup Guide — ReelWrapped

## 1. Environment Variables
Copy `.env.example` to `.env` (or configure in Vercel / Supabase / GitHub Secrets):
- `SUPABASE_URL` — Supabase project URL
- `SUPABASE_ANON_KEY` — Supabase anon/public key
- `NEXT_PUBLIC_SUPABASE_URL` — Same URL for Next.js client
- `NEXT_PUBLIC_SUPABASE_ANON_KEY` — Same anon key for Next.js client
- `NEXT_PUBLIC_BACKEND_URL` — Deployed `backend/` URL (optional)
- `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` — Android release signing (optional)

## 2. Supabase Database Setup (Free Tier)
1. Create a free Supabase project at https://supabase.com.
2. Run `backend/supabase/migrations/001_initial_schema.sql` in the Supabase SQL Editor.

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
