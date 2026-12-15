# WrappiZ — Home-Screen Widget Design System

**Date**: 2026-12-14  
**Supported Themes**: All 14 free WrappiZ visual themes (`SUNSET_SOCIAL` default + 13 optional themes)  
**Widget Providers**: 10 dedicated `AppWidgetProvider`s in `AndroidManifest.xml`

---

## 1. Visual Language & Typography

- **Primary Statistics (`widget_hero_image`)**: Rendered through `FontRegistry.getCanvasTypefaceForText(...)` with `fontFeatureSettings = "tnum"` so every theme preserves its authentic display/numeral font (`Bricolage Grotesque`, `JetBrains Mono`, `VT323`, `Playfair Display`, `Space Grotesk`, `Quicksand`, `Instrument Serif`, etc.) on Android `RemoteViews` without fuzzy scaling.
- **Hierarchy & Compact Formatting**:
  - **Compact cells (`1×1`, `2×1`)**: `formatCompactCount()` (`546`, `1.2K`, `1.25K`, `12.5K`, `105K`, `125.5K`, `1.2M`).
  - **Expanded cells (`4×2`, `4×3`)**: Exact locale-formatted counts shown alongside compact headlines (`Exact: 125,450`) and full unrounded totals spoken in `contentDescription` for TalkBack.
- **No Unfilled Voids**: Each grid tier enforces bounded aspect bitmaps and structured visual groups (`eyebrow` -> hero metric -> secondary delta/context -> chart/streak visual -> tracking status).

---

## 2. Wallpaper-Safe Background Styles (`WidgetBackgroundStyle`)

| Style | Key | Visual Treatment | Best Wallpaper Pairing |
|---|---|---|---|
| **Solid** | `SOLID_THEME` | Theme `surface` fill + theme border (`#ECDDD3` / Neo-Brutalist `#111111`) | Clean pastel or minimal wallpapers |
| **Soft Gradient** *(default)* | `SOFT_GRADIENT` | Diagonal blend (`surface` -> `heroBackground`) + accent rim | Universal home screens (Sunset Social warm warmth) |
| **Frosted Glass** | `SEMI_TRANSPARENT` | Translucent surface + accent border + soft radial scrim | Photography & gradient wallpapers |
| **Dark** | `DARK` | High-contrast dark cocoa card (`#181413` -> `#241D1A`, `#FFF8F3` ink) | Bright / light daytime wallpapers |
| **Light** | `LIGHT` | Warm ivory card (`#FFFFFF` -> `#FAF4EF`, `#261916` ink) | Dark / AMOLED night wallpapers |
| **Minimal Scrim** | `MINIMAL_TRANSPARENT` | Transparent card (`0.34x` alpha tint) + central radial scrim for contrast | Busy / high-contrast wallpapers |

Users can further customize corner shape (`ROUNDED`, `SQUIRCLE`, `PILL`, `SHARP`), opacity (`30%..100%`), optional accent override, illustration mode/position/scale (`70%..120%`), density (`COMPACT`, `BALANCED`, `EXPANDED`), and Privacy Mode (`masks counts & categories`).

---

## 3. Complete 10-Widget Lineup & Domain Illustrations

| Widget Type | Default Grid | Supported Resize Range | Primary Focus | Illustration Subject (`WidgetIllustrationRegistry`) |
|---|---|---|---|---|
| `DAILY_COUNTER` | `2×2` | `1×1` -> `4×3` | Organic Reels today, vs-yesterday delta, 7D bar chart (`4×2+`) | Verified category sticker or `DAILY_COUNTER_PHONE` |
| `DAILY_SCROLL_TIME` | `2×1` | `2×1` -> `4×2` | Estimated scrolling duration (`Xh Ym`) & session count | `PEAK_MOON` / `PEAK_SUN` / `SCROLL_TIME_STOPWATCH` |
| `DAILY_OVERVIEW` | `4×1` | `3×1` -> `4×3` | Horizontal count + time + delta + mini spark bars | `DAILY_OVERVIEW_ACTIVITY` |
| `WEEKLY_ACTIVITY` | `4×2` | `3×2` -> `4×3` | Weekly total + labeled `MO..SU` activity bars + Peak day | `CALENDAR_WEEK` cartoon calendar |
| `SCROLL_DNA` | `2×2` | `2×2` -> `4×3` | Top category + stacked % DNA bars + coverage badge | Dynamic top category sticker (`CAT_*`, `NEUTRAL_ABSTRACT`) |
| `MONTHLY_WRAPPED` | `4×2` | `2×2` -> `4×3` | Monthly total, duration & Mini Era / Peak preview card | `WRAPPED_CARDS` stacked story cards |
| `MINIMAL_COUNTER` | `1×1` | `1×1` -> `4×2` | Minimal micro badge (`1×1`); upgrades smoothly when enlarged | `WRAPPIZ_PLAY` |
| `AD_EXPOSURE` | `2×2` | `2×2` -> `4×2` | Filtered sponsored ads (strictly `+0` organic) + ratio bar | `AD_MEGAPHONE` |
| `DAILY_STREAK` *(new)* | `2×2` | `1×1` -> `4×2` | Consecutive active days + personal best + 7-day dot strip | `STREAK_FLAME` cartoon flame |
| `QUICK_INSIGHTS` *(new)* | `4×3` | `4×2` -> `4×3` | Combined count, duration, streak, top DNA & 7-day bars | `DAILY_OVERVIEW_ACTIVITY` |

All **22** `WidgetIllustrationSubject` artwork glyphs render on bounded Canvas bitmaps cached inside `LruCache<String, Bitmap>(28)` with theme-matched borders/halos. Zero `MediaProjection` or Instagram media assets are used.
