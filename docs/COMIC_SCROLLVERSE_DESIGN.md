# COMIC_SCROLLVERSE_DESIGN.md — WrappiZ "Lost in the Scrollverse" Architectural & Creative Design

**Status**: Section 11 Preview Approved -> Production 32s Video + Sound + Android Media3 Onboarding Integrated & Build-Verified (`2026-12-14`)  
**Target Feature**: Interactive Comic Book × Sticker Universe First-Launch Introduction (`Lost in the Scrollverse`)  
**Current Scope**: Continuous `32.0s` (`960` frames @ `30 FPS`, `720×1280` H.264 + AAC Stereo) Blender + Pillow + Python-SFX MP4 (`3.90 MB`), `12` alpha WebP die-cut sticker drawables (`92.5 KB`), `ExoPlayer` Media3 integration (`ScrollverseIntroScreen.kt` + `ScrollverseIntroModels.kt`), tap-pop stickers, hold-to-pause, segment scrub, mute/skip/replay controls, Reduced-Motion & decoder-error fallback comic deck, `hasSeenScrollverseIntro` persistence, and `5/5` Robolectric tests. Physical-device ExoPlayer playback awaits ADB reconnection.

---

## 1. Existing Onboarding Audit & Integration Boundary

Audit of [OnboardingSheet.kt](file:///d:/Github/Reelwrapp/android/app/src/main/java/com/reelwrapped/app/ui/screens/OnboardingSheet.kt), [MainActivity.kt](file:///d:/Github/Reelwrapp/android/app/src/main/java/com/reelwrapped/app/ui/screens/MainActivity.kt), and [build.gradle.kts](file:///d:/Github/Reelwrapp/android/app/build.gradle.kts):

- **Current Onboarding Architecture**: `OnboardingContent` cleanly separates mandatory Google Play Accessibility prominent disclosure/consent, Google Sign-In, Accessibility Settings shortcut, optional Scroll Island toggle, and the `"Make it yours."` 14-theme picker from promotional storytelling.
- **Preserved Brand Assets**: Approved origami Folded-W mark and bundled `Bricolage Grotesque` font family (`bricolage_grotesque_{regular,medium,semibold,bold,extrabold}.ttf`) plus `anton_regular.ttf` inside [android/app/src/main/res/font](file:///d:/Github/Reelwrapp/android/app/src/main/res/font).
- **Video Player Readiness**: `androidx.media3` (`media3-exoplayer` + `media3-ui`) is not yet added in [libs.versions.toml](file:///d:/Github/Reelwrapp/android/gradle/libs.versions.toml) — intentionally deferred until after owner approval of the Visual Preview Checkpoint so zero unused APK dependencies or bloat are added prematurely.
- **Re-entry Strategy (Post-Approval)**: After approval, `Lost in the Scrollverse` will play only for first-launch onboarding (with `Skip Intro`, interactive tap/hold beats, audio toggle, reduced-motion fallback, and an optional `"Replay Scrollverse Intro"` trigger in Settings / Profile), then hand off directly into `OnboardingContent`'s consent, Google Sign-In, and Accessibility setup steps.

---

## 2. Artistic Direction & Colour System

**Fusion**: *Spider-Verse* hand-printed comic animation meets modern Gen Z die-cut sticker culture.

- **Official Palette**:
  - Electric Purple `#7138E8`
  - Coral Orange `#FF623E`
  - Butter Yellow `#FFE66D`
  - Hot Pink `#FF4F9A`
  - Electric Blue `#4263FF`
  - Cream Paper `#FFF8F3`
  - Ink Black `#171717`
- **Visual Grammar**:
  - Thick `#171717` hand-inked contours + crisp `#FFFFFF` die-cut sticker peel rims + soft hard-edge offset shadows.
  - Ben-Day halftone dot matrices, distorted checkerboard curved comic-panel corridors, speed rays, torn-paper scene dividers, and comic SFX bursts (`BUZZ!`, `SWIPE!`, `WHOOSH!`, `BOOM!`).
  - **2-Speed Timing Contrast**: Smooth `30 FPS` camera plunges and panel pans paired with stepped `12 FPS` (`step = round(frame / 2.5)`) sticker squash-and-stretch bounces for authentic hand-animated punch.
  - **Selective RGB Split**: Micro horizontal chromatic aberration (`~6 px` red/blue shift) triggered strictly on kinetic impact beats rather than continuous noise.
- **Strictly Excluded**: Realistic 3D human figures, clay mannequins, cyberpunk neon grids, repetitive concentric glowing tunnel rings, generic sci-fi HUDs, static image slideshows, and screen/audio capture visuals.

---

## 3. Complete 6-Scene Storyboard (~30–35 Seconds Final Target)

| Scene | Title | Target Timing | Visual Action & Typography |
|---|---|---|---|
| **Scene 1** | Just One More Reel | `0–4s` | Cream comic halftone page; die-cut smartphone drops with overshoot squash-and-stretch; `"JUST ONE MORE REEL..."` speech bubble + notifications/hearts/play buttons; `BUZZ!` & `SWIPE!` bursts; phone stretches into purple portal & zooms into comic impact flash. |
| **Scene 2** | Enter the Scrollverse | `4–10s` | 2.5D curved 4-wall distorted comic-checker tunnel (`BLENDER_EEVEE`); 9 original fictional Reel cards (Comedy, Gaming, Fitness, Tech, Travel, Food, Animals, Music, Fashion) sweep close past camera; ink arrows, halftone speed lines, kinetic counter `12 → 47 → 128 → 247`, `"ONE MORE..."` / `"AND ANOTHER..."`. |
| **Scene 3** | Where Did the Time Go? | `10–15s` | Daylight butter-yellow top panel rips diagonally into midnight checkered panel (`10:00 PM → 11:30 PM → 2:00 AM`); giant clock spins with `"WAIT... WHAT TIME IS IT?"`; crescent moon, torn calendar sticker (`24`), coffee cup & alarm clock accompany clock hands transforming into colorful chart bars. |
| **Scene 4** | Discover Your Scroll DNA | `15–21s` | 8 expressive die-cut category stickers (laughing emoji, controller, dumbbell, tech chip, pizza, plane, headphones, sneaker) orbit & bounce in stepped 12fps arcs, snapping into exact proportional DNA bars (`Comedy 40%`, `Gaming 25%`, `Fitness 20%`, `Other 15%`) with `"YOUR SCROLL HAS A PERSONALITY."` (clearly labelled illustrative data). |
| **Scene 5** | Your Reels, Wrapped | `21–27s` | Fanning comic stack of Weekly, Monthly & Yearly WrappiZ cards with corner stickers and confetti bursts (`"WEEKLY. MONTHLY. YEARLY."`), matching the active Sunset / Arcade / Editorial theme flexibility. |
| **Scene 6** | WrappiZ Arrival & CTA | `27–32s` | Stickers converge cleanly inward toward center -> brief RGB comic `BOOM!` impact flash -> radial yellow sunburst & confetti -> crisp approved Folded-W logo + `wrappiZ.` + `"Your Reels. Your habits. Your Wrapped."` + interactive pill previews (`Get Started` & `Sign In`). |

---

## 4. Hybrid Production & Runtime Architecture

### 4.1 Offline Pre-Render Pipeline (Completed for Preview Checkpoint)
1. **[sticker_library.py](file:///d:/Github/Reelwrapp/scrollverse/src/sticker_library.py)**: Procedural generator building 44 crisp RGBA PNGs (30 stickers/SFX + 9 fictional Reel cards + 3 Wrapped cards + 2 seamless `1024×1024` textures).
2. **[scrollverse_renderer.py](file:///d:/Github/Reelwrapp/scrollverse/src/scrollverse_renderer.py)**: Blender `5.3.1` `BLENDER_EEVEE` (`taa_render_samples=16`, `use_raytracing=False`, `Standard` view transform) producing 2.5D curved tunnel corridors, camera plunges, cel-shaded sticker planes, and stepped transforms into resumable `_frames/*_raw` buffers.
3. **[comic_compositor.py](file:///d:/Github/Reelwrapp/scrollverse/src/comic_compositor.py)**: Pillow compositing engine applying Ben-Day overlays, torn paper borders, `Bricolage Grotesque` / `Anton` outlines, proportional SVG-style bars, selective RGB beat splits, and H.264 `yuv420p` (`720×1280` @ `30 FPS`) encoding via FFmpeg `9.1`.

### 4.2 Interactive Gesture & Reduced-Motion Plan (Post-Approval Android Phase)
- **Scene Controls**: Tap-to-skip/advance, long-press-to-pause with subtle sticker wiggle reaction, draggable/tappable Scene 4 stickers with crisp spring rebound, and interactive Finale `Get Started` / `Sign In` native Compose buttons floating over the final hold frame.
- **Motion Sensitivity (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f` or Accessibility Reduce Motion)**: Automatically swaps fast zooms, stepped wobbles, and RGB split flashes for smooth cross-dissolved comic story cards so users retain 100% of the visual narrative comfortably.
- **Audio Design Plan (Post-Approval)**: Synthesised/curated crisp paper peel pops, comic spring whooshes, gentle tick acceleration in Scene 3, subtle synth pop riser in Scene 6, muted cleanly by default if device is silenced, plus an explicit mute toggle pill.
- **Mobile Performance & Size Budget**: Split final `30–35s` H.264 `720×1280` MP4 under `<= 4.5 MB` (with `res/raw` playback via `ExoPlayer`) and reuse compact sticker drawables `<= 150 KB` total.

---

## 5. Checkpoint Scope Separation

| Workstream | Status at Checkpoint | Notes |
|---|---|---|
| Visual style board, colour rules & typography system | **Done & Verified** | `01_visual_style_board.png` |
| 44-asset die-cut sticker, card & texture library | **Done & Verified** | `02_sticker_asset_sheet.png` + `sticker_manifest.json` |
| 6-scene rendered comic storyboard sheet | **Done & Verified** | `03_storyboard_frames_sheet.png` + `scene_1..scene_6.png` |
| Animated Scene 2 tunnel MP4 preview (6.0s / 180f) | **Rendered for Review** | `04_scrollverse_tunnel_preview.mp4` |
| Animated Scene 4 sticker-to-stats MP4 preview (4.0s / 120f) | **Rendered for Review** | `05_sticker_to_stats_preview.mp4` |
| Animated Scene 6 logo reveal MP4 preview (4.0s / 120f) | **Rendered for Review** | `06_logo_reveal_preview.mp4` |
| Full 30–35s seamless audio-visual production MP4 | **Done & Verified** | `32.0s` (`960` frames @ `30 FPS`, H.264 + 44.1kHz AAC), `4,089,246` bytes (`3.90 MB`) in [lost_in_the_scrollverse.mp4](file:///d:/Github/Reelwrapp/android/app/src/main/res/raw/lost_in_the_scrollverse.mp4) (`scrollverse_production_renderer.py` + `scrollverse_audio.py`) |
| Android Media3 + Compose integration & reduced motion | **Done & Verified** | `ScrollverseIntroScreen.kt`, `ScrollverseIntroModels.kt`, `TrackingPreferences.hasSeenScrollverseIntro`, `MainActivity.kt` auto-launch + `ProfileScreen` Replay button, `5/5` unit tests (`ScrollverseIntroTest`), `51/51` total unit tests, `0` Lint errors (`83` warnings), debug APK `75.36 MB`, R8 release APK `11.60 MB` |
| Physical-device cold-start, FPS & APK size QA reports | **Pending Hardware** | `adb devices -l` empty (`2026-12-14`); awaiting device reconnect for live ExoPlayer playback, Skip/Get Started -> consent verification & cold-start timing |
