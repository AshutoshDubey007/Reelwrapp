# Installation-Scoped Onboarding Verification Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Installation-bound first-launch intro trigger (`InstallIntroStore`), independence from Google Auth / Supabase / cloud backup / Android Auto Backup, and uninstall/reinstall/clear-data/app-update semantics.

---

## 1. Root Cause of Previous Risk

Previously, `hasSeenScrollverseIntro` was stored inside Preferences DataStore (`reelwrapped_prefs` in `TrackingPreferences.kt`) alongside user preferences and account tokens, and `TrackingCoordinator.observePreferences()` continuously mirrored `prefs.hasSeenScrollverseIntro` into `LiveTrackingStatus`. Storing onboarding completion alongside general preferences risks coupling installation intro replay behaviour to preference storage or backup/restore semantics rather than cleanly binding it to the local Android installation lifecycle.

---

## 2. Implemented Architecture (`InstallIntroStore.kt`)

Created `android/app/src/main/java/com/reelwrapped/app/data/local/InstallIntroStore.kt` and integrated it into `TrackingCoordinator.kt`:
- **Storage Location**: Strict binary marker file `wrappiz_intro_install_marker.v1` inside `Context.noBackupFilesDir`.
  - Excluded by Android platform contract from Android Auto Backup (`allowBackup`) and Device-to-Device transfer without disabling backup behaviour for unrelated user data.
  - Never written to Supabase, user profile tables, or cloud-synced preference payloads.
- **Installation Binding (`PackageInfo.firstInstallTime`)**:
  - Marker stores `${firstInstallTimeMs}:v1`.
  - `hasCompletedForCurrentInstall()` verifies that the marker's stored timestamp matches the current installation's `PackageInfo.firstInstallTime`. Any mismatch invalidates and removes the stale marker.
- **APK Update Migration**:
  - When updating from a pre-`InstallIntroStore` build (`lastUpdateTimeMs > firstInstallTimeMs` AND legacy DataStore `hasSeenScrollverseIntro == true`), `InstallIntroStore` migrates completion to `noBackupFilesDir` automatically so existing users who update do not re-watch onboarding.
  - On any fresh installation / reinstallation (`firstInstallTimeMs == lastUpdateTimeMs`), `legacyDataStoreCompleted` is **never** trusted as completed, protecting against restored preference artifacts.

---

## 3. Scenario Matrix (Automated vs Hardware Pending)

| Scenario | Implementation / Mechanism | Robolectric Unit Verification (`FullscreenIntroAndWrappedTest`) | Physical Device Status |
|---|---|---|---|
| **First fresh installation** | `noBackupFilesDir` empty, `firstInstallTime == lastUpdateTime` | **PASS** (`hasCompletedForCurrentInstall == false`) | **Pending ADB** |
| **Normal restart / Force stop** | Marker persists in `noBackupFilesDir` matching `firstInstallTime` | **PASS** (`hasCompletedForCurrentInstall == true`) | **Pending ADB** |
| **Sign out & sign in (same account)** | `InstallIntroStore` completely decoupled from Google JWT / Supabase state | **PASS** (token set -> cleared -> re-set keeps completion `true`) | **Pending ADB** |
| **Application update (existing user)** | Preserves `noBackupFilesDir`; migrates legacy DataStore completion when `lastUpdateTime > firstInstallTime` | **PASS** (`first < lastUpdate` preserves/migrates `true`) | **Pending ADB** |
| **Backup restoration guard** | Even if DataStore `hasSeenScrollverseIntro = true` restored on fresh install (`first == lastUpdate`), rejected | **PASS** (`false` on fresh install despite restored pref) | **Pending ADB** |
| **Uninstall & reinstall** | Android deletes `noBackupFilesDir` + assigns new `firstInstallTime` | **PASS** (timestamp change invalidates & deletes stale marker) | **Pending ADB** |
| **Clear application data** | Android deletes `noBackupFilesDir` + DataStore (`store.clear()`) | **PASS** (returns `false`, does not rely on cloud/account state) | **Pending ADB** |
| **Replay from Profile** | `MainActivity` sets `forceReplayScrollverse = true` (`isReplay = true`) without erasing DB/Room stats | Verified via code inspection (`MainActivity.kt`, `ProfileScreen.kt`) | **Pending ADB** |

---

## 4. Physical Device Execution Note

All automated matrix assertions above executed and passed in `FullscreenIntroAndWrappedTest` (`57/57` total unit tests passing). Physical device uninstall/reinstall, backup restore, Settings -> Clear Data, and Google account re-login end-to-end checks on hardware remain **pending** until an Android device is connected over ADB (`adb.exe devices -l` empty during this run).
