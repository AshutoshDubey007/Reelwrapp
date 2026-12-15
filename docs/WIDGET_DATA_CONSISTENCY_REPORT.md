# WrappiZ — Widget Data Consistency & Rollover Report

**Date**: 2026-12-14  
**Authoritative Data Store**: `ReelWrappedDatabase` (Room `v7`) + `TrackingPreferences` (DataStore)

---

## 1. Single Source of Truth Pipeline

Every widget metric renders from the exact same combined Room entities used by **Home**, **Insights**, **History**, and **Wrapped**:

- **Organic Reel Counts & Durations**: Summed from `daily_stats` (`totalTransitions`, `totalDurationMs`) for `LocalDate.now()` and `today.minusDays(1)` across all combined profile/unassigned rows without double counting.
- **Sponsored Ads Isolation**: Read exclusively from `daily_stats.sponsoredCount` and `monthlyRecap.sponsoredAppearancesCount` so ads only appear in `AD_EXPOSURE` (`+0` to organic counts).
- **Consecutive Streaks (`WidgetDataRepository.computeActiveStreaks`)**: Counts contiguous active dates (`totalTransitions > 0`) cleanly while keeping yesterday's active streak intact before today's first Reel is watched.
- **Honest Zero State vs. Studio Sample Preview**: Home-screen widgets never fabricate counts (`isIllustrative = false`, new installs show `0`). Only **Widget Studio** allows toggling `"Sample data"` (`WidgetDataRepository.illustrativePreviewSnapshot`) with a visible disclaimer banner.

---

## 2. Lifecycle Triggers, Rollover & Config Isolation

- **Coalesced Live Updates**: `TrackingCoordinator.scheduleWidgetRefresh(coalesceMs = 2_000L)` debounces rapid Reel scrolls and checks `WidgetRefreshCoordinator.hasAnyPinnedWidgets()` upfront (doing zero DB/bitmap work when no widgets are pinned). Stop/Pause, Privacy toggle, Theme changes, and Cloud Sync use short `200–500ms` refreshes.
- **Midnight Date Rollover & Time Changes**:
  - `WidgetDateChangeReceiver` (`AndroidManifest.xml`) handles `ACTION_DATE_CHANGED`, `ACTION_TIME_SET`, and `ACTION_TIMEZONE_CHANGED`.
  - `WidgetRefreshCoordinator.scheduleNextMidnightRollover()` schedules a non-waking `OneTimeWorkRequest` (`WidgetMidnightRefreshWorker` via `WorkManager`) 15 seconds after local midnight (`ExistingWorkPolicy.REPLACE`) while widgets are pinned, automatically canceling the unique work when all widgets are deleted (`onDisabled` / empty pinned list).
- **Restart & Non-Destructive Deletion**:
  - `BootCompletedReceiver` refreshes pinned widgets on device boot (`ACTION_BOOT_COMPLETED`).
  - `AppWidgetProvider.onDeleted(...)` removes only per-widget JSON styling in `wrappiz_widget_configs` `SharedPreferences` and never modifies `reelwrapped_poc.db`.
- **Interruption / Disabled Accessibility Routing**: `WrappizWidgetRenderer.destinationFor(...)` routes stopped `DAILY_COUNTER` taps directly to `TRACKING_SETTINGS` while continuing to show preserved historical metrics.
