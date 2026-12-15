# Metadata Isolation & Contamination Prevention Report — WrappiZ

**Last Updated**: 2026-12-14  
**Scope**: Per-appearance generation isolation (`transitionGenerationId`), `ViewPager2` offscreen residue stripping, missing-metadata honesty, and async classifier race prevention.

---

## 1. Root Causes of Metadata Contamination

1. **`ViewPager2` Pre-Settle Transition Snapshot**: On `TYPE_VIEW_SCROLLED`, Instagram's `rootInActiveWindow` frequently still held the outgoing Reel's offscreen `ViewHolder` text/IDs. Only `creatorUsername` within `<450ms` had a partial check; captions, hashtags, and audio leaked straight into the next Reel.
2. **Sticky First-Write Merge (`mergeMetadata(a, b)`)**: Used `a.caption ?: b.caption` and `(a.hashtags + b.hashtags).distinct()`. Once `Reel A`'s caption/audio entered `a`, later settled nodes from `Reel B` could never replace `a.caption`/`a.audioTitle`, and `Reel B`'s hashtags became a union of Reel A + Reel B.
3. **Unchecked Async Classification Updates**: `ClassificationTask` wrote to `recognized_reels` by row ID without validating `transitionGenerationId`.

---

## 2. Generation-Isolated Metadata Lifecycle

1. **Outgoing Finalization & Outgoing Poison Snapshot**: On any new confirmed transition (`isNewReelTransition`), `TrackingCoordinator` finalizes the outgoing generation (`finalizePendingReel`), snapshots its metadata into `PoisonSignature(generationId, transitionElapsedMs, creator, caption, audioTitle, hashtags)`, clears `pendingMetadata = ReelMetadataSnapshot()`, allocates a fresh `activeTransitionGenerationId` and `appearanceUuid`, and resets active duration intervals.
2. **Stale Residue Stripping (`sanitizeIncomingMetadataForGeneration`)**: Strips carried-over `creator`, `caption`, `audioTitle`, or exact `hashtags` matching `PoisonSignature` inside the settle window unless distinct settled signals confirm an authentic repeat (`A -> B -> A`). Stripped events increment `staleMetadataStrippedCount`.
3. **Settled-Wins Intra-Generation Merge (`mergeGenerationMetadata`)**: Within one generation, newly settled metadata replaces empty/pre-settle stub values and swaps hashtag sets cleanly rather than concatenating pre-settle residue.
4. **Generation-Locked Async Classifier (`RecognizedReelDao.updateClassification`)**: `ClassificationTask` carries `expectedGenerationId`, and the SQL `UPDATE` enforces `userCorrected = 0 AND (transitionGenerationId = 0 OR transitionGenerationId = :expectedGenerationId)`.
5. **Missing Metadata Policy**: Reels with zero/missing caption/creator/audio remain `UNKNOWN` (`metadataCompleteness = EMPTY`/`MINIMAL`) — never inherited from an earlier Reel.

---

## 3. Verification

- **Executed Test (`TrackingIntegrityAndClassificationTest`)**: Simulated `Reel A (Food)` -> transition frame `T=0` carrying `Reel A` offscreen ViewHolder -> delayed settled `Reel B (Kotlin Programming)` -> `Reel C` with completely missing metadata. Verified `Reel B` stored `PROGRAMMING`, zero `#food`/`butter chicken` contamination, `staleMetadataStrippedCount >= 1`, and `Reel C` remained empty & `UNKNOWN`.
- **Pending Hardware**: Physical Instagram live scroll trace (`adb devices -l` empty).
