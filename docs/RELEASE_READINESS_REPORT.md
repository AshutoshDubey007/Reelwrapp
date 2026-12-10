# WrappiZ — Production Release Readiness Report

**Last Updated**: 2026-12-11  
**Application ID**: `com.reelwrapped.app` | **Version**: `1.0.0-wrappiz` (`versionCode = 2`) | **SDKs**: `minSdk 29` / `compileSdk 36` / `targetSdk 36`

---

## 1. Release Build & R8 Verification

Verified on the latest release build (`.\gradlew.bat assembleRelease bundleRelease --no-daemon`):
- **`debuggable=false` & `jniDebuggable=false`**: Confirmed (`Release debuggable_attr_count = 0` in compiled release `AndroidManifest.xml` via `aapt2`).
- **R8 Minification & Resource Shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`)**: Enabled cleanly (`proguard-rules.pro` preserves `ReelsAccessibilityService`, `FloatingCounterService`, `BootCompletedReceiver`, `CloudSyncWorker`, and Room `@Entity`/`@Dao`).
- **All Bundled Fonts Preserved**: Verified **`49/49` `.ttf` fonts** (including `Bricolage Grotesque`, all 14 theme typography profiles, and `Noto Sans Devanagari`) survived resource shrinking inside `app-release-unsigned.apk`.
- **Development Diagnostics Excluded from Release**:
  - `ProfileScreen` Developer Diagnostics UI, `TrackingCoordinator.toggleTestOverlay()`, `setUiInspectorEnabled()`, `ReelsAccessibilityService` event `Log.d`, and `TrackingCoordinator` decision `Log.d` are gated behind `if (BuildConfig.DEBUG)`.
  - `proguard-rules.pro` adds `-assumenosideeffects class android.util.Log { d(...); v(...); }`.
  - Release `classes.dex` scan confirmed **`0` occurrences** of debug `"decision screen="` strings, **`0` occurrences** of `MediaProjection`, `AudioPlaybackCapture`, `SYSTEM_ALERT_WINDOW`, `getInstalledPackages`, or `USAGE_STATS`.
- **Generated Artifacts**:
  - Updated Debug APK: `android/app/build/outputs/apk/debug/app-debug.apk` (**`66,466,629` bytes / `63.39 MB`**, SHA-256 `db0369a557591a9374764e2720457073bede8cb3a49f2066c27919413b85154d`)
  - Instrumentation Test APK: `android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` (**`4,052,723` bytes / `3.86 MB`**)
  - Debug AAB: `android/app/build/outputs/bundle/debug/app-debug.aab` (**`19,398,799` bytes / `18.50 MB`**)
  - Unsigned Release APK: `android/app/build/outputs/apk/release/app-release-unsigned.apk` (**`6,460,608` bytes / `6.16 MB`**)
  - Unsigned Release AAB: `android/app/build/outputs/bundle/release/app-release.aab` (**`7,350,034` bytes / `7.01 MB`**)

---

## 2. Production Signing Configuration & Google Play Internal Testing

- **Credential Check Status**: Checked host environment on 2026-12-11 — `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and gitignored `android/keystore.properties` are **all unset / absent**. No replacement production keystore was generated.
- **How to Generate Signed Release APK + AAB** *(preserve existing production keystore if one already exists!)*:
  ```powershell
  $env:KEYSTORE_PATH = "C:\secure\wrappiz-upload.jks"
  $env:KEYSTORE_PASSWORD = "<store-password>"
  $env:KEY_ALIAS = "<key-alias>"
  $env:KEY_PASSWORD = "<key-password>"
  cd android
  .\gradlew.bat assembleRelease bundleRelease --no-daemon
  ```
  *(Or store those 4 properties in gitignored `android/keystore.properties`: `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.)*
- **Google Play Internal Testing Checklist** *(Do NOT publish publicly without approval)*:
  1. Upload signed `app-release.aab` to **Play Console -> Testing -> Internal testing**.
  2. Complete the **Permissions -> Accessibility API** declaration (`isAccessibilityTool = false`, package-scoped metadata-only consumer analytics, attach prominent disclosure & consent flow video from `OnboardingSheet`).
  3. Install Play Internal Testing build on a consumer phone **with Developer Options and ADB turned OFF**.

---

## 3. Intelligent Automatic Tracking Lifecycle & User Controls

Implemented across `TrackingCoordinator.kt`, `ReelsAccessibilityService.kt`, `ScrollIslandController.kt`, `HomeScreen.kt`, and `ProfileScreen.kt`:
- **`STANDBY` (Dormant Standby)**: When Accessibility is enabled once and the user is outside Instagram or on non-Reels Instagram screens (`OUTSIDE_INSTAGRAM` / `INSTAGRAM_NON_REELS`), `TrackingCoordinator` finalizes active sessions, resets transient metadata, stops `sessionTickerJob`, detaches Scroll Island (stopping all animators), and drops redundant outside-Instagram events in `ReelsAccessibilityService` before queueing onto `signalChannel`.
- **`RUNNING` (Automatic Active Tracking)**: Entering Instagram Reels automatically resumes tracking, restores today's cumulative Room count (`authoritativeTodayCount`), starts a fresh `TrackingSessionEntity` and ticker, and attaches Scroll Island if enabled (`default OFF`).
- **`PAUSED` (Temporary Pause)**: Explicit **Pause Tracking / Resume Tracking** control in Home & Profile suspends counting while keeping Accessibility enabled for instant resume.
- **`STOPPED` (Explicit User Stop Tracking)**: Explicit **Stop Tracking** in Profile saves any open Reel/session to Room, preserves 100% of history, removes Scroll Island, calls official `AccessibilityService.disableSelf()`, and explains clearly that reactivation requires Android Accessibility Settings.

---

## 4. Controlled Compatibility & Remaining Production Blockers

| Gate / Blocker | Current Verified Status | Required Resolution |
|---|---|---|
| **IRCTC Compatibility (Signed / Play Build)** | Sideloaded debug APK (`app-debug.apk`) flagged as `"WrappiZ"` by IRCTC Appdome, whereas Play-installed `BrainPal` (`com.brainrot.android`) was not flagged. Signed release & Play Internal Testing builds are **untested**. | Sign `app-release.aab`, upload to Play Internal Testing, test manually on `motorola_edge_50_fusion` with **Developer Options & ADB OFF** across IRCTC, GPay, PhonePe, Paytm, UTS, SBI YONO, and CRIS SwaRail. |
| **IRCTC / Appdome Official Compatibility Inquiry** *(if Play release still blocked)* | Prepared below | Contact CRIS / IRCTC support (`care@irctc.co.in`) citing Play Store package ID `com.reelwrapped.app`, `isAccessibilityTool=false`, `android:packageNames="com.instagram.android"`, zero `SYSTEM_ALERT_WINDOW`, `allowAudioPlaybackCapture=false`, and SHA-256 Play App Signing certificate. |
| **>= 100 Real-World Ground-Truth Reel Validation** | **Pending human test** *(unit `26/26` passed; prior hardware `WrappizInstrumentedTest` `3/3` cannot substitute for real Instagram swipes)*. | Human tester runs `>=100` real Instagram Reels covering rapid swipes, cancelled swipes, comments, account switches, exits, and screen lock (`target >= 99%` precision & recall). |
| **Google Play Accessibility Policy Approval** | **External Blocker** | Formal Play Console App Review of non-disability `AccessibilityService` use case. |
| **Supabase Remote Migrations (`005` & `006`)** | **Pending Owner CLI Auth/Approval** | Run `npx supabase migration list` -> `db push` on `dpcemlgmpbfnrbcwrpro`. |
| **Android Signing Keystore Env Vars** | **Unset on host** | Supply `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. |
