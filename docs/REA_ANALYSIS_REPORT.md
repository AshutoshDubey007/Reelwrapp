# WrappiZ — REA APK Analysis Report

**Analysis Date**: 2026-12-10  
**Target Artifacts**:
- Debug APK: `android/app/build/outputs/apk/debug/app-debug.apk` (`65,565,282` bytes, SHA-256 `14ef15ea924c5cea7484814b29af6ed0141cd12c8a53c74e02007f12585621c7`)
- Unsigned R8 Release APK: `android/app/build/outputs/apk/release/app-release-unsigned.apk` (`6,395,072` bytes, SHA-256 `30298430d61b9410e9033654b7bfa41a9fd720e61982df0e72dcebdb8381dcc7`)

---

## 1. Phase 1 — REA Readiness & Provider Availability

Checked `rea` MCP server (`morluto/rea`) directly during this session:

| REA Capability / Provider | Status | Exact Evidence / Observed Output |
|---|---|---|
| **REA MCP Server Connection** | **Connected** | `rea` MCP active in session (`285` declared tools) |
| **`inspect_apk_signature`** | **Executed** | Debug: `ev_e1d3f331a60e59c91febcfc35f6ad5fa104aa020961054e81a59169aa6eb14ec` (v2 signer `418b325e...`); Release: `ev_314d0dc3463a5d2fac49bc0770a5792a0f6df49588c23fbe77e83851b5848c3b` (`0` signers, unsigned) |
| **`inspect_artifact` + `inspect_analysis_view`** | **Executed** | Debug: `ev_d05e8adebc768e0141c3221657b30fb44c1fce5817d135694f66e171ab9d1675` (`164` nodes, `223` occurrences, `0` integrity contradictions); Release: `ev_b49c0af90c12f8041bc882ae92c9c0de861f59bfc108e70e874bf29f9a6c0fa5` (`110` nodes, `169` occurrences, `status: "complete"`) |
| **`audit_release_exposure`** | **Executed** | Debug: `ev_64b62051...` (`exposed: 0`); Release: `ev_4d1b49e7...` (`exposed: 0`, `not_observed: 2`) |
| **`list_frida_devices`** | **Executed** | Detected `local`, `socket`, `barebone`, and `adb-ZA222V2ZQX-ssYlVe._adb-tls-connect._tcp` (`motorola edge 50 fusion`) |
| **`inspect_android_package` / JADX** | **Unavailable** | `capability_unavailable`: `REA_JADX_MCP_JAR is not set.` |
| **`inspect_adb_client` / `list_adb_devices`** | **Unavailable** | `capability_unavailable`: `The adb binary could not be selected from the Windows PATH/PATHEXT.` (`REA_ADB_PATH` unset in MCP env) |
| **`inspect_apktool_client`** | **Unavailable** | `capability_unavailable`: `The apktool launcher was not found on the selected Windows PATH/PATHEXT.` |
| **`inspect_jeb_client`** | **Unavailable** | `capability_unavailable`: `fetch failed` on `http://127.0.0.1:8425/mcp` |
| **CLI (`rea doctor`)** | **Unavailable on PATH** | `'rea' is not recognized` in host shell |

### Exact Configuration Commands for Full Optional REA Providers on Windows
If the project owner wishes to enable JADX/ADB/Apktool inside REA MCP later:
```powershell
# 1. Point REA MCP to existing Android SDK ADB:
#    REA_ADB_PATH = "C:\Users\Ashutosh\AppData\Local\Android\Sdk\platform-tools\adb.exe"
#
# 2. Download verified jadx-headless-mcp JAR and wire REA_JADX_MCP_JAR:
#    URL: https://github.com/1013503897/jadx-headless-mcp/releases/download/v0.8.0/jadx-headless-mcp-0.8.0-all.jar
#    Verify SHA-256: 4b9a01c23845c123c217840182d2b5f2c26a7ca20dec3d08810b310fc80a2372
#    REA_JADX_MCP_JAR = "<absolute-path>\jadx-headless-mcp-0.8.0-all.jar"
#
# 3. Optional Apktool: set REA_APKTOOL_COMMAND = "<absolute-path>\apktool.bat"
```
*Note: Where REA JADX/ADB providers returned `capability_unavailable`, Android SDK `aapt2` (`36.0.0`), DEX/ZIP string inspection, direct host `adb.exe`, and source inspection were used explicitly alongside bundled REA tools and are clearly labelled below.*

