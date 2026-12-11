# WrappiZ

### Your scroll has a story.

**WrappiZ** is a privacy-focused Android application that automatically tracks Instagram Reels activity and transforms scrolling habits into personalised statistics, content insights and beautiful Wrapped experiences.

Discover how many Reels you scroll through, understand your content interests, explore your Scroll DNA and revisit your digital habits through Daily, Weekly, Monthly, Annual and All-Time Wrapped recaps.

No Instagram login. No account linking. No screen recording.

---

## Features

### Intelligent Reel Tracking

- Automatic Instagram Reels appearance tracking.
- Combined tracking across Instagram accounts used on the device.
- Daily, weekly, monthly and all-time statistics.
- Estimated scrolling duration.
- Session history.
- Peak scrolling hours.
- Activity comparisons.
- Automatic tracking activation during Instagram Reels usage.
- Efficient standby behaviour outside Instagram.
- Manual Pause, Resume and Stop Tracking controls.
- Sponsored advertisement filtering and comment-section false-positive prevention under active refinement.

### Scroll DNA

Discover the patterns behind your scrolling habits through metadata-based content classification.

Supported content categories include:

- Comedy and Memes
- Fashion and Lifestyle
- Fitness and Sports
- Cricket and Football
- Gaming
- Technology and Artificial Intelligence
- Programming and Education
- Business and Finance
- Travel and Food
- Music and Dance
- Movies and Entertainment
- Motivation
- Animals
- Automotive
- Photography
- News
- Other and Unknown

The classification architecture uses available Reel metadata, multilingual text normalisation, weighted classification and confidence-based categorisation.

Classification does not directly analyse Instagram video frames or audio.

### Personalised Wrapped

Turn everyday scrolling into meaningful visual stories.

- Daily recap
- Weekly recap
- Monthly Wrapped
- Annual Wrapped
- All-Time Wrapped
- Content category distribution
- Most observed creators, where metadata is available
- Most active day
- Peak scrolling hour
- Session statistics
- Content diversity
- Personalised Scroll DNA

Wrapped stories use available recorded statistics rather than fabricated personal insights.

### Animated Sharing Studio

Theme-aware sharing experiences designed for Instagram Stories, Reels, WhatsApp and other supported platforms.

The sharing system supports or is being extended to support:

- Static PNG cards.
- Animated MP4 sharing cards.
- Complete Wrapped story sequences.
- Independent export themes.
- Animated numerical counters.
- Category illustrations.
- Theme-specific motion graphics.
- Customisable card layouts.
- Live export previews.
- Local video rendering.
- Optional licensed or original soundtracks.

Standard export formats:

| Format | Resolution / Ratio |
|---|---|
| Portrait PNG | 4:5 |
| Story PNG | 9:16 |
| Animated MP4 | 9:16 |
| Data export | JSON |

Additional square and portrait video export configurations are planned as part of Sharing Studio development.

### Scroll Island

An optional floating Reel counter that appears during supported Instagram Reels activity.

- Current Reel count.
- Automatic appearance and dismissal.
- Theme-aware styling.
- Customisable positioning.
- Independent appearance preferences.
- Lightweight accessibility overlay.
- Automatic standby outside supported Instagram screens.

Scroll Island uses Android's accessibility overlay infrastructure rather than screen recording.

### Home Screen Widget Studio

Customisable Android home-screen widgets designed to display useful scrolling insights without opening WrappiZ.

Widget designs include:

| Widget | Preferred size |
|---|---|
| Minimal Reel Counter | 2×1 |
| Daily Reel Counter | 2×2 |
| Estimated Scroll Time | 2×2 |
| Top Content Category | 2×2 |
| Daily Overview | 4×1 |
| Weekly Activity | 4×2 |
| Monthly Wrapped | 4×2 |
| Scroll DNA | 2×2 / 4×2 |

Widget Studio development includes:

- Independent widget configurations.
- Theme selection.
- Original statistic-related illustrations.
- Adaptive widget typography.
- Responsive layouts.
- Compact home-screen designs.
- Optional illustration visibility.
- Privacy mode.
- Efficient event-driven updates.
- Launcher resizing support.
- Offline statistics.

Widget dimensions depend on Android launcher capabilities. Compact layouts and text-overflow corrections remain part of ongoing validation.

---

## Cinematic Introduction

### Falling Into the Scroll

