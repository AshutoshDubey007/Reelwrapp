# BrainPal vs WrappiZ — Authorised Technical & Hardware Comparison

**Comparison Date**: 2026-12-10  
**Device**: Motorola Edge 50 Fusion (`motorola_edge_50_fusion` / `cuscoi_g`), Android **16** (SDK `36`)  
**Targets Compared**:
- **BrainPal**: `com.brainrot.android` (`versionName=25.0.718`, `versionCode=718`, `minSdk=32`, `targetSdk=36`), installed via Google Play (`installerPackageName=com.android.vending`).
- **WrappiZ**: `com.reelwrapped.app` (`versionName=1.0.0-wrappiz`, `versionCode=2`, `minSdk=29`, `targetSdk=36`), installed via local debug ADB (`installerPackageName=null`, `initiatingPackageName=com.android.shell`, `flags=[DEBUGGABLE]`).

*Scope & Methodology Note: BrainPal's APK/DEX binaries were **NOT** pulled or decompiled. All technical facts below come strictly from Android OS `dumpsys package com.brainrot.android`, `dumpsys accessibility`, `appops get com.brainrot.android`, `dumpsys activity services`, live isolated device execution, and BrainPal's published privacy policy (`https://brainpalapp.ai/legal/privacy-policy`).*

---

## 1. Verified Architecture & Permission Comparison (OS-Observed)

