# Payment & Banking App Compatibility Report — WrappiZ

**Last Updated**: 2026-12-14  
**Reference Comparison**: [PAYMENT_APP_COMPATIBILITY.md](PAYMENT_APP_COMPATIBILITY.md), [BRAINPAL_COMPARISON_REPORT.md](BRAINPAL_COMPARISON_REPORT.md), and [ACCESSIBILITY_COMPATIBILITY_REPORT.md](ACCESSIBILITY_COMPATIBILITY_REPORT.md).

---

## 1. Established Technical Facts

1. **Package Filtering Limitation**: `android:packageNames="com.instagram.android"` limits which events Android dispatches to `ReelsAccessibilityService`, **never** hiding an active AccessibilityService from third-party security checks (`AccessibilityManager.getEnabledAccessibilityServiceList` / `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`).
2. **Standby Mode Does Not Disable Accessibility Permission**: Entering `TrackingServiceStatus.STANDBY` suspends timers and overlay attachment outside Instagram while keeping Android's accessibility binding active. Payment apps that flag enabled accessibility services continue to see the enabled permission unless the user invokes **Stop Tracking** (`AccessibilityService.disableSelf()`).
3. **Minimal Surface & Immediate Overlay Removal**:
   - `SYSTEM_ALERT_WINDOW` is **not** requested.
   - `flagRetrieveInteractiveWindows` and `typeViewClicked` remain removed (`accessibility_service_config.xml` holds only minimal flags).
   - `Scroll Island` detaches immediately (`0 ms` on leaving Instagram / screen lock / DM transition) with `350 ms` package-name-only watchdog when attached.
   - Outside `com.instagram.android`, `onAccessibilityEvent` returns immediately before accessing `rootInActiveWindow` or `event.source`.

---

## 2. Live Comparison Baseline vs Current Pending Validation Matrix

Earlier physical tests on `motorola edge 50 fusion` (Android 16) observed:
- **IRCTC Rail Connect (`4.3.23`)**: Displayed **`"Accessibility Permission detected"`** listing **`"WrappiZ"`** whenever the debug WrappiZ accessibility service was enabled (active or dormant standby), cleared immediately when Accessibility was disabled; Google Play–installed `BrainPal` (`com.brainrot.android` `25.0.718`) did not trigger the IRCTC accessibility popup in the isolated A/B test.
- **Google Pay (`360.1.1`), UTS, CRIS SwaRail**: Launched without accessibility blocks in the earlier active-session check (UPI PIN entry / financial transactions were not initiated).

| Condition Tested | IRCTC Rail Connect | Google Pay | PhonePe / Paytm | Status |
|---|---|---|---|---|
| **Accessibility Enabled & Active (Debug APK)** | **Blocked** (`"Accessibility Permission detected"` listing `WrappiZ` — earlier live check) | Opened main screen (`no UPI PIN tested`) | Not installed on prior phone | Re-verification **Pending ADB** |
| **Accessibility Enabled but Dormant (`STANDBY`)** | **Flagged identically** (`STANDBY` does NOT disable Android Accessibility permission) | Pending re-test | Pending | **Pending ADB** |
| **Tracking Paused (`PAUSED`)** | **Accessibility still ON** -> expected to remain flagged | Pending re-test | Pending | **Pending ADB** |
| **Overlay Disabled (`floatingCounterEnabled = false`)** | Flagged in prior isolated test (check targets Accessibility binding, not overlay) | Opened main screen | Pending | Re-verification **Pending ADB** |
| **Tracking Fully Stopped (`disableSelf()`)** | **Cleared** in prior session once Accessibility off (ADB dev-options warning remained while ADB enabled) | Cleared | Pending | Verified earlier; re-check **Pending ADB** |
| **Signed Release Build (`app-release.apk`)** | Unexecuted (`app-release-unsigned.apk` generated; signing keystore env vars missing) | Unexecuted | Unexecuted | **Blocked on Keystore + ADB** |
| **Play Internal Testing + Dev Options & Wireless Debugging OFF** | Unexecuted (Play Console upload pending) | Unexecuted | Unexecuted | **Blocked on Keystore + Play + ADB** |

---

## 3. Compliant User-Controlled Mitigation

- WrappiZ never hides or spoofs its AccessibilityService, never disables security checks, and never silently toggles permissions when banking apps launch.
- Users encountering banking/IRCTC blocks have an explicit one-tap **Stop Tracking** control (Home/Profile/Quick Controls) that saves the active session, removes Scroll Island, calls `AccessibilityService.disableSelf()`, and provides direct instructions to re-enable WrappiZ in Android Accessibility Settings when ready.