WrappiZ's new first-launch experience is designed as an interactive cinematic journey rather than a conventional onboarding slideshow.

The story follows an original stylised human character who opens Instagram for five minutes and unexpectedly falls into a digital rabbit hole.

The animated journey introduces:

1. **Just five minutes** — A relatable nighttime scrolling scene.
2. **Falling into the scroll** — A cinematic overhead free-fall through floating Reel cards.
3. **Behind every scroll** — Short-video cards transform into organised data.
4. **Scroll DNA** — Content categories and statistical patterns emerge.
5. **All wrapped up** — Statistics assemble into personalised Wrapped cards.
6. **Welcome to WrappiZ** — A cinematic sunset and brand reveal.

### Animation Production

The cinematic introduction is being developed using:

- Blender.
- Python-based animation scripting.
- Rigged 3D character animation.
- Original 3D environments.
- GPU-assisted rendering.
- Cinematic camera paths.
- Particle effects.
- Animated typography.
- FFmpeg video processing.

The approved falling posture uses an overhead camera looking down at the character's back while the character falls face-down through the digital tunnel.

### Interactive Android Integration

The intended architecture combines pre-rendered cinematic segments with native Android interactions.

- Tappable animated objects.
- Swipe-triggered transitions.
- Interactive category previews.
- Animated Wrapped reveals.
- Native Jetpack Compose controls.
- Offline Media3 playback.
- Automatic progression.
- Skip introduction.
- Direct sign-in.
- Reduced-motion fallback.
- Replay introduction.

Blender project files, raw rendered frames and production scripts remain separate from distributed Android assets.

Only necessary compressed media and fallback resources are intended to be included in release builds.

The cinematic experience is currently under development and requires visual approval, rendering benchmarks and physical-device validation.

---

## Design System

### Sunset Social

WrappiZ's official default visual identity uses warm editorial colours, expressive typography, rounded layouts and original illustrations.

**Typography:** Bricolage Grotesque

| Design token | Colour |
|---|---|
| Background | #FFF8F3 |
| Peach | #FFDCC8 |
| Coral | #E96649 |
| Cocoa | #30201D |
| Secondary text | #7D5F53 |
| Soft orange | #FFBA94 |
| Warm yellow | #F8EBCB |

Sunset Social remains the default light appearance unless the user explicitly selects another theme.

### Fourteen Free Themes

| Theme | Visual identity |
|---|---|
| Sunset Social | Warm editorial |
| Electric Lime | High-contrast neon |
| Retro Editorial | Vintage magazine |
| Neo-Brutalism | Bold graphic layouts |
| Monolith Matrix | Industrial dot-matrix |
| Soft Minimalism | Refined and understated |
| Y2K Digital Pop | Retro-futuristic |
| Swiss Typography | Structured editorial grids |
| Aurora Glass | Atmospheric gradients |
| Pixel Arcade | Retro digital graphics |
| Liquid Chrome | Metallic futuristic |
| Japanese Zen | Calm organic minimalism |
| Urban Streetwear | Bold urban typography |
| Fluid Gradient | Flowing organic shapes |

All fourteen themes are free.

The existing theme architecture includes:

- Independent appearance preferences.
- Theme-specific typography.
- Local font rendering.
- Theme-aware charts.
- Theme-aware Scroll Island.
- Theme-aware Wrapped exports.
- Web theme persistence.

Theme-specific widget illustrations and animated sharing profiles are part of ongoing development.

### Branding

WrappiZ's updated logo direction uses a folded W-shaped ribbon combining:

- Short-video activity.
- Statistical insights.
- Personalised Wrapped experiences.

The logo is intended to unify Android launcher branding, Instagram presence, website assets and Google Play promotional materials.

Final asset integration remains subject to implementation verification.

---

## Privacy First

WrappiZ is designed around strict, metadata-only tracking.

### What WrappiZ Uses

- Legitimately exposed Instagram accessibility metadata.
- Reel appearance transitions.
- Supported content descriptions.
- Available captions and hashtags.
- Available creator and audio labels.
- Session timestamps.
- Locally calculated statistics.

Tracking is restricted to the supported Instagram package:

`com.instagram.android`

### What WrappiZ Does Not Collect

- Screen recordings.
- Screenshots.
- Instagram video frames.
- Microphone recordings.
- Captured Instagram audio.
- Instagram passwords.
- Instagram login credentials.
- Session cookies.
- Direct messages.
- Unrelated application content.

