# WrappiZ — Customisable Android Home-Screen Widgets & Illustrations Report

**Date**: 2026-12-11  
**Implementation Approach**: Native `AppWidgetProvider` (`minSdk 29+`) + `RemoteViews` + bounded LRU Canvas bitmaps (`0` new Maven/Glance dependencies; `+171.3 KB` release APK delta including animated sharing + all 8 widgets + Widget Studio)

---

## 1. Supported Android Home-Screen Widget Types (`8 Total`)

| Widget Type | Provider Class | Preferred Grid | Reconfigurable | Deep-Link Destination |
|---|---|---|---|---|
| `DAILY_COUNTER` | `WrappizDailyCounterWidgetProvider` | `2×2` | Yes | `HOME` *(or `TRACKING_SETTINGS` if tracking stopped)* |
| `DAILY_SCROLL_TIME` | `WrappizScrollTimeWidgetProvider` | `2×2` | Yes | `HOME` |
| `DAILY_OVERVIEW` | `WrappizDailyOverviewWidgetProvider` | `4×2` | Yes | `HOME` |
| `WEEKLY_ACTIVITY` | `WrappizWeeklyWidgetProvider` | `4×2` | Yes | `INSIGHTS` |
| `SCROLL_DNA` | `WrappizScrollDnaWidgetProvider` | `4×4` | Yes | `CATEGORIES` (`Insights`) |
| `MONTHLY_WRAPPED` | `WrappizMonthlyWrappedWidgetProvider` | `4×2` | Yes | `WRAPPED` |
| `MINIMAL_COUNTER` | `WrappizMinimalCounterWidgetProvider` | `2×1` | Yes | `HOME` |
| `AD_EXPOSURE` | `WrappizAdExposureWidgetProvider` | `2×2` | Yes | `INSIGHTS` *(strictly separate from organic count)* |

All 8 providers are registered in `AndroidManifest.xml` alongside `WrappizWidgetConfigureActivity` (`ACTION_APPWIDGET_CONFIGURE`, `widgetFeatures="reconfigurable|configuration_optional"`) and `WidgetPinSuccessReceiver`.

## 2. Theme-Specific Vector & Stat-Adaptive Illustrations (`WidgetIllustrationRegistry`)

- **17 Distinct Subjects**: `DAILY_COUNTER_PHONE`, `SCROLL_TIME_STOPWATCH`, `DAILY_OVERVIEW_ACTIVITY`, `WEEKLY_CHART`, `MONTHLY_WRAPPED_GIFT`, `PEAK_SUN`, `PEAK_MOON`, `CAT_COMEDY`, `CAT_FASHION`, `CAT_FITNESS`, `CAT_GAMING`, `CAT_TECHNOLOGY`, `CAT_MUSIC`, `CAT_FOOD`, `CAT_TRAVEL`, `CAT_SPORTS`, `AD_MEGAPHONE`, `WRAPPIZ_PLAY`, and `NEUTRAL_ABSTRACT`.
- **Theme Styling Across All 14 Themes**: Adapts geometry & surface finish per active `ThemeId` / `HeroStyle` (Sunset concentric glow, Neo-Brutalist thick black offset shadows, Pixel/Matrix grid dots, Swiss hairline strokes, Aurora luminous gradients, Retro editorial frames, etc.).
- **Honest Dynamic Selection (`AUTO_FROM_STATS`)**: Picks verified category artwork (from real classified Room records) or day/night peak indicator (`PEAK_MOON` / `PEAK_SUN`) or widget-appropriate vector; masks personal stat illustrations under `privacyMode` (`NEUTRAL_ABSTRACT`); allows manual user override (`THEME_SPECIFIC`, `WRAPPIZ_BRAND`, `MINIMAL_ICON`, `NONE`), placement (`TOP_END`, `BOTTOM_END`, `LEFT_SIDE`), and scale (`70%..120%`), backed by a bounded `LruCache<String, Bitmap>(28)`.

## 3. Customization, Widget Studio & Privacy Guarantees

- **Per-Instance Persistence (`WidgetConfigStore`)**: Stores independent `WidgetConfig` JSON entries per `appWidgetId` (type, follow app theme or independent 14-theme override, corner shape `ROUNDED`/`SQUIRCLE`/`PILL`/`SHARP`, background opacity `30%..100%` step `5%`, accent override, duration/comparison/status toggles, density, `privacyMode`, illustration options). Deleting a home-screen widget cleans only `SharedPreferences` config and **never** alters Room history.
- **Widget Studio (`WidgetStudioScreen.kt`)**: Reachable from both **Home** (`HomeScreen` -> `Home Screen Widgets`) and **Profile -> Appearance -> Home Screen Widgets**, featuring pinned-widget switcher, live interactive Canvas preview, clear `Sample data` vs `Your data` toggle (`"Illustrative preview only — pinned home screen widgets always render your actual local stats"`), official `AppWidgetManager.requestPinAppWidget` with graceful manual instructions on unsupported launchers, and JSON config copy.
- **Sponsored Ad & Zero-Fabrication Isolation (`WidgetDataRepository`)**: Uses the exact combined Room `DailyStatEntity` / `RecognizedReelEntity` / `WrappedAnalyticsEngine` truth without touching `AccessibilityService` or polling every second; sponsored ads appear only in `AD_EXPOSURE` (`+0` organic count); new users see `0` on launcher widgets (never fake counts).
- **Coalesced Event-Driven Refreshes (`WidgetRefreshCoordinator`)**: Debounced (`2,000 ms` during tracking; `200–500 ms` on Stop/Pause/Theme change/Sync/Boot) in `TrackingCoordinator`, `CloudSyncWorker`, and `BootCompletedReceiver`; skips work completely when zero widgets are pinned (`!hasAnyPinnedWidgets()`).

## 4. Verification Status

- **Automated Unit Suite (`AnimatedShareAndWidgetTest`)**:
  - Verified independent per-`appWidgetId` CRUD, `30..100%` opacity clamping, pending-pin adoption, and non-destructive widget deletion.
  - Verified all 17 illustration subjects + dynamic stat routing (`FITNESS`, `PEAK_MOON`, `PEAK_SUN`, `AD_MEGAPHONE`, `PRIVACY_MODE`, `NONE`) + non-uniform native Skia bitmaps across all `14` themes.
  - Verified all `8` widget `RemoteViews` inflations (`MINIMAL_COUNTER` hides `widget_secondary` as `View.GONE`; all other 7 render `View.VISIBLE`), deep-link routing (`TRACKING_SETTINGS` when stopped, `WRAPPED`, `CATEGORIES`, `INSIGHTS`, `HOME`), and `privacyMode` masking.
  - Verified all 8 providers and `WrappizWidgetConfigureActivity` remain unstripped inside R8-minified `app-release-unsigned.apk`.
- **Pending Physical Device Validation**: Live launcher placement via `requestPinAppWidget`, multi-widget resize on Android 16 launcher grid, reboot persistence check, and manual tap-navigation verification (`adb devices -l` currently empty).
