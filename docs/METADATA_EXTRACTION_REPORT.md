# WrappiZ — Passive Accessibility Metadata Extraction Report

**Date**: 2026-12-11  
**Modules Audited & Updated**: `MetadataExtractor.kt`, `SponsoredContentDetector.kt`, `ReelsStateMachine.kt`, `TrackingCoordinator.kt`, `RecognizedReelDao`, `RecognizedReelEntity`  
**Constraint Compliance**: Strictly passive accessibility node inspection on `com.instagram.android`. Zero auto-clicking (`See more`, comments, or profiles), zero comment-content storage, zero DM extraction, zero screenshot/MediaProjection usage, zero audio capture, and zero metadata blocking in the Reel counting path.

---

## 1. Legitimately Exposed Metadata Inventory

When Instagram renders a Reel inside `clips_viewer_view_pager` (`com.instagram.android`), `MetadataExtractor.extract(snapshot)` inspects exposed `AccessibilityNodeInfo` text and `contentDescription` nodes to extract when present:
1. **Creator Username** (`clips_author_username` / `@username` patterns, Unicode NBSP trimmed, `reel by @handle` fallback, strictly separated from caption author tags).
2. **Caption Snippet** (`clips_caption_component` or heuristic visible text node, stripped of trailing UI controls such as `... more` / `… See more`, and never sourced from audio or comment nodes).
3. **Hashtags**:
   - `rawHashtags`: preserves original CamelCase (`#FitnessMotivation`) for downstream compound splitting in `TextNormalizer`.
   - `hashtags`: normalised lowercase tags preserving Unicode combining marks (`\p{L}\p{M}\p{N}_`, fixing Hindi `#फिटनेस` truncation).
4. **Audio Title, Artist & Original Audio Flag**:
   - Parsed from `audio` resource IDs or `Artist · Title` middle-dot separators.
   - Guarded against UI timestamp/button noise (e.g., `0:14 · Follow`, `2d`, `14s`) via `timeTokenRegex` and `"follow"` exclusion.
5. **Accessible Content Descriptions** (capped to `<= 8` descriptive labels).
6. **Exposed Official Reel URL / Shortcode** (only when an explicit `instagram.com/reel/<id>` link appears in accessibility text; clearly distinguished from `PROBABLE_METADATA_MATCH` fingerprints).
7. **Detected Language (`EN`, `HI`, `HINGLISH`, `HI_EN_MIXED`, `UNKNOWN`)**:
   - Devanagari detection (`[\u0900-\u097F]`), combining-mark-safe Unicode tokenization (`[^\p{L}\p{M}\p{N}]+`), and expanded Hinglish vocabulary (`aaj`, `subah`, `bhai`, `yaar`, `banaya`, `padhai`, `mast`, etc.).
8. **Metadata Coverage Score (`0f..1f`)**: Weighted completeness computed from exposed creator, caption, hashtags, audio, and official ID fields (`computeCoverage`).

---

## 2. Hardening Applied in This Phase

| Edge Case / Hazard | Previous Risk | Implemented Fix |
|---|---|---|
| **Hindi / Devanagari combining marks (`matras`, `virama`)** | Regex `[^\p{L}\p{N}]+` chopped `वर्कआउट` and `#फिटनेस` at vowel marks (`\p{M}` omitted) | Updated `hashtagRegex` & `detectLanguage` in `MetadataExtractor.kt` + tokenizer in `TextNormalizer.kt` to `[\p{L}\p{M}\p{N}]` |
| **Truncated caption expansion hints** | Trailing `... more`, `…`, `See more` leaked into tokens & fingerprints | Added `trailingMoreRegex` cleanup in `MetadataExtractor.kt` |
| **False audio labels (`0:14 · Follow`)** | Timer/button text occasionally matched `·` splitter heuristics | Added `timeTokenRegex` and explicit `follow` rejection inside audio parser |
| **Fallback caption bleeding into audio/comments** | Generic text heuristic could accidentally scan comment/audio resource nodes | Excluded nodes with `id.contains("audio")` or `id.contains("comment")` from fallback caption selection |
| **Delayed metadata enrichment overwriting manual edits** | Delayed `WINDOW_CONTENT_CHANGED` metadata updates could overwrite user category corrections | `RecognizedReelDao` and `TrackingCoordinator` protect `userCorrected == true` rows (`USER_CORRECTED`), while merging `rawHashtags` and recomputing `metadataCoverage` cleanly |
| **Comment subtree content leakage** | Overlapping comment sheet rows or usernames could be scraped into `caption`/`creator` | Added `flattenNonCommentVisibleNodes()` subtree exclusion in `MetadataExtractor.kt` + strictly gated `MetadataExtractor.extract()` on `INSTAGRAM_REELS && REEL_ACTIVE` |
| **Sponsored CTA button text polluting descriptions** | CTA button labels (`"Shop now"`, `"Install now"`) appeared in fallback descriptions | Added `ctaNoiseLabels` filtering in `MetadataExtractor.kt` while keeping `SponsoredContentDetector` separate |
| **Counting latency under delayed/missing metadata** | Waiting for captions/NLP would delay transition confirmation | Counting stays synchronous inside `ReelsStateMachine` + `TrackingCoordinator` Room commit; classification runs asynchronously on a bounded queue (`capacity = 16`, `DROP_OLDEST`) |

---

## 3. Room Schema Migrations (`v4 -> v5 -> v6`)

- **`MIGRATION_4_5`**: `metadataCoverage`, `classifierVersion`, `classificationSource`, `userCorrected` (`LEGACY_HISTORICAL` default for existing rows).
- **`MIGRATION_5_6`**: Non-destructive columns for ad isolation & uncertainty (`contentType`, `adEvidenceCsv`, `isAdUncertain` on `recognized_reels`; `contentType` on `reel_appearances`; `sponsoredCount`, `sponsoredDurationMs`, `unclassifiedDurationMs` on `daily_stats`), preserving 100% of historical counts cleanly.

---

## 4. Insights & Wrapped Presentation Honesty

- `WrappedAnalyticsEngine` computes `classifiedAppearancesCount`, `unclassifiedAppearancesCount`, and `topCategoriesBreakdown` with explicit dual denominators:
  - **`% of classified`**: Category share across appearances that actually exposed classifiable metadata.
  - **`% of all detected`**: Category share across all detected Reel transitions.
- `InsightsScreen` presents the exact observed summary (`"X Reel appearances detected. Y classified using available captions and hashtags. Z could not be classified."`) and includes an optional **Review / Correct Observed Categories** panel allowing **Change category**, **Mark as Unknown / Remove Category**, all stored purely locally (`userCorrected = true`).
- `WrappedScreen` unlocks `"Your <Category> Era"` and narrative personality tags only when reliable evidence exists (`>= 3` appearances in the top category and `>= 25%` coverage or `>= 5` classified appearances), and attaches `sparseMetadataNotice` instead of inventing unsupported insights.
