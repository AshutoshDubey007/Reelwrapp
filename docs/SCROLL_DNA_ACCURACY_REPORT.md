# Scroll DNA & Personality Honesty Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Minimum sample & coverage thresholds, explicit `"Your Scroll DNA is still taking shape."` fallback, honest `UNKNOWN` exclusion, and category duration attribution (`WrappedAnalyticsEngine`, `InsightsScreen`).

---

## 1. Root Cause Fixed

Previously in `WrappedAnalyticsEngine.kt`:
- `derivePersonality()` returned `"Steady Scroller"` after `5` transitions and `eraTitle` unlocked whenever `classifiedAppearances >= 5` even if total watched Reels were `100` (`5%` classification coverage!).
- Users with mostly sparse/unknown Reels (`344/549` unknown = `62.7%`) still received confident-sounding archetype/era labels despite inadequate topic evidence.

---

## 2. Implemented Scroll DNA Rules (`WrappedAnalyticsEngine.kt` & `InsightsScreen.kt`)

1. **Strict Multi-Condition Confidence Thresholds**:
   - **Minimum Sample Size**: `totalTransitions >= 8` AND `classifiedAppearances >= 5`.
   - **Minimum Classification Coverage**: `classificationCoveragePercent >= 35` (`classifiedAppearances / allAppearancesDenom >= 35%`).
   - **Era Evidence**: `topGenreAppearances >= 4` on top of the sample + coverage gates.
2. **Calibrating Fallback**: Whenever sample size OR coverage fails these gates, `reelPersonality` returns **`"Your Scroll DNA is still taking shape."`**, `eraTitle = null`, and `sparseMetadataNotice` explains the actual observed coverage percentage cleanly.
3. **Explicit Dual Denominators + Duration Distribution**:
   - Tracks `totalTransitions`, `classifiedAppearancesCount`, `unclassifiedAppearancesCount`, and `classificationCoveragePercent` (`coverage.genreCoveragePercent` calculated across confirmed appearances).
   - `CategoryShareStat` now calculates both `% of classified`, `% of all detected`, and **`estimatedDurationMs` / `durationPercent`** across classified categories, never reassigning `UNKNOWN` Reels to the top category.
4. **Insights UI Visibility (`InsightsScreen.kt`)**: Surfaces `"X% classification coverage"` and `"Scroll DNA: ..."` explicitly above category bars.

---

## 3. Verification

- Verified in `TrackingIntegrityAndClassificationTest`: `100` organic Reels with `15` classified (`15%` coverage) -> `reelPersonality == "Your Scroll DNA is still taking shape."`, `eraTitle == null`, `coverage.genreCoveragePercent == 15`.
- Verified in `WrappedAnalyticsEngineTest`: `8/8` classified Comedy (`100%` coverage) -> unlocks `"Your Comedy Era"`, while `1/10` (`10%` coverage) preserves `eraTitle == null` and distinct `100% of classified` vs `10% of all detected`.
