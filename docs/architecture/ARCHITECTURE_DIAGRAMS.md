# System & Component Architecture Diagrams — WrappiZ

**Audit Date**: 2026-12-15 (`All diagrams verified directly against active codebase paths`)

---

## 1. End-to-End High-Level System & Trust Boundary Diagram

```mermaid
flowchart TB
    subgraph Device["Android Device (com.reelwrapped.app — Trust Boundary 1: Local Sandbox)"]
        IG["Instagram App (com.instagram.android)"]
        AS["ReelsAccessibilityService + ReelsEventThrottle"]
        SI["ScrollIslandController (TYPE_ACCESSIBILITY_OVERLAY)"]
        FCS["FloatingCounterService (SpecialUse FGS Notification)"]
        SM["ReelsStateMachine + SponsoredContentDetector"]
        ME["MetadataExtractor (Non-Comment Subtree) + MetadataFingerprintEngine"]
        ML["GenreClassifier v2.0-hybrid (5 Layers, TextNormalizer, SemanticTextClassifier)"]
        TC["TrackingCoordinator (@Singleton Mutex + Channels)"]
        DB[("Room SQLite v7 + DataStore + noBackupFilesDir")]
        UI["MainActivity + Compose (14 Themes, Intro, Wrapped, Widgets)"]
        CSW["CloudSyncWorker (WorkManager HTTPS)"]

        IG -- "Scoped AccessibilityEvents (No DMs/Audio/Screenshots)" --> AS
        AS -- "AccessibilitySignal" --> TC
        TC --> SM
        TC --> ME
        ME --> ML
        TC -- "Diffed Status" --> SI
        TC -- "Live Notification" --> FCS
        TC -- "withTransaction" --> DB
        DB --> UI
        DB --> CSW
        TC -- "StateFlow" --> UI
    end

    subgraph Cloud["Cloud Network Boundary (Opt-In Google Sign-In Only — TLS/HTTPS)"]
        GOOG["Google OAuth (Chrome Custom Tabs)"]
        SUPA["Supabase Auth (GoTrue) + PostgREST + RLS PostgreSQL"]
        API["Optional Node.js API (:4000 /api/v1/*)"]
        WEB["Next.js 15 Web Portal (13 Routes)"]

        UI <--> GOOG
        GOOG --> SUPA
        CSW -- "Bearer JWT + Stats/Reels/Appearance (No Captions/Hashtags)" --> API
        CSW -- "Direct PostgREST Upsert (Default when no backendUrl)" --> SUPA
        API -- "RLS Client" --> SUPA
        WEB <--> SUPA
        WEB -- "DELETE /api/v1/account" --> API
    end
```

---

## 2. Tracking Threading, Channels & Data Ownership Pipeline

```mermaid
flowchart LR
    AE["Accessibility Main Thread"] -->|"trySend (non-blocking)"| SC["Channel<AccessibilitySignal>(512, DROP_OLDEST)"]
    SC -->|"coordinatorMutex.withLock"| PS["processSignalSequentially()"]
    PS -->|"Transition Confirmed"| TX["Room withTransaction: AppearanceEntity + DailyStatEntity"]
    PS -->|"Settled Metadata trySend"| CC["Channel<ClassificationTask>(16, DROP_OLDEST)"]
    CC -->|"Dispatchers.Default"| CL["GenreClassifier -> Room updateClassification(expectedGenId)"]
    TX -->|"2s Debounce"| WR["WidgetRefreshCoordinator (10 Providers)"]
    TX -->|"Session Close / Sync"| WK["WorkManager -> CloudSyncWorker"]
```

---

## 3. Accessibility & Foreground / Background Lifecycles

```mermaid
stateDiagram-v2
    [*] --> STOPPED: Permission Off / Explicit disableSelf()
    STOPPED --> STANDBY: Enabled in Android Settings outside Reels
    STANDBY --> RUNNING: User opens IG Reels (REEL_ACTIVE)
    RUNNING --> REELS_INTERRUPTED: Comments / Share Sheet / Keyboard / Ad
    REELS_INTERRUPTED --> RUNNING: Overlay Closed (Context Restored, +0)
    RUNNING --> STANDBY: Exit IG / Feed / DMs (0ms Overlay Detach + Save)
    RUNNING --> PAUSED: User taps Pause (Pill / Notif / Profile)
    PAUSED --> STOPPED: User taps Stop Tracking -> disableSelf()
    RUNNING --> STOPPED: User taps Stop Tracking / Widget Turn Off -> disableSelf()
```
*(Notice: Both `STANDBY` and `PAUSED` remain enabled inside Android `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`; only `STOPPED` via `disableSelf()` clears OS detection by IRCTC/Appdome.)*
