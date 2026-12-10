# System Architecture — ReelWrapped

## 1. High-Level Overview (Metadata-Only, Zero Screen/Audio Capture)

ReelWrapped is an Android-first, privacy-preserving content-intelligence platform for Instagram Reels (`com.instagram.android`), backed by Supabase (Phase 3) and a Next.js web portal (Phase 4).

**Strict Privacy Architecture**: ReelWrapped does **not** use `MediaProjection`, screen sharing, screen recording, screenshots, `AudioPlaybackCapture`, or microphone recording.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        Android Device (On-Device)                       │
│                                                                         │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │ AccessibilityService (ReelsTrackingService)                       │  │
│  │ - Package: com.instagram.android                                  │  │
│  │ - ReelsStateMachine (filters comments/likes/shares/profile/DMs)   │  │
│  │ - MetadataExtractor (creator, caption, hashtags, audio, links)    │  │
│  └──────────────────────────────┬────────────────────────────────────┘  │
│                                 ▼                                       │
│  ┌───────────────────────────────────────────────────────────────────┐  │
│  │ TrackingCoordinator                                               │  │
│  │ - MetadataFingerprintEngine (SHA-256 + Jaccard/weighted match)    │  │
│  │ - Multilingual GenreClassifier (English, Hindi, Hinglish)         │  │
│  │ - WrappedAnalyticsEngine (Scroll DNA, Personality, Audio Era)     │  │
│  └──────────────────────────────┬────────────────────────────────────┘  │
│                                 ▼                                       │
│  ┌──────────────────────────┐    ┌───────────────────────────────────┐  │
│  │ Room Database (Local)    │    │ FloatingCounterService (Optional) │  │
│  │ - Sessions, Reels, Stats │    │ - Pill / Notification / Hidden    │  │
│  └──────────────────────────┘    └───────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────────────┘
```

## 2. Core On-Device Modules

1. **Tracking & Attribution Engine (`tracking/`)**
   - `ReelsAccessibilityService`: Observes `com.instagram.android` window/scroll/content events using configurable `ReelsSignatureConfig` + structural heuristics + a live **PoC UI Tree Inspector**, throttles redundant `2048` content floods, ignores ReelWrapped's own overlay window, handles `ACTION_SCREEN_OFF`, and renders **Scroll Island** autonomously without requiring `MainActivity` to be opened first.
   - `ReelsStateMachine`: Deterministic state machine (`OUTSIDE_INSTAGRAM`, `INSTAGRAM_NON_REELS`, `REEL_ACTIVE`, `REELS_INTERRUPTED`, `TRACKING_PAUSED`) filtering comments, share sheets, account switcher dialogs, DMs, likes, and loops, while handling recycled ViewPager swipes and transient null/loading frames.
   - `AccountAttributionStateMachine` (`AccountAttribution.kt`): Explicit multi-account states (`UNASSIGNED`, `MANUALLY_SELECTED`, `AUTOMATICALLY_DETECTED`, `SWITCH_SUSPECTED`, `SWITCH_CONFIRMED`, `IDENTITY_UNCERTAIN`), ensuring account identity never blocks Reel counting and creator handles are never mistaken for the active user's account.
   - `MetadataExtractor`: Extracts Reel creator `@username`, caption, `#hashtags`, audio title/artist/"Original audio", language (`EN`, `HI`, `HINGLISH`, `HI_EN_MIXED`), and legitimately exposed Reel URLs/IDs, plus strict self-account signals strictly from self-profile and account-switcher surfaces.
   - `TrackingCoordinator`: Serialized `Channel` + `Mutex` coordinator managing autonomous startup, 1-second active Reel session ticker, 8-step clean account switching, session reassignment, and per-profile Room persistence (`MIGRATION_2_3` preserving pre-migration rows as `UNASSIGNED` / `LEGACY_HISTORICAL`).

2. **Scroll Island Overlay (`overlay/`)**
   - `ScrollIslandController`: Dynamic Island-inspired `TYPE_ACCESSIBILITY_OVERLAY` controller featuring account avatar initial badges, rolling-digit transitions, `+1` badge, live session timer, status dot, quick profile switcher in Expanded mode, 6 themes, magnetic edge snapping, bubble mode, and milestone celebrations (`10, 25, 50, 100, 250, 500`). Floating Counter visibility is **OFF by default** while background counting runs continuously once Accessibility is granted.

3. **Metadata Recognition, Multilingual NLP & Optional Import (`recognition/`, `ml/`, `analytics/`)**
   - `MetadataFingerprintEngine`: Generates deterministic SHA-256 metadata fingerprints and computes similarity scores, distinguishing `EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, `NEWLY_DETECTED`, and `UNIDENTIFIED`.
   - `GenreClassifier`: Multilingual semantic classifier supporting English, Hindi (Devanagari), and Hinglish across 26 categories with calibrated confidence scores and `UNKNOWN` fallback.
   - `WrappedAnalyticsEngine`: Computes account-scoped Monthly, Annual, and All-Time Scroll DNA, Reel Personality, Algorithm Evolution, Audio Era, Longest Session, and Hall of Fame metrics from real Room records.
   - `InstagramExportImporter`: Optional local JSON/ZIP importer with path-traversal guards, decompression-bomb byte/entry limits, private-message exclusion, import preview, and `IMPORTED_HISTORY` tagging.
   - `RecapShareCardGenerator` / `RecapMp4Generator` / `DataExportHelper`: On-device 1080x1350 PNG cards, 720x1280 H.264 MP4 story export, and portable JSON export with account `@username` and `@creator` handles hidden by default unless explicitly opted in.
