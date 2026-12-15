# Project Architecture Overview — WrappiZ

**Audit Date**: 2026-12-15  
**Repository Root**: `D:\Github\Reelwrapp`  
**Methodology**: Direct inspection of Kotlin/TypeScript/SQL/XML/Gradle source code, build outputs (`aapt2` / `REA`), live non-destructive ADB inspection (`ZA222V2ZQX`), and executed unit/build/audit runs. Every claim is labeled **Verified**, **Partially verified**, **Inferred**, **Untested**, or **Not implemented**.

---

## 1. Application Identity & Platform Targets

| Attribute | Value | Verification |
|---|---|---|
| **Product Name** | **WrappiZ** (legacy internal project/DB naming: `ReelWrapped` / `reelwrapped`) | **Verified** (`strings.xml`, `AndroidManifest.xml`, `.gradle`) |
| **Android Package / Application ID** | `com.reelwrapped.app` | **Verified** (`android/app/build.gradle.kts:12,29`) |
| **Android Version** | `versionCode = 2`, `versionName = "1.0.0-wrappiz"` | **Verified** (`android/app/build.gradle.kts:32-33`) |
| **Backend & Web Version** | `0.5.0` (`reelwrapped-backend`, `reelwrapped-web`) | **Verified** (`backend/package.json:3`, `web/package.json:3`) |
| **Android SDK Levels** | `minSdk = 29` (Android 10), `compileSdk = 36`, `targetSdk = 36` (Android 16) | **Verified** (`android/app/build.gradle.kts:13,30-31`) |
| **Supported Android Versions** | Android 10 through Android 16 (verified on API 36 hardware & API 37 emulator image) | **Verified** (`build.gradle.kts`, `adb`, `TEST_REPORT.md`) |
| **Application Purpose** | Privacy-first, metadata-only Instagram Reels consumption tracker, on-device multilingual categorizer, live Scroll Island overlay, home-screen widgets, and Weekly/Monthly/Yearly Wrapped recap & video exporter without Instagram login, screen capture, or audio recording | **Verified** (`ReelsAccessibilityService`, `TrackingCoordinator`, `OnboardingContent`) |

---

## 2. Implementation Status Matrix

