# AGENTS.md — ReelWrapped Universal Engineering Instructions

This file is the single source of truth for all AI coding agents (Antigravity, Claude Code, Codex, etc.) and human engineers working on **ReelWrapped**.

## 1. Mission & Core Principles

ReelWrapped automatically tracks and analyses Instagram Reels (`com.instagram.android`) consumed by users on Android and generates personalised monthly and annual recaps.

- **No screen or audio capture**: Never use `MediaProjection`, screen sharing, screen recording, screenshots, `AudioPlaybackCapture`, or microphone recording.
- **Metadata-based content intelligence**: Use `AccessibilityService` and legitimate Android APIs to extract creator usernames, captions, hashtags, audio titles/artists, accessible content descriptions, and exposed Reel links/IDs (if any). Perform multilingual NLP (English, Hindi, Hinglish), metadata fingerprinting, similarity matching, and confidence-scored genre classification.
- **Honest distinction**: Clearly distinguish exact Reel ID matches (only if legitimately exposed) from probable metadata matches. Never describe metadata classification as visual video analysis.
- **Real functionality only**: Never use dummy data, simulated tracking, fake analytics, or fabricated AI results in production.
- **No invented Instagram IDs**: Do not hardcode or invent Instagram accessibility resource IDs (`viewIdResourceName`). Observe them on a physical device or use structural/heuristic UI tree matching with configurable signatures.
- **Official APIs only**: Never use unofficial Instagram APIs, stolen session cookies, password collection, private API reverse engineering, or authentication bypasses.
- **Strict privacy**: Never collect private messages, passwords, or unrelated app content.
- **Honest reporting**: Never claim a feature works or a test passed unless it was actually executed and observed. Clearly distinguish verified, partially working, unverified, and blocked capabilities in `docs/FEASIBILITY.md`.

## 2. Repository Layout

- `android/` — Native Kotlin Android application (Jetpack Compose, Material 3, Hilt, Room, AccessibilityService, WorkManager, on-device multilingual NLP & metadata fingerprinting).
- `backend/` — Node.js + TypeScript + Supabase PostgreSQL migrations, RLS policies, Edge Functions / APIs (Phase 3).
- `web/` — Next.js + TypeScript + Tailwind CSS + Framer Motion + Recharts (Phase 4).
- `docs/` — Living engineering documentation (`ARCHITECTURE.md`, `PROJECT_STATUS.md`, `FEASIBILITY.md`, `DECISIONS.md`, `TEST_REPORT.md`, `HANDOFF.md`, `TASKS.md`).

## 3. Session Startup Checklist

1. Read `AGENTS.md`, `docs/PROJECT_STATUS.md`, `docs/HANDOFF.md`, and `docs/FEASIBILITY.md`.
2. Inspect `git status` and `git log -n 5`.
3. Identify the current development phase and pick up unfinished work without overwriting uncommitted changes from another agent.
4. Run relevant tests/builds before and after making changes.
5. Update `docs/PROJECT_STATUS.md`, `docs/TEST_REPORT.md`, `docs/HANDOFF.md`, and `CHANGELOG.md` with actual observed results.

## 4. Build & Test Commands

### Android (`android/`)
Requires JDK 21 (`C:\Program Files\Java\jdk-21` on Windows) and Android SDK (`local.properties` or `ANDROID_HOME`).
- Run unit tests: `./gradlew testDebugUnitTest` (Windows: `.\gradlew.bat testDebugUnitTest`)
- Build debug APK: `./gradlew assembleDebug` (Windows: `.\gradlew.bat assembleDebug`)
- Install on device: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

## 5. Google Play & Android Policy Guardrails

- Never declare the AccessibilityService as an `isAccessibilityTool` disability tool.
- Always show prominent disclosure and require affirmative user consent before enabling AccessibilityService or overlay permissions.
- Never hide mandatory Foreground Service notifications.
- Treat Google Play Accessibility API approval as an unresolved feasibility requirement until formally reviewed/approved.