---

## 2. Compiled APK Binary & Container Evidence (`app-debug.apk` & `app-release-unsigned.apk`)

| Artifact Metric | Debug APK (`app-debug.apk`) | Unsigned R8 Release APK (`app-release-unsigned.apk`) | Verification Tool |
|---|---|---|---|
| **Exact Byte Size** | `65,565,282` bytes | `6,395,072` bytes | REA `inspect_apk_signature` & `inspect_artifact` |
| **Container Graph** | `164` nodes, `223` occurrences, `0` integrity contradictions | `110` nodes, `169` occurrences, `0` integrity contradictions | REA `inspect_artifact` |
| **APK Signing Schemes** | `v2` (`1` debug signer `418b325e...`) | `none` (`0` signers; unsigned awaiting Play upload keystore) | REA `inspect_apk_signature` |
| **DEX Layout** | `14` DEX files (`classes.dex` `44.06 MB` + `classes2..14.dex`) | Single R8-minified `classes.dex` (`2,992,224` bytes) | REA `inspect_analysis_view` |
| **Native `.so` Libraries** | Jetpack only: `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` (4 ABIs) | Same Jetpack-only `.so` pair | APK ZIP + Android `aapt2` |
| **Debuggable Flag** | `android:debuggable=true` | Absent (`false`) | Android SDK `aapt2 dump xmltree` |
| **Release Exposure Checks** | `exposed: 0` (`unknown: 12`, `not_assessed: 3`) | `exposed: 0` (`not_observed: 2`, `unknown: 3`, `not_assessed: 1`) | REA `audit_release_exposure` |
| **Sensitive String Audit in Release `classes.dex`** | `0` hits for `MediaProjection`, `AudioPlaybackCapture`, `SYSTEM_ALERT_WINDOW`, `getInstalledPackages`, `queryIntentActivities`, `USAGE_STATS`; `2` hits for `disableSelf` | Audited in release `classes.dex` | Host DEX binary scan |

---

## 3. Compiled Manifest, Permissions & Accessibility Configuration (`aapt2` + Hardware `dumpsys`)

### Merged APK Permissions (`aapt2 dump permissions` — Identical Debug & Release)
1. `android.permission.INTERNET` — Google/Supabase cloud backup & analytics sync (optional; offline tracking requires no network)
2. `android.permission.FOREGROUND_SERVICE` & `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` — `FloatingCounterService` (`android:foregroundServiceType="specialUse"`)
3. `android.permission.POST_NOTIFICATIONS` — Optional live counter notification
4. `android.permission.RECEIVE_BOOT_COMPLETED` — Merged from `BootCompletedReceiver` and WorkManager `RescheduleReceiver`
5. `android.permission.WAKE_LOCK` — Transitive from WorkManager (`CloudSyncWorker`)
6. `android.permission.ACCESS_NETWORK_STATE` — Transitive from WorkManager
7. `com.reelwrapped.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` — AndroidX Core signature guard

**Confirmed Absent**: `SYSTEM_ALERT_WINDOW`, `PACKAGE_USAGE_STATS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `RECORD_AUDIO`, `CAMERA`, `READ_MEDIA_*`, `QUERY_ALL_PACKAGES`, `DETECT_SCREEN_CAPTURE`, and `AD_ID`.  
`<application>` explicitly declares `android:allowBackup="false"` and `android:allowAudioPlaybackCapture="false"`.  
`<queries>` declares only `com.instagram.android` and `https://www.instagram.com` `ACTION_VIEW`.

