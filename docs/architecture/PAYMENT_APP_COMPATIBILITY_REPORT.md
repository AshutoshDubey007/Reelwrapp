# Payment, Railway & Banking App Compatibility Report — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Hardware evidence reproduced on Motorola Edge 50 Fusion Android 16; Play-signed release behavior untested`)

---

## 1. Why Banking / IRCTC Apps Detect WrappiZ Despite Package Filtering & Standby

1. **`android:packageNames="com.instagram.android"` Only Filters Event Delivery**: Android delivers `AccessibilityEvent`s solely from Instagram, **never** hiding `com.reelwrapped.app/com.reelwrapped.app.tracking.ReelsAccessibilityService` from system-wide OS queries (`AccessibilityManager.getEnabledAccessibilityServiceList(FEEDBACK_ALL_MASK)` or `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`).
2. **`STANDBY` and `PAUSED` Modes Do NOT Change OS Enabled State**: Outside Instagram (`STANDBY`) or while user-paused (`PAUSED`), `TrackingCoordinator` halts timers/classification and detaches `ScrollIslandController`, **but the AccessibilityService remains enabled in Android Settings**, so security SDKs still detect it.
3. **Only `AccessibilityService.disableSelf()` Clears OS Registration**: Triggered cleanly by WrappiZ's explicit user-initiated **Stop Tracking** button (`ProfileScreen`, `HomeScreen`, and Widget `Turn Off` button -> `TrackingCoordinator.stopTracking()` -> `ReelsAccessibilityService.requestDisableSelf()`).
4. **No Overlay Leakage**: `ScrollIslandController` uses `TYPE_ACCESSIBILITY_OVERLAY`, is `false` by default, detaches at `0 ms` on leaving Instagram / opening DMs / screen lock, and runs a `350 ms` foreground watchdog strictly while attached — verified never to remain attached over banking apps.

---

## 2. Legitimate WrappiZ vs BrainPal Comparison (`Verified via OS Diagnostics`)

On `motorola edge 50 fusion` (`Android 16`, `2026-12-10`, isolated `Settings.Secure` tests without modifying/decompiling BrainPal binaries):

| Dimension | WrappiZ (`com.reelwrapped.app`) | BrainPal (`com.brainrot.android` `25.0.718`) | Verified Impact |
|---|---|---|---|
| **Distribution / Build** | Local sideloaded `app-debug.apk` (`installer=null`, `flags=[DEBUGGABLE]`) | Google Play (`com.android.vending`), `debuggable=false` | **Candidate Differentiator (`Unverified Root Cause`)** |
| **Accessibility Capabilities** | `capabilities=1` (`CAN_RETRIEVE_WINDOW_CONTENT`) | `capabilities=33` (`CAN_RETRIEVE_WINDOW_CONTENT \| CAN_PERFORM_GESTURES`) | BrainPal has **broader** accessibility permissions |
| **Event Types & Timeout** | `WINDOW_STATE \| WINDOW_CONTENT \| VIEW_SCROLLED`, `120ms` | `+ TYPE_WINDOWS_CHANGED`, `500ms` | WrappiZ is narrower |
| **Sensitive Queries / Perms** | Zero `SYSTEM_ALERT_WINDOW`, zero `USAGE_STATS`, `com.instagram.android` only | Declares `SYSTEM_ALERT_WINDOW`, `PACKAGE_USAGE_STATS`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `90+` `<queries>` incl. Indian UPI/banking apps | WrappiZ requests drastically fewer permissions |
| **IRCTC Rail Connect Result** | **FLAGGED** (`"Accessibility Permission detected"` explicitly naming `"WrappiZ"`) | **NOT FLAGGED** (zero Accessibility dialog even when tested together with WrappiZ; Appdome listed `"WrappiZ"` alone) | **Verified Hardware Fact** (`Why` remains unproven without signed Play Internal build test) |

---

## 3. Payment & Railway Compatibility Matrix (**Actual Observed Results**)

| Application | WrappiZ Accessibility Disabled (`disableSelf()`) | WrappiZ Debug APK Enabled (Scroll Island OFF & ON) | BrainPal (Play) Only Enabled | WrappiZ Signed Release / Play Internal Build |
|---|---|---|---|---|
| **IRCTC Rail Connect** (`cris.org.in.prs.ima` `4.3.23`) | **Pass** (`"WrappiZ"` warning cleared; wireless ADB notice stayed only while ADB active) | **BLOCKED (P0)** (`"Accessibility Permission detected"` -> `"Close App"` / `"Go to Settings"`, `STANDBY` & `PAUSED` also flagged) | **Pass** (zero Accessibility popup) | **Untested** (Upload keystore & Play Internal Testing pending) |
| **Google Pay** (`com.google.android.apps.nbu.paisa.user` `360.1.1`) | **Launched cleanly** | **Launched cleanly** to main/biometric screen *(live UPI PIN transfer **Untested**)* | **Launched cleanly** | **Untested** |
| **UTS** (`com.cris.utsmobile`) | **Launched cleanly** | **Launched cleanly** (`MainMenuActivity`) | **Launched cleanly** | **Untested** |
| **CRIS SwaRail / RailOne** (`org.cris.aikyam`) | **Untested separately** | **Developer-Mode notice only** (no Accessibility block reported) | **Launched cleanly** | **Untested** |
| **YONO SBI** (`com.sbi.lotusintouch`) | **Untested** | Hit generic `"Application Error"` on ADB force-launch | Showed `"Manage Developer Mode"` | **Untested** |
| **PhonePe** | **Untested** *(Not installed)* | **Untested** *(Not installed)* | **Untested** *(Not installed)* | **Untested** |
| **Paytm** | **Untested** *(Not installed)* | **Untested** *(Not installed)* | **Untested** *(Not installed)* | **Untested** |
| **BHIM** | **Untested** *(Not installed)* | **Untested** *(Not installed)* | **Untested** *(Not installed)* | **Untested** |

---

## 4. Alternative Official Android APIs Evaluation (**Verified**)

- **`UsageStatsManager`**: Provides **only** package foreground/background session timestamps (`com.instagram.android`). **Cannot** distinguish Reels from DMs/Feed or count individual Reel swipes without fabricating fake averages (prohibited). Compatible with IRCTC/UPI, but unsuitable as a live counter.
- **Official Instagram Graph API**: Exposes metrics **only** for owned Business/Creator posts; zero consumer watch-history or scroll feed endpoints exist.
- **Instagram Data Export ZIP/JSON (`InstagramExportImporter`)**: Already supported natively offline for post-hoc historical imports; zero permissions needed, but delayed/manual.

**Verdict**: **No public alternative API can replace `AccessibilityService` for live individual Reel counting.** WrappiZ uses explicit `Stop Tracking` (`disableSelf()`) + Widget 1-tap `Turn Off`/`Turn On` toggle (never auto-disabling on banking launch), and requires testing a **Play-signed Internal Testing build** with Developer Options OFF to determine whether Appdome still flags signed Play provenance.
