# Project Directory Structure — WrappiZ

**Audit Date**: 2026-12-15 (`Verification: Verified against disk tree — 420 clean tracked/config files + 2,774 pre-render Scrollverse PNG/frame assets excluding build/, node_modules/, .gradle/, .next/, .git/`)

---

## 1. Complete Meaningful Repository Tree

```text
D:/Github/Reelwrapp/
├── .env.example                          # Template env vars for Supabase, Web URL, Backend URL, and retired OAuth key
├── .gitignore                            # Root git exclusions
├── AGENTS.md / CLAUDE.md                 # Universal engineering guardrails & agent workspace rules
├── CHANGELOG.md                          # Versioned chronological delivery log (up to 1.9.2)
├── README.md                             # Project summary & setup documentation
├── .github/
│   └── workflows/
│       └── ci.yml                        # GitHub Actions CI: Android unit/debug APK, Backend TS/test, Web Next build
├── docs/                                 # Engineering reports, audits, feasibility docs & this docs/architecture/ suite
│
├── android/                              # Native Kotlin Android App (minSdk 29, targetSdk/compileSdk 36)
│   ├── build.gradle.kts / settings.gradle.kts / gradle.properties
│   ├── gradle/
│   │   ├── libs.versions.toml            # Version catalog (AGP 8.9.1, Kotlin 2.1.20, Compose BOM, Hilt, Room, Media3)
│   │   └── wrapper/                      # Gradle 8.13 wrapper JAR & properties
│   └── app/
│       ├── build.gradle.kts              # BuildConfig (SUPABASE_URL/ANON_KEY), release R8/shrink, keystore resolution
│       ├── proguard-rules.pro            # Keep rules for services, Room, Hilt, WorkManager; strips Log.d & Log.v
│       └── src/
│           ├── main/
│           │   ├── AndroidManifest.xml   # Permissions, MainActivity, OAuth deep link, Services, 10 AppWidgetProviders, FileProvider
│           │   ├── assets/
│           │   │   └── FONT_LICENSES.txt # SIL OFL 1.1 font licensing documentation
│           │   ├── res/
│           │   │   ├── drawable/         # App icons & widget_toggle_pill_bg.xml
│           │   │   ├── drawable-nodpi/   # 12 alpha WebP comic sticker drawables (94,776 bytes total)
│           │   │   ├── font/             # 49 bundled SIL OFL 1.1 .ttf font files (6,827,616 bytes total)
│           │   │   ├── layout/           # 7 widget runtime layouts (1x1..4x3 + host) & 10 widget_preview layouts
│           │   │   ├── raw/
│           │   │   │   └── lost_in_the_scrollverse.mp4  # 32.0s H.264/AAC onboarding movie (4,089,246 bytes)
│           │   │   ├── values/           # strings.xml, themes.xml, colors.xml
│           │   │   └── xml/              # accessibility_service_config.xml, backup_rules.xml, data_extraction_rules.xml,
│           │   │                         # file_paths.xml, widget_info_*.xml (10 providers)
│           │   └── java/com/reelwrapped/app/
│           │       ├── ReelWrappedApplication.kt       # @HiltAndroidApp application entry point
│           │       ├── MainActivity.kt                 # Single-activity Compose host, deep links, root nav & edge-to-edge players
│           │       ├── analytics/
│           │       │   ├── AnimatedShareCardModels.kt  # Per-theme animation config & share state models
│           │       │   ├── AnimatedShareCardRenderer.kt# Theme-styled Canvas renderer for share cards
│           │       │   ├── DataExportHelper.kt         # FileProvider JSON export (summary + appearances ledger)
│           │       │   ├── InstagramExportImporter.kt  # Safe SAF ZIP/JSON archive importer (excludes PM/sensitive paths)
│           │       │   ├── RecapMp4Generator.kt        # Legacy share MP4 export utility
│           │       │   ├── RecapNotificationHelper.kt  # Weekly/Monthly/Yearly wrapped availability notifications
│           │       │   ├── RecapShareCardGenerator.kt  # Static PNG export generator
│           │       │   ├── WrappedAnalyticsEngine.kt   # Authoritative Recap, Scroll DNA, Audio Era, Coverage & Period filter
│           │       │   ├── WrappedStoryCanvasRenderer.kt # 10-scene unified Compose Preview & MP4 frame Canvas renderer
│           │       │   ├── WrappedStoryTimeline.kt     # Weekly/Monthly/Yearly snapshot builder & adaptive scene selection
│           │       │   └── WrappedVideoRenderer.kt     # MediaCodec + MediaMuxer 9:16 30fps H.264 exporter + 3-file cache
│           │       ├── auth/
│           │       │   └── MetaUnifiedLoginManager.kt  # Active Google/Supabase OAuth URL & JWT helpers + retired Meta stubs
│           │       ├── data/local/
│           │       │   ├── InstallIntroStore.kt        # First-install onboarding flag in noBackupFilesDir + firstInstallTime
│           │       │   ├── ReelDaos.kt                 # 7 Room DAOs (profiles, sessions, reels, appearances, stats, consents, logs)
│           │       │   ├── ReelEntities.kt             # 7 Room entities & daily composite scopeKey logic
│           │       │   ├── ReelWrappedDatabase.kt      # Room DB v7, MIGRATION_2_3..6_7, pre-upgrade .bak backup helper
│           │       │   └── TrackingPreferences.kt      # Jetpack DataStore preferences + theme migration & JWT storage
│           │       ├── di/
│           │       │   └── DatabaseModule.kt           # Hilt SingletonComponent providing Room DB & DAOs
│           │       ├── domain/model/
│           │       │   ├── GenreCategory.kt            # 27 content categories + UNKNOWN fallback
│           │       │   └── RecognitionModels.kt        # ContentType, MatchClassification, InterruptionType, ClassificationResult
│           │       ├── ml/
│           │       │   ├── GenreClassifier.kt          # 5-layer hybrid EN/HI/Hinglish classifier (v2.0-hybrid)
│           │       │   ├── SemanticTextClassifier.kt   # TF-IDF centroid + char 3-5-gram cosine scorer (pure Kotlin)
│           │       │   └── TextNormalizer.kt           # NFC cleanup, generic-tag strip, CamelCase split, spell map
│           │       ├── overlay/
│           │       │   ├── FloatingCounterService.kt   # FOREGROUND_SERVICE_SPECIAL_USE notification + SCREEN_OFF hook
│           │       │   └── ScrollIslandController.kt   # TYPE_ACCESSIBILITY_OVERLAY floating pill, drag/snap, diffed rendering
│           │       ├── recognition/
│           │       │   └── MetadataFingerprintEngine.kt# SHA-256 metadata fingerprint + Jaccard/creator/audio similarity matcher
│           │       ├── sync/
│           │       │   └── CloudSyncWorker.kt          # WorkManager OneTimeWork cloud uploader (Backend or PostgREST REST)
│           │       ├── tracking/
│           │       │   ├── AccountAttribution.kt       # Legacy/helper account attribution enums & candidate model
│           │       │   ├── ActiveInstagramAccountResolver.kt # Legacy/helper IG handle resolver
│           │       │   ├── BootCompletedReceiver.kt    # BOOT_COMPLETED tracking-gap logger + counter restart + widget refresh
│           │       │   ├── MetadataExtractor.kt        # Visibility-scoped non-comment metadata extractor + language detector
│           │       │   ├── ReelsAccessibilityService.kt# AccessibilityService, reverse Z-order node walk, 350ms watchdog, disableSelf
│           │       │   ├── ReelsEventThrottle.kt       # High-frequency scroll/content burst filter preventing binder stalls
│           │       │   ├── ReelsSignatureConfig.kt     # View IDs, screen indicators, comment/share/ad/CTA markers & debounce timings
│           │       │   ├── ReelsStateMachine.kt        # Deterministic screen classifier & transition/dedup/fling state machine
│           │       │   ├── SponsoredContentDetector.kt # Separates inserted Instagram Sponsored ads vs Paid Partnerships vs Organic
│           │       │   └── TrackingCoordinator.kt      # Core @Singleton orchestrator: Channels, Mutex, Room writes, PoisonFilter, Ticker
│           │       ├── ui/
│           │       │   ├── ImmersiveSystemBars.kt      # Edge-to-edge WindowInsetsControllerCompat helper
│           │       │   ├── MainViewModel.kt            # Hilt VM merging Room Flows + liveStatus (holds legacy/combined scopes)
│           │       │   ├── screens/                    # Home, Insights, WrappedLanding, FullScreenWrappedPlayer, Profile, Appearance,
│           │       │   │                               # ThemeSelection, ThemePreview, WidgetStudio, CinematicIntro, OnboardingSheet,
│           │       │   │                               # plus retired LinkProfileSheet & AccountSwitcherBar
│           │       │   └── theme/                      # ThemeModels, ThemeRegistry (14 themes), FontRegistry, Theme, ThemedComponents
│           │       └── widget/
│           │           ├── WidgetConfigStore.kt        # SharedPreferences per-appWidgetId configuration store
│           │           ├── WidgetEnableAccessibilityActivity.kt # Activity bridge to open Accessibility Settings from widget tap
│           │           ├── WidgetIllustrationRegistry.kt # Vector/Canvas renderer for 22 subjects across 14 themes
│           │           ├── WidgetModels.kt             # 10 WidgetTypes, 6 BackgroundStyles, WidgetStatsSnapshot
│           │           ├── WrappizWidgetProviders.kt   # 10 AppWidgetProviders, WidgetRefreshCoordinator, DateChange & Worker
│           │           ├── WrappizWidgetRenderer.kt    # RemoteViews builder + SizeF API 31+ layout mapper + bitmap numerals
│           │           └── WrappizWidgetConfigureActivity.kt # Native AppWidget configuration screen on pin
│           ├── test/java/com/reelwrapped/app/        # 17 Robolectric/JUnit unit test suites (65 @Test cases)
│           └── androidTest/java/com/reelwrapped/app/ # 2 instrumented suites (WrappizInstrumentedTest, WidgetRuntimeInstrumentationTest)
│
├── backend/                              # Node.js 22 + TypeScript Cloud Sync / Recap API & Supabase Artifacts
│   ├── package.json / tsconfig.json
│   ├── src/
│   │   ├── server.ts                     # HTTP server: /health, /api/v1/{sync,preferences,export,profiles/:id,account,summary}
│   │   ├── validation.ts                 # Zod schemas (SyncPayloadSchema, AppearancePreferencesSchema, 14 themes)
│   │   ├── recapAggregator.ts            # Server recap rollup excluding SPONSORED_AD rows
│   │   └── metaUnifiedLogin.ts           # Deprecated Meta OAuth URL/account helper library (kept for legacy tests)
│   ├── tests/                            # 3 Node test files (12 tests)
│   └── supabase/
│       ├── config.toml                   # Edge Function JWT config (verify_jwt = false on retired Meta OAuth functions)
│       ├── functions/                    # 3 Deno Edge Functions (start/callback return retired; disconnect revokes tokens)
│       └── migrations/                   # 001_initial_schema.sql .. 006_appearance_preferences.sql
│
├── web/                                  # Next.js 15 App Router Web Dashboard & Compliance Pages
│   ├── next.config.ts / tsconfig.json / postcss.config.mjs / package.json
│   ├── public/fonts/                     # 49 self-hosted WOFF2 font files (1,590,936 bytes)
│   └── src/
│       ├── lib/                          # supabase.ts browser client, themes.ts (14-theme web mirror)
│       ├── components/                   # ThemeProvider.tsx (localStorage + Supabase profiles.appearance_preferences sync)
│       └── app/                          # /, /auth, /dashboard, /recaps, /wrapped, /share/[id], /privacy, /terms,
│                                         # /account/delete, /robots.ts, /sitemap.ts
│
└── scrollverse/                          # Offline 3D/2D Blender + Pillow + FFmpeg Production Pipeline (1.85 GB on disk)
    ├── src/                              # sticker_library.py, comic_compositor.py, scrollverse_audio.py, renderers
    ├── assets/                           # 44 original RGBA PNGs (stickers, cards, textures) + sticker_manifest.json
    └── renders/                          # 2,774 rendered frames & preview renders (checkpoint/ and production/)
```