| Dimension | WrappiZ (`com.reelwrapped.app`) | BrainPal (`com.brainrot.android` `25.0.718`) | Evidence Source |
|---|---|---|---|
| **Distribution / Installer** | Sideloaded local `app-debug.apk` (`com.android.shell`, `DEBUGGABLE`) | **Google Play (`com.android.vending`)**, release build (`debuggable=false`) | `dumpsys package` |
| **Requires `AccessibilityService`?** | **Yes** (`com.reelwrapped.app/.tracking.ReelsAccessibilityService`) | **Yes** (`com.brainrot.android/.services.ReelsAccessibilityService`) | `dumpsys accessibility` |
| **Accessibility Capabilities** | `capabilities=1` (`CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT`) | `capabilities=33` (`CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT \| CAPABILITY_CAN_PERFORM_GESTURES`) | `dumpsys accessibility` |
| **Accessibility Event Types** | `TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOW_CONTENT_CHANGED`, `TYPE_VIEW_SCROLLED` | `TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOW_CONTENT_CHANGED`, `TYPE_VIEW_SCROLLED`, `TYPE_WINDOWS_CHANGED` | `dumpsys accessibility` |
| **Notification Timeout / Label** | `120ms` / `WrappiZ Reels Tracker` | `500ms` / `BrainPal 🧠` | `dumpsys accessibility` |
| **Overlay Permission** | `TYPE_ACCESSIBILITY_OVERLAY` only (`SYSTEM_ALERT_WINDOW` **not** requested) | Declares `android.permission.SYSTEM_ALERT_WINDOW` (`granted=false` on device) | `dumpsys package` / `aapt2` |
| **App Usage Stats Permission** | **Not requested** (`PACKAGE_USAGE_STATS` absent) | Declares `android.permission.PACKAGE_USAGE_STATS` (`AppOps: No operations / default`) | `dumpsys package` / `appops` |
| **Battery / Boot / Audio Flags** | `RECEIVE_BOOT_COMPLETED`, `allowAudioPlaybackCapture=false`, no battery exemption request | `RECEIVE_BOOT_COMPLETED` (`PermissionHealthBootReceiver`), `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (`granted=true`), `PRIVATE_FLAG_ALLOW_AUDIO_PLAYBACK_CAPTURE`, `DETECT_SCREEN_CAPTURE`, `ACTIVITY_RECOGNITION` | `dumpsys package` |
| **Supported Apps / `<queries>`** | **Strictly Instagram only** (`com.instagram.android`) | Manifest `queriesPackages` lists **~90+ packages**: IG, IG Lite, YouTube, Snapchat, Facebook, TikTok/Trill, ShareChat, WhatsApp, plus **60+ Indian UPI & banking apps** (`GPay`, `PhonePe`, `Paytm`, `SBI`, `HDFC`, `ICICI`, `BHIM`, etc.) | `dumpsys package` / `aapt2` |
| **Minimized / IG-Closed State** | Accessibility stays bound passively; events outside IG ignored at entry; `Scroll Island` detached | Observed bound in `dumpsys activity services` (`ReelsAccessibilityService`, `SandboxedProcessService`, `FirebaseMessagingService`) while IG is force-stopped | `dumpsys activity services` |
| **Offline Tracking Support** | **Yes** (Room SQLite local persistence; Cloud Sync optional) | Documented local tracking in privacy policy *(offline sync/telemetry specifics not runtime-probed)* | Source / Public Docs |

---

## 2. Live Isolated Hardware Behavior (`motorola_edge_50_fusion`, Android 16)

Each service was tested **independently** by setting `Settings.Secure.enabled_accessibility_services` to exclusively one service at a time (plus one dual-enabled baseline), force-stopping the target banking/railway app before launch, waking the display, and inspecting the live window & `uiautomator dump`.

| Target App Tested | Only BrainPal Enabled | Both BrainPal + WrappiZ Enabled | Only WrappiZ Enabled (Updated Build) | WrappiZ Disabled (`null`) |
|---|---|---|---|---|
| **IRCTC Rail Connect** (`cris.org.in.prs.ima` `4.3.23`) | **No `"Accessibility Permission detected"` dialog.** Only `"ADB Wireless Debugging Detected"` appeared while wireless ADB was attached; `ap_cv_black_listed_apps_b` absent. | **Blocked:** `"Accessibility Permission detected"` listed **only `"WrappiZ"`** (`item_text_view = "WrappiZ"`). **BrainPal was not listed.** | **Blocked:** `"Accessibility Permission detected"` listed **`"WrappiZ"`** (`Close App` / `Go to Settings`). | **`"Accessibility Permission detected"` & `"WrappiZ"` disappeared.** Only ADB Wireless Debugging warning remained. |
| **Google Pay** (`com.google.android.apps.nbu.paisa.user` `360.1.1`) | Launched cleanly (`BiometricPrompt` / `MainActivity`; zero accessibility dialog). *Live UPI PIN/payment not executed.* | — | Launched cleanly (`BiometricPrompt` / `ConfirmDeviceCredentialActivity`; zero accessibility dialog). *Live UPI PIN/payment not executed.* | Launched cleanly (`MainMenu` / `MainActivity` observed prior session). |
| **UTS** (`com.cris.utsmobile`) | Launched cleanly to `MainMenuActivity`. | — | Launched cleanly to `MainMenuActivity`. | Launched cleanly. |
| **CRIS SwaRail / RailOne** (`org.cris.aikyam`) | Opened to `MainActivity`. *(ADB dump did not flag BrainPal accessibility.)* | — | Showed `"Developer Mode"` warning only (`RailOne app identified "Developer Mode" is enabled.`); **no Accessibility warning or `"WrappiZ"` shown**. | — |
| **SBI YONO** (`com.sbi.lotusintouch`) | Opened to App Check UI displaying `"Manage Developer Mode"` (no Accessibility mention visible in hierarchy). | — | Hit `"Application Error: com.sbi.lotusintouch"` when force-stopped & launched via ADB. | Not separately re-tested without ADB. |
| **PhonePe (`com.phonepe.app`) & Paytm (`net.one97.paytm`)** | **Not installed on device** (`pm list packages` absent). | — | **Not installed on device.** | — |

---

## 3. Verified Findings vs Unverified Assumptions

### Verified Facts
1. **BrainPal genuinely relies on `AccessibilityService`** (`com.brainrot.android.services.ReelsAccessibilityService`) with `CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT | CAPABILITY_CAN_PERFORM_GESTURES` (`33`) — it actually requests *more* OS permissions (`SYSTEM_ALERT_WINDOW`, `PACKAGE_USAGE_STATS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `DETECT_SCREEN_CAPTURE`, 90+ `<queries>` packages including banking/UPI apps) than WrappiZ requests (`CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT = 1`, `com.instagram.android` only, `allowAudioPlaybackCapture=false`).
2. **IRCTC (`cris.org.in.prs.ima` `4.3.23`, protected by Appdome) did NOT list BrainPal even when BrainPal was bound**, whereas it explicitly listed `"WrappiZ"` whenever `com.reelwrapped.app` was enabled (whether alone or alongside BrainPal).
3. Therefore, **WrappiZ's minimal capabilities alone (`capabilities=1`, removing `typeViewClicked`, `packageNames="com.instagram.android"`, `Scroll Island OFF`) are NOT why IRCTC flagged WrappiZ while sparing BrainPal** — BrainPal had *broader* accessibility capabilities (`capabilities=33` + `TYPE_WINDOWS_CHANGED`) and passed IRCTC's accessibility filter anyway!

### Explicit Unverified Assumptions / Unknowns (Not Claimed as Proven)
1. **Why IRCTC / Appdome Exempted BrainPal (`Hypothesis — Unverified Without Play-Signed Release Test`)**:
   - Observable OS differences that distinguish BrainPal on this device are:
     - `installerPackageName = com.android.vending` (installed from **Google Play** with Play signing / release certificate vs WrappiZ's local sideloaded **`DEBUGGABLE`** APK via `com.android.shell`), **and/or**
     - Potential Appdome / CRIS **vendor allowlisting** of known Play Store package/certificate pairs (or heuristic trust scoring based on Play installer provenance + `debuggable=false`), **or** subtle `accessibility_service_config` metadata (`notificationTimeout=500`, `canPerformGestures`, etc.).
   - We cannot determine whether Play-signed release WrappiZ is exempted by IRCTC/Appdome until a **signed release / Google Play Internal Testing build** is tested on a device without USB/wireless debugging.
2. **Live Side-by-Side 100-Reel Counting & Full UPI PIN Transactions**:
   - Individual Reel counting inside a signed-in Instagram session for BrainPal vs WrappiZ, and full end-to-end financial PIN flows in Google Pay / PhonePe / Paytm / SBI YONO, were not executed in automated ADB runs and remain unverified.