### 2.1 Implemented Features (**Verified**)
- **Combined Instagram Reels Counting Engine**: Tracks confirmed Reel appearances from Dedicated Reels tab, Home feed Reels (`clips_viewer`), Explore, Search, Profile Reels grids, Saved Reels, and shared DM Reel links (`ReelsStateMachine`, `TrackingCoordinator`, `ReelsEventThrottle`).
- **False-Positive & Ad Exclusion**: Comment-sheet state suspension & subtree pruning, share-sheet/caption exclusion, ViewPager2 fling-settle & delayed index-echo deduplication, and `SponsoredContentDetector` ad isolation (`SPONSORED_AD` tracked separately, excluded from organic totals and recaps).
- **Local Privacy-Safe Metadata & Classification (`2.0-hybrid`)**: Extracts creator handles, captions, hashtags (Unicode NFC + Devanagari `\p{M}`), audio titles/artists, and exposes 5-layer hybrid EN/HI/Hinglish categorization across 27 `GenreCategory` values (`TextNormalizer`, `GenreClassifier`, `SemanticTextClassifier`).
- **Scroll Island & Notification Counter**: Optional `TYPE_ACCESSIBILITY_OVERLAY` floating pill (`ScrollIslandController`, default `OFF`) with Compact/Bubble/Expanded modes, drag-to-snap, `350ms` foreground-package watchdog, and `FloatingCounterService` special-use foreground notification.
- **14 Customisable Free UI Themes + Bundled Offline Typography**: Led by default **Sunset Social** (`SUNSET_SOCIAL`, light Cream/Peach/Coral editorial palette + `Bricolage Grotesque`) plus 13 additional themes backed by 49 SIL OFL 1.1 `.ttf` fonts on Android and 49 `.woff2` fonts on Web.
- **10-Provider Responsive Home-Screen Widgets + Widget Studio**: `DAILY_COUNTER`, `DAILY_SCROLL_TIME`, `DAILY_OVERVIEW`, `WEEKLY_ACTIVITY`, `SCROLL_DNA`, `MONTHLY_WRAPPED`, `MINIMAL_COUNTER`, `AD_EXPOSURE`, `DAILY_STREAK`, and `QUICK_INSIGHTS` across 6 grid XML layouts (`1×1`–`4×3`), API 31+ `SizeF` mapping, Sunset `previewLayout`, 6 background styles, 22 illustration subjects, midnight rollover, and 1-tap `Turn Off`/`Turn On` tracking permission toggle.
- **Full-Screen Wrapped & 9:16 H.264 MP4 Export**: `WrappedLandingScreen` (Weekly/Monthly/Yearly + Past selector) and root-level edge-to-edge `FullScreenWrappedPlayer` sharing Canvas rendering 1:1 with MediaCodec `1080×1920` (fallback `720×1280`) silent 30 FPS H.264 MP4 export (`WrappedVideoRenderer`) + JSON data export (`DataExportHelper`) + official Instagram ZIP/JSON import (`InstagramExportImporter`).
- **"Lost in the Scrollverse" Onboarding**: Full-screen `CinematicIntroScreen` (`Media3 ExoPlayer` playing bundled `32.0s` comic MP4 + 12 WebP interactive stickers + Reduced-Motion card deck fallback) persisted per installation via `InstallIntroStore` (`noBackupFilesDir` + `firstInstallTime`), handing off to `OnboardingContent` disclosure & Google Sign-In.
- **Offline-First Local Room Storage (`v7`)**: `7` Room entities with atomic `ReelAppearanceEntity` (`unique appearanceUuid`), generation isolation (`PoisonSignature`), and SQLite pre-upgrade `.bak` backup.

### 2.2 Partially Implemented / Environment-Blocked Features (**Partially verified** / **Untested**)
- **Google Sign-In & Supabase Cloud Backup (`CloudSyncWorker`, `MetaUnifiedLoginManager`, `/api/v1/sync`)**: Android, Backend, and Web implementations exist, **but** `BuildConfig.SUPABASE_URL` / `SUPABASE_ANON_KEY` default to `""` unless injected via Gradle/env properties, remote migrations `005` & `006` remain pending owner Supabase CLI push, and no live Supabase round-trip was executed in this workspace.
- **Production Release Signing & Play Distribution**: Release build enables R8 + resource shrinking (`isDebuggable = false`, `isMinifyEnabled = true`, `isShrinkResources = true`), **but** `KEYSTORE_PATH`/`keystore.properties` is unconfigured (`app-release-unsigned.apk` and `app-release.aab` are unsigned).
- **Web Dashboard / Recaps / Account Pages (`web/`)**: Next.js 15 app builds 13/13 routes cleanly, **but** `/auth`, `/account/delete`, `/recaps`, `/wrapped`, `/share/[id]`, `/privacy`, `/terms` still carry legacy dark classes (`text-white` / `bg-[#16161E]`) that clash with light default `--wz-bg` (`#FFF8F3`), and `web/src/app/wrapped/page.tsx` renders only a 3-slide summary rather than matching Android's 10-scene Wrapped.
- **IRCTC Rail Connect Compatibility**: Root-caused and mitigated via explicit `Stop Tracking` (`disableSelf()`); sideloaded debug `app-debug.apk` still triggers Appdome `"Accessibility Permission detected"` on IRCTC, whereas **Signed Release / Play Internal Testing behavior remains Untested**.

