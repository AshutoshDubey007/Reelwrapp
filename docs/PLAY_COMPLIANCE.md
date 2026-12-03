# Google Play Compliance & Data Safety — ReelWrapped

> **Feasibility Notice**: Google Play approval for `AccessibilityService` usage outside disability accessibility tools is an **unresolved feasibility gate** until formally reviewed and approved by Google Play.

## 1. AccessibilityService Declaration
- `android:isAccessibilityTool="false"` is set in `accessibility_service_config.xml`.
- Prominent disclosure is displayed on the **Connect** screen prior to opening Android Accessibility Settings.
- Affirmative user consent is recorded locally in `consent_records`.

## 2. Data Safety Summary
- **Data collected (on-device, optional opt-in cloud sync)**:
  - App activity metadata: Reel transition timestamps, approximate dwell duration, creator usernames, captions, hashtags, audio labels, and inferred content categories.
- **Data NOT collected**:
  - Screenshots, video frames, audio recordings, microphone input, Instagram passwords, session cookies, private messages, or data from unrelated apps.
- **Deletion & Export**:
  - Local data: **Clear All** in Debug/Settings + **Export JSON** in Wrapped.
  - Cloud data: `DELETE /api/v1/account` and `/account/delete` web page.
