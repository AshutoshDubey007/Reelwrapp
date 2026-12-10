# System Architecture — WrappiZ (ReelWrapped)

## 1. High-Level Overview (Metadata-Only, Zero Screen Capture, No Instagram Login)

**WrappiZ** (internal package `com.reelwrapped.app`) is an Android-first, privacy-preserving Instagram Reels analytics platform (`com.instagram.android`), backed by Supabase PostgreSQL (`backend/`) and a Next.js web portal (`web/`) using **Google Sign-In** for optional cloud sync and Web access.

**Strict Privacy Architecture**: WrappiZ does **not** use `MediaProjection`, screen sharing, screen recording, screenshots, `AudioPlaybackCapture`, or microphone recording. It never asks for Instagram credentials, Meta OAuth tokens, session cookies, Direct Messages, payment apps, or unrelated apps.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        Android Device (On-Device)                       │
│                                                                         │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │ AccessibilityService (ReelsAccessibilityService)                  │  │
│  │ - Package: com.instagram.android (bails before root walk outside) │  │
│  │ - 350ms foreground-package watchdog when Scroll Island is visible │  │
│  │ - ReelsStateMachine (confirmed transitions, filters DMs/comments) │  │
│  │ - MetadataExtractor (creator, caption, hashtags, audio, links)    │  │
│  └──────────────────────────────┬────────────────────────────────────┘  │
│                                 ▼                                       │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │ TrackingCoordinator (Single-Writer Channel + Mutex)               │  │
│  │ - Combined WrappiZ tracking (no Instagram account linking needed) │  │
│  │ - Preserves historical account rows cleanly without double count  │  │
│  │ - MetadataFingerprintEngine (SHA-256 + Jaccard/weighted match)    │  │
│  │ - Multilingual GenreClassifier (English, Hindi, Hinglish)         │  │
│  │ - WrappedAnalyticsEngine (Scroll DNA, Personality, Audio Era)     │  │
│  └──────────────────────────────┬────────────────────────────────────┘  │
│                                 ▼                                       │
│  ┌──────────────────────────┐    ┌───────────────────────────────────┐  │
│  │ Room v4 Database (Local) │    │ ScrollIslandController (Optional) │  │
│  │ - Sessions, Reels,       │    │ - TYPE_ACCESSIBILITY_OVERLAY      │  │
│  │   Appearances, DailyStats│    │ - Default OFF; instant hide on    │  │
│  │ - Non-destructive v2->v4 │    │   leaving Instagram or lock       │  │
│  └──────────────────────────┘    └───────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────────────┘
```

## 2. Core On-Device Modules (`android/`)

1. **Tracking Engine (`tracking/`)**
   - `ReelsAccessibilityService`: Observes `com.instagram.android` window/scroll/content events using `ReelsSignatureConfig` + structural heuristics + debug **UI Tree Inspector**. Bails out before touching `rootInActiveWindow` on non-Instagram packages, throttles `2048` content floods, excludes WrappiZ's own overlay window, detaches Scroll Island immediately on `OUTSIDE_INSTAGRAM` / `ACTION_SCREEN_OFF` / `350ms` foreground-package check, and resumes autonomously.
   - `ReelsStateMachine`: Deterministic state machine (`OUTSIDE_INSTAGRAM`, `INSTAGRAM_NON_REELS`, `REEL_ACTIVE`, `REELS_INTERRUPTED`, `TRACKING_PAUSED`) filtering Home Feed, Explore, Stories, comments, share sheets, DMs, horizontal swipes, likes, and video loops, with pending-swipe confirmation and initial-entry `fromIndex == toIndex` calibration to reject cancelled/partial swipes.
   - `MetadataExtractor`: Extracts visible Reel creator `@username`, caption, `#hashtags`, audio title/artist/"Original audio", language (`EN`, `HI`, `HINGLISH`, `HI_EN_MIXED`), and legitimately exposed Reel URLs/IDs.
   - `TrackingCoordinator`: Serialized `Channel` + `Mutex` coordinator managing combined tracking across any Instagram account used on the device, 1-second active Reel session ticker, atomic Room `withTransaction` writes, and additive historical + unassigned daily totals without double-counting. *(Legacy `AccountAttribution.kt` & `ActiveInstagramAccountResolver.kt` remain dormant/unwired on the live path for backward compatibility.)*

   - **Centralized 14-Theme & Typography Engine (`ui/theme/`, `ui/screens/AppearanceScreen.kt`, `ThemeSelectionScreen.kt`, `ThemePreviewScreen.kt`)**: `WrappizTheme` + `ThemeRegistry` + `FontRegistry` provide `SUNSET_SOCIAL` (official light default with Bricolage Grotesque typography, `#FFF8F3`/`#FFDCC8`/`#E96649`) plus all 13 optional visual styles across Home, Insights (bar/line/heatmap/hourly charts), adaptive 11-slide Wrapped (`WrappedScreen`), PNG/9:16 PNG/9:16 MP4 exports, Scroll Island (`ThemeOverlayStyle` with custom `.ttf`), and Devanagari Hindi/Hinglish fallbacks without duplicating ViewModels or interrupting `TrackingCoordinator`.

