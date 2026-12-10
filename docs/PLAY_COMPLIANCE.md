# Google Play Compliance, Accessibility Eligibility & Data Safety — WrappiZ

> **Release Blocker Notice**: Google Play restricts `AccessibilityService` usage outside disability accessibility tools. **WrappiZ does NOT claim to be a disability accessibility tool** (`android:isAccessibilityTool="false"`). Formal Google Play Accessibility API review/approval remains an **UNRESOLVED RELEASE BLOCKER** until reviewed and approved by Google Play. The presence of similar consumer scroll-tracking apps (such as BrainPal) on Google Play does **not** guarantee approval for WrappiZ.

## 1. AccessibilityService Policy Assessment & Eligibility
- **Service Declaration**: `android:isAccessibilityTool="false"` in `android/app/src/main/res/xml/accessibility_service_config.xml`.
- **Package Scope**: Strictly `android:packageNames="com.instagram.android"`.
- **Capabilities Minimized**: `flagRetrieveInteractiveWindows` has been removed (service never inspects system-wide interactive windows via `getWindows()`).
- **Eligibility Assessment**:
  - WrappiZ is a consumer personal-analytics / digital-wellbeing insight tool (not a disability assistive tool).
  - Under Google Play's AccessibilityService API policy, non-`isAccessibilityTool` apps are only permitted when:
    1. No narrower public Android API (`UsageStatsManager`, Notification Listener, official APIs) can achieve the core functionality — `UsageStatsManager` only provides coarse app foreground time and cannot distinguish Instagram Reels from Home Feed/DMs or extract visible Reel metadata.
    2. A prominent in-app disclosure and affirmative user consent are presented **before** directing the user to Android Accessibility Settings.
    3. The app does not perform autonomous unscripted UI actions, bypass security/payment controls, or collect undisclosed data.
  - **Outcome**: Even with full technical compliance, final eligibility rests on Google Play's manual App Review of the Permissions Declaration Form and demo video.

## 2. Prominent Disclosure & User Consent Flow (In-App)
- **Where Shown**:
  - `OnboardingSheet.kt` ("HOW WRAPPIZ WORKS" -> Step 1 "One-Time Accessibility Permission") prior to launching `Settings.ACTION_ACCESSIBILITY_SETTINGS`.
  - `LinkProfileSheet.kt` (explicit consent checkbox before launching self-profile detection via Accessibility).
- **Disclosed Scope**: Explains clearly that Accessibility is used solely on `com.instagram.android` to count Reels transitions and read visible Reel metadata (creator handle, caption, hashtags, audio label), and never captures screenshots, video, audio, passwords, DMs, or unrelated apps.
- **Consent Audit Trail**: Affirmative consent actions are persisted locally in Room (`consent_records` with `permissionType`, `granted`, `timestampMs`, `disclosureVersion = "2.0-metadata"`).

## 3. Permissions Justification Matrix
| Permission / Capability | Purpose | Justifiable? | Notes |
|---|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` (`com.instagram.android`) | Detect Reels transitions & extract visible Reel metadata | **Policy Gate** | Core functionality; requires Play Console declaration + demo video |
| `INTERNET` | Optional Google Sign-In, optional Meta Unified Login (Business/Creator), optional Cloud Sync | **Yes** | Local-only mode works offline with zero network calls |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | Optional Notification-mode live counter (`FloatingCounterService`) | **Yes** | Declared with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`; only started when user selects Notification mode |
| `POST_NOTIFICATIONS` | Show optional Notification-mode counter | **Yes** | Runtime requested on Android 13+ |
| `RECEIVE_BOOT_COMPLETED` | Record honest tracking gap & restore optional Notification-mode counter after reboot | **Yes** | Does not auto-bypass Accessibility |
| `SYSTEM_ALERT_WINDOW` | **Removed** | N/A | Scroll Island uses `TYPE_ACCESSIBILITY_OVERLAY` |
| `MediaProjection` / `RECORD_AUDIO` / `READ_EXTERNAL_STORAGE` | **Prohibited & Absent** | N/A | Zero screen/audio capture |

## 4. Google Play Data Safety Declaration Summary
- **Collected / Processed On-Device (Cloud Sync Strictly Opt-In)**:
  - *App activity / In-app user content metadata*: Reel transition timestamps, dwell duration, creator usernames, captions, hashtags, audio labels, inferred genre categories (`GenreClassifier`).
  - *App info & identifiers (opt-in sync/auth only)*: Random `device_key` UUID, Google OAuth user ID (via Supabase Auth), optional Meta Business/Creator `ig_account_id` (via Meta Unified Login).
- **NOT Collected**:
  - Screenshots, video frames, microphone or playback audio, Instagram passwords, session cookies, Direct Messages, financial/payment app screens, or unrelated app data.
- **Security Practices**:
  - Data encrypted in transit via HTTPS/TLS.
  - Server-side OAuth tokens encrypted at rest via AES-256-GCM and unreachable from client keys (`REVOKE ALL`).
  - `android:allowBackup="false"` prevents ADB/cloud backup extraction of local Room DB.
- **User Controls & Deletion**:
  - In-app JSON export (`DataExportHelper`).
  - In-app local reset (**Profile -> Reset Data**) and per-profile deletion (**Profile -> Remove**).
  - Cloud & Account Deletion URL: `/account/delete` (`DELETE /api/v1/account` and `DELETE /api/v1/profiles/:id`).

## 5. Play Store Listing Description Draft (Accurate & Non-Misleading)
- **Short Description**: `Track your Instagram Reels Privately. View Scroll DNA, Top Creators & Wrapped Recaps.`
- **Key Disclosures for Store Listing**:
  - Clearly state: *"WrappiZ uses Android's Accessibility Service strictly on Instagram (`com.instagram.android`) with your explicit permission to count Reels and read visible Reel metadata on-device. WrappiZ never records your screen, never captures audio, and never reads DMs or passwords. WrappiZ is an independent analytics app and is not affiliated with Instagram or Meta."*
- **Play Console Demo Video Checklist**:
  1. Show first launch -> Prominent Accessibility Disclosure sheet (`OnboardingSheet`).
  2. Show user tapping "Enable Accessibility Permission" -> Android Accessibility Settings -> enabling "WrappiZ Reels Tracker".
  3. Show opening Instagram Reels -> optional Scroll Island counter incrementing -> opening WrappiZ Home, Insights, and 9:16 Wrapped story export.