WrappiZ does not use:

- MediaProjection.
- AudioPlaybackCapture.
- Unofficial Instagram APIs.
- Automated Instagram interactions.
- Automatic advertisement skipping.
- Instagram account linking.
- Payment application security bypasses.

Optional Google authentication is intended for supported WrappiZ account and cloud-backup functionality, not Instagram authentication.

Accessibility access requires explicit user consent.

Users can pause or stop tracking and explore supported application functionality without immediately activating tracking.

---

## Tracking Architecture

WrappiZ uses an Instagram-specific tracking engine built around Android AccessibilityService.

```text
Instagram Accessibility Events
              |
              v
      Screen Identification
              |
              v
   Reel Transition Detection
              |
              v
   Appearance Confirmation
              |
              v
   Organic / Sponsored Detection
              |
              v
     Metadata Classification
              |
              v
       Room Database
              |
              +----> Home Dashboard
              +----> Scroll Island
              +----> Insights
              +----> Wrapped Analytics
              +----> Home Screen Widgets
              +----> Optional Cloud Sync
```

The architecture is designed to separate confirmed Reel appearances from unrelated Instagram UI interactions.

### Counting Behaviour

The intended counting rules are:

| Interaction | Organic Reel increment |
|---|---:|
| Confirmed organic Reel | +1 |
| Genuine next organic Reel | +1 |
| Sponsored advertisement | +0 |
| Opening comments | +0 |
| Scrolling comments | +0 |
| Closing comments | +0 |
| Opening share sheet | +0 |
| Expanding caption | +0 |
| Partial or cancelled swipe | +0 |
| Stationary playback | +0 |

Comment interruption handling, advertisement detection and real-world counting accuracy require ongoing regression and physical-device validation.

### Tracking Lifecycle

| State | Behaviour |
|---|---|
| RUNNING | Reel tracking pipeline processes eligible Instagram activity |
| STANDBY | Tracking engine remains dormant outside supported activity |
| PAUSED | Tracking temporarily suspended by the user |
| STOPPED | Tracking explicitly stopped |

Standby mode suspends unnecessary processing, timers and overlays.

Android accessibility permission may remain enabled while the internal tracking engine is dormant.

WrappiZ does not silently re-enable a disabled accessibility service.

---

## Application Architecture

```text
Reelwrapp/
├── android/
│   └── app/
│       └── src/
│           └── main/
│               ├── java/
│               ├── res/
│               └── AndroidManifest.xml
│
├── backend/
│   └── Node.js + TypeScript API
│
├── web/
│   └── Next.js Web Portal
│
├── docs/
│   └── Engineering and Compliance Documentation
│
└── animation/
    └── Proposed Cinematic Production Workspace
```

The animation directory structure is illustrative and should be aligned with the actual production workspace.

---

## Technology Stack

### Android

- Kotlin
- Jetpack Compose
- Material 3
- Hilt Dependency Injection
- Room Database v4
- WorkManager
- DataStore
- Android AccessibilityService
- TYPE_ACCESSIBILITY_OVERLAY
- SHA-256 metadata fingerprinting
- On-device multilingual NLP
- Supabase Auth
- Google Sign-In
- Native PNG and H.264 MP4 export infrastructure
- Android AppWidget infrastructure for Widget Studio
- Android Media3 for cinematic introduction integration

Media3 integration and the complete Widget Studio implementation require final verification.

### Backend

- Node.js
- TypeScript
- Zod v4
- Supabase
- PostgreSQL
- Row Level Security
- Authentication
- Combined statistics endpoints
- Sync endpoints
- Export endpoints
- Appearance preferences
- Account deletion API

### Web

- Next.js 15
- React 19
- Tailwind CSS v4
- Recharts
- Self-hosted WOFF2 fonts
- Google-authenticated user sessions
- Interactive theme showcase
- User-isolated appearance persistence

### Animation and Creative Production

- Blender
- Python
- FFmpeg
- Procedural 3D modelling
- Character rigging
- GPU-assisted rendering
- Native Compose animation
- Original vector illustrations

### Fonts

- 49 bundled SIL Open Font License TTF assets.
- Bricolage Grotesque as the default application typeface.
- Noto Sans Devanagari fallback.
- Self-hosted WOFF2 assets for the web portal.

---

## Web Portal

The WrappiZ web portal includes the following supported routes:

