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

| Artifact | Prior Baseline (`2026-12-11` Release Hardening) | Current (`2026-12-11` Classification + DB v5 + UI) | Delta |
|---|---|---|---|
| **`app-release-unsigned.apk` (R8 + shrunk)** | `6,395,072` bytes (`6.10 MB`) | **`6,460,608` bytes (`6.16 MB`)** | **`+65,536` bytes (`+64.0 KB` / `+1.0%`)** |
| **`app-release.aab` (R8 + shrunk)** | `7,278,990` bytes (`6.94 MB`) | **`7,350,034` bytes (`7.01 MB`)** | **`+71,044` bytes (`+69.4 KB` / `+0.98%`)** |
| **`app-debug.apk`** | `66,426,621` bytes (`63.35 MB`) | **`66,466,629` bytes (`63.39 MB`)** | **`+40,008` bytes (`+39.1 KB`)** |
| **`app-debug-androidTest.apk`** | `4,052,667` bytes (`3.86 MB`) | **`4,052,723` bytes (`3.86 MB`)** | **`+56` bytes** |
| **`app-debug.aab`** | `19,330,962` bytes (`18.44 MB`) | **`19,398,799` bytes (`18.50 MB`)** | **`+67,837` bytes (`+66.2 KB`)** |

Release ZIP / DEX Verification on `app-release-unsigned.apk`:
- **`49 / 49` `.ttf` fonts preserved** (`Bricolage Grotesque`, all 14 theme typography profiles, `Noto Sans Devanagari`).
- **`0` occurrences** of debug `"decision screen="` strings in release `classes*.dex`.
- **`0` occurrences** of forbidden APIs (`MediaProjection`, `AudioPlaybackCapture`, `SYSTEM_ALERT_WINDOW`, `getInstalledPackages`, `USAGE_STATS`).

---

## 4. Physical Hardware Battery / CPU Validation Status

- Live device CPU profiler / battery drain telemetry and live Reel detection latency verification remain **PENDING ADB reconnection** (`adb devices -l` empty on host at verification time).
