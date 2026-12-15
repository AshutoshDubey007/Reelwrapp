# WrappiZ — 14 Customisable UI Themes & Sunset Social Typography Report

**Date**: 2026-12-11 (Updated for Animated Share Studio & 14-Theme Home-Screen Widgets)  
**Official Default Theme**: `SUNSET_SOCIAL` (`#FFF8F3` cream bg, `#FFDCC8` peach hero, `#E96649` primary accent, `#30201D` dark-brown text, `#B74C35` accent text, `#F8EBCB` Wrapped warm yellow, `#D18D36` Wrapped accent; stays light by default even in Android Dark Mode)  
**Access Policy**: All 14 visual themes, typography profiles, variants, Scroll Island overrides, and Wrapped export styles are **100% free** with zero subscriptions or logins required.

---

## 1. All 14 Selectable Themes & Bundled Offline Typography

| # | Theme ID | Public Name | Default Accent / Bg | Display Font | Body Font | Statistics Font |
|---|---|---|---|---|---|---|
| 1 | `SUNSET_SOCIAL` *(Default)* | Sunset Social | `#E96649` / `#FFF8F3` | Bricolage Grotesque | Bricolage Grotesque | Bricolage Grotesque |
| 2 | `SOFT_MINIMALISM` | Soft Minimalism | `#6189E8` / `#F0F3F8` | Manrope | Manrope | Manrope |
| 3 | `ELECTRIC_LIME` | Electric Lime | `#D4FF3F` / `#111111` | Barlow Condensed | Inter | Barlow Condensed |
| 4 | `RETRO_EDITORIAL` | Retro Editorial | `#B37D07` / `#F5F0E6` | Playfair Display | DM Sans | Space Grotesk |
| 5 | `NEO_BRUTALISM` | Neo-Brutalism | `#3448FF` / `#F7F7F2` | Archivo Black | Space Grotesk | Archivo Black |
| 6 | `NOTHING_OS` | Monolith Matrix | `#FF4747` / `#0B0B0B` | Doto | IBM Plex Mono | Doto |
| 7 | `Y2K_DIGITAL_POP` | Y2K Digital Pop | `#7B57F5` / `#EDE9FF` | Unbounded | Plus Jakarta Sans | Unbounded |
| 8 | `SWISS_TYPOGRAPHY` | Swiss Typography | `#FF492E` / `#FAFAF8` | Archivo | Inter | Archivo |
| 9 | `AURORA_GLASS` | Aurora Glass | `#81E9E1` / `#090D1C` | Sora | Sora | Sora |
| 10 | `PIXEL_ARCADE` | Pixel Arcade | `#F7D66D` / `#181B24` | Pixelify Sans | IBM Plex Mono | Pixelify Sans |
| 11 | `LIQUID_CHROME` | Liquid Chrome | `#C5CDDA` / `#101114` | Michroma | Exo 2 | Exo 2 |
| 12 | `JAPANESE_ZEN` | Japanese Zen | `#54684F` / `#F2EFE8` | Cormorant Garamond | Noto Sans | Jost |
| 13 | `URBAN_STREETWEAR` | Urban Streetwear | `#FF682B` / `#191919` | Anton | Barlow | Anton |
| 14 | `FLUID_GRADIENT` | Fluid Gradient | `#7B5CFA` / `#F7F5FF` | Urbanist | Urbanist | Urbanist |

- **Multilingual Offline Fallback**: `Noto Sans Devanagari` (`400`, `700`) is bundled offline in both `android/app/src/main/res/font/` and `web/public/fonts/` for Hindi/Hinglish text across Compose, Canvas PNG cards, and MP4 stories.
- **Font Licensing**: All 24 font families are bundled under **SIL OFL 1.1** ([FONT_LICENSES.md](FONT_LICENSES.md) & `android/app/src/main/assets/FONT_LICENSES.txt`).

---

## 2. Signature Experience & Redesign Summary (`android/`)

- **Font Engine & Wordmark (`FontRegistry.kt`, `ThemeModels.kt`, `ThemeRegistry.kt`, `ThemedComponents.kt`)**:
  - Added `FontRegistry` with offline resource font loading (`ResourcesCompat.getFont`), thread-safe caching, Devanagari script routing, and graceful fallback to `Typeface.DEFAULT`.
  - Built signature `WrappizWordmark` (`Bricolage Grotesque` ExtraBold 800, tightened kerning, `#30201D` + `#E96649` Z in Sunset Social, adaptive contrast in optional dark themes).
- **Safe Preference Migration (`TrackingPreferences.kt`)**:
  - New and pre-migration implicit users (`Keys.APP_THEME_ID` unset) automatically receive `SUNSET_SOCIAL`.
  - Existing users who previously selected `SOFT_MINIMALISM` or another explicit theme retain their stored choice via `Keys.EXPLICIT_THEME_SELECTED` + non-destructive checks.
  - Unknown/corrupted theme strings resolve safely to `SUNSET_SOCIAL`; `milestonesEnabled` defaults to `false`.
