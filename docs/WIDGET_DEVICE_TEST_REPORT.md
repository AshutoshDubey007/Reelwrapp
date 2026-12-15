# WrappiZ — Widget Device & Emulator Test Report

**Date**: 2026-12-14  
**Environments Tested**:
1. **Android 17 Emulator (`Medium_Phone_API_37.0`, API 37, Pixel Launcher `com.google.android.apps.nexuslauncher`)**
2. **Physical Motorola Edge 50 Fusion (`ZA222V2ZQX`, Android 16, Motorola Launcher `com.motorola.launcher3`)**

---

## 1. Automated Device Instrumentation Tests (`connectedDebugAndroidTest` on Android 17 Emulator)

Executed `.\gradlew.bat connectedDebugAndroidTest --no-daemon` (`ANDROID_SERIAL=emulator-5554`):
- **Result**: **5/5 tests PASSED, 0 failures, 0 errors, 0 skipped** (`TEST-Medium_Phone_API_37.0(AVD) - 17-_app-.xml`).
- `WrappizInstrumentedTest` (`3/3` passed): database `v2->v7` migration integrity, `ReelsStateMachine` live runtime filtering, `ThemeRegistry` & `TrackingPreferences` across all 14 themes.
- `WidgetRuntimeInstrumentationTest` (`2/2` passed):
  - Verified all **10** registered `AppWidgetProvider`s in `AppWidgetManager.installedProviders`, with `WrappizWidgetConfigureActivity` and non-zero API 31+ `previewLayout`.
  - Inflated live `RemoteViews` across all **10** widget types × **6** responsive buckets (`1×1`, `2×1`, `2×2`, `4×1`, `4×2`, `4×3`) × **6** `WidgetBackgroundStyle`s (`SOLID_THEME`, `SOFT_GRADIENT`, `SEMI_TRANSPARENT`, `DARK`, `LIGHT`, `MINIMAL_TRANSPARENT`) on Android 17 UI host (`widget_hero_image` & `widget_bg_image` non-null drawables, `1×1` hides `widget_secondary`, `2×1..4×3` display informative secondary metrics).
  - Verified Room `DailyStatEntity` + `RecognizedReelEntity` + `TrackingSessionEntity` aggregation: empty state stays `0`, large counts format cleanly (`125,450` -> `125.5K` with TalkBack exact `"125,450"`), sponsored ads remain strictly separated (`29` filtered, `+0` organic), streaks compute cleanly (`3` days), and `WidgetDateChangeReceiver.onReceive(ACTION_DATE_CHANGED)` runs crash-free (`nullable goAsync()`).

---

## 2. Live Launcher & Studio Verification Results

| Check | Device / Launcher | Result | Observed Evidence |
|---|---|---|---|
| **All 10 Providers Discoverable** | Android 17 (`emulator-5554`) Pixel Launcher | **PASS** | `dumpsys appwidget` lists providers `[36..45]`; Pixel Launcher Widget Picker displays `"WrappiZ · 10 widgets"` |
| **`requestPinAppWidget` Flow** | Android 17 Pixel Launcher + Widget Studio | **PASS** | Native `"Add to home screen"` system sheet renders `REELS TODAY · 124 · 52m · +14% vs yest`, pins `WrappizDailyCounterWidgetProvider` cleanly |
| **Pinned Launcher Rendering** | Android 17 Pixel Launcher Page 2 | **PASS** | Renders Sunset gradient card, `TODAY'S REELS`, phone mascot, `0`, `0m`, `Tracking off`, refresh icon |
| **Widget Studio Controls** | Android 17 (`emulator-5554`) | **PASS** | Interactive preview renders `1×1`, `2×1`, `2×2`, `4×1`, `4×2`, `4×3` grids + `Theme`/`Dark`/`Bright`/`Sunset` background switches without chip clipping |
| **Physical APK Upgrade & Preservation** | Motorola Edge 50 Fusion (`ZA222V2ZQX`) | **PASS** | Installed updated `app-debug.apk` cleanly (`Success`); `dumpsys appwidget` confirmed pinned widget `id=8` (`WrappizDailyCounterWidgetProvider` on `com.motorola.launcher3`) preserved with `zombie=false` |

> **Honest Scope Note**: After installing the updated APK onto `ZA222V2ZQX`, ADB was detached while the owner tested directly on the phone, so live post-update Motorola drag-resize screenshots and hardware `connectedDebugAndroidTest` logs remain to be captured if an additional hardware ADB trace is desired.
