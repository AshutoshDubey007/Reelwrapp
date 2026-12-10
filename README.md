# WrappiZ (ReelWrapped)

**WrappiZ** automatically tracks and analyses Instagram Reels (`com.instagram.android`) watched on Android using metadata-only `AccessibilityService` intelligence and generates personalised Daily, Weekly, Monthly, Annual, and All-Time Wrapped recaps — **without ever requiring an Instagram login or account linking** — featuring **Sunset Social** (official light editorial default with **Bricolage Grotesque** typography) plus **13 optional free visual themes (14 total)**.

> **Strict Privacy Architecture**: Zero screen recording, zero `MediaProjection`, zero screenshots, zero `AudioPlaybackCapture`, and zero microphone recording. Direct Messages (`DMs`), passwords, Instagram credentials, and unrelated applications are never inspected.

## Simplified Architecture

- `android/` — Native Kotlin Android app (Jetpack Compose, Material 3, Hilt, Room v4, WorkManager, DataStore, package-scoped `AccessibilityService`, optional `Scroll Island` via `TYPE_ACCESSIBILITY_OVERLAY`, combined Reels tracking across any Instagram account used on the device, 14 customisable UI themes with 49 bundled SIL OFL 1.1 offline TTF fonts + Noto Sans Devanagari fallback, Google Sign-In via Supabase Auth, on-device multilingual NLP, SHA-256 metadata fingerprinting, 4:5 PNG / 9:16 PNG / 9:16 H.264 MP4 / JSON exports, and optional Instagram archive JSON/ZIP importer).
- `backend/` — Node.js + TypeScript sync, combined summary/export, appearance preference endpoints, and account deletion API (`server.ts`), Zod v4 validation (`SUNSET_SOCIAL` + 14-theme allowlist), Supabase PostgreSQL migrations (`001`–`006`) with Row Level Security.
- `web/` — Next.js 15 + React 19 + Tailwind CSS v4 + Recharts portal (`/`, `/auth`, `/dashboard`, `/recaps`, `/wrapped`, `/share/[id]`, `/privacy`, `/terms`, `/account/delete`) with Sunset Social identity, self-hosted WOFF2 fonts, interactive 14-theme showcase, and Google-user isolated theme persistence.
- `docs/` — Living engineering, compliance, licensing, and test documentation ([RELEASE_READINESS_REPORT.md](docs/RELEASE_READINESS_REPORT.md), [REA_ANALYSIS_REPORT.md](docs/REA_ANALYSIS_REPORT.md), [BRAINPAL_COMPARISON_REPORT.md](docs/BRAINPAL_COMPARISON_REPORT.md), [ALTERNATIVE_TRACKING_FEASIBILITY.md](docs/ALTERNATIVE_TRACKING_FEASIBILITY.md), [ACCESSIBILITY_COMPATIBILITY_REPORT.md](docs/ACCESSIBILITY_COMPATIBILITY_REPORT.md), [PAYMENT_APP_COMPATIBILITY.md](docs/PAYMENT_APP_COMPATIBILITY.md), [THEME_IMPLEMENTATION_REPORT.md](docs/THEME_IMPLEMENTATION_REPORT.md), [FONT_LICENSES.md](docs/FONT_LICENSES.md), [PROJECT_STATUS.md](docs/PROJECT_STATUS.md), [TEST_REPORT.md](docs/TEST_REPORT.md), [SECURITY_AUDIT.md](docs/SECURITY_AUDIT.md), [PLAY_COMPLIANCE.md](docs/PLAY_COMPLIANCE.md), [DEPLOYMENT.md](docs/DEPLOYMENT.md), [HANDOFF.md](docs/HANDOFF.md)).

## Prerequisites

- **JDK 21** (e.g., `%USERPROFILE%\.jdks\jdk-21.0.13.1+2`)
- **Android SDK** (`ANDROID_HOME` or `local.properties`)
- **Node.js 22+** (for `backend/` and `web/`)

## Build & Test Commands

### Android (`android/`)
```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug --no-daemon
```

Install onto a connected physical device:
```powershell
adb install -r android\app\build\outputs\apk\debug\app-debug.apk
```

### Backend (`backend/`)
```powershell
cd backend
npm ci
npm run build
npm test
```

### Web (`web/`)
```powershell
cd web
npm ci
npx tsc --noEmit
npm run build
```

## Current Status & Open Gates
- Automated unit tests and builds are verified across Android (`26/26` unit tests across 10 suites, `0` lint errors / `45` warnings, `49/49` bundled TTF fonts verified in R8 release; `3/3` hardware `connectedDebugAndroidTest` passed on `motorola_edge_50_fusion - 16` in the prior pass), Backend (`11/11` tests, `0` audit vulnerabilities), and Web (`13/13` routes, `2` non-critical bundled `next/postcss` build-time advisories) — see [docs/TEST_REPORT.md](docs/TEST_REPORT.md) and [docs/RELEASE_READINESS_REPORT.md](docs/RELEASE_READINESS_REPORT.md).
- REA artifact audit (`inspect_apk_signature`, `inspect_artifact`, `audit_release_exposure`, `list_frida_devices`) and live isolated BrainPal (`com.brainrot.android`) vs WrappiZ hardware comparison completed — IRCTC (`4.3.23`) exempted Play-installed BrainPal (`capabilities=33`) while flagging sideloaded debug WrappiZ (`capabilities=1`), whereas `Google Pay`, `UTS`, and `CRIS SwaRail` showed no accessibility blocks ([docs/REA_ANALYSIS_REPORT.md](docs/REA_ANALYSIS_REPORT.md), [docs/BRAINPAL_COMPARISON_REPORT.md](docs/BRAINPAL_COMPARISON_REPORT.md), [docs/ALTERNATIVE_TRACKING_FEASIBILITY.md](docs/ALTERNATIVE_TRACKING_FEASIBILITY.md), [docs/ACCESSIBILITY_COMPATIBILITY_REPORT.md](docs/ACCESSIBILITY_COMPATIBILITY_REPORT.md)).
- Remaining physical/release validation includes Play-signed release testing against IRCTC, `>=100`-Reel human ground-truth audit, `PhonePe`/`Paytm` (not installed), and upload keystore + Supabase CLI pushes (see [docs/HANDOFF.md](docs/HANDOFF.md)).
- Supabase migrations `005`–`006` require owner CLI auth/approval (`dpcemlgmpbfnrbcwrpro`), release signing requires upload keystore env vars, and Google Play Accessibility API approval remains an unresolved external policy gate (see [docs/PLAY_COMPLIANCE.md](docs/PLAY_COMPLIANCE.md)).
