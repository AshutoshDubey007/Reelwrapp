# WrappiZ — Home-Screen Widget Performance & Memory Report

**Date**: 2026-12-14  
**Rendering Architecture**: `AppWidgetProvider` + `RemoteViews` (`Map<SizeF, RemoteViews>` on API 31+) + bounded Skia bitmaps (`0` extra Maven/Glance runtime overhead)

---

## 1. Zero Impact on Reel-Counting Latency

- **Off Critical Path**: `TrackingCoordinator.scheduleWidgetRefresh(coalesceMs = 2_000L)` never blocks `ReelsAccessibilityService.onAccessibilityEvent` or `signalChannel`.
- **Upfront No-Op Fast-Path**: `WidgetRefreshCoordinator.hasAnyPinnedWidgets()` exits immediately before opening `ReelWrappedDatabase` or loading DataStore if the user has no pinned widgets.
- **Coalesced Debouncing**: Rapid consecutive Reel scrolls cancel pending `scheduledJob` coroutines inside a `SupervisorJob + Dispatchers.IO` scope, folding dozens of rapid scroll transitions into a single batched database query + `AppWidgetManager.updateAppWidget` pass.

---

## 2. Bounded Bitmap Allocation & Binder Memory Budgets

`WrappizWidgetRenderer` constrains bitmap allocation to prevent `TransactionTooLargeException` or excessive `RemoteViews` heap retention:

| Bitmap Component | Bounds / Pixel Allocation | Notes |
|---|---|---|
| `renderBackgroundBitmap(...)` | `(widthDp.coerceIn(52, 460) * 2) × (heightDp.coerceIn(48, 380) * 2)` | Scales smoothly per bucket (`1×1` ~73 KB; `2×2` ~384 KB ARGB_8888) |
| `renderSingleMetricBitmap(...)` | Tight-cropped `(measured + 12px) × (56..124px)` | Eliminates wasted horizontal alpha pixels around numerals |
| `renderWeeklyBarsBitmap(...)` / `renderScrollDnaBarsBitmap(...)` | `140..520 px × 72..196 px` | Only generated for `4×1`, `4×2`, `4×3`, or chart-centric `2×2` widgets |
| `WidgetIllustrationRegistry` | `LruCache<String, Bitmap>(28)` | Caches rendered `88..176px` square vector glyphs per `(subject, themeId, accent, size)` |

Android 17 (`emulator-5554`) `dumpsys appwidget` recorded `views_bitmap_memory = 1892128` bytes (~1.80 MB) across a live multi-size mapped `RemoteViews` entry without frame drops or binder warnings.

---

## 3. Battery & Background Wakeup Hygiene

- **No Background Polling Loops**: Standard `updatePeriodMillis="1800000"` (`30 min`) is used purely as system fallback alongside event-driven triggers.
- **Non-Waking Midnight Rollover**: `WidgetRefreshCoordinator.scheduleNextMidnightRollover()` schedules a single `WorkManager` `OneTimeWorkRequest` at local midnight + 15s (`ExistingWorkPolicy.REPLACE`) only while at least one widget is pinned, canceling immediately on `onDisabled(...)`.
- **Standby Behavior**: `WidgetDateChangeReceiver` checks `hasAnyPinnedWidgets()` before calling `goAsync()` and runs updates asynchronously on `Dispatchers.IO`.
