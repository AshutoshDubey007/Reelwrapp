# WrappiZ — Alternative Tracking Architecture Feasibility Report

**Last Updated**: 2026-12-10  
**Scope**: Evaluate documented Android & official Meta/Instagram APIs for live individual Instagram Reel appearance tracking with fewer permissions and zero payment/IRCTC accessibility triggers.

---

## 1. Comparative Matrix

| Mechanism / API | Live Individual Reel Counting? | Accurate Session Duration? | Offline Tracking? | Background Reliability | Privacy Protection | Google Play Compliance | IRCTC / Banking Compatibility |
|---|---|---|---|---|---|---|---|
| **1. Package-Scoped `AccessibilityService` *(Current WrappiZ)*** | **Yes.** Inspects Instagram-only `clips_viewer_view_pager` scroll & screen transitions | **Yes.** Exact enter/exit & swipe timestamps + screen-off closure | **Yes.** 100% local Room DB | **High** while user keeps Accessibility ON (OS kills/restart gaps recorded cleanly) | **High when hardened:** strict `packageNames="com.instagram.android"`, DM exclusion, zero capture | **Requires Google Play Accessibility API approval** (`isAccessibilityTool="false"`; consumer analytics is a **release risk/blocker** until Play review passes) | **Blocked on IRCTC Appdome** (`"Accessibility Permission detected"`) while enabled from local debug build; requires Play-signed check or user `Stop Tracking -> disableSelf()` |
| **2. `UsageStatsManager` (`queryEvents` / `UsageEvents`)** | **No.** Exposes only package-level `ACTIVITY_RESUMED` / `ACTIVITY_PAUSED` timestamps for `com.instagram.android` | App-level Instagram time **only** (mixes DMs, Feed, Stories, Profile, Reels) | **Yes** (queries local OS event log) | **High** (`GET_USAGE_STATS` AppOps permission, low battery) | **High** (no screen nodes read) | **Eligible** (`PACKAGE_USAGE_STATS` Screen-Time / Digital Wellbeing workflows) | **Compatible** (does not trigger `AccessibilityManager` threat checks) |
| **3. Official Instagram Data Export ZIP/JSON *(Already Implemented in WrappiZ)*** | **Historical only.** Post-hoc user-requested export imported via SAF (`InstagramExportImporter`) | Limited to timestamps in Meta export | **Yes** (local file import) | **N/A** (manual periodic import) | **Highest** (zero background permissions) | **100% Compliant** | **100% Compatible** |
| **4. Official Instagram / Meta Graph API** | **No.** Exposes insights/metrics **only** for media owned by an authenticated Professional/Creator/Business account | **No.** Zero consumer watch-history or Reels feed scroll APIs exist | **No** | **N/A** | Requires Meta OAuth tokens | Compliant for creator analytics, unusable for viewer tracking | **Compatible**, but functionally incapable of consumer Reel counting |
| **5. `MediaSessionManager` / `NotificationListenerService`** | **No.** Android isolates third-party app media controllers unless an active playback notification is published; Instagram Reels does **not** emit per-Reel notifications or MediaSession item IDs | **No** | **N/A** | Fragile / unsupported | Requires sensitive Notification Access | Restricted / unsuitable | May avoid Accessibility checks, but **cannot detect Reel swipes** |
| **6. `MediaProjection` / `AudioPlaybackCapture` / Root / Private APIs** | Prohibited | Prohibited | Prohibited | Prohibited | **Violates WrappiZ zero-capture policy** | Policy violation | Rejected (**Never allowed**) |

---

## 2. Clear Architectural Conclusion

1. **No suitable non-Accessibility Android or official Instagram API exists for live individual Reel counting.**
   - `UsageStatsManager` can report *"Instagram was open for 14 minutes"*, but it cannot distinguish watching 18 Reels from chatting in Instagram DMs for 14 minutes without fabricating counts — **fabricating Reel counts from screen-time averages is strictly rejected.**
   - Official Meta APIs provide zero consumer watch history.
   - `AccessibilityService` (`canRetrieveWindowContent="true"`, `packageNames="com.instagram.android"`, `isAccessibilityTool="false"`) remains the **only** legitimate Android API capable of real-time, per-Reel counting without screen recording or unofficial APIs.
2. **Honest Dual-Track Product Recommendation**:
   - **Primary Live Tracker**: Retain minimal Instagram-scoped `AccessibilityService` + **user-controlled `Stop Tracking` (`AccessibilityService.disableSelf()`)** + clear Android Settings reactivation UI (preserving all Room history).
   - **Zero-Permission Fallback**: Keep offline **Instagram Data Export ZIP/JSON import** (`InstagramExportImporter`) prominently supported for users who prefer not to leave Accessibility enabled, and submit **Play-signed release / Internal Testing** builds to validate whether Google Play provenance resolves Appdome/IRCTC false-positive flagging.