---

## 2. Responsibility Summary by Subsystem

| Subsystem | Key Files | Core Responsibility |
|---|---|---|
| **Accessibility Boundary** | `ReelsAccessibilityService.kt`, `ReelsEventThrottle.kt`, `accessibility_service_config.xml` | Event filtering strictly on `com.instagram.android`, burst throttling prior to Binder IPC, reverse Z-order visible tree snapshotting, `TYPE_ACCESSIBILITY_OVERLAY` lifecycle, explicit `disableSelf()`. |
| **State & Tracking Core** | `ReelsStateMachine.kt`, `TrackingCoordinator.kt`, `SponsoredContentDetector.kt` | Screen detection, fling-safe transition counting, comment/ad isolation, `PoisonSignature` carryover prevention, monotonic active dwell timers, Room transactions. |
| **Metadata & Intelligence** | `MetadataExtractor.kt`, `MetadataFingerprintEngine.kt`, `GenreClassifier.kt`, `TextNormalizer.kt`, `SemanticTextClassifier.kt` | Non-comment visible metadata extraction, language ID, privacy-preserving SHA-256 fingerprinting, 5-layer hybrid EN/HI/Hinglish categorization. |
| **Persistence & Sync** | `ReelWrappedDatabase.kt`, `TrackingPreferences.kt`, `InstallIntroStore.kt`, `CloudSyncWorker.kt` | Room `v7` local truth store, DataStore prefs + JWT token, per-install intro flag in `noBackupFilesDir`, WorkManager cloud upload. |
| **Presentation & Media** | `MainActivity.kt`, `MainViewModel.kt`, `ui/screens/*`, `ui/theme/*`, `analytics/*`, `widget/*` | Jetpack Compose Material 3 UI, 14 custom themes, 10 AppWidgets with responsive `SizeF`, ExoPlayer onboarding, Canvas/MediaCodec 9:16 Wrapped exports. |
| **Cloud / Web** | `backend/src/*`, `backend/supabase/*`, `web/src/*` | Supabase RLS PostgreSQL storage, optional REST sync/export/delete API, Next.js consumer showcase, web dashboard, privacy/terms/deletion portals. |