| Route | Purpose |
|---|---|
| `/` | Product landing page |
| `/auth` | Authentication |
| `/dashboard` | User statistics |
| `/recaps` | Recap history |
| `/wrapped` | Wrapped experience |
| `/share/[id]` | Supported shared recaps |
| `/privacy` | Privacy policy |
| `/terms` | Terms of service |
| `/account/delete` | Account deletion |

The web portal follows the Sunset Social identity and supports user-isolated theme preferences.

---

## Account and Profile

The consumer-facing Profile experience is being redesigned around a clean, personalised account dashboard.

Planned sections include:

### Your Space

- User avatar or initials.
- Account information.
- Lifetime statistics.
- Cloud backup status.
- Current appearance.

### Creative Studio

- Appearance.
- Widget Studio.
- Sharing Studio.
- Scroll Island.

### Tracking and Privacy

- Tracking controls.
- Privacy and permissions.
- Backup and synchronisation.
- Data management.
- Account management.

### Support

- Replay cinematic introduction.
- Help and feedback.
- Report a problem.
- Privacy policy.
- Terms of service.
- Application version.

Production Profile screens must not expose Supabase URLs, internal endpoints, raw backend errors, privileged credentials or unnecessary developer configuration.

---

## Data Storage and Synchronisation

WrappiZ uses Room as its local statistics storage layer.

Optional Supabase-backed synchronisation supports eligible authenticated user data.

The backend uses PostgreSQL migrations and Row Level Security to enforce account isolation.

Current migration series:

`001–006`

Requirements:

- Preserve historical tracking records.
- Use non-destructive database migrations.
- Prevent duplicate synchronisation.
- Maintain account isolation.
- Protect privileged server credentials.
- Support offline functionality.
- Reconcile eligible statistical corrections.

Remote migrations `005–006` still require authorised deployment.

---

## Prerequisites

### Android Development

- JDK 21
- Android SDK
- Android platform tools
- Gradle Wrapper
- Android Studio or compatible development environment

### Backend and Web Development

- Node.js 22+
- npm
- Supabase project configuration

### Cinematic Production

- Blender
- FFmpeg
- Compatible GPU and graphics drivers recommended
- Sufficient storage for rendered frames

The cinematic production environment should be benchmarked separately from normal Android development.

---

## Build and Test

