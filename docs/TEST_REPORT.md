# Test Report — ReelWrapped

## 1. Automated Unit Tests (`android/`, 2026-12-04)

Executed via `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon` (JDK 21, Gradle 8.13, AGP 8.9.1):
**Result**: `BUILD SUCCESSFUL` in 2m 5s — **10/10 test cases passed across 7 suites, 0 skipped, 0 failures, 0 errors.**

| Test Suite | Test Cases | Passed | Notes |
|---|---|---|---|
| `com.reelwrapped.app.AccountAttributionTest` | 4 | 4 | Multi-signal `ActiveInstagramAccountResolver`, creator-handle isolation, self-profile & clicked switcher switch, `SWITCH_DETECTED -> IDENTITY_UNKNOWN/UNASSIGNED`, new unlinked account `CONFIRMATION_REQUIRED` prompt, `Follow`-button rejection of external profiles |
| `com.reelwrapped.app.AutonomousTrackingPolicyTest` | 1 | 1 | `floatingCounterEnabled` default `false`, `shouldShowScrollIsland` gating |
| `com.reelwrapped.app.GenreClassifierTest` | 1 | 1 | English, Hindi (Devanagari), Hinglish classification + `UNKNOWN` fallback |
| `com.reelwrapped.app.MetadataExtractorTest` | 1 | 1 | Extracts `@username`, caption, `#hashtags`, original audio, language, exposed Reel ID |
| `com.reelwrapped.app.MetadataFingerprintEngineTest` | 1 | 1 | Distinguishes `EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, and `UNIDENTIFIED` |
| `com.reelwrapped.app.ReelsStateMachineTest` | 1 | 1 | Reels entry, home feed/DM/loop filtering, null-root & ViewPager2 transient scroll recovery |
| `com.reelwrapped.app.WrappedAnalyticsEngineTest` | 1 | 1 | Scroll DNA, Reel Personality, Audio Era, Algorithm Evolution, account label & Hall of Fame |

Build artifact verified:
- `android/app/build/outputs/apk/debug/app-debug.apk` (61,728,233 bytes)

## 2. Backend & Web Checks (2026-12-04)

- `backend/` (`npm test; npm run build`, then `npm test`): `pass 1, fail 0`, TypeScript `tsc` exited `0`.
- `web/` (`npx tsc --noEmit`): exited `0`.

## 3. Physical-Device Verification (`motorola_edge_50_fusion`, Instagram `457.0.0.55.73`)

- Installed APK cleanly (`adb install -r -t` -> `Success`, cold launch `TotalTime: 1544 ms`).
- Verified via `sqlite3` that `MIGRATION_2_3` preserved `294` legacy `recognized_reels` and `105` `tracking_sessions` as `UNASSIGNED`/`LEGACY_HISTORICAL` alongside linked profile `@_ashutosh_0.1.0_`.
- Pending unlocked user interaction & Android 16 Accessibility toggle for live Tests 1–8 (`ReelWrappedAcc` node observation and two-account switch test).
