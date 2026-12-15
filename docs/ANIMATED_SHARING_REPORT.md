# WrappiZ — Theme-Aware Animated Wrapped Sharing Cards Report

**Date**: 2026-12-11  
**Status**: Implemented & Verified in Robolectric Native-Graphics Unit Suite (`42/42` total unit tests, `0` Android lint errors; physical-device MediaCodec MP4 muxing & share-sheet visual pass pending hardware)

---

## 1. Architecture & Shared Deterministic Timeline

To avoid duplicate animation logic between in-app preview and video encoding, **Share Studio**, **Static PNG**, and **H.264 MP4** exports share one deterministic renderer (`AnimatedShareCardRenderer.renderFrame`):

- **`WrappedMotionRegistry.kt`** (`ui/theme/WrappedMotionRegistry.kt`): Defines `WrappedMotionStyle` (14 distinct animation personalities) and `ThemeMotionProfile` (`countEasePower`, `barStaggerSpan`, `sharpTransitions`, `quantizedSteps`) for every theme in `ThemeId.entries`.
- **`AnimatedShareCardModels.kt`** (`analytics/AnimatedShareCardModels.kt`): Defines `ShareExportFormat` (`STATIC_PNG`, `ANIMATED_VIDEO`, `ANIMATED_STORY`, `COMPLETE_STORY_SEQUENCE`), `ShareAspectRatio` (`STORY_9_16` `1080×1920`, `POST_4_5` `1080×1350`, `SQUARE_1_1` `1080×1080`, all with `720p` MediaCodec fallbacks), `16` verified `ShareCardFocus` focuses, `AnimationIntensity` (`SUBTLE`, `BALANCED`, `DYNAMIC`), `CardBackgroundStyle`, `OptionalAudioMode` (`SILENT`, `ORIGINAL_CHIME`), and `ExportConfiguration`.
- **`AnimatedShareCardRenderer.kt`** (`analytics/AnimatedShareCardRenderer.kt`):
  - Derives honest `ShareCardRenderData` directly from `WrappedAnalyticsEngine` (`WrappedRecapSummary` + `DailyStatEntity`) — excluding `SPONSORED_AD` counts from organic totals, excluding creator handles unless explicitly toggled ON, marking empty zero-data states cleanly without fabricating statistics, and using bundled `Noto Sans Devanagari` fallback via `FontRegistry.getCanvasTypefaceForText()` for Hindi/Hinglish text.
  - Supports **reduced motion** cleanly (`ValueAnimator.areAnimatorsEnabled()` and `!decorativeAnimations`, settling frames at crisp end-reveal `0.78 × duration`).
  - Supports `COMPLETE_STORY_SEQUENCE` chapter slicing across available populated focuses.

## 2. All 14 Distinct Theme Animation Personalities

| Theme ID | Motion Style | Characteristic Visual & Kinetic Behaviour |
|---|---|---|
| `SUNSET_SOCIAL` | `SUNSET_ORBIT_EXPAND` | Expanding warm sunset circles, rolling Bricolage numerals & rounded bars |
| `ELECTRIC_LIME` | `ELECTRIC_KINETIC_PULSE` | Sharp neon pulse rings, fast kinetic Barlow Condensed reveal & punchy bars |
| `RETRO_EDITORIAL` | `EDITORIAL_PAGE_TURN` | Printed magazine fold sweep, editorial serif headline reveals & hairline rules |
| `NEO_BRUTALISM` | `BRUTAL_STICKER_BOUNCE` | Bouncing offset sticker badges, hard-edged geometric slide & halftone accent |
| `NOTHING_OS` | `DOT_MATRIX_SCAN` | Quantized LED dot-matrix numeral steps & horizontal optical scan sweep |
| `SOFT_MINIMALISM` | `MINIMAL_FADE_GROW` | Gentle opacity fades, floating subtle halo & unhurried bar growth |
| `Y2K_DIGITAL_POP` | `Y2K_ORBIT_SPARKLE` | Orbiting chrome capsules, twinkling 4-point sparkles & glossy motion |
| `SWISS_TYPOGRAPHY` | `SWISS_GRID_SLIDE` | Orthogonal Swiss grid rule reveal & precision tabular sliding numerals |
| `AURORA_GLASS` | `AURORA_RIBBON_WAVE` | Undulating atmospheric aurora wave curtains & translucent card layering |
| `PIXEL_ARCADE` | `PIXEL_ARCADE_STEP` | Stepped 8-bit frame quantization (`quantizedSteps=12`) & segmented retro bars |
| `LIQUID_CHROME` | `CHROME_METALLIC_SHEEN` | Diagonal specular metallic reflections sweeping across liquid chrome arcs |
| `JAPANESE_ZEN` | `ZEN_WASHI_RIPPLE` | Slowly expanding concentric washi ripples & unhurried typography emerge |
| `URBAN_STREETWEAR` | `STREETWEAR_POSTER_SLAM` | Diagonal caution stripes, condensed slam reveal & taped label accents |
| `FLUID_GRADIENT` | `FLUID_MORPH_BLOB` | Morphing organic gradient blobs & smooth pastel wave bar fills |

## 3. Share Studio UI & Export Pipeline (`ShareStudioScreen.kt`, `RecapShareCardGenerator.kt`, `RecapMp4Generator.kt`)

- **Interactive Share Studio (`ShareStudioScreen.kt`)**: Launched directly from **WrappedScreen** (`Open Animated Share Studio (14 Themes)`), offering 60fps Canvas preview (`withFrameNanos`), Play/Pause/Replay, format/aspect/theme/focus/duration (`5/10/15s`)/intensity/background/audio/creator-privacy toggles, export progress bar, and instant **Cancel** (`AtomicBoolean`).
- **PNG & MediaStore + FileProvider (`RecapShareCardGenerator.kt`)**: Exports clean PNGs (`wrappiz_<theme>_<aspect>.png`) shared via `FileProvider` (`${applicationId}.fileprovider`) or saved directly to `Pictures/WrappiZ` via MediaStore (`saveImageFileToMediaStore`), automatically pruning stale cached exports via `pruneOldExports()`. Preserves backward-compatible `generatePngUri()` / `renderPngFile()`.
- **H.264 MP4 Encoder (`RecapMp4Generator.kt`)**: Renders `30 FPS` H.264 video (`1080p` primary with automatic `720p` hardware-encoder fallback), checks `cancelledFlag` every frame (`CancellationException`), synthesizes optional pure-math `44.1 kHz` PCM chime samples when `ORIGINAL_CHIME` is selected (keeping video-track muxing isolated and resilient), and saves to `Movies/WrappiZ` via `saveVideoFileToMediaStore`.

## 4. Verification & Remaining Physical Checks

- **Robolectric Skia Native Graphics (`AnimatedShareAndWidgetTest`)**:
  - Verified all `14` `WrappedMotionRegistry` profiles are distinct and render non-uniform pixel frames across all `3` aspect ratios (`9:16`, `4:5`, `1:1`) -> **42 frame permutations verified**.
  - Verified Hindi/Devanagari rendering, huge numbers (`999,999`), honest zero state (`0`, `isIllustrative = true`), excluded creator handle privacy, reduced motion, stale file cleanup (`pruneOldExports`), and MP4 `CancellationException` abort.
- **Pending on Hardware**: Real device H.264 `MediaCodec` bitrate/frame-time profiling and visual playback check in Instagram Stories & WhatsApp (`adb devices -l` detached during build verification).
