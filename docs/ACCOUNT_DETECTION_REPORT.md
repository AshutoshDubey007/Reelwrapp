# Multi-Account Isolation & Automatic Account Detection Report — WrappiZ

> **Product Direction Update (2026-12-10)**: WrappiZ has been simplified to track **combined Reels activity** directly under the WrappiZ user without requiring Instagram login, profile linking, or automatic Instagram account switching (`TrackingCoordinator`, `ScrollIslandController`, `MainViewModel`). Historical account-specific records in Room and Supabase are **preserved non-destructively** and summed into combined analytics without double-counting (`DailyStatDao.getAllByDate`, `005_retire_meta_oauth_and_simplify_sync.sql`). The audit notes below apply to historical multi-profile records and legacy migration safety.

**Audit Date**: 2026-12-10  
**Scope**: End-to-end trace across `ReelsAccessibilityService` -> `ActiveInstagramAccountResolver` -> `AccountAttributionStateMachine` -> `TrackingCoordinator` -> Room v4 -> `MainViewModel` -> `ScrollIslandController` -> `CloudSyncWorker` / `backend/`.  
**Physical-Device Status**: Unit-tested and migration-verified (`MIGRATION_2_3` preserved 294 legacy rows on `motorola_edge_50_fusion` earlier); live two-account regression (`Account A 10 -> Account B 5 -> Account A 3`) is **PENDING active ADB device connection**.

---

## 1. End-to-End Isolation Audit & Bugs Fixed

1. **Cross-Account History Cache Contamination (`TrackingCoordinator.kt`, FIXED)**:
   - *Bug Found*: `finalizePendingReel()` previously fell back to `reelDao.getRecentReels()` (all profiles!) when `recentReelsCache` was empty (such as immediately after switching to an account with 0 prior Reels). A matching Reel watched on Account B could update Account A's `RecognizedReelEntity` row instead of inserting under Account B.
   - *Fix*: Changed fallback to `reelDao.getRecentReelsForScope(activeProfileId)`.
2. **Global Counters Leaking Into `HomeScreen` (`MainViewModel.kt`, `MainActivity.kt`, FIXED)**:
   - *Bug Found*: `HomeScreen` displays the active tracking profile's `todayReelsCount`, but previously received `dailyStats`, `sessions`, and `recap` from `MainViewModel.analyticsScope` (which defaults to `AnalyticsScope.AllAccounts`). Switching from Account A to Account B could display combined 7-day bars or Account A's last session on Account B's Home view.
   - *Fix*: Added `activeProfileDailyStats`, `activeProfileSessions`, and `activeProfileRecap` in `MainViewModel` strictly filtered by `liveStatus.attribution.activeProfileId` (`null` = Unassigned) and wired `HomeScreen` to them. `InsightsScreen` and `WrappedScreen` retain `AnalyticsScopeFilterBar` (`All Accounts`, per-profile, `Unassigned`).
3. **DM Click Hijacking Account Switcher (`TrackingCoordinator.kt`, FIXED)**:
   - *Bug Found*: `clickedWhileSwitcherActive` previously triggered whenever `signal.clickedLabel.contains("chats", ignoreCase = true)`, even if the user was inside Direct Messages!
   - *Fix*: Blocked `clickedWhileSwitcherActive` on `INSTAGRAM_DIRECT_MESSAGES` and `INSTAGRAM_CONVERSATION`, and required either `lastSwitcherOpenAtMs < 10_000L` or `AccountAttributionStatus.SWITCH_DETECTED`.
4. **Deep Account-Switcher Row Text (`ReelsAccessibilityService.kt`, FIXED)**:
   - *Bug Found*: `extractClickedHandleText()` only inspected depth 1 children, missing `@username` nodes nested deeper in Instagram's Compose/Litho switcher bottom sheets.
   - *Fix*: Traverses up to depth 4 (max 20 nodes) to capture clicked account row handles reliably.
5. **Global Query Truncation (`ReelDaos.kt`, `MainViewModel.kt`, FIXED)**:
   - *Bug Found*: `observeRecentReels()` (`LIMIT 200`) and `observeRecentSessions()` (`LIMIT 50`) could crowd out one profile's history when another profile accumulated >200 Reels.
   - *Fix*: Added unbounded `observeAllReels()` and `observeAllSessions()` flows for accurate multi-account Insights and Annual/All-Time Wrapped.
6. **Cloud Sync Nullable `profileId` Constraints (`004_idempotent_sync_constraints.sql`, `server.ts`, `CloudSyncWorker.kt`, FIXED)**:
   - Added generated `profile_scope` column (`COALESCE(instagram_profile_id::text, 'UNASSIGNED')`) + `onConflict` clauses in `server.ts` so repeated syncs of `UNASSIGNED` records never create duplicates or fail with `23505`. Added `dailyStats` payload to `CloudSyncWorker.kt`.

---

## 2. Supported vs Unsupported Automatic Detection Scenarios

| Scenario | Behaviour | Status |
|---|---|---|
| Opening own Instagram Profile tab (`Edit profile` + `Share profile` + `profile_tab` selected) | Resolves `@username`, switches cleanly if linked or prompts association if unlinked (`CONFIRMATION_REQUIRED`) while storing Reels as `UNASSIGNED` | **Unit-tested** (`AccountAttributionTest`) |
| Opening Instagram Account Switcher and tapping a linked account | Detects `INSTAGRAM_ACCOUNT_SWITCHER`, resolves clicked/checked row, executes 8-step clean switch | **Unit-tested** |
| Opening Account Switcher and cancelling without confirming | Transitions `SWITCH_DETECTED -> IDENTITY_UNKNOWN` (`activeProfileId = null`), preventing silent attribution to the wrong account | **Unit-tested** |
| Opening someone else's profile (`Follow` / `Following` / `Requested`) | Classified as `EXTERNAL_PROFILE` and rejected; active user attribution unchanged | **Unit-tested** |
| Watching Reels (creator handles in `clips_author_username`) | Classified as `NON_IDENTITY_SURFACE`; creator handle never mistaken for active user | **Unit-tested** |
| Switching to an unlinked own account | Stores subsequent activity under `UNASSIGNED` (`profileId = null`) and prompts lightweight confirmation | **Unit-tested** |
| Direct switch inside Instagram without opening Profile tab or Switcher | **Unsupported** (Instagram does not broadcast an OS intent/API on internal account switches; manual switch via WrappiZ or Scroll Island Expanded switcher chip is available) | **Architectural Limit** |

---

## 3. Mandatory Physical-Device Two-Account Test Checklist (Pending Device)

1. **Manual Switching Baseline**: Link Account A & Account B manually -> select Account A -> watch 10 Reels -> tap Scroll Island / Home switcher -> select Account B -> watch 5 Reels -> switch back to Account A -> watch 3 Reels. Verify **Account A = 13**, **Account B = 5**, **Combined = 18**, zero cross-account contamination, and separate Wrapped stories.
2. **Automatic Switching**: Repeat using Instagram's Profile tab / Account Switcher without touching WrappiZ UI.
3. **Negative & Lifecycle Cases**:
   - Open an external creator's profile (`Follow` button) -> verify active account does not change.
   - Open Account Switcher and press Back without selecting -> verify `IDENTITY_UNKNOWN` / `UNASSIGNED` isolation (never silently attributed if switch suspected).
   - Switch to an unlinked Account C -> verify Reels count under `Unassigned` and prompt appears.
   - Force-stop/restart Instagram, force-stop/restart WrappiZ, and track offline -> verify session restoration & zero loss.
