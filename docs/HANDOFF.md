# Agent Handoff — ReelWrapped

## Current State
- Multi-account Instagram Profile Linking, Smart Account Attribution (`AccountAttributionStateMachine`), Scroll Island multi-account HUD, Account-scoped Monthly/Annual Wrapped, Optional Instagram JSON/ZIP Import, Room `MIGRATION_2_3`, Supabase `002_instagram_profiles.sql` + RLS, and Phase A tracking/timer/overlay fixes are implemented and verified via unit tests (`9/9` passed across 7 suites), Android APK build (`61,941,200` bytes), backend tests/build, and web typecheck.

## Physical Device Multi-Account Test Checklist (Once ADB Connected)
1. Install APK over existing build (to verify `MIGRATION_2_3` preserves legacy rows as `UNASSIGNED` + `LEGACY_HISTORICAL`):
   `adb install -r android\app\build\outputs\apk\debug\app-debug.apk`
2. Verify Accessibility permission works one-time and opening Instagram directly counts Reels autonomously without opening ReelWrapped.
3. Verify Floating Counter defaults OFF (counts in background), then toggle ON on Home/Profile and confirm Scroll Island attaches reliably with live 1s session timer ticking.
4. Execute two-account test: Link Account A & Account B -> select Account A -> watch 10 Reels -> switch to Account B (via Scroll Island or Instagram profile/switcher) -> watch 5 Reels -> switch back to Account A -> watch 3 Reels -> confirm `13` on Account A, `5` on Account B, `18` Combined, and separate Wrapped stories.
