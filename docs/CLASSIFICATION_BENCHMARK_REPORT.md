# Classification Benchmark & Ambiguity Audit Report — WrappiZ

**Last Updated**: 2026-12-14  
**Evaluator**: `ClassificationBenchmarkTest` (`704` held-out EN/HI/Hinglish examples across `27` categories) + `GenreClassifierTest` + `TrackingIntegrityAndClassificationTest` (`ambiguity traps`).

---

## 1. Fixes Implemented in `GenreClassifier` & `TextNormalizer`

1. **Background Audio Guard (`MUSIC` FP Elimination)**: Exempted `GenreCategory.MUSIC` from scoring on `audioTitle`/`audioArtist` ticker metadata (`scoreKeywords` & `semanticInputText`), so trending background music on Comedy/Travel/Fitness/Dance Reels never classifies as `MUSIC`.
2. **Creator Handle Corroboration (`0.42×`)**: Normalized `creatorUsername` tokens (`chef_aarav`, `code_with_dev`) assist strong domain terms cleanly without triggering false positives on weak single words.
3. **Negative Context Guards for Ambiguity Traps**:
   - **Flirting / Compliments vs `ANIMALS`**: Flirt/romantic cues (`flirt`, `crush`, `rizz`, `butterflies`, `catwalk`, `puppy eyes`, `like a fox`, `beast`) without literal pet/wildlife anchors dampen `ANIMALS` (`×0.15`).
   - **Gym Comedy vs `FITNESS`**: Humor/meme/skit cues (`funny`, `comedy`, `emoji_laugh`, `prank`) without structured workout terms dampen `FITNESS` (`×0.35`).
   - **AI Comedy / Parody vs `ARTIFICIAL_INTELLIGENCE`**: Humor/comedy cues paired with casual `"ai"` mention without technical ML/engineering cues (`llm`, `neural`, `pytorch`, `rag`, etc.) dampen `ARTIFICIAL_INTELLIGENCE` (`×0.25`).
4. **Expanded EN/HI/Hinglish Domain Vocabulary**: Added clean phrases (`tiffin`, `nashta`, `ladakh`, `rishikesh`, `udaipur`, `gymlife`, `legday`, `grwm`, `fitcheck`, `codewithme`, `indexfund`) while preserving strict `UNKNOWN` on generic viral hashtags (`#viral`, `#trending`, `#fyp`, `#explore`, `#reels`).

---

## 2. Measured Benchmark Results (`ClassificationBenchmarkTest`, Executed 2026-12-14)

| Configuration | Examples | Exact Acc | Acceptable Acc | Macro P | Macro R | Macro F1 | UNKNOWN Spec (`FP`) | Coverage | Latency |
|---|---|---|---|---|---|---|---|---|---|
| **Layer A+B (Weighted Keyword)** | 704 | `94.60%` | `95.88%` | `0.9829` | `0.9580` | `0.9683` | `100.0%` (`0`) | `88.21%` | `0.83 ms/Reel` |
| **Layer C (Semantic N-Gram)** | 704 | `50.14%` | `50.71%` | `0.9651` | `0.4902` | `0.6132` | `100.0%` (`0`) | `42.76%` | `0.11 ms/Reel` |
| **Full Hybrid v2.0** | 704 | **`96.45%`** | **`97.16%`** | **`0.9844`** | **`0.9713`** | **`0.9768`** | **`100.0%` (`0`)** | **`89.77%`** | **`1.19 ms/Reel`** |

- **Selected Per-Category Scores (`HYBRID_V2_FULL`)**: `COMEDY` `P=1.000 R=1.000 F1=1.000`; `FITNESS` `P=1.000 R=0.971 F1=0.985`; `CRICKET` `P=1.000 R=0.962 F1=0.980`; `PROGRAMMING` `P=1.000 R=1.000 F1=1.000`; `ARTIFICIAL_INTELLIGENCE` `P=1.000 R=1.000 F1=1.000`; `FINANCE` `P=1.000 R=1.000 F1=1.000`; `FOOD` `P=1.000 R=0.939 F1=0.969`; `FASHION` `P=1.000 R=0.852 F1=0.920`; `ANIMALS` `P=1.000 R=0.957 F1=0.978`; `UNKNOWN` `TP=56 FP=16 FN=0 P=0.778 R=1.000 F1=0.875`.
- **Precision Priority**: 16 ambiguous items stayed conservatively in `UNKNOWN` rather than forcing risky guesses (`0` generic-tag false positives into any topic category).
- **Ambiguity Trap Suite (`TrackingIntegrityAndClassificationTest`)**: All 4 required prompt ambiguity traps + background audio guard **PASSED (`5/5`)**.

---

## 3. Remaining Gap (Live Instagram Metadata Coverage)

Synthetic/held-out text benchmarks achieve `97.16%` accuracy when captions exist, whereas real-world Instagram Reels frequently omit exposed caption text (`62.7%` Unknown in Dec 12–14 export). Real-device live field precision/coverage measurement after `MIGRATION_6_7` & metadata isolation fixes remains **pending ADB connection**.
