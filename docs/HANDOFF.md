# Agent Handoff & Consolidated Physical-Device / External Action Checklist — WrappiZ

## Current State (2026-12-10)
- **Simplified Architecture Complete & Build-Verified**:
  - **Instagram OAuth Removed**: Retired Meta Unified Login, `wrappiz://oauth/meta/callback`, Instagram profile linking/verification, and multi-account switcher UI across Android, Backend (`005_retire_meta_oauth_and_simplify_sync.sql`), and Web. **Google Sign-In via Supabase Auth** is the primary authentication method (offline local-only tracking also works without sign-in).
  - **Combined Tracking & Zero Double Counting**: Removed account resolution from `TrackingCoordinator`'s critical path. New activity tracks seamlessly under the WrappiZ user (`profileId = null`) across any Instagram account watched, while historical account-specific records are preserved and summed accurately without double-counting.
  - **Scroll Island**: Preserved live count, 1s session timer, themes, milestones, Compact/Bubble/Expanded modes, drag/snap, and `350ms` foreground watchdog (`default OFF`); removed IG avatar circles and account-switcher chips.
  - **REA APK Audit, Same-Device BrainPal Comparison & Hardware Checks (`docs/REA_ANALYSIS_REPORT.md`, `docs/BRAINPAL_COMPARISON_REPORT.md`, `docs/ALTERNATIVE_TRACKING_FEASIBILITY.md`, `docs/ACCESSIBILITY_COMPATIBILITY_REPORT.md`)**:
    - Audited debug & R8 release APKs via bundled `rea` MCP tools (`inspect_apk_signature`, `inspect_artifact`, `inspect_analysis_view`, `audit_release_exposure`, `list_frida_devices`; documented `REA_JADX_MCP_JAR` / `REA_ADB_PATH` / `REA_APKTOOL_COMMAND` setup for external providers) plus Android SDK `aapt2`.
    - Live isolated A/B tests on `motorola_edge_50_fusion` (Android 16): **BrainPal** (`com.brainrot.android` `25.0.718`, Play-installed, `capabilities=33`) did **not** trigger IRCTC `"Accessibility Permission detected"`, and when both services ran together IRCTC listed **only `"WrappiZ"`**. Both apps launched `Google Pay`, `UTS`, and `CRIS SwaRail` without accessibility blocks (`PhonePe` and `Paytm` not installed).
    - Added `shouldDetachOverlayImmediately()` (`0ms` DM/Conversation detach), `BuildConfig.DEBUG` logcat guard, `ContextCompat.RECEIVER_NOT_EXPORTED`, dead callback cleanup, and explicit **Stop Tracking** (`AccessibilityService.disableSelf()`).
  - **Intelligent Automatic Lifecycle & Production Build Hardening (`docs/RELEASE_READINESS_REPORT.md`, `TrackingCoordinator.kt`, `HomeScreen.kt`, `ProfileScreen.kt`, `app/build.gradle.kts`, `proguard-rules.pro`)**:
    - Added explicit dormant `TrackingServiceStatus.STANDBY` when Accessibility is enabled outside Instagram/non-Reels, automatically resuming `RUNNING` when Instagram Reels opens, stopping timers & animators cleanly on exit, and filtering repeated non-Instagram standby events before queueing onto `signalChannel`.
    - Surfaced distinct user controls for **Automatic Tracking / Standby**, temporary **Pause / Resume Tracking** (Accessibility stays ON), and explicit **Stop Tracking** (`disableSelf()` -> Accessibility OFF while preserving all history), plus release gating (`isDebuggable = false`, `isJniDebuggable = false`, dev diagnostics gated behind `BuildConfig.DEBUG`, `Log.d`/`Log.v` ProGuard stripping, `49/49` bundled TTF fonts verified retained).
  - **Intelligent On-Device Classification `2.0-hybrid` & Scroll DNA (`docs/CATEGORY_CLASSIFICATION_REPORT.md`, `docs/METADATA_EXTRACTION_REPORT.md`, `docs/PERFORMANCE_REPORT.md`)**:
    - Implemented 5-layer hybrid EN/HI/Hinglish classifier across 27 categories (all 26 original + `PROGRAMMING`), fixing Devanagari Unicode mark (`\p{M}`) truncation in `TextNormalizer` and `MetadataExtractor`, adding bounded async classification (`Channel(capacity=16)` cancelled on `STANDBY`/`PAUSED`/`STOPPED`), non-destructive Room `MIGRATION_4_5` (`userCorrected` protection + `<0.65` creator prior exclusion), local category correction dialog in `InsightsScreen`, documented `% of classified` vs `% of all detected` denominators, and sparse-data Era guards in `WrappedAnalyticsEngine` & `WrappedScreen`.
    - Verified **`97.16%` acceptable accuracy / `0.9768` Macro F1 / `100%` `UNKNOWN` specificity / `0.68 ms/Reel`** on `704` held-out EN/HI/Hinglish examples (`+64 KB` release APK delta).
  - **Tests & Artifacts**: Final build verified with `31/31` unit tests across `11` suites + `0` lint errors (`45` warnings); updated [app-debug.apk](android/app/build/outputs/apk/debug/app-debug.apk) (`66,466,629` bytes), [app-release-unsigned.apk](android/app/build/outputs/apk/release/app-release-unsigned.apk) (`6,460,608` bytes), and [app-release.aab](android/app/build/outputs/bundle/release/app-release.aab) (`7,350,034` bytes). *(Note: `3/3` hardware `connectedDebugAndroidTest` passed on an earlier session; wireless ADB is currently detached so `MIGRATION_4_5` hardware test re-run is pending.)*

