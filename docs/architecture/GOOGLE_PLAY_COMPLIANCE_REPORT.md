# Google Play Protect & Policy Compliance Audit — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified code/manifest controls; Google Play Store review remains UNRESOLVED EXTERNAL BLOCKER`)

---

## 1. Distinction Between Three Frequently Confused Security / Review Systems

1. **Google Play Store Policy Review (Human + Automated App Review)**: Reviews Android app store submissions, Accessibility API Permissions Declaration Forms, demo videos, Data Safety disclosures, and User Data compliance before public/production track approval. **Status: Not yet submitted / Unapproved.**
2. **Google Play Protect Scan**: On-device/server malware & Harmful App verification applied to Play-distributed (and optionally sideloaded) APKs. **Status: No official Play Protect Play Console verification has been executed on WrappiZ yet (`Untested`).**
3. **Third-Party In-App Security Shields (e.g., IRCTC Appdome)**: Heuristic runtime shields embedded *inside individual banking/railway apps* that inspect `AccessibilityManager.getEnabledAccessibilityServiceList()` or `Settings.Secure` / ADB / installer provenance. Even a 100% Google Play-compliant Accessibility app can be flagged by third-party app shields (see [PAYMENT_APP_COMPATIBILITY_REPORT.md](PAYMENT_APP_COMPATIBILITY_REPORT.md)).

---

## 2. Google Play Policy Checklist (`Target SDK 36` — Android 16 Compliant Base)

| Policy Domain | Actual WrappiZ Implementation (`Verified`) | Compliance Status & Remaining Action |
|---|---|---|
| **Accessibility API Policy — `isAccessibilityTool`** | `android:isAccessibilityTool="false"` (`accessibility_service_config.xml:9`) — truthfully declares WrappiZ is NOT a disability tool. | **Compliant technically**; **HIGH-RISK POLICY GATE**: Google Play strictly restricts non-disability `AccessibilityService` usage unless no public API alternative exists and core functionality passes manual Play Console review + demo video. |
| **Prominent Disclosure & Affirmative Consent** | `OnboardingContent` (`OnboardingSheet.kt:82-165`) displays prominent disclosure + required unchecked `Checkbox` gating the `"Enable Accessibility Permission"` button (`enabled = disclosureAccepted`) and logs consent to `consent_records`. | **Verified (`Compliant`)**; legacy `LinkProfileSheet.kt` still exists unused in tree. |
| **Capability Minimization** | Scoped to `packageNames="com.instagram.android"`, `canRetrieveWindowContent="true"`, `flagReportViewIds`, `typeViewClicked` removed, `flagRetrieveInteractiveWindows` omitted, `canPerformGestures` false, `SYSTEM_ALERT_WINDOW` omitted (`TYPE_ACCESSIBILITY_OVERLAY`). | **Verified (`Minimized`)** |
| **Target SDK & Background / FGS Compliance** | `compileSdk 36`, `targetSdk 36` (exceeds current Play 2025/2026 target SDK mandates); `FloatingCounterService` declares `foregroundServiceType="specialUse"` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` and keeps a mandatory non-dismissible notification when running (`NotificationManager.IMPORTANCE_LOW`). | **Verified** (`Play reviewer will check specialUse FGS justification`) |
| **User Data, Privacy Policy & Data Safety** | Privacy Policy & Terms exist both in-app (`ProfileScreen`) and hosted Web routes (`/privacy`, `/terms`), explicitly disclosing Instagram-only metadata collection and excluding DMs/passwords/screenshots/audio. All 49 bundled fonts use verified **SIL OFL 1.1** (`assets/FONT_LICENSES.txt`), and Scrollverse comic assets are 100% original. | **Partially Compliant — Action Needed**: Ensure Play Store Listing Privacy Policy URL points cleanly to live HTTPS `/privacy` URL, fix web readable text contrast on `/privacy`, `/terms`, `/account/delete`, and complete Data Safety form accurately matching `PRIVACY_DATA_FLOW_REPORT.md`. |
| **Account & Data Deletion Requirement** | Web `/account/delete` calls `DELETE /api/v1/account` (wipes domain rows); Android Profile provides `"Reset All Local Statistics"`. | **Incomplete (`Blocker`)**: Cloud `DELETE /api/v1/account` must also delete the `profiles` row and Supabase `auth.users` identity (via `supabase.auth.admin.deleteUser`) so Google Play's in-app & web full account deletion mandate is met cleanly. |
| **Release Signing** | `isDebuggable = false`, R8 enabled, `allowBackup = false`. | **Blocked**: Must configure upload keystore & sign `.aab` (`bundleRelease`) before uploading to Play Internal Testing. |

> **Honest Assessment**: WrappiZ's code satisfies technical minimization and disclosure rules (`isAccessibilityTool="false"`, single-package filtering, `disableSelf()`, zero forbidden capture APIs), **but Google Play approval cannot be guaranteed** due to Play's strict scrutiny of non-disability `AccessibilityService` apps, and account deletion + release keystore + Play Data Safety declarations remain incomplete before store submission.