### Compiled `res/xml/accessibility_service_config.xml` & Live Service State
Verified in compiled binary (`aapt2 dump xmltree`) and on `motorola edge 50 fusion` (`dumpsys accessibility`):
- `packageNames = "com.instagram.android"`
- `accessibilityEventTypes = 0x00001820` (`TYPE_WINDOW_STATE_CHANGED | TYPE_WINDOW_CONTENT_CHANGED | TYPE_VIEW_SCROLLED`)
- `accessibilityFlags = 0x00000011` (`FLAG_DEFAULT | FLAG_REPORT_VIEW_IDS`)
- `accessibilityFeedbackType = 0x00000010` (`FEEDBACK_GENERIC`)
- `notificationTimeout = 120`
- `canRetrieveWindowContent = true`
- `isAccessibilityTool = false`

---

## 4. Architecture Comparison: APK vs Source Code & Hardening Applied

Compared compiled manifest, resources, and `ReelsAccessibilityService.kt`, `ReelsStateMachine.kt`, `TrackingCoordinator.kt`, `ScrollIslandController.kt`, and `FloatingCounterService.kt`:

1. **Reel Appearance Detection & Metadata Extraction**:
   - `ReelsAccessibilityService.onAccessibilityEvent()` exits early with zero node inspection whenever `pkg != "com.instagram.android"`.
   - `TYPE_WINDOW_CONTENT_CHANGED` events during active `REEL_ACTIVE` state are throttled (`320ms`), bounded at `MAX_DEPTH=28` / `MAX_NODES=320`, and off-screen nodes are discarded.
   - `ReelsStateMachine` confirms Reel transitions via `clips_viewer_view_pager` scroll + screen classification, rejects Home Feed, Stories, Comments, Share Sheets, DMs, Conversations, and partial/cancelled swipes.
   - Missing creator/caption/audio metadata never prevents valid Reel counting.
2. **Overlay Architecture & Foreground Watchdog**:
   - Uses `WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY` (`FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN`) rather than `SYSTEM_ALERT_WINDOW`.
   - Floating Scroll Island defaults to `false` (`floatingCounterEnabled = false`) and detaches immediately on screen lock (`ACTION_SCREEN_OFF`), pause, stop, or `OUTSIDE_INSTAGRAM`, backed by a `350ms` watchdog that runs **only while Scroll Island is attached** (`pm.isInteractive` + `rootInActiveWindow?.packageName`).
3. **Battery Consumption Assessment**:
   - `ScrollIslandSymbolView` uses zero infinite animation loops (`260ms`/`320ms` one-shot animators gated on `ValueAnimator.areAnimatorsEnabled()`).
   - `overlayWatchdogJob` does zero polling when Scroll Island is disabled/hidden or when the screen is off (`pm.isInteractive == false`).
   - `TYPE_VIEW_CLICKED` removal + `320ms` content-change throttling avoid unnecessary wakeups.
4. **Confirmed Unnecessary Complexity & Hardening Implemented**:
   - **Immediate (`0ms`) DM / Conversation Overlay Detach**: Added `ReelsAccessibilityService.shouldDetachOverlayImmediately()` so entering `INSTAGRAM_DIRECT_MESSAGES` or `INSTAGRAM_CONVERSATION` detaches Scroll Island immediately (`0ms`) rather than waiting `450ms`.
   - **Release Logcat Guard**: Gated per-event `Log.d(TAG, "IG event type=...")` in `ReelsAccessibilityService.kt` behind `if (BuildConfig.DEBUG)`.
   - **Explicit Broadcast Hardening**: Updated `ACTION_SCREEN_OFF` receiver registrations in `ReelsAccessibilityService.kt` and `FloatingCounterService.kt` to use `ContextCompat.registerReceiver(..., ContextCompat.RECEIVER_NOT_EXPORTED)`.
   - **Dead Code Removal**: Removed unused `onSwitchProfile` callback from `ScrollIslandController.kt` and `ReelsAccessibilityService.kt`.
