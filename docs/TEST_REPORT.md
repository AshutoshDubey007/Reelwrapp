# Test Report — ReelWrapped

## 1. Automated Unit Tests (`android/`)

Executed via `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon` (JDK 21, Gradle 8.13, AGP 8.9.1):
**Result**: `BUILD SUCCESSFUL` — **5/5 tests passed, 0 skipped, 0 failures, 0 errors.**

| Test Suite | Test Cases | Passed | Notes |
|---|---|---|---|
| `com.reelwrapped.app.GenreClassifierTest` | 1 | 1 | English, Hindi (Devanagari), Hinglish classification + `UNKNOWN` fallback |
| `com.reelwrapped.app.MetadataExtractorTest` | 1 | 1 | Extracts `@username`, caption, `#hashtags`, original audio, language, exposed Reel ID |
| `com.reelwrapped.app.MetadataFingerprintEngineTest` | 1 | 1 | Distinguishes `EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, and `UNIDENTIFIED` |
| `com.reelwrapped.app.ReelsStateMachineTest` | 1 | 1 | Reels entry, debounce, comment overlay filtering, scroll transition, session end |
| `com.reelwrapped.app.WrappedAnalyticsEngineTest` | 1 | 1 | Scroll DNA, Reel Personality, Audio Era, Algorithm Evolution from real entities |

Build artifact verified:
- `android/app/build/outputs/apk/debug/app-debug.apk` (60,728,578 bytes)

## 2. Physical Device Startup & Regression Verification

Executed on physical Android device (`adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp`) via ADB:
- **Existing-install cold relaunch**: `Status: ok`, `TotalTime: 1266 ms`, process stayed alive (`PID=6691`)
- **Fresh-install cold launch** (after `adb uninstall`): `Status: ok`, `TotalTime: 1608 ms`, process stayed alive (`PID=8528`)
- **Crash buffer (`adb logcat -b crash -d`)**: 0 fatal exceptions (empty after both launches)
- **Permissions**: App launches cleanly without Accessibility permission or Overlay permission granted.

## 3. Physical Device 100-Reel Validation Protocol

*Not yet executed (requires physical Android device with `com.instagram.android` installed).*

### Metrics to Measure on Physical Device
1. Reel transition detection precision & recall (100 manually verified Reels)
2. False-positive rate (likes, comments, shares, profile visits, DMs, loading)
3. Creator username extraction coverage (%)
4. Caption & hashtag extraction coverage (%)
5. Audio metadata extraction coverage (%)
6. Exposed Reel URL/ID frequency (%) vs probable metadata match accuracy
7. Multilingual (English/Hindi/Hinglish) genre classification accuracy
8. Battery, memory, and CPU usage over 15–30 min session
9. Behaviour on screen lock, app switch, service interruption, and device reboot
