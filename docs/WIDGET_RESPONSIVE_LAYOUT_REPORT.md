# WrappiZ — Responsive Widget Layout & Multi-Size Architecture Report

**Date**: 2026-12-14  
**Target SDK**: `compileSdk 36` / `targetSdk 36` / `minSdk 29`  
**Android 12+ Adaptive Sizing**: Implemented via `RemoteViews(Map<SizeF, RemoteViews>)` (`OPTION_APPWIDGET_SIZES`)

---

## 1. Six Dedicated Grid-Bucket Layouts

Instead of reusing a single monolithic layout, `WrappizWidgetRenderer.selectSizeBucket(type, widthDp, heightDp)` selects a purpose-built XML layout based on the launcher cell bounds reported by Android (`OPTION_APPWIDGET_SIZES` on API 31+, or `max(minWidth, maxWidth) × max(minHeight, maxHeight)` below API 31):

| Size Bucket | Width / Height Bounds (`dp`) | Layout Resource | Visual Structure |
|---|---|---|---|
| **1×1 (`ONE_BY_ONE`)** | `w < 108 && h < 100` | `wrappiz_widget_1x1.xml` | Compact icon + short uppercase label + centered hero count (`546`, `1.2K`) |
| **2×1 (`TWO_BY_ONE`)** | `w < 200 && h < 96` | `wrappiz_widget_2x1.xml` | Flush-left eyebrow + tight-cropped hero numeral + secondary duration strip + right illustration/refresh |
| **2×2 (`TWO_BY_TWO`)** | `w < 200 && h >= 96` | `wrappiz_widget_2x2.xml` | Top eyebrow/illustration header + large hero stat or inline bars + 2-line secondary + tracking status footer |
| **4×1 (`FOUR_BY_ONE`)** | `w >= 200 && h < 96` | `wrappiz_widget_4x1.xml` | 3-zone horizontal activity bar: illustration + metric + delta/session text + compact 7D spark-bars |
| **4×2 (`FOUR_BY_TWO`)** | `w >= 200 && h in 96..174` | `wrappiz_widget_4x2.xml` | Dual-column card: left headline stat & delta; right illustration badge + exact count tag + rich visualization chart |
| **4×3 (`FOUR_BY_THREE`)** | `w >= 200 && h >= 175` | `wrappiz_widget_4x3.xml` | Full analytical card: branded header + hero & comparison row + full chart/DNA stage + status footer |

---

## 2. Launcher Cell Bound Configuration (`res/xml/widget_info_*.xml`)

| Provider XML | `targetCell` | `minWidth × minHeight` | `minResize` | `maxResize` | `previewLayout` |
|---|---|---|---|---|---|
| `widget_info_minimal_counter.xml` | `1×1` | `52 × 52dp` | `48 × 48dp` | `440 × 260dp` | `wrappiz_preview_1x1` |
| `widget_info_scroll_time.xml` | `2×1` | `110 × 52dp` | `110 × 48dp` | `440 × 260dp` | `wrappiz_preview_2x1` |
| `widget_info_daily_counter.xml` | `2×2` | `110 × 110dp` | `56 × 56dp` | `440 × 360dp` | `wrappiz_preview_2x2` |
| `widget_info_scroll_dna.xml` | `2×2` | `110 × 110dp` | `110 × 104dp` | `480 × 380dp` | `wrappiz_preview_2x2` |
| `widget_info_ad_exposure.xml` | `2×2` | `110 × 110dp` | `110 × 84dp` | `440 × 260dp` | `wrappiz_preview_2x2` |
| `widget_info_daily_streak.xml` | `2×2` | `110 × 110dp` | `56 × 56dp` | `440 × 260dp` | `wrappiz_preview_2x2` |
| `widget_info_daily_overview.xml` | `4×1` | `240 × 52dp` | `180 × 48dp` | `480 × 360dp` | `wrappiz_preview_4x1` |
| `widget_info_weekly_activity.xml` | `4×2` | `240 × 110dp` | `180 × 104dp` | `480 × 380dp` | `wrappiz_preview_4x2` |
| `widget_info_monthly_wrapped.xml` | `4×2` | `240 × 110dp` | `110 × 104dp` | `480 × 380dp` | `wrappiz_preview_4x2` |
| `widget_info_quick_insights.xml` | `4×3` | `240 × 180dp` | `220 × 110dp` | `480 × 420dp` | `wrappiz_preview_4x3` |

---

## 3. Adaptive Typography & Anti-Overflow Safeguards

- **Tight Horizontal Bitmap Cropping**: In `renderSingleMetricBitmap`, non-centered metric bitmaps allocate width strictly from `measureText(text) + 12px` (`scaleType="fitStart"` on `2×1`/`2×2`/`4×1`/`4×2`/`4×3`), while `1×1` tiles center cleanly with `fitCenter`. This prevents oversized empty space around 1-to-3-digit counts (`0`, `12`, `546`).
- **Auto-Fit Scaling**: Oversized values (`125.5K`, `1.25K`, `12h 45m`, long category names) scale down within `availableW` (`22px` floor) paired with `android:ellipsize="end"` on companion text lines (`widget_secondary`, `widget_footer`).
- **Real-Time Resize Rebinding**: `WrappizWidgetProviders.onAppWidgetOptionsChanged(...)` triggers `WidgetRefreshCoordinator.refreshNow(...)` asynchronously off the UI thread whenever a user drags a widget resize handle.
