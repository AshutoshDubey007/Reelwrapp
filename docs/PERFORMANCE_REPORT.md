# WrappiZ — Classification Lifecycle & Artifact Performance Report

**Date**: 2026-12-11  
**Build Environment**: Microsoft OpenJDK `21.0.13.1+2`, Gradle `8.13`, AGP `8.9.1`, `compileSdk 36`, `targetSdk 36`, `minSdk 29`

---

## 1. Bounded Asynchronous Processing & Lifecycle Integration

`TrackingCoordinator.kt` decouples classification from transition counting using a bounded `Channel<ClassificationTask>(capacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)`:
- **Reel counting critical path**: Unchanged single-writer `signalChannel` + Room `withTransaction` (`ReelsStateMachine`). Missing captions, hashtags, or slow classification never delay or prevent a confirmed Reel appearance from counting.
- **`RUNNING` state** (Instagram Reels active in foreground): Launches `classificationWorkerJob` on `Dispatchers.Default` / IO boundary to classify metadata asynchronously, look up high-confidence local creator history (`>= 0.65` or `userCorrected = 1`), persist predictions to Room (`updateClassification`), and update `DebugDiagnosticsState` latency/drop metrics.
- **`STANDBY` state** (outside Instagram or non-Reels Instagram screens) and **`PAUSED` / `STOPPED` states**: Cancels `classificationWorkerJob`, drains pending unstarted queue tasks (`drainPendingClassificationTasks`), resets transient pending metadata, stops session tickers, and detaches Scroll Island so zero background NLP/extraction work continues outside Reels.
- **Rapid Scroll Backpressure**: Bounded capacity `16` with `DROP_OLDEST` guarantees memory remains bounded under extreme rapid scrolling instead of buffering an unbounded backlog of stale captions.

---

## 2. Measured Classification Latency & Throughput

Measured via `ClassificationBenchmarkTest` (`benchmark_hybrid_layers_and_mandatory_examples`) across all **704** multilingual test cases:

| Engine Stage | 704-Item Total Runtime | Per-Reel Mean Latency | Peak Extra Heap / Model Size |
|---|---|---|---|
| **V1 Baseline Classifier** | `307.58 ms` | `0.44 ms` | `0 KB` native binary |
| **Layer A+B (Normalizer + Lexicon)** | `507.52 ms` | `0.72 ms` | `0 KB` native binary |
| **Layer C (Pure-Kotlin Semantic Cosine-4gram)** | `98.22 ms` | `0.14 ms` | `0 KB` native binary |
| **Full 5-Layer Hybrid (`2.0-hybrid`)** | **`477.71 ms`** | **`0.68 ms`** | **`0 KB` native binary** |

Sub-millisecond (`0.68 ms/Reel`) execution off the Accessibility callback and main UI threads ensures zero UI jank and negligible CPU/battery impact compared to native neural inference runtimes (`15–90 ms/Reel`).

---

## 3. Artifact Size Impact (Before vs. After Phase Upgrade)

| Artifact | Prior Baseline (`2026-12-11` P0 Accuracy) | Current (`2026-12-11` Animated Share + 8 Widgets) | Delta |
|---|---|---|---|
| **`app-release-unsigned.apk` (R8 + shrunk)** | `6,493,376` bytes (`6.19 MB`) | **`6,668,828` bytes (`6.36 MB`)** | **`+175,452` bytes (`+171.3 KB` / `+2.7%`)** |
| **`app-release.aab` (R8 + shrunk)** | `7,372,344` bytes (`7.03 MB`) | **`7,657,488` bytes (`7.30 MB`)** | **`+285,144` bytes (`+278.5 KB` / `+3.9%`)** |
| **`app-debug.apk`** | `66,147,705` bytes (`63.08 MB`) | **`66,822,189` bytes (`63.73 MB`)** | **`+674,484` bytes (`+658.7 KB`)** |
| **`app-debug-androidTest.apk`** | `4,052,779` bytes (`3.87 MB`) | **`4,052,779` bytes (`3.87 MB`)** | **`0` bytes** |
| **`app-debug.aab`** | `19,430,119` bytes (`18.53 MB`) | **`19,645,407` bytes (`18.74 MB`)** | **`+215,288` bytes (`+210.2 KB`)** |

Release ZIP / DEX Verification on `app-release-unsigned.apk`:
- **`49 / 49` `.ttf` fonts preserved** (`Bricolage Grotesque`, all 14 theme typography profiles, `Noto Sans Devanagari`).
- **`0` occurrences** of debug `"decision screen="` strings in release `classes*.dex`.
- **`0` occurrences** of forbidden APIs (`MediaProjection`, `AudioPlaybackCapture`, `SYSTEM_ALERT_WINDOW`, `getInstalledPackages`, `USAGE_STATS`).
- Comment-sheet and sponsored-ad filtering execute deterministically on `ReelsStateMachine` / `SponsoredContentDetector` without blocking Scroll Island or the UI thread; comment scrolling stops metadata extraction (`REELS_INTERRUPTED`), and `STANDBY` cancels background NLP queues cleanly.
- **Widget Runtime & Illustration Cache Efficiency**: Native `AppWidgetProvider` + `RemoteViews` avoids Glance runtime overhead (`0` added Maven deps), caches rendered theme illustrations in `LruCache(28)`, bails immediately on `WidgetRefreshCoordinator.scheduleRefresh` when zero widgets are pinned, and coalesces live tracking updates behind a `2,000 ms` debounce window (zero 1-second background polling loops).

---

## 4. Physical Hardware Battery / CPU Validation Status

- Live device CPU profiler / battery drain telemetry and live Reel detection latency verification remain **PENDING ADB reconnection** (`adb devices -l` empty on host at verification time).
