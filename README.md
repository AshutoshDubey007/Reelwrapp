# ReelWrapped

**ReelWrapped** automatically tracks and analyses Instagram Reels (`com.instagram.android`) consumed on Android and generates personalised monthly and annual recaps.

> **Status**: Phase 0 — Technical Feasibility & Native Android Proof of Concept.

## Architecture

- `android/` — Native Kotlin Android app (Jetpack Compose, Material 3, Hilt, Room, AccessibilityService, MediaProjection, AudioPlaybackCapture, ML Kit OCR).
- `backend/` — Supabase PostgreSQL + Edge Functions + Node.js/TypeScript (Phase 3).
- `web/` — Next.js + Tailwind CSS + Framer Motion + Recharts (Phase 4).
- `docs/` — Architecture, feasibility report, test results, decisions, tasks, and agent handoff notes.

## Prerequisites

- **JDK 21** (e.g., `C:\Program Files\Java\jdk-21`)
- **Android SDK** (Platform 35 / Build Tools 35+, `adb`)
- **Physical Android device** (Android 10+ / API 29+ recommended; Android 14+ / API 34+ for app-specific MediaProjection) with Instagram (`com.instagram.android`) installed for Phase 0 validation.

## Quick Start (Android PoC)

```powershell
cd android
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

Install onto a connected device:

```powershell
adb install -r android\app\build\outputs\apk\debug\app-debug.apk
```

See [docs/HANDOFF.md](docs/HANDOFF.md) and [docs/FEASIBILITY.md](docs/FEASIBILITY.md) for the physical-device 100-Reel validation protocol.
