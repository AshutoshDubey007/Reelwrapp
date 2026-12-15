# WrappiZ — Reel Detection Accuracy & Interaction Matrix Report

**Date**: 2026-12-11  
**Modules**: `ReelsStateMachine.kt`, `SponsoredContentDetector.kt`, `MetadataExtractor.kt`, `TrackingCoordinator.kt`, `ScrollIslandController.kt`

---

## 1. End-to-End Event Pipeline Audited

```
AccessibilityEvent (com.instagram.android only)
 -> ReelsAccessibilityService (180ms 2048 debounce, own-pkg & outside-IG guard)
 -> TrackingCoordinator.signalChannel -> coordinatorMutex
 -> ReelsStateMachine.onSignal (Screen classification + Interruption state + Pending scroll check)
 -> SponsoredContentDetector.classify (ORGANIC_REEL / SPONSORED_AD / NON_REEL / UNKNOWN)
 -> Atomic Room update (DailyStatEntity / TrackingSessionEntity / RecognizedReelEntity)
 -> LiveTrackingStatus StateFlow -> ScrollIslandController (UI pill/bubble/expanded)
 -> Bounded Channel(16) async NLP -> WrappedAnalyticsEngine -> Insights / Wrapped / CloudSyncWorker
```

---

## 2. Complete P0 Automated Regression Matrix (Section 19 Verified)

All scenarios below were executed via deterministic event sequences against `ReelsStateMachine`, `SponsoredContentDetector`, `TrackingCoordinator`, Room `ReelWrappedDatabase`, and `WrappedAnalyticsEngine` in [P0ReelAccuracyAndAdMatrixTest.kt](file:///d:/Github/Reelwrapp/android/app/src/test/java/com/reelwrapped/app/P0ReelAccuracyAndAdMatrixTest.kt), [ReelsStateMachineTest.kt](file:///d:/Github/Reelwrapp/android/app/src/test/java/com/reelwrapped/app/ReelsStateMachineTest.kt), and [WrappizRegressionSuiteTest.kt](file:///d:/Github/Reelwrapp/android/app/src/test/java/com/reelwrapped/app/WrappizRegressionSuiteTest.kt):

| Test Sequence | Expected Organic | Observed Automated |
|---|---:|---:|
| Open first confirmed organic Reel | 1 | **1 (PASS)** |
| Open Reel -> Open comments | 1 | **1 (PASS)** |
| Open Reel -> Open comments -> Close comments | 1 | **1 (PASS)** |
| Open Reel -> Scroll 50 comments | 1 | **1 (PASS)** |
| Open Reel -> Open comments 10 times | 1 | **1 (PASS)** |
| Open Reel -> Expand replies -> Collapse replies -> Sort -> Close | 1 | **1 (PASS)** |
| Open Reel -> Type comment -> Close keyboard | 1 | **1 (PASS)** |
| Open Reel -> Comments -> Profile -> Return | 1 | **1 (PASS)** |
| Open Reel -> Comments -> Close comments -> Next Reel | 2 | **2 (PASS)** |
| Open Reel -> Share sheet -> Close share sheet | 1 | **1 (PASS)** |
| Open Reel -> Expand caption -> Scroll caption -> Collapse caption | 1 | **1 (PASS)** |
| Open Reel -> Like -> Save -> Pause -> Resume | 1 | **1 (PASS)** |
| Reel A -> Reel B -> Reel A (revisit counts as appearance) | 3 | **3 (PASS)** |
| Reel A -> Partial swipe -> Cancel | 1 | **1 (PASS)** |
| Reel A -> Stationary 60 seconds | 1 | **1 (PASS)** |
| Organic Reel -> Advertisement | 1 | **1 (PASS)** |
| Organic Reel -> Advertisement -> Organic Reel | 2 | **2 (PASS)** |
| Organic Reel -> Two advertisements -> Organic Reel | 2 | **2 (PASS)** |
| Advertisement -> Organic Reel | 1 | **1 (PASS)** |
| Stationary advertisement | 0 | **0 (PASS)** |
| Advertisement -> Open comments -> Close comments | 0 | **0 (PASS)** |
| Advertisement with delayed sponsored label | 0 | **0 (PASS)** *(reconciled 2 -> 1)* |
| Organic promotional Reel | 1 | **1 (PASS)** |
| Organic paid-partnership Reel | 1 | **1 (PASS)** |
| 20 confirmed organic Reel appearances | 20 | **20 (PASS)** |
| Home Feed posts (20x), DMs/Conversations (10x), Horizontal swipe | 0 | **0 (PASS)** |

---

## 3. Physical-Device Ground-Truth Protocol (Pending Hardware Connection)

`adb devices -l` reported zero connected Android devices at verification time (`2026-12-11`). Targets (`>= 99%` precision/recall, `0` comment false increments, `0` ads counted as organic) remain **verification targets**, not claimed live hardware measurements, until executed manually on physical hardware using the protocol in [HANDOFF.md](file:///d:/Github/Reelwrapp/docs/HANDOFF.md).
