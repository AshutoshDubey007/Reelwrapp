# Security Audit — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified across source code, Manifest, Gradle, Backend/Web, npm audit, and REA MCP static checks`)

---

## 1. REA MCP Release Artifact Inspection (`2026-12-15`)

Executed directly on `android/app/build/outputs/apk/release/app-release-unsigned.apk` (`12,499,600` B, `sha256: cc1866c271c415d879749a13d5f0798e90995b226030ec162e0cf21ae6e1e511`) and `debug/app-debug.apk` (`78,654,103` B, `sha256: cafa06d2...`):
- **`inspect_apk_signature`**:
  - `app-debug.apk`: `v2` signed (`self_consistent = true`, single debug cert `sha256: 418b325e...`).
  - `app-release-unsigned.apk`: **`strongest_scheme: "none"` (`0` v1/v2/v3 signers)** — release APK cannot be installed onto Android devices until signed with a private keystore.
- **`audit_release_exposure` (`app-release-unsigned.apk`)**:
  - `native.debug_companions`: `not_observed` (`0` `.pdb`/`.dSYM`/`.debug`/`.map` files).
  - `packaging.extractable_payload`: `not_observed`.
  - Limitations: REA `inspect_android_package` was not run (JADX MCP JAR provider unconfigured; manifest & DEX properties verified directly via `AndroidManifest.xml`, `build.gradle.kts`, `proguard-rules.pro`, and prior `aapt2` checks).

---

## 2. Consolidated Security Findings Table

| Severity | Component | Exact Location | Verified Observation | Risk & Recommended Mitigation |
|---|---|---|---|---|
| **High** | **Release Signing** | `android/app/build.gradle.kts:47-74` | `KEYSTORE_PATH` / `keystore.properties` absent in build environment -> release APK/AAB are **unsigned**. | Cannot upload to Google Play or validate production release APKs on hardware. Provision upload keystore + CI/env secrets safely outside repo. |
| **Medium** | **Token Storage (Android)** | `TrackingPreferences.kt:108,263-267` | Supabase Google OAuth JWT (`supabase_access_token`) stored in **unencrypted DataStore** (`reelwrapped_prefs.preferences_pb`), mitigated partially by `allowBackup="false"` and app sandbox. | Accessible on rooted devices. Migrate auth token storage to Android Keystore-backed `EncryptedSharedPreferences` / Tink AEAD. |
| **Medium** | **Missing HTTP CORS & Malformed JSON `500`** | `backend/src/server.ts:45-51,99,365` | (1) `server.ts` omits `Access-Control-Allow-Origin`/`OPTIONS`, breaking cross-origin browser requests (`web/src/app/account/delete`). (2) `JSON.parse(raw)` inside `POST /api/v1/sync` throws into generic `catch` returning `500` + `err.message`; caught `err.message` leaks DB/internal errors. | Add explicit allowlisted CORS origin headers, return `400` on invalid JSON across all POST/PUT handlers, and sanitize `500` error strings in production. |
| **Medium** | **Auth Deletion Completeness** | `backend/src/server.ts:302-324` | `DELETE /api/v1/account` deletes rows from 9 domain tables via user JWT RLS, **leaving `profiles` row and `auth.users` identity record alive**. | Google Play Account Deletion policy expects full account deletion. Trigger Supabase Edge Function or Admin API (`deleteUser`) with service role after verifying user JWT. |
| **Medium** | **OAuth Flow / Refresh Gap** | `MetaUnifiedLoginManager.kt:47-51,141-151` | Google Sign-In uses browser implicit redirect (`access_token` returned in URL fragment/query). Redirect URI fragments can linger in browser history and lack OAuth refresh tokens (`~1h` expiry). | Switch Android Google Sign-In to Credential Manager ID token + `signInWithIdToken` or PKCE Authorization Code flow with refresh tokens. |
| **Medium** | **Transitive Web Dependency Advisories** | `web/package.json` (`next@^15.2.2`, installed `15.5.29`) | `npm audit` reports **2 vulnerabilities** (1 moderate `next`, 1 high transitive `postcss <= 8.5.22`: `GHSA-qx2v-qp2m-jg93`, `GHSA-6g55-p6wh-862q`, `GHSA-fxqj-rqcc-2cmp`, `GHSA-r28c-9q8g-f849`). Build-time CSS only; fix requires major `next@16.5.1`. | Schedule tested Next.js 16 major upgrade when ready (`Backend`: **0** npm vulnerabilities verified). |
| **Low** | **Exported `BootCompletedReceiver` & Deep Link** | `AndroidManifest.xml:43-51,76-82` | `BootCompletedReceiver` has `android:exported="true"` without `permission`; `MainActivity` OAuth `VIEW` deep link accepts `wrappiz://oauth/supabase/callback` (`BROWSABLE`). | Deep link validates exact path + extracts token only; mark `BootCompletedReceiver` or keep intent action filter strictly checked (`intent?.action != Intent.ACTION_BOOT_COMPLETED` already verified at line 33). |
| **Low / OK** | **Implicit Audio / Screen / Log Hardening** | `AndroidManifest.xml:24-27`, `proguard-rules.pro:15-18`, `backup_rules.xml`, `data_extraction_rules.xml` | `allowAudioPlaybackCapture="false"`, `allowBackup="false"`, explicit backup `<exclude>` rules, `RECEIVER_NOT_EXPORTED` on `SCREEN_OFF` receivers, R8 `assumenosideeffects` strips `Log.d`/`Log.v`, zero hardcoded secrets in `.kt`/`.ts`/`.tsx` (`BuildConfig` reads env/Gradle props). | Maintain (`Verified`). Cleanly remove unused debug inspector / legacy Meta helpers when auditing release attack surface. |
