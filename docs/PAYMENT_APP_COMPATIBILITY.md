# Payment Application Compatibility Audit — WrappiZ

**Audit Date**: 2026-12-10  
**Scope**: `AndroidManifest.xml`, `accessibility_service_config.xml`, `ReelsAccessibilityService.kt`, `ScrollIslandController.kt`, APK signing/distribution, and comparison against BrainPal's publicly documented model.  
**Physical-Device Status**: Tested live on `motorola edge 50 fusion` (Android 16, SDK 36) before wireless ADB disconnected (`task-1501`). **IRCTC Rail Connect (`4.3.23`) confirmed blocking with `"Accessibility Permission detected"` listing `"WrappiZ"` whenever `ReelsAccessibilityService` is enabled**, and stopping immediately when Accessibility was disabled (`enabled_accessibility_services = null`). Full analysis in [ACCESSIBILITY_COMPATIBILITY_REPORT.md](ACCESSIBILITY_COMPATIBILITY_REPORT.md).

7. **Unused `typeViewClicked` Removed & Explicit `Stop Tracking -> disableSelf()` (Added 2026-12-10)**:
   - Removed unused `typeViewClicked` from `accessibility_service_config.xml` and set `android:allowAudioPlaybackCapture="false"` on `<application>` in `AndroidManifest.xml`.
   - Wired explicit user-triggered **Stop Tracking** (`TrackingCoordinator.stopTracking()` -> `ReelsAccessibilityService.requestDisableSelf()` using official `AccessibilityService.disableSelf()`) to save the active Reels session cleanly, preserve all historical data, detach Scroll Island, and turn off the Accessibility Service so IRCTC/banking apps can be used without hunting through settings. Never triggers automatically on banking/payment app launch.

---

## 1. Root-Cause Audit: Why Payment & Banking Apps Restrict Access

Package filtering (`android:packageNames="com.instagram.android"`) **only** limits which `AccessibilityEvent`s Android dispatches to `ReelsAccessibilityService`; it does **not** hide the service from other applications. Financial and ticketing apps (Google Pay, PhonePe, Paytm, IRCTC Rail Connect, banking apps) query `AccessibilityManager.getEnabledAccessibilityServiceList()` and `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` at launch or before UPI PIN entry and inspect:

1. **`CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT` + `isAccessibilityTool="false"`**:
   - WrappiZ declares `android:canRetrieveWindowContent="true"` (required to read Instagram Reels node metadata) and `android:isAccessibilityTool="false"` (required by Google Play policy for non-disability apps).
   - Many Indian fintech/UPI SDKs treat any enabled non-disability AccessibilityService with window-content retrieval as a potential screen-reading / overlay-jacking risk.
2. **Unused `flagRetrieveInteractiveWindows` (Fixed)**:
   - Previously, `accessibility_service_config.xml` included `flagRetrieveInteractiveWindows`, which signals system-wide multi-window inspection capability (`getWindows()`). WrappiZ never calls `getWindows()`.
   - **Fix Applied**: Removed `flagRetrieveInteractiveWindows` from `accessibility_service_config.xml` (leaving `flagDefault|flagReportViewIds`).
3. **Unchecked `rootInActiveWindow` Outside Instagram (Fixed)**:
   - Previously, `ReelsAccessibilityService.onAccessibilityEvent()` called `rootInActiveWindow` and walked up to 320 nodes *before* checking `if (pkg == "com.instagram.android")`.
   - **Fix Applied**: Added an early return before touching `rootInActiveWindow` or `event.source` whenever `pkg != "com.instagram.android"`. Non-Instagram packages only emit a minimal `{packageName, eventType, timestampMs}` signal with `rootNode = null`.
4. **Immediate Overlay Removal Outside Instagram — Including Package-Filtered Transitions (Fixed)**:
   - Previously, `observeOverlayState()` waited `450ms` before detaching `Scroll Island` (`TYPE_ACCESSIBILITY_OVERLAY`) when switching out of Instagram, **and** because `android:packageNames="com.instagram.android"` filters out Home/GPay/IRCTC `AccessibilityEvent`s, `onAccessibilityEvent()` would not fire when leaving Instagram!
   - **Fix Applied**: (a) Detaches `Scroll Island` immediately (`0ms`) whenever `detectedScreen == OUTSIDE_INSTAGRAM`, `trackingState == OUTSIDE_INSTAGRAM`, or `ACTION_SCREEN_OFF` fires; and (b) Added a lightweight `350ms` foreground-package-only watchdog (`ensureOverlayForegroundWatchdog()` + `shouldHideOverlayForForegroundPackage`) inside `ReelsAccessibilityService.kt` that runs **strictly while Scroll Island is attached** (`lastOverlayRequestedVisible == true`), checks only `rootInActiveWindow?.packageName`, and immediately detaches the overlay if the active window package is no longer `com.instagram.android` (never traversing child nodes or reading screen content).
