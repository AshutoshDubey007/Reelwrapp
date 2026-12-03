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

1. **Tracking Engine (`tracking/`)**
   - `ReelsAccessibilityService`: Observes `com.instagram.android` window/scroll/content events using configurable `ReelsSignatureConfig` + structural heuristics + a live **PoC UI Tree Inspector**.
   - `ReelsStateMachine`: Deterministic state machine (`IDLE`, `INSTAGRAM_OTHER`, `REELS_ACTIVE`, `OVERLAY_COMMENTS`, `OVERLAY_SHARE`, `CREATOR_PROFILE`, `DIRECT_MESSAGES`, `PAUSED`) with debounce.
   - `MetadataExtractor`: Extracts creator `@username`, caption, `#hashtags`, audio title/artist/"Original audio", accessible `contentDescription`s, language (`EN`, `HI`, `HINGLISH`, `HI_EN_MIXED`), and legitimately exposed Reel URLs/IDs (if present).

2. **Metadata Recognition & Multilingual NLP (`recognition/`, `ml/`)**
   - `MetadataFingerprintEngine`: Generates deterministic SHA-256 metadata fingerprints and computes similarity scores, clearly distinguishing `EXACT_REEL_ID_MATCH`, `PROBABLE_METADATA_MATCH`, `NEWLY_DETECTED`, and `UNIDENTIFIED`.
   - `GenreClassifier`: Multilingual semantic classifier supporting English, Hindi (Devanagari), and Hinglish across 26 categories with calibrated confidence scores and honest `UNKNOWN` fallback.

3. **Wrapped Analytics & Sharing (`analytics/`)**
   - `WrappedAnalyticsEngine`: Computes Scroll DNA, Reel Personality, Algorithm Evolution, Audio Era, and Monthly/Annual Wrapped summaries strictly from tracked Room records.
   - `RecapShareCardGenerator`: Renders shareable 1080x1350 PNG recap cards with privacy controls.