- **Sunset Social Home, Insights & Wrapped (`HomeScreen.kt`, `InsightsScreen.kt`, `WrappedScreen.kt`)**:
  - Home displays `WrappizWordmark`, formatted date, greeting, profile avatar badge, status chip, peach `#FFDCC8` hero with layered sunset vector art and tabular Bricolage numerals (`NumberFormat`), interactive inspectable weekly rhythm bars (`Reels` / `Est. min` toggle), 4-tile concise insights, and warm-yellow `#F8EBCB` **"That's so you."** Wrapped editorial preview.
  - Insights includes period filters, explicit scrolling-duration estimation clarity, daily bar chart, activity trajectory line chart, 28-day consistency calendar heatmap, 24-hour distribution chart, sessions breakdown, and category/creator/audio metadata rankings.
  - Wrapped features 11 adaptive story card types skipping empty categories without fabricating data, lifecycle pause, reduced motion support, card PNG (1080×1350), 9:16 PNG (1080×1920), 9:16 H.264 MP4 (720×1280), and Canvas/MP4 native `.ttf` font rendering with Devanagari support (`RecapShareCardGenerator.kt`, `RecapMp4Generator.kt`).
- **Scroll Island (`ScrollIslandController.kt`)**: Uses actual bundled `.ttf` fonts via `FontRegistry`, locale-formatted tabular counts, warm `#FFF8F3` cream / `#ECDDD3` border / `#E96649` coral indicator under Sunset Social, while keeping zero effect on background counting, timers, or payment-app safety.
- **Theme-Aware Animated Sharing Cards (`WrappedMotionRegistry.kt`, `AnimatedShareCardRenderer.kt`, `ShareStudioScreen.kt`, [ANIMATED_SHARING_REPORT.md](ANIMATED_SHARING_REPORT.md))**: Each of the 14 themes has a distinct kinetic personality (expanding sunset circles, electric neon pulse, editorial page turn, brutalist sticker bounce, dot-matrix scan, serene air, Y2K orbit sparkle, Swiss grid slide, aurora wave, pixel steps, liquid chrome sheen, Japanese Zen washi ripple, streetwear slam, fluid gradient blob) shared deterministically across Share Studio Canvas preview, configured PNG cards, and H.264 MP4 stories.
- **Theme-Aware Home-Screen Widgets & Illustrations (`widget/`, `WidgetStudioScreen.kt`, [WIDGET_IMPLEMENTATION_REPORT.md](WIDGET_IMPLEMENTATION_REPORT.md))**: 8 reconfigurable Android widgets styled dynamically with all 14 themes, custom `.ttf` typography, 17 theme-styled domain illustrations, corner shapes, `30%..100%` opacity, and per-widget Privacy Mode.

---

## 3. Website, Backend Validation & Size Deltas

- **Website (`web/`)**: Self-hosted `49` `.woff2` files (`1,590,936` bytes / `1.52 MB`) via `@font-face` in `globals.css`; added `SUNSET_SOCIAL` default (`themes.ts`), zero-flash bootstrap script (`layout.tsx`), per-Google-user cache isolation (`ThemeProvider.tsx`), interactive **"14 styles. One WrappiZ."** showcase (`page.tsx`), and 14-theme authenticated selector (`dashboard/page.tsx`).
- **Backend (`backend/`)**: Updated `validation.ts` (`SUPPORTED_THEME_IDS`, `DEFAULT_THEME_ID = "SUNSET_SOCIAL"`, safe fallback normalization) and verified `profiles.id -> auth.users(id)` (`auth.uid() = id` RLS in `001_initial_schema.sql`).
- **Measured Android Artifact Sizes vs Previous Baseline** *(Raw bundled TTF fonts: `49` files, `6,827,616` bytes / `6.51 MB`)*:
  - Debug APK: `62,697,915` -> **`65,616,305` bytes (`62.58 MB`, `+2.78 MB`)**
  - Debug AAB: `16,153,003` -> **`19,327,600` bytes (`18.43 MB`, `+3.03 MB`)**
  - Unsigned R8 Release APK: `3,255,002` -> **`6,411,420` bytes (`6.11 MB`, `+3.01 MB`)**
  - Unsigned R8 Release AAB: `4,096,221` -> **`7,284,735` bytes (`6.95 MB`, `+3.04 MB`)**

---

## 4. Verification & Pending Hardware Gates

- **Implemented & Tested (`25/25` Android unit tests, `11/11` Backend tests, `13/13` Web routes, `0` Android lint errors / `45` warnings)**.
- **Compiled Not Executed on Hardware**: `3` instrumentation tests in `app-debug-androidTest.apk` (`connectedDebugAndroidTest` awaits physical ADB device).
- **Pending Physical Hardware**: Real-device visual check of all 14 themes, TalkBack/scaling, MP4 video playback, Scroll Island over live Reels, 100+ Reel precision/recall audit, and payment-app compatibility testing.
