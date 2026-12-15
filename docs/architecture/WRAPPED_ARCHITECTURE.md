# Wrapped & Animated Sharing Architecture — WrappiZ

**Audit Date**: 2026-12-15 (`Status: Verified across analytics/*.kt, WrappedScreen, FullScreenWrappedPlayer`)

---

## 1. Wrapped Periods & Authoritative Data Pipeline (**Verified**)

- **Supported Periods (`WrappedPeriod`)**: Strictly **Weekly** (ISO Monday–Sunday weeks, up to 12 windows), **Monthly** (`YYYY-MM`), and **Yearly** (`YYYY`), enumerated via `WrappedStoryTimeline.availablePeriodWindows()`.
- **Source of Truth**: All counts and durations read exclusively from Room (`DailyStatEntity`, `RecognizedReelEntity`, `TrackingSessionEntity`) via `WrappedAnalyticsEngine.filterByPeriod()` + `buildRecap()`. **Sponsored ads (`contentType == "SPONSORED_AD"`) are excluded** from organic counts, creators, audio, genres, and Scroll DNA; illustrative demo stats are **never** injected into real Wrapped cards (`CinematicIntroScreen` uses clearly labeled illustrative figures strictly inside the intro video/deck).
- **Period Rollup Subtlety (`Verified`)**: `filterByPeriod()` matches `dailyStats` cleanly by calendar `dateIso`, while matching `recognizedReels` by `lastSeenMs` (which updates when an older Reel is re-watched). Thus period totals (`totalTransitions`, `totalDurationMinutes`) are date-exact via `daily_stats`, whereas per-period creator/category weights can reflect cross-period `appearanceCount` totals for repeat-watched Reels.
- **Notifications (`RecapNotificationHelper`)**: Checks asynchronously on `Dispatchers.IO` (`MainActivity:188-192`) to post lightweight availability notifications when Weekly/Monthly/Yearly windows complete cleanly (respecting `POST_NOTIFICATIONS`).

---

## 2. Full-Screen Story Playback & Adaptive Scenes

- **UI Architecture**: `WrappedLandingScreen` (`WrappedScreen.kt`, Tab 2) presents strictly 3 period cards + `"Past"` picker sheet. Selecting any period captures an immutable `WrappedSnapshot` and sets `MainActivity`'s root-level `activeWrappedSnapshot` state, launching **`FullScreenWrappedPlayer` outside `Scaffold`/`NavigationBar`**.
- **Adaptive Scene Engine (`WrappedStoryTimeline`, `rendererVersion = 3`)**: Constructs up to **9 active story scenes** (`INTRO`, `REEL_COUNT`, `SCROLL_TIME`, `ACTIVITY_PATTERNS`, `PEAK_HOUR`, `TOP_CATEGORIES`, `SCROLL_DNA`, `COMPARISONS`, unified `FINAL_CARD`) and automatically **omits** sparse/unavailable scenes (e.g., `TOP_CATEGORIES` omitted when classified Reels `< 3`; `COMPARISONS` omitted when prior window has 0 Reels).
- **Edge-to-Edge Controls**: Uses `ImmersiveSystemBarsEffect(true)` + `BackHandler`, hairline top progress bars inside display-cutout safe insets, tap-left (`34%`) / tap-right (`66%`), hold (`>=220ms`) silent pause, and `ON_PAUSE`/`ON_STOP` lifecycle handling.

---

## 3. Unified Canvas Rendering & 9:16 MediaCodec MP4 Export

| Layer | Implementation Details (`Verified`) |
|---|---|
| **Shared Artwork (`WrappedStoryCanvasRenderer`)** | Single deterministic `Canvas` renderer drives **both** live 60fps in-app Compose story frames **and** offline MP4 frames across all **14 Theme Motion Identities** (`ScrollAnimation`, `WrappedMotionRegistry`), ensuring 1:1 visual fidelity between preview and export. Honors Reduced Motion cleanly and bundles Hindi Devanagari typography (`FontRegistry.notoSansDevanagari`). |
| **Static PNG & Animated Share (`AnimatedShareCardRenderer` / `RecapShareCardGenerator`)** | Generates theme-specific PNG share cards (`FINAL_CARD` defaults `excludeUsernamesByDefault = true` unless user toggles sharing `@usernames` in Profile -> Privacy). |
| **MP4 Encoding (`WrappedVideoRenderer`)** | Encodes silent `9:16` `30 FPS` H.264 `.mp4` using Android **`MediaCodec` + `MediaMuxer`** (`1080×1920`, automatic graceful fallback to `720×1280` on constrained encoders), cooperative `AtomicBoolean` cancellation flag, written atomically via `.tmp` rename. |
| **Bounded File Cache & Native Sharing** | Caches MP4s inside `cacheDir/wrapped_exports/` keyed by `wrappiz_{period}_{periodKey}_{statsRevision}_{theme}_{mode}_v{rendererVersion}.mp4`, prunes files older than `48h` keeping max `MAX_CACHED_VIDEOS = 3`, and hands a read-only URI via `FileProvider` (`${applicationId}.fileprovider`) to `Intent.ACTION_SEND` (`Share` button on closing scene — zero format dialog friction). |