### Android

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug --no-daemon
```

Install the debug APK on a connected Android device:

```powershell
adb install -r android\app\build\outputs\apk\debug\app-debug.apk
```

Run connected instrumentation tests:

```powershell
cd android
.\gradlew.bat connectedDebugAndroidTest --no-daemon
```

Build the release Android App Bundle:

```powershell
cd android
.\gradlew.bat bundleRelease --no-daemon
```

Production distribution requires the appropriate upload signing configuration.

### Backend

```powershell
cd backend
npm ci
npm run build
npm test
```

### Web

```powershell
cd web
npm ci
npx tsc --noEmit
npm run build
```

---

## Testing and Quality Assurance

### Last Verified Test Baseline

| Component | Recorded result |
|---|---|
| Android unit tests | 26/26 passed |
| Android test suites | 10 |
| Android lint errors | 0 |
| Android lint warnings | 45 |
| Release font assets | 49/49 verified |
| Physical-device instrumentation | 3/3 passed in prior test run |
| Backend tests | 11/11 passed |
| Backend audit vulnerabilities | 0 at recorded baseline |
| Web routes | 13/13 built |
| Web build-time advisories | 2 recorded |

Previously tested physical device:

**Motorola Edge 50 Fusion — Android 16**

These results represent the last documented verification baseline. They must not be interpreted as confirmation that all subsequently requested features have been implemented or passed regression testing.

### Additional Validation Required

- At least 100 manually verified Reel appearances.
- Advertisement detection precision and recall.
- Comment-section false-positive prevention.
- Duplicate appearance prevention.
- Delayed and recycled metadata handling.
- Multilingual classification accuracy.
- Widget resizing.
- Widget text overflow.
- All fourteen widget themes.
- Animated sharing export consistency.
- Cinematic introduction playback.
- Interactive animation transitions.
- First-launch persistence.
- Profile production cleanup.
- Release build regression testing.

---

## Accessibility Compatibility

WrappiZ's accessibility implementation has undergone initial artifact inspection and physical-device compatibility investigation.

The previous analysis used REA tooling and compared WrappiZ with the Play-installed BrainPal application.

### Recorded Observations

- IRCTC version 4.3.23 flagged the sideloaded WrappiZ debug build.
- BrainPal was not flagged by the same accessibility check during the recorded comparison.
- Google Pay, UTS and CRIS SwaRail did not show the same accessibility-specific block during the recorded checks.
- PhonePe and Paytm were unavailable for testing.

The exact cause of the different IRCTC treatment remains unconfirmed.

Installation provenance, signing configuration and application-specific security policies require further investigation through legitimate release testing.

WrappiZ does not bypass security checks or conceal its accessibility service.

---

## Production Security

Existing release-hardening measures include:

- Release debugging disabled.
- JNI debugging disabled.
- R8 minification.
- Resource shrinking.
- Debug-only diagnostic controls.
- Release log stripping.
- Local font asset verification.
- Restricted accessibility event scope.
- Server-side privileged credential handling.
- Supabase Row Level Security.

Production builds must not expose unnecessary technical configuration through the consumer interface.

---

## Project Status

### Verified Engineering Baseline

- Native Android application architecture.
- Local statistics storage.
- Accessibility-based tracking infrastructure.
- Automatic tracking lifecycle.
- Fourteen-theme registry.
- Bundled offline fonts.
- Existing Wrapped and export infrastructure.
- Backend API test baseline.
- Web build baseline.
- Initial release-hardening measures.
- Initial physical-device compatibility investigation.

### Active Development

- Comment-section counting corrections.
- Sponsored advertisement filtering.
- Intelligent multilingual content classification.
- Improved Reel identity continuity.
- Theme-specific animated sharing cards.
- Sharing Studio.
- Compact Widget Studio.
- Responsive widget typography and illustrations.
- Production Profile redesign.
- Removal of developer-facing backend configuration.
- New WrappiZ logo integration.
- Falling Into the Scroll cinematic introduction.
- Humanised rigged character.
- Overhead free-fall animation.
- Interactive cinematic transitions.
- First-launch Skip and direct sign-in experience.

### Release Blockers

- Upload keystore configuration.
- Signed release APK and AAB.
- Google Play internal testing.
- Google Play AccessibilityService declaration and approval.
- Play-distributed release compatibility testing against IRCTC.
- PhonePe and Paytm compatibility testing.
- Real-world Reel counting ground-truth audit.
- Remote Supabase migrations 005–006.
- Updated regression tests for newly developed functionality.
- Final cinematic asset and application-size optimisation.

---

## Documentation

### Engineering

- [Architecture](docs/ARCHITECTURE.md)
- [Project Status](docs/PROJECT_STATUS.md)
- [Test Report](docs/TEST_REPORT.md)
- [Release Readiness](docs/RELEASE_READINESS_REPORT.md)
- [Deployment](docs/DEPLOYMENT.md)
- [Development Handoff](docs/HANDOFF.md)

### Privacy and Security

- [Security Audit](docs/SECURITY_AUDIT.md)
- [Google Play Compliance](docs/PLAY_COMPLIANCE.md)
- [Accessibility Compatibility](docs/ACCESSIBILITY_COMPATIBILITY_REPORT.md)
- [Payment Application Compatibility](docs/PAYMENT_APP_COMPATIBILITY.md)
- [Alternative Tracking Feasibility](docs/ALTERNATIVE_TRACKING_FEASIBILITY.md)

### Technical Investigation

- [REA Analysis](docs/REA_ANALYSIS_REPORT.md)
- [BrainPal Comparison](docs/BRAINPAL_COMPARISON_REPORT.md)

### Design and Licensing

- [Theme Implementation](docs/THEME_IMPLEMENTATION_REPORT.md)
- [Font Licenses](docs/FONT_LICENSES.md)

Additional implementation reports for widgets, animated sharing, classification, cinematic onboarding and Profile redesign should be linked once the corresponding files exist and their contents have been verified.

---

## Independence and Disclaimer

WrappiZ is an independent application.

It is not affiliated with, endorsed by or sponsored by Instagram, Meta Platforms, Spotify or other referenced platforms.

Instagram is referenced solely to identify the supported application.

Reel counts represent detected appearances rather than guaranteed unique videos or completed video views.

Scrolling durations are estimates.

Content classification depends on available metadata and may be incomplete or inaccurate.

---

## WrappiZ

**Your Reels. Your habits. Your Wrapped.**

Every scroll tells a story.

Discover yours.