5. **Redundant Overlay Permissions**:
   - Verified `SYSTEM_ALERT_WINDOW` is **not** requested in `AndroidManifest.xml` (`TYPE_ACCESSIBILITY_OVERLAY` is used exclusively when Floating Counter is enabled).
   - Floating Counter remains **OFF by default** (`floatingCounterEnabled = false`).
6. **Development/Debug APK vs Play-Signed Release Build**:
   - Sideloaded debug APKs (`android:debuggable="true"`, debug keystore, `installerPackageName == null` / ADB install) frequently fail stricter banking/Play-Integrity checks (e.g., Google Pay / IRCTC / RBI-regulated UPI apps that reject sideloaded or debug-signed AccessibilityServices).
   - **Comparison with BrainPal (`https://brainpalapp.ai/legal/privacy-policy`)**:
     - Publicly, BrainPal uses Android's Accessibility Service API for local scroll-detection/counting on short-form video apps (Instagram, YouTube Shorts, etc.) without reading private messages or recording video content, and states on-device processing.
     - Crucially, BrainPal is distributed via **Google Play** (`com.android.vending` installer, Play App Signing, non-debuggable release binary) and may also benefit from Play distribution trust or specific anti-fraud SDK allowlists. Even with identical technical minimalism, **package filtering alone does not guarantee payment-app compatibility** for an unsigned/sideloaded APK, and BrainPal's Play Store availability does not guarantee identical allowlisting for WrappiZ.

---

## 2. Consolidated Physical-Device Testing Matrix

Execute each row under identical conditions (Instagram tracked, then opening the target payment app) across the controlled comparison matrix below:
1. **Control 0**: Both WrappiZ and BrainPal AccessibilityServices disabled
2. **Control B**: BrainPal (Google Play) Accessibility enabled, WrappiZ disabled
3. **WrappiZ-BG**: WrappiZ Accessibility enabled, BrainPal disabled, Scroll Island OFF
4. **WrappiZ-Overlay**: WrappiZ Accessibility enabled, BrainPal disabled, Scroll Island ON
5. **WrappiZ-Signed-Release**: Signed non-debuggable `app-release.apk` (`android:debuggable="false"`)
6. **WrappiZ-Play-Internal**: Google Play Internal Testing build (`installer = com.android.vending`)

| Target App | Test Case | Control 0 | BrainPal (Play) | WrappiZ-BG (Debug) | WrappiZ-Overlay (Debug) | WrappiZ-Signed-Release | WrappiZ-Play-Internal |
|---|---|---|---|---|---|---|---|
| **Google Pay (`360.1.1`)** | Open app, view home | *Not run separately (see WrappiZ-BG)* | *BrainPal not installed* | **Opened cleanly** (`MainActivity`; `integrity_warning_floating_view_stub` GONE; no UPI PIN tested) | *Pending Device* | *Pending Keystore* | *Pending Play* |
| **IRCTC Rail Connect (`4.3.23`)** | Open app, launch check | **WrappiZ accessibility block cleared** *(ADB dev warning remained while ADB active)* | *BrainPal not installed* | **BLOCKED**: `"Accessibility Permission detected"` listing `"WrappiZ"` | *Pending Reconnect* | *Pending Keystore* | *Pending Play* |
| **UTS (`com.cris.utsmobile`)** | Open app, main menu | *Not run* | *N/A* | **Opened cleanly** (`MainMenuActivity`) | *Pending Reconnect* | *Pending Keystore* | *Pending Play* |
| **PhonePe / Paytm / Banking** | Open app | *Not installed on test device* | *N/A* | *Not installed* | *Not installed* | *Pending Device* | *Pending Device* |
| **Overlay Exit Check** | Scroll Island ON in IG Reels -> switch to GPay/Home (verify <=350ms vanish) | N/A | N/A | N/A | *Pending Device* | *Pending Device* | *Pending Device* |

*Important*: Never attempt to bypass, spoof, or conceal enabled AccessibilityServices from payment apps. If any payment app still restricts a Play-distributed build due to `canRetrieveWindowContent="true"`, document it honestly as an OS/fintech-SDK constraint requiring user pause/toggle guidance.
