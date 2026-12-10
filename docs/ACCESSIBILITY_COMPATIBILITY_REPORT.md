# WrappiZ — Accessibility Compatibility Investigation & Mitigation Report

**Investigation Date**: 2026-12-10  
**Tested Device**: Motorola Edge 50 Fusion (`motorola_edge_50_fusion` / `cuscoi_g`), Android **16** (SDK `36`), Instagram `457.0.0.55.73` (`targetSdk=37`)  
**Severity**: **P0 Production Blocker** (Sideloaded/non-allowlisted enabled AccessibilityService triggers Appdome `"Accessibility Permission detected"` in IRCTC Rail Connect)  
**Honest Resolution Status**: **Mitigated for user control (explicit `Stop Tracking` via `disableSelf()`) + REA/APK hardened (`0ms` DM overlay detach, release logcat guard, `RECEIVER_NOT_EXPORTED`, `allowAudioPlaybackCapture="false"`, `typeViewClicked` removed). IRCTC compatibility with WrappiZ Accessibility *enabled* remains UNRESOLVED on sideloaded debug builds and requires Play-signed release validation.** *(Note: Physical A/B testing revealed Play-installed BrainPal `com.brainrot.android` did NOT trigger IRCTC's `"Accessibility Permission detected"` sheet.)*

See also: [REA_ANALYSIS_REPORT.md](REA_ANALYSIS_REPORT.md), [BRAINPAL_COMPARISON_REPORT.md](BRAINPAL_COMPARISON_REPORT.md), and [ALTERNATIVE_TRACKING_FEASIBILITY.md](ALTERNATIVE_TRACKING_FEASIBILITY.md).

---

## 1. Root Cause Supported by Direct Hardware Evidence

On `motorola edge 50 fusion` (`dumpsys accessibility` + `uiautomator dump` of `cris.org.in.prs.ima` `4.3.23`), IRCTC Rail Connect renders an Appdome Accessibility Threat Defense bottom sheet whenever WrappiZ's `ReelsAccessibilityService` is enabled in Android Accessibility Settings:

- **Dialog Container / Title** (`cris.org.in.prs.ima:id/ap_tv_threat_title_b`): `"Accessibility Permission detected"`
- **Message** (`cris.org.in.prs.ima:id/ap_tv_description_navigation_title_b`): `"IRCTC Rail Connect app identified accessibility permission is enabled in your device. For security reasons, we recommend to disable it. For more details, contact customer care."`
- **Recommendation** (`cris.org.in.prs.ima:id/ap_tv_recommendation_text_b`): `"Disable accessibility permission for enhanced security"`
- **Flagged App Entry** (`cris.org.in.prs.ima:id/ap_rv_black_listed_apps_b` -> `item_text_view`): **`"WrappiZ"`**
- **Actions**: **`"Close App"`** (`ap_close_app_b`) and **`"Go to Settings"`** (`ap_btn_fix_issue_b`)

### Technical Root Cause on Android
1. Android `android:packageNames="com.instagram.android"` in `accessibility_service_config.xml` **only filters which `AccessibilityEvent`s are delivered to WrappiZ**. It does **not** remove `com.reelwrapped.app/com.reelwrapped.app.tracking.ReelsAccessibilityService` from system-wide `AccessibilityManager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)` or `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`.
2. At runtime (`dumpsys accessibility`), Android reported WrappiZ as:
   - `label=WrappiZ Reels Tracker`
   - `feedbackType=[FEEDBACK_GENERIC]`
   - `capabilities=1` (`CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT`)
   - `isAccessibilityTool=false` (mandated by Google Play policy for non-disability apps)
   - `packageNames=[com.instagram.android]` (enforced by event filter)
3. When `ReelsAccessibilityService` was turned off (`Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES = null`), **the `"Accessibility Permission detected"` sheet and `"WrappiZ"` entry disappeared immediately** from IRCTC. *(Note: during wireless ADB attachment, a separate developer-options Appdome `"Close App"` warning still appeared due to ADB itself.)*

---

## 2. Service Capability Audit (`AndroidManifest.xml`, `accessibility_service_config.xml`, Runtime)

| Capability / Attribute | Prior Value | Current Audited Value | Necessary for Reel Counting? | Notes & Justification |
|---|---|---|---|---|
| `canRetrieveWindowContent` | `true` | `true` | **Yes (Required)** | Needed to detect `clips_viewer_view_pager`, reject Home Feed / DMs / Stories / Comments / Share Sheets, and read creator/caption/audio metadata |
| `canPerformGestures` | `false` (default) | `false` | No | Omitted; WrappiZ never performs clicks or swipes |
| `canRequestTouchExplorationMode` | `false` (default) | `false` | No | Omitted |
| `canRequestFilterKeyEvents` | `false` (default) | `false` | No | Omitted |
| `flagRetrieveInteractiveWindows` | Omitted (`0`) | Omitted (`0`) | No | Already removed; confirmed `0` in `dumpsys accessibility` |
| `accessibilityFlags` | `flagDefault\|flagReportViewIds` | `flagDefault\|flagReportViewIds` | **Yes (Required)** | `flagReportViewIds` exposes `clips_viewer_view_pager`, `feed_tab`, DM view IDs |
| `accessibilityFeedbackType` | `feedbackGeneric` | `feedbackGeneric` | Required XML field | Valid non-spoken consumer service feedback type |
| `packageNames` | `com.instagram.android` | `com.instagram.android` | **Yes (Required)** | Strictly scopes accessibility event delivery to Instagram |
| `isAccessibilityTool` | `false` | `false` | Policy-Mandated | Non-disability analytics tool must never set `true` |
| `eventTypes` | `...\|typeViewClicked` | `typeWindowStateChanged\|typeWindowContentChanged\|typeViewScrolled` | **`typeViewClicked` Removed** | Click-based IG switcher resolution was retired; removing `typeViewClicked` reduces unnecessary event delivery |
| `SYSTEM_ALERT_WINDOW` | Not requested | Not requested | No | Scroll Island uses `TYPE_ACCESSIBILITY_OVERLAY` strictly when enabled (default OFF) |
| `allowAudioPlaybackCapture` | Unset (default `true`) | `false` *(Added)* | No | Explicitly sets `allowAudioPlaybackCapture="false"` on `<application>` in `AndroidManifest.xml` |

---

## 3. Observed Hardware Test Matrix (`motorola edge 50 fusion`, Android 16)

*(All tests run without bypassing security controls or initiating financial transactions. Target apps tested are packages actually installed on the device.)*

| Condition | IRCTC Rail Connect (`cris.org.in.prs.ima` 4.3.23) | Google Pay (`com.google.android.apps.nbu.paisa.user` 360.1.1) | UTS (`com.cris.utsmobile`) | CRIS SwaRail (`org.cris.aikyam`) | Notes |
|---|---|---|---|---|---|
| **WrappiZ Accessibility DISABLED** (`enabled_accessibility_services = null`) | **`WrappiZ` / Accessibility dialog DISAPPEARED** (`ap_cv_black_listed_apps_b` absent) | Launched cleanly | Opened cleanly | — | Separate wireless-ADB Developer Options warning remained while ADB attached |
| **Only BrainPal (`com.brainrot.android`) ENABLED** | **NO Accessibility dialog for BrainPal** (only `"ADB Wireless Debugging Detected"` while ADB active) | Launched cleanly (`BiometricPrompt` / `MainActivity`) | Opened cleanly (`MainMenuActivity`) | Opened (`MainActivity`) | Play-installed (`com.android.vending`, `debuggable=false`, `capabilities=33`) |
| **Both BrainPal + WrappiZ ENABLED** | **BLOCKED:** `"Accessibility Permission detected"` listed **only `"WrappiZ"`** (`BrainPal` absent from `ap_rv_black_listed_apps_b`) | — | — | — | Live simultaneous test (`dumpsys accessibility` confirmed both bound) |
| **Only WrappiZ ENABLED, Scroll Island OFF (`app-debug.apk`)** | **BLOCKED:** `"Accessibility Permission detected"` listing **`"WrappiZ"`** (`Close App` / `Go to Settings`) | Launched cleanly (`BiometricPrompt` / `ConfirmDeviceCredentialActivity`) | Opened cleanly (`MainMenuActivity`) | `"Developer Mode"` notice only (no Accessibility warning) | SBI YONO (`com.sbi.lotusintouch`) hit `"Manage Developer Mode"` under BrainPal and `"Application Error"` on ADB force-launch under WrappiZ |
| **PhonePe / Paytm** | Not installed (`pm list packages` absent) | — | — | — | Remains **Not Tested / Pending device with PhonePe/Paytm installed** |
| **Signed Release Build / Play Internal Testing Build** | **Pending**: Upload keystore env vars unset & Play Internal Testing not uploaded | **Pending** *(live UPI PIN also unverified)* | **Pending** | **Pending** | Unsigned R8 release APK compiled (`6,395,072` bytes) |

---

## 4. BrainPal Comparison Summary

Full details in [BRAINPAL_COMPARISON_REPORT.md](BRAINPAL_COMPARISON_REPORT.md):
- Live hardware observation confirmed Play-installed BrainPal (`com.brainrot.android` `25.0.718`) runs `com.brainrot.android.services.ReelsAccessibilityService` with `capabilities=33` (`CAN_RETRIEVE_WINDOW_CONTENT | CAN_PERFORM_GESTURES`), declares `SYSTEM_ALERT_WINDOW`, `PACKAGE_USAGE_STATS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, and ~90+ `queriesPackages` (including Indian UPI/banking apps), yet **IRCTC did not list BrainPal** while explicitly listing sideloaded debug **WrappiZ**.
- Why Appdome exempted BrainPal (`com.android.vending` installer provenance / `debuggable=false` vs vendor allowlist) cannot be verified without testing a **Play-signed release / Play Internal Testing** build of WrappiZ without ADB debugging active.

---

## 5. Non-Accessibility Alternative API Feasibility

| API / Mechanism | Detect Individual Reel Appearances? | Live In-App Counting? | Accuracy Limits | Permissions & Compliance | IRCTC / Payment Compatibility |
|---|---|---|---|---|---|
| **`UsageStatsManager` (`queryEvents` / `UsageEvents`)** | **No.** Only emits package-level foreground/background activity timestamps (`com.instagram.android` opened/closed) | **No.** Cannot see inside Instagram `ViewPager2` swipes or differentiate Reels vs DMs/Feed/Stories | Cannot count individual Reels without fabricating averages (**prohibited**) | Requires special `PACKAGE_USAGE_STATS` AppOps permission (less restrictive than Accessibility, Play-permitted) | **Compatible** (does not trigger IRCTC accessibility blocks) |
| **Official Instagram Graph API** | **No.** Exposes metrics only for media published/owned by a professional creator/business account | **No.** Zero consumer watch-history or scroll feed endpoints exist | Completely unavailable for consumer personal Reel watching | Requires Meta App Review & Business/Creator login (violates current product architecture) | **Compatible** (no Android service needed, but non-functional for this use case) |
| **Android Lifecycle / Notifications / `MediaSessionManager`** | **No.** Sandboxed apps cannot inspect third-party app fragment navigation or short-video scroll adapters | **No.** Instagram does not broadcast playback controller metadata per Reel scroll | Zero visibility into feed vs Reels | Blocked by Android app sandbox | N/A |
| **User-Authorized Instagram Data Export ZIP/JSON** *(Already Supported)* | Historical only (post-hoc records when user requests & imports archive from Instagram) | **No.** Delayed hours/days until user downloads ZIP and imports manually | Depends on Instagram export retention | Zero special permissions; offline `SAF` document picker in WrappiZ (`InstagramExportImporter`) | **100% Compatible** |

**Conclusion**: No legitimate public Android or Meta API can count live individual Instagram Reel appearances without `AccessibilityService` (`canRetrieveWindowContent="true"` + `packageNames="com.instagram.android"`). Therefore, preserving **honest, user-controlled explicit Stop Tracking** paired with existing offline Instagram Data Import is the only compliant architecture.

---

## 6. Implemented User-Controlled `Stop Tracking` Flow

Because payment/railway apps cannot be reliably unblocked while an AccessibilityService remains enabled (and auto-toggling when banking/IRCTC apps open is strictly prohibited):

1. Removed unused `typeViewClicked` from `accessibility_service_config.xml` and set `android:allowAudioPlaybackCapture="false"` in `AndroidManifest.xml`.
2. Added explicit **`ReelsAccessibilityService.requestDisableSelf()`** using Android's official `AccessibilityService.disableSelf()` API (`API 24+`).
3. Updated **`TrackingCoordinator.stopTracking()`**:
   - Explicitly triggered only by user click (**Stop Tracking** in Profile & Settings).
   - Acquires `coordinatorMutex.withLock` and **finalizes/saves any open Reel & `TrackingSessionEntity` to Room** cleanly before shutting down.
   - Preserves **100% of historical Room statistics & themes** (Sunset Social, Bricolage Grotesque, all 14 themes intact).
   - Detaches Scroll Island immediately, stops foreground notification (`FloatingCounterService`), calls `ReelsAccessibilityService.requestDisableSelf()`, and displays clear status: *"Reel tracking is stopped and Accessibility Service is disabled. Payment & railway apps (like IRCTC) can be used freely. Re-enable in Android Accessibility Settings when ready."*
4. Updated **`HomeScreen.kt`** & **`ProfileScreen.kt`** to provide a one-tap legitimate reactivation path back to `Settings.ACTION_ACCESSIBILITY_SETTINGS` without bypassing Android permissions.
5. **Compiled APK Audit & Additional Hardening (`aapt2` + ZIP/DEX Verification)**:
   - Audited compiled `app-debug.apk` and R8-minified `app-release-unsigned.apk` via Android SDK `aapt2`: verified merged permissions contain only `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, and `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (zero `SYSTEM_ALERT_WINDOW`, `RECORD_AUDIO`, `CAMERA`, `PACKAGE_USAGE_STATS`, `QUERY_ALL_PACKAGES`), `res/xml/accessibility_service_config.xml` compiles strictly to `accessibilityEventTypes=0x00001820` (`WINDOW_STATE_CHANGED | WINDOW_CONTENT_CHANGED | VIEW_SCROLLED`), `accessibilityFlags=0x00000011` (`FLAG_DEFAULT | FLAG_REPORT_VIEW_IDS`), `packageNames="com.instagram.android"`, `isAccessibilityTool=false`, `canRetrieveWindowContent=true`, and release DEX contains zero `MediaProjection` / `AudioPlaybackCapture` / `SYSTEM_ALERT_WINDOW` / `getInstalledPackages` references (native libs are strictly Jetpack `libandroidx.graphics.path.so` and `libdatastore_shared_counter.so`).
   - Added `ReelsAccessibilityService.shouldDetachOverlayImmediately()` (`0ms` overlay detach on `INSTAGRAM_DIRECT_MESSAGES` and `INSTAGRAM_CONVERSATION` in addition to `OUTSIDE_INSTAGRAM`), gated per-event `Log.d` strictly behind `BuildConfig.DEBUG`, registered `ACTION_SCREEN_OFF` receivers with `ContextCompat.RECEIVER_NOT_EXPORTED` in both `ReelsAccessibilityService.kt` and `FloatingCounterService.kt`, and removed the leftover unused `onSwitchProfile` callback from `ScrollIslandController.kt`.

---

## 7. Post-Change Regression & Build Results

  - **Android** (`.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest bundleDebug assembleRelease bundleRelease lintDebug --no-daemon`):
  - **26/26 unit tests passed** (`0` failed, `0` skipped across 10 suites), including assertions in `WrappizRegressionSuiteTest` verifying `STANDBY`/`RUNNING`/`PAUSED`/`STOPPED` lifecycle transitions, XML capability minimization, IRCTC/GPay/PhonePe/Paytm overlay hiding, `0ms` DM/Conversation detach, session finalization on pause/stop, and safe unbound `requestDisableSelf()`.
  - **3/3** instrumentation tests (`WrappizInstrumentedTest`) passed on `motorola edge 50 fusion - 16` prior to the final `STANDBY` lifecycle pass; re-running on the updated build awaits ADB reconnection.
  - **Lint**: **0 errors, 45 warnings**.
  - **Updated Artifacts**:
    - Debug APK: `android/app/build/outputs/apk/debug/app-debug.apk` (**`66,426,621` bytes**)
    - Unsigned R8 Release APK: `android/app/build/outputs/apk/release/app-release-unsigned.apk` (**`6,395,072` bytes**, `debuggable=false`, `49/49` TTF fonts, `0` debug log strings)
    - Unsigned R8 Release AAB: `android/app/build/outputs/bundle/release/app-release.aab` (**`7,278,990` bytes**)

---

## 8. Remaining Platform Limitations & Required Hardware Follow-Ups

- **Platform Reality**: Even with `typeViewClicked` removed, `flagRetrieveInteractiveWindows` omitted, `packageNames="com.instagram.android"`, `Scroll Island` off by default, and `allowAudioPlaybackCapture="false"`, **IRCTC Rail Connect (Appdome) still displays `"Accessibility Permission detected"` listing `"WrappiZ"` when sideloaded `app-debug.apk`'s `ReelsAccessibilityService` is enabled**, while exempting Play-installed `com.brainrot.android`.
- **Pending Live / Release Checks**:
  1. Re-enable/test **Stop Tracking** manually on-device inside WrappiZ Profile (`disableSelf()` -> IRCTC launch without Developer Options).
  2. Test a **Play-signed release / Google Play Internal Testing build** (`debuggable=false`, `com.android.vending` installer) against IRCTC with Developer Options off to determine whether Play provenance removes Appdome flagging.
  3. Test live **Google Pay UPI PIN transaction**, **PhonePe**, **Paytm**, and **`>=100` ground-truth Reels** with interactive Instagram usage.
