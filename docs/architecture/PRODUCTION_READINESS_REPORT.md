# Production & Release Readiness Report — WrappiZ

**Audit Date**: 2026-12-15 (`Status: NOT PRODUCTION-READY for Public Google Play Launch — 5 P0/High Blockers Remain`)

---

## 1. Immediate Production Blockers (Must Complete Before Store Submission)

| Priority | Blocker | Verified Evidence | Required Resolution |
|---|---|---|---|
| **P0** | **1. Missing Upload Keystore & Unsigned Release `.apk`/`.aab`** | `build.gradle.kts:47-74`, `REA inspect_apk_signature` (`strongest_scheme: none`), `app-release.aab` stale since `2026-12-11` | Generate/configure Play Upload Keystore via env/secrets (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), run clean `./gradlew bundleRelease`, inspect V2/V3/AAB signatures. |
| **P0** | **2. Google Play Accessibility API Policy Approval** | `accessibility_service_config.xml` (`isAccessibilityTool="false"`), `PLAY_COMPLIANCE.md` | Submit Permissions Declaration Form + compliant demo video in Google Play Console proving no alternative API (`UsageStatsManager`/Graph API) supports core functionality. Expect multi-week manual review risk. |
| **P0** | **3. IRCTC Rail Connect Appdome Block & Untested Signed Play Build** | `ACCESSIBILITY_COMPATIBILITY_REPORT.md` (flagging sideloaded `app-debug.apk` `"WrappiZ"` while sparing Play-installed BrainPal) | Upload Play-signed build to **Google Play Internal Testing**, test on non-rooted phone with Developer Options & ADB **OFF** against IRCTC, GPay UPI PIN, PhonePe, Paytm, and YONO; contact Appdome/IRCTC support if Play provenance still flags. |
| **P1** | **4. Live `100`-Reel Hardware Verification of `v1.9.2` Fix** | Unit tests pass `65/65`, physical `v1.9.2` APK installed onto `ZA222V2ZQX` (`2026-12-15`), live scroll logs not yet captured | Execute 100-Reel ground-truth count + smoothness test (`>=99%` precision/recall, `+1` per Reel, zero scroll jank) + physical `MediaCodec` 9:16 MP4 export + instrumentation test run on `Medium_Phone_API_37.0` AVD. |
| **P1** | **5. Supabase Production Migrations (`005` & `006`) + Key Injection + Full Account Deletion** | Remote Supabase `005`/`006` not yet pushed; `BuildConfig.SUPABASE_URL` empty in default local builds; `DELETE /api/v1/account` does not remove `auth.users` | Push SQL `005` & `006` via approved CLI, inject public `SUPABASE_URL`/`SUPABASE_ANON_KEY` in release CI/Gradle, and add `auth.admin.deleteUser()` + CORS headers on backend. |

---

## 2. Build & CI/CD Pipeline Audit (`.github/workflows/ci.yml` & Deployment)

- **GitHub Actions (`.github/workflows/ci.yml`)**: Runs on push/PR to `main` across 3 jobs:
  1. `android`: JDK 21 (Temurin) -> `./gradlew testDebugUnitTest assembleDebug --no-daemon` *(Does **not** run `lintDebug`, `assembleRelease`, or emulator instrumentation tests).*
  2. `backend`: Node 22 -> `npm ci && npm run build && npm test`.
  3. `web`: Node 22 -> `npm ci && npm run build` *(Next.js static/SSR build; no deployment workflow or Vercel config committed yet).*
- **Missing Deployment Infrastructure**: No automated CD pipeline to Vercel (Web), container/Fly/Railway host (Backend), Supabase migration runner, or Google Play Fastlane/Gradle Play Publisher (`Internal Testing -> Closed Testing -> Production`).

---

## 3. Consolidated Verdict by Architecture Pillar

| Area | Score / Maturity | Honest Rationale |
|---|---|---|
| **Tracking Accuracy & Ad Filtering** | **Strong (`Unit-Verified`), Pending Field Pass** | Generation isolation, comment immunity, fling-settle `+2` fix (`1.9.2`), burst throttle, atomic `appearanceUuid` ledger pass `65/65` tests; awaiting live `1.9.2` phone confirmation. |
| **Database Integrity & Migrations** | **Good Local / Incomplete Cloud Parity** | Room `v7` non-destructive migrations & `.bak` safe; lacks Room indices/schema export & one-way cloud sync lacks restore + `v6/v7` ad/appearance columns. |
| **Security & Privacy** | **High Privacy, Medium Token/API Gaps** | Zero DMs/passwords/screenshots/audio capture (`Verified`); needs Keystore-encrypted JWT storage, OAuth refresh tokens, backend CORS, and full `auth.users` deletion. |
| **Widgets, Themes, Wrapped & Intro** | **Feature-Complete & Visually Rich** | 14 free themes, 49 OFL fonts, 10 responsive SizeF widgets + quick toggle, ExoPlayer + MediaCodec 9:16 MP4 + noBackupFilesDir persistence. Web subpages need light-mode CSS alignment. |
| **Play Store & Banking Compatibility** | **Blocked Externally** | Technical minimization exemplary (`isAccessibilityTool="false"`, `disableSelf()`), **but** Play Accessibility review + IRCTC Play-build result + upload keystore remain unresolved blockers. |
