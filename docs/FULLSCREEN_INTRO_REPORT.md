# Full-Screen Cinematic Introduction Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Edge-to-edge `CinematicIntroScreen` ("Lost in the Scrollverse"), immersive Android system bar handling, default-muted autoplay, tap-reveal transient controls, lifecycle safety, and transition into onboarding / authentication.

---

## 1. Root Cause of Previous UI & Behaviour Gaps

Inspecting the prior `ScrollverseIntroScreen` (`android/app/src/main/java/com/reelwrapped/app/ui/screens/ScrollverseIntroScreen.kt`) and `MainActivity.kt` identified four specific UX issues:
1. **Unwanted surrounding chrome**: Top story-segment progress bars (`6` clickable segments), a `"SCENE 01"` badge, permanent top buttons (mute, still-panel toggle, skip), and bottom helper text (`"Tap for stickers · Hold to pause · Tap top bars to jump"`) remained continuously visible over the animation.
2. **Audio unmuted on launch**: `isMuted` defaulted to `false`.
3. **System bars visible during playback**: `MainActivity` called `enableEdgeToEdge()`, leaving status bar and navigation bar icons drawn across the intro without immersive mode hiding or cutout handling.
4. **Cold-start single-frame flicker / manual ending dependency**: While `hasLoadedInitialPrefs` initialized on cold launch, `MainActivity` fell through to render `Scaffold` (Home) for initial composition frames before switching to the intro, and reaching video end required tapping Finale buttons rather than smoothly transitioning automatically.

---

## 2. Implemented Changes

- **Dedicated Top-Level Composable (`CinematicIntroScreen.kt`)**:
  - Created `android/app/src/main/java/com/reelwrapped/app/ui/screens/CinematicIntroScreen.kt` as an independent full-screen route in `MainActivity.kt` (`ScrollverseIntroScreen.kt` now delegates cleanly to `CinematicIntroScreen`).
  - Removed all permanently visible story progress bars, `"SCENE 01"` labels, card frames, theme selectors, and permanent bottom hint strings.
  - Added scene-matched smooth edge background fill (`Color(activeScene.bgHex)`) behind `PlayerView` (`RESIZE_MODE_FIT`) so dialogue and comic illustrations never clip or stretch on varying display aspect ratios (`16:9`, `19.5:9`, `20:9`) while occupying the full display edge-to-edge.
- **Immersive System Bars & Cutout Safety (`ImmersiveSystemBars.kt`, `MainActivity.kt`)**:
  - Created `ImmersiveSystemBarsEffect` using `WindowCompat.getInsetsController`, `WindowInsetsCompat.Type.systemBars()`, `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, and API 28+/30+ `layoutInDisplayCutoutMode` (`ALWAYS` / `SHORT_EDGES`), restoring normal system bars immediately in `onDispose`.
  - Guarded `MainActivity.kt`'s `SideEffect` `enableEdgeToEdge(...)` when `isFullScreenImmersiveRoute` is active so recompositions never fight immersive bar hiding.
  - Added a startup holding container while `!status.hasLoadedInitialPrefs` so Home / Wrapped screens never flash behind the cinematic introduction on fresh installs.
- **Audio, Autoplay, Tap-Reveal & Auto-Transition (`CinematicIntroScreen.kt`)**:
  - Audio is **muted by default** (`isMuted = true`) and playback begins automatically (`playWhenReady = true`).
  - Single tap toggles minimal floating **`Sound`** + **`Skip`** (or **`Done`** on Profile replay) inside `WindowInsets.statusBars.union(WindowInsets.displayCutout)` safe insets and auto-hides them after **`2,800 ms`**.
  - Press-and-hold (`>= 240 ms`) pauses quietly while held and resumes on release; `ON_PAUSE` / `ON_STOP` pause cleanly; `ExoPlayer` is released on exit.
  - At scene finale (`FINALE_CTA_REVEAL_MS`) and `Player.STATE_ENDED`, first-launch users transition cleanly to `Get Started` / Google `Sign In` / Onboarding, whereas Profile replays return smoothly to Profile without forcing setup dialogs.
  - Reduced-motion (`ANIMATOR_DURATION_SCALE <= 0f`) and `PlaybackException` decoder fallback preserve accessible panel navigation via `CinematicReducedMotionDeck`.

---

## 3. Verification Status

- **Automated Unit & Build Checks (`2026-12-14`, Executed)**:
  - `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon`: **`BUILD SUCCESSFUL`** (**`57/57`** unit tests passing across **`16`** suites, **`0`** lint errors / `92` warnings).
  - Updated [app-debug.apk](file:///d:/Github/Reelwrapp/android/app/build/outputs/apk/debug/app-debug.apk) (`77,800,331` bytes) and [app-release-unsigned.apk](file:///d:/Github/Reelwrapp/android/app/build/outputs/apk/release/app-release-unsigned.apk) (`12,426,136` bytes) generated.
- **Physical Device Verification (Pending ADB Connection)**:
  - `adb.exe devices -l` returned no connected device in this session (`List of devices attached` empty).
  - Live visual checks (Android 15/16 immersive bar hiding, punch-hole cutout avoidance, tap-reveal `2.8s` auto-hide, muted autoplay, end transition, background/resume pause, and zero cold-start flicker) remain **pending physical device execution**.
