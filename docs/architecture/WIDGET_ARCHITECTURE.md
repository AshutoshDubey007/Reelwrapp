# Home-Screen Widget Architecture — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified across Android widget sources, XML resources, and pre-toggle emulator verification`)

---

## 1. Registered Widget Providers (`10` Total) & XML Specifications

All providers use classic **`AppWidgetProvider` + `RemoteViews`** (zero Glance dependency overhead) configured via `android/app/src/main/res/xml/widget_info_*.xml` and `WrappizWidgetProviders.kt`:

| `WrappizWidgetType` | `AppWidgetProvider` Class | Default Grid | Purpose | Preview Resource |
|---|---|---|---|---|
| `DAILY_COUNTER` | `WrappizDailyCounterWidgetProvider` | `2×2` | Today's organic Reel count, delta, duration & status | `wrappiz_preview_daily_counter.xml` |
| `DAILY_SCROLL_TIME` | `WrappizScrollTimeWidgetProvider` | `2×1` | Estimated scrolling duration & today sessions | `wrappiz_preview_scroll_time.xml` |
| `DAILY_OVERVIEW` | `WrappizDailyOverviewWidgetProvider` | `4×1` | Horizontal count + yesterday delta + scroll time | `wrappiz_preview_daily_overview.xml` |
| `WEEKLY_ACTIVITY` | `WrappizWeeklyWidgetProvider` | `4×2` | 7-day activity bars & weekly total | `wrappiz_preview_weekly_activity.xml` |
| `SCROLL_DNA` | `WrappizScrollDnaWidgetProvider` | `2×2` | Top observed categories & metadata coverage | `wrappiz_preview_scroll_dna.xml` |
| `MONTHLY_WRAPPED` | `WrappizMonthlyWrappedWidgetProvider` | `4×2` | Monthly summary card & direct Wrapped launcher | `wrappiz_preview_monthly_wrapped.xml` |
| `MINIMAL_COUNTER` | `WrappizMinimalCounterWidgetProvider` | `1×1` | Minimal counter scaling intelligently from `1×1` -> `2×2` | `wrappiz_preview_minimal_counter.xml` |
| `AD_EXPOSURE` | `WrappizAdExposureWidgetProvider` | `2×2` | Filtered sponsored ads (excluded from organic) | `wrappiz_preview_ad_exposure.xml` |
| `DAILY_STREAK` | `WrappizStreakWidgetProvider` | `2×2` | Consecutive tracked days computed from Room `daily_stats` | `wrappiz_preview_daily_streak.xml` |
| `QUICK_INSIGHTS` | `WrappizQuickInsightsWidgetProvider` | `4×3` | Detailed analytics, top category & 7-day chart | `wrappiz_preview_quick_insights.xml` |

---

## 2. Responsive Layouts, Styling, Illustrations & Quick Permission Toggle

- **6 Responsive XML Layouts**: `wrappiz_widget_1x1.xml`, `wrappiz_widget_2x1.xml`, `wrappiz_widget_2x2.xml`, `wrappiz_widget_4x1.xml`, `wrappiz_widget_4x2.xml`, `wrappiz_widget_4x3.xml` selected by `WrappizWidgetRenderer.selectSizeBucket()`.
- **API 31+ Dynamic Resize Mapping**: `buildSizeMappedRemoteViews()` reads `AppWidgetManager.OPTION_APPWIDGET_SIZES` (`ArrayList<SizeF>`) and returns `RemoteViews(Map<SizeF, RemoteViews>)` on Android 12+, letting launchers resize seamlessly across buckets without triggering full updates.
- **6 Wallpaper-Safe Surface Styles**: `SOLID_THEME`, `SOFT_GRADIENT`, `SEMI_TRANSPARENT`, `DARK`, `LIGHT`, `MINIMAL_TRANSPARENT`.
- **Theme Integration & Typography**: Supports inheriting active app theme or independent per-widget theme; renders hero numerals via tight-cropped `Canvas` bitmaps using bundled `.ttf` fonts (`FontRegistry.getCanvasTypeface`).
- **22 Cartoon Illustration Subjects (`WidgetIllustrationRegistry`)**: Cached in bounded `LruCache(28)` styled per theme.
- **1-Tap Tracking Permission Toggle Pill (`v1.9.1`)**: On `2×1`..`4×3` widgets (controlled by `WidgetConfig.showQuickToggle`, `widget_toggle_pill`), displays `Turn Off` (fires `ACTION_TOGGLE_TRACKING` broadcast -> finalizes session -> `disableSelf()`) or `Turn On` (`PendingIntent.getActivity` launching `WidgetEnableAccessibilityActivity` -> `Settings.ACTION_ACCESSIBILITY_SETTINGS` cleanly avoiding Android 14+ BAL restrictions).

---

## 3. Root Cause Analysis of Earlier "Oversized Empty Counter Widget" Bug (**Verified**)

Prior to `v1.9.0`, pinned counter widgets showed `"REELS / 546"` in the top-left of a mostly empty box due to **six verified code defects** (documented in `WIDGET_ROOT_CAUSE_REPORT.md`):
1. All widgets shared one monolithic layout (`wrappiz_widget_host.xml`) whose `@id/widget_hero_image` used `layout_weight="1"` + `scaleType="fitStart"`, leaving blank transparent Bitmap margin (`220..380 × 66..136 px`) on the right and bottom.
2. `MINIMAL_COUNTER` explicitly suppressed `widget_secondary`, `widget_footer`, illustrations, and `widget_refresh_btn` even when placed/resized into large `2×2` or `4×2` cells.
3. `WrappizWidgetProviders` ignored `OPTION_APPWIDGET_SIZES` `SizeF` bundles on Android 12+.
4. Provider XML dimensions prevented `1×1` downscaling (`minResizeHeight="80dp"`) and conflicted with string descriptions.
5. `android:previewLayout` was missing across all `widget_info_*.xml`, causing launcher widget pickers to show blank white app-icon tiles.
6. Only flat solid backgrounds existed without dark/light/scrim options.

**Current Status**: Resolved via `v1.9.0` + `v1.9.1`; verified in `AnimatedShareAndWidgetTest` and pre-toggle `WidgetRuntimeInstrumentationTest` (`2/2` on API 37 emulator); physical screenshot artifacts of the `v1.9.0` layout exist in `brain/.../widget_screenshots/`. *(Re-running `WidgetRuntimeInstrumentationTest` after the `v1.9.1` toggle pill addition remains pending.)*

---

## 4. Data Sources, Refresh Cadence & Persistence

- **Data Source**: Direct read queries against `ReelWrappedDatabase` (`daily_stats`, `recognized_reels`, `tracking_sessions`) + `TrackingPreferences`.
- **Update Triggers (Zero 1s Polling)**:
  - `TrackingCoordinator.scheduleWidgetRefresh(coalesceMs = 2_000L)` debounces updates only when `WidgetRefreshCoordinator.hasAnyPinnedWidgets()` is `true`.
  - `BootCompletedReceiver` refreshes after reboot; `WidgetDateChangeReceiver` (`DATE_CHANGED`, `TIME_SET`, `TIMEZONE_CHANGED`) + non-waking `WorkManager` `wrappiz_widget_midnight_rollover` handle midnight date rollover.
- **Config Persistence**: `WidgetConfigStore` persists JSON per `appWidgetId` inside SharedPreferences `wrappiz_widget_configs`; widget removal cleans only UI config (`deleteConfigs`), preserving all Room analytics.
