# WrappiZ — Home-Screen Widget Root Cause Report

**Date**: 2026-12-14  
**Scope**: Diagnosis of oversized/empty Reel counter widget (`REELS / 546`) and layout, sizing, and preview defects across `android/`.

---

## 1. Observed Symptom

When pinned on an Android home screen, the WrappiZ counter widget occupied a multi-cell rounded rectangle containing only `"REELS"` and `"546"` in the top-left corner while ~70–75% of the widget container remained blank background. Additionally, the Android system widget picker rendered generic app icons instead of themed widget previews prior to placement.

---

## 2. Verified Root Causes in Code & Resources

Inspection of the widget implementation prior to this redesign identified **six concrete structural causes**:

1. **Single Monolithic XML Layout (`wrappiz_widget_host.xml`)**
   - All 8 original `AppWidgetProvider`s shared one vertical/horizontal layout regardless of launcher grid dimensions (`1×1`, `2×1`, `2×2`, `4×1`, `4×2`, `4×3`).
   - Inside `wrappiz_widget_host.xml`, `@id/widget_hero_image` used `android:layout_width="match_parent"`, `android:layout_height="0dp"`, `android:layout_weight="1"`, and `android:scaleType="fitStart"`.
   - `WrappizWidgetRenderer.renderSingleMetricBitmap(...)` rendered numerals into a fixed `220..380 × 66..136 px` canvas anchored at `x = 2f`, leaving extensive blank transparent canvas on the right and bottom inside larger launcher bounds.

2. **Blank Content Suppression on `MINIMAL_COUNTER`**
   - In `widget_info_minimal_counter.xml`, `resizeMode="horizontal|vertical"` allowed users or launchers to place/resize `MINIMAL_COUNTER` into larger `2×1`, `2×2`, or `4×2` cells.
   - However, `WrappizWidgetRenderer.buildRemoteViews(...)` suppressed `widget_secondary` (`View.GONE`), omitted `widget_footer` (`""`), disabled illustrations (`allowIll = false`), and hid `widget_refresh_btn` purely based on `config.widgetType == WrappizWidgetType.MINIMAL_COUNTER` — even when expanded into large bounds.

3. **Missing Android 12+ (`API 31+`) `RemoteViews(Map<SizeF, RemoteViews>)` Mapping**
   - `WrappizWidgetProviders.kt` supplied a single `RemoteViews` computed from `OPTION_APPWIDGET_MIN_WIDTH` / `MIN_HEIGHT` and ignored `AppWidgetManager.OPTION_APPWIDGET_SIZES` (`ArrayList<SizeF>`).
   - Launchers on Android 12–17 (including Pixel Launcher and Motorola Launcher) could not swap between size-tuned layouts when dragging resize handles or rotating screens.

4. **Inconsistent Provider Metadata Bounds**
   - `widget_info_daily_counter.xml` (`minResizeHeight="80dp"`) and `widget_info_minimal_counter.xml` (`targetCellWidth="2"`, `minWidth="110dp"`) did not support true `1×1` downscaling (`56dp`) or declared `maxResizeWidth`/`maxResizeHeight` bounds.
   - Descriptions in `strings.xml` conflicted with XML `targetCellWidth`/`targetCellHeight` (`DAILY_OVERVIEW` string `(4×2)` vs XML `4×1`; `SCROLL_DNA` string `(4×4)` vs XML `2×2`).

5. **Missing `previewLayout` in System Widget Picker**
   - All `widget_info_*.xml` omitted `android:previewLayout` and relied on `wrappiz_widget_host.xml` without `android:text` defaults, causing Pixel Launcher (`emu_04_picker_expanded.png`) to show a generic launcher icon inside a blank white box prior to pinning.

6. **Single-Style Flat Background Without Wallpaper Scrims**
   - `WidgetConfig` only exposed `shape` and `backgroundOpacityPercent` (`30..100%`), painting a flat uniform fill without gradient depth, dark/light override cards, or scrim protection against busy wallpapers.

---

## 3. Resolution Applied

- Replaced single-layout rendering with **6 dedicated responsive layouts** (`wrappiz_widget_1x1.xml`, `wrappiz_widget_2x1.xml`, `wrappiz_widget_2x2.xml`, `wrappiz_widget_4x1.xml`, `wrappiz_widget_4x2.xml`, `wrappiz_widget_4x3.xml`).
- Tight-cropped non-centered metric bitmaps (`bmpW = (measured + 12).coerceIn(72, maxW)`) and enlarged scale ratios (`0.78f..0.86f`) so numerals scale crisply with zero dead horizontal padding.
- Enabled size-adaptive progression so stretched `MINIMAL_COUNTER` instances reveal duration/comparison pills, charts (`4×2`), and illustrations instead of blank margins.
- Added `buildSizeMappedRemoteViews(...)` over `OPTION_APPWIDGET_SIZES` on API 31+ (`WidgetRefreshCoordinator.updateSingleWidget`).
- Added Sunset Social `wrappiz_preview_*.xml` layouts via `android:previewLayout` (`tools:targetApi="s"`) across all 10 providers.
- Added 6 wallpaper-safe `WidgetBackgroundStyle` modes (`SOLID_THEME`, `SOFT_GRADIENT`, `SEMI_TRANSPARENT`, `DARK`, `LIGHT`, `MINIMAL_TRANSPARENT`).