### 2.3 Pending / Retired / Not Implemented Items (**Not implemented**)
- **Instagram OAuth / Meta Unified Login**: Intentionally retired across Android UI, `MetaUnifiedLoginManager` (`requestAuthorizeUrl` returns failure), Backend Edge Functions (`meta-oauth-start` returns `410 Gone`, `meta-oauth-callback` redirects with `meta_oauth_retired`), and `005_retire_meta_oauth_and_simplify_sync.sql` token revocation. Legacy helper methods/UI files still remain in the codebase (`MainViewModel`, `AccountSwitcherBar.kt`, `LinkProfileSheet.kt`, `backend/src/metaUnifiedLogin.ts`).
- **True `auth.users` Account Deletion**: `DELETE /api/v1/account` deletes child rows via user JWT RLS, **not implemented** for deleting the Supabase `auth.users` identity row itself (no Service Role `auth.admin.deleteUser` call).
- **Google Play Store Listing / Internal Testing Submission & Accessibility API Review**: **Not implemented / Pending external submission**.

---

## 3. Technology Stack

| Layer | Technologies & Verified Versions |
|---|---|
| **Android App** | Kotlin `2.1.20`, AGP `8.9.1`, Gradle `8.13`, KSP `2.1.20-1.0.32`, Jetpack Compose BOM `2025.04.01`, Material 3, Navigation Compose `2.8.9`, Hilt `2.56.1`, Room `2.7.1`, DataStore Preferences `1.1.4`, WorkManager `2.10.1`, Coroutines `1.10.2`, Media3 ExoPlayer `1.5.1`, MediaCodec/MediaMuxer, AppWidget `RemoteViews`, JUnit `4.13.2`, Robolectric `4.14.1`, Truth `1.4.4` |
| **Backend API** | Node.js ESM (`type: module`), TypeScript `5.8.2`, `@supabase/supabase-js` `2.49.1`, Zod `4.6.7`, native `node:http` & `node:test` |
| **Database & Auth** | Local: SQLite via Room (`version = 7`). Cloud: Supabase PostgreSQL + GoTrue (Google OAuth) + PostgREST + Row-Level Security + Deno Edge Functions |
| **Web Portal** | Next.js `15.5.29` (App Router), React `19.0.0`, Tailwind CSS + PostCSS `4.0.9`, Framer Motion `12.4.7`, Recharts `2.15.1`, Lucide React `0.475.0` |
| **Onboarding Production** | Blender `5.3.1` (`BLENDER_EEVEE`), Python `Pillow` + synthetic stereo WAV (`scrollverse_audio.py`), FFmpeg `9.1` (`720×1280` H.264 + 44.1 kHz AAC) |

---

## 4. Build Configurations & Verified Artifact Inventory

| Artifact Path | Build Type & Signing Status (`REA` / Gradle Verified) | Exact Size (`bytes` / MiB) | Built / Verified Timestamp |
|---|---|---|---|
| `android/app/build/outputs/apk/debug/app-debug.apk` | `debuggable=true`, R8 `false`, **v2 signed** (`sha256: 418b325e...`) | `78,654,103` B (`75.01 MiB`) | `2026-12-15 15:09:29` |
| `android/app/build/outputs/apk/release/app-release-unsigned.apk` | `debuggable=false`, `jniDebuggable=false`, R8 + resource-shrunk, **unsigned** (`strongest_scheme: none`) | `12,499,600` B (`11.92 MiB`) | `2026-12-15 15:15:41` |
| `android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | Android instrumentation test APK (**stale prior build**, before 12-15 P0/widget edits) | `1,491,650` B (`1.42 MiB`) | `2026-12-14 23:31:01` |
| `android/app/build/outputs/bundle/debug/app-debug.aab` | Debug App Bundle (**stale 12-11 build**) | `19,645,407` B (`18.74 MiB`) | `2026-12-11 15:20:01` |
| `android/app/build/outputs/bundle/release/app-release.aab` | Unsigned R8 release App Bundle (**stale 12-11 build**, needs `bundleRelease` refresh + upload key) | `7,657,488` B (`7.30 MiB`) | `2026-12-11 15:24:04` |

*(Environments: Development local host with JDK `21.0.13.1+2` + Android SDK 36; physical test device `motorola edge 50 fusion` [`ZA222V2ZQX`, Android 16 / SDK 36, IG `458.0.0.58.163`]; production Supabase project & Google Play upload keystore not configured in repo.)*