2. **Scroll Island Overlay (`overlay/`)**
   - `ScrollIslandController`: Dynamic Island-inspired `TYPE_ACCESSIBILITY_OVERLAY` capsule supporting Compact, Bubble, and Expanded modes (`Pause/Resume`, `Bubble`, `Open App`), rolling-digit combined Reel transitions, `+1` badge, live session timer, all 14 selectable visual themes & offline fonts (inherited or independently customized), magnetic edge snapping, and optional milestones (disabled by default). Disabled by default (`floatingCounterEnabled = false`).

3. **Metadata Recognition, Multilingual NLP, Exports & Optional Import (`recognition/`, `ml/`, `analytics/`)**
   - `MetadataFingerprintEngine`: Deterministic SHA-256 metadata fingerprints + similarity matching (`EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, `NEWLY_DETECTED`, `UNIDENTIFIED`).
   - `GenreClassifier`: Multilingual semantic classifier supporting English, Hindi (Devanagari), and Hinglish across 26 categories with `UNKNOWN` fallback.
   - `WrappedAnalyticsEngine`: Monthly, Annual, and All-Time combined Scroll DNA, Reel Personality, Algorithm Evolution, Audio Era, Daily Average, Consistency, Category Diversity, Month-to-Month comparison, Longest Session, and Hall of Fame metrics from real Room records.
   - `InstagramExportImporter`: Optional local JSON/ZIP importer with path-traversal guards, decompression-bomb caps, DM exclusion, and full-scope deduplication.
   - `RecapShareCardGenerator` / `RecapMp4Generator` / `DataExportHelper`: On-device 1080×1350 PNG cards, 720×1280 H.264 MP4 story export, and portable JSON export with handles hidden by default.

4. **Authentication & Optional Cloud Sync (`auth/`, `sync/`)**
   - `MetaUnifiedLoginManager`: Coordinates **Google Sign-In via Supabase Auth** (`wrappiz://oauth/supabase/callback`). Instagram Meta Unified Login client flows and `wrappiz://oauth/meta/callback` intent filters are retired.
   - `CloudSyncWorker`: Opt-in WorkManager worker syncing `recognized_reels` and `daily_stats` idempotently under the signed-in Google/Supabase user when out of Local-Only mode.

## 3. Cloud Backend & Web Portal (`backend/`, `web/`)
- **Backend API (`backend/src/`)**: Node.js + TypeScript server with Supabase JWT verification, Zod v4 payload validation, per-IP rate limiting, `POST /api/v1/sync`, `GET`/`PUT /api/v1/preferences`, `GET /api/v1/summary`, `GET /api/v1/export`, and `DELETE /api/v1/account`.
- **Supabase PostgreSQL (`backend/supabase/migrations/`)**: Migrations `001`–`006` with strict RLS, generated `profile_scope` unique constraints, non-destructive Meta OAuth retirement (`005_retire_meta_oauth_and_simplify_sync.sql`), and cross-device theme persistence (`006_appearance_preferences.sql`). Edge Functions `meta-oauth-start` & `meta-oauth-callback` return `410`/redirect disabled; `meta-oauth-disconnect` remains for legacy token scrubbing.
- **Web Portal (`web/src/app/`)**: Next.js 15 App Router site with 13-theme CSS-variable `ThemeProvider`, interactive landing page showcase (`/`), Google Sign-In (`/auth`), themed Personal Dashboard (`/dashboard`), Monthly Recaps (`/recaps`), Wrapped viewer (`/wrapped`), public share cards (`/share/[id]`), SEO (`robots.txt`, `sitemap.xml`), and legal/deletion pages (`/privacy`, `/terms`, `/account/delete`).
