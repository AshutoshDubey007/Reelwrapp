# Cinematic Onboarding Architecture ("Lost in the Scrollverse") — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified in scrollverse/, CinematicIntroScreen.kt, ScrollverseIntroModels.kt, InstallIntroStore.kt, MainActivity.kt`)

---

## 1. Hybrid Production vs Real-Time Architecture Distinction (**Verified**)

WrappiZ's onboarding combines **prerecorded offline-rendered 3D/2D animation** with **lightweight interactive Jetpack Compose overlays**:

| Component | Type | Actual Files & Specs |
|---|---|---|
| **Offline-Rendered Story Movie** | **Prerecorded** (`MP4` H.264 + AAC Stereo) | `android/app/src/main/res/raw/lost_in_the_scrollverse.mp4` (`4,089,246` bytes / `3.90 MiB`, `32.0s` = `960` frames @ `30 FPS`, `720×1280` portrait). Produced by Blender `5.3.1` (`BLENDER_EEVEE`), Python `Pillow` composites (`comic_compositor.py`, `sticker_library.py`), `scrollverse_audio.py`, and FFmpeg `9.1` (`scrollverse/src/scrollverse_production_renderer.py`). Intermediate assets (`44` PNGs + `2,774` renders = `1.85 GB`) stay strictly outside the APK in `scrollverse/`. |
| **Interactive Sticker Assets** | **Genuine Real-Time 2D Overlay** | `12` alpha `.webp` die-cut stickers in `res/drawable-nodpi/` (`94,776` bytes / `92.55 KiB` total). Interactive Compose spring tap-pop animations & tactile bursts layered over the video/deck in `CinematicIntroScreen.kt`. |
| **Playback Engine** | **Native Android `Media3 ExoPlayer`** | Embedded via `PlayerView` inside `CinematicIntroScreen.kt`, starts muted (`volume = 0f`, `isMuted = true`), autoplays immediately (`playWhenReady = true`), pauses on `ON_PAUSE`/`ON_STOP`, and calls `exoPlayer.release()` on `DisposableEffect` `onDispose`. |
| **Immersive Overlay Controls** | **Genuine Compose Overlay** | Uses `ImmersiveSystemBarsEffect(enabled = true)` + `BackHandler`; single tap reveals `2.8s` auto-hiding `Sound` & `Skip` pills inside cutout-safe insets; long-press (`pointerInput`) pauses silently while held; Scene 6 reveals native `Get Started` & `Sign In` CTAs (`ScrollversePalette` Cream `#FFF8F3`, Ink Black, Electric Purple, Coral). |
| **Reduced-Motion & Error Fallback** | **Genuine Interactive Card Deck** | `ScrollverseIntroController.shouldUseReducedMotionDeck()` automatically switches to an accessible 6-card interactive comic deck when `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` or on `ExoPlayer.onPlayerError` (tested cleanly without video hardware decoders in `ScrollverseIntroTest`). |

---

## 2. Installation-Scoped First-Launch Persistence (`InstallIntroStore.kt`)

- **Problem Solved**: Ensures the cinematic intro auto-plays on fresh installation and re-installation — even when signing into an existing Google/Supabase account or when Android Auto Backup is active — while never replaying on restarts, force-stops, APK updates, or sign-out/sign-in.
- **Storage Mechanism**: Writes `wrappiz_intro_install_marker.v1` containing `"$firstInstallTimeMs:v1"` strictly inside **`context.noBackupFilesDir`** (OS-excluded from cloud Auto Backup and D2D transfer, wiped automatically on uninstall or Settings -> Clear Data).
- **Verified Edge Cases (`FullscreenIntroAndWrappedTest`)**:
  - Compares recorded timestamp against `PackageInfo.firstInstallTime`. Stale copied markers with mismatched `firstInstallTime` are deleted and trigger fresh playback.
  - Migrates legacy `hasSeenScrollverseIntro` DataStore boolean cleanly only when `PackageInfo.lastUpdateTime > firstInstallTime` (genuine APK upgrade).
  - Decoupled from `TrackingPreferences.hasLoadedInitialPrefs` splash hold (`MainActivity.kt:375-382` holds Cream `#FFF8F3` briefly until loaded so Home never flashes before intro).
  - **On-Demand Replay**: Exposed via Profile -> Support -> `"Replay cinematic introduction"` (`forceReplayScrollverse = true`).