---

## 1. Connecting a Physical Android Device (ADB Setup)

`adb devices -l` returned empty in this session. Use `$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe`:

### Option A — USB Debugging
1. Phone: **Settings -> About phone -> tap Build number 7 times** -> Developer options.
2. **Settings -> System -> Developer options -> USB debugging** ON.
3. Plug in USB-C cable, accept **Allow USB debugging**, and verify:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
   ```

### Option B — Wireless Debugging (Android 11+)
1. Enable **Wireless debugging** under Developer options on the same Wi-Fi.
2. Pair and connect:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" pair <PHONE_IP>:<PAIR_PORT>
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" connect <PHONE_IP>:<CONNECT_PORT>
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
   ```

### Post-Connection Commands
```powershell
# Install debug APK preserving existing Room DB
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r android\app\build\outputs\apk\debug\app-debug.apk

# Run instrumentation tests on device
cd android; $env:JAVA_HOME = "$env:USERPROFILE\.jdks\jdk-21.0.13.1+2"; $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"; .\gradlew.bat connectedDebugAndroidTest --no-daemon

# Stream privacy-safe WrappiZ diagnostics
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" logcat -v time ReelWrappedAcc:V *:S
```

---

## 2. Consolidated Owner Actions Required

### A. Physical Android Device Validation Checklist
1. **Accessibility Stop Tracking & Play-Signed Release IRCTC Verification (`docs/ACCESSIBILITY_COMPATIBILITY_REPORT.md`)**:
   - Tap **Stop Tracking** manually in WrappiZ Profile (while Reels active) -> verify session saves, `disableSelf()` toggles off, and test IRCTC without Developer Options; retest a Play-signed Internal Testing build vs IRCTC once upload keystore is configured. (`PhonePe` & `Paytm` also remain untested as not installed on test device.)
2. **Physical Validation & Multi-Theme Visual Pass**:
   - Inspect all 14 themes (especially `SUNSET_SOCIAL` contrast, Bricolage Grotesque & Hindi/Devanagari rendering, small/large screen layouts, TalkBack, reduced motion, 9:16 PNG & MP4 exports, and Scroll Island live overlay appearance over Instagram Reels).
2. **100+ Reel Ground-Truth Audit (`docs/REEL_DETECTION_REPORT.md`)**:
   - Watch >= 100 manually observed Reels (initial entry, normal/rapid swipes, partial/cancelled swipes, comments, share sheet, Home Feed posts, Stories, DMs, lock/unlock). Verify >= 99% precision and recall.
3. **Instagram Account Switching Without Reset & Offline Tracking**:
   - Watch Reels on IG Account A, switch inside Instagram to Account B, watch Reels -> confirm combined counter continues without resetting or duplicating, and offline tracking persists cleanly.
4. **Scroll Island & Wrapped Exports**:
   - Verify Floating Counter defaults OFF, shows automatically over Reels when enabled, ticks 1s session timer, drags/snaps, animates milestones/themes, and exports real PNG & MP4 recaps cleanly.

### B. Supabase Deployment (`dpcemlgmpbfnrbcwrpro`) — Non-Destructive Cleanup
*(Requires Supabase CLI login and owner approval — Meta OAuth secrets are no longer required.)*
1. Inspect remote state **before** applying `005` and `006`: `npx.cmd supabase login` -> `npx.cmd supabase link --project-ref dpcemlgmpbfnrbcwrpro` -> `npx.cmd supabase migration list`.
2. Run read-only SQL check on `instagram_oauth_connections` (`WHERE revoked_at IS NULL AND token_ciphertext <> 'REVOKED'`). If any legacy tokens exist, revoke via `meta-oauth-disconnect` **before** running `005`.
3. Push pending migrations (`005_retire_meta_oauth_and_simplify_sync.sql` preserves all historical records cleanly and `006_appearance_preferences.sql` adds `profiles.appearance_preferences JSONB`):
   ```powershell
   npx.cmd supabase db push --dry-run
   npx.cmd supabase db push
   ```
3. Verify Google OAuth login & sync on Android (`wrappiz://oauth/supabase/callback`) and Web (`/auth`, `/dashboard`, `/recaps`, `/wrapped`, `/account/delete`), plus Row Level Security between two test users.

### C. Release Signing & Google Play Gate (`docs/DEPLOYMENT.md`, `docs/PLAY_COMPLIANCE.md`)
1. Provide upload keystore via `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` -> build signed AAB (`.\gradlew.bat bundleRelease`).
2. Submit Google Play AccessibilityService Permissions Declaration + prominent disclosure demo video (`OnboardingSheet`).
