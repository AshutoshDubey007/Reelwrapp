import test from "node:test";
import assert from "node:assert/strict";
import { aggregateRecapFromRecords } from "../src/recapAggregator.js";
import { SyncPayloadSchema } from "../src/validation.js";

test("aggregateRecapFromRecords computes real rankings and coverage", () => {
  const payload = SyncPayloadSchema.parse({
    deviceKey: "pixel-8",
    reels: [
      {
        contentFingerprint: "fp-1",
        creatorUsername: "creator_one",
        audioLabel: "Track A",
        primaryGenre: "TECHNOLOGY",
        appearanceCount: 3,
        totalVisibleDurationMs: 120_000,
        firstSeenMs: 1700000000000,
        lastSeenMs: 1700000120000,
      },
      {
        contentFingerprint: "fp-2",
        creatorUsername: null,
        audioLabel: null,
        primaryGenre: "UNKNOWN",
        appearanceCount: 1,
        totalVisibleDurationMs: 60_000,
        firstSeenMs: 1700000200000,
        lastSeenMs: 1700000260000,
      },
    ],
    dailyStats: [
      {
        dateIso: "2026-12-03",
        totalTransitions: 4,
        recognizedVideos: 1,
        repeatedAppearances: 2,
        totalDurationMs: 180_000,
        trackingGapsCount: 0,
      },
    ],
  });

  const result = aggregateRecapFromRecords(payload.reels, payload.dailyStats);
  assert.equal(result.totalTransitions, 4);
  assert.equal(result.repeatedAppearances, 2);
  assert.equal(result.totalDurationMinutes, 3);
  assert.equal(result.topCreators[0]?.name, "creator_one");
  assert.equal(result.creatorCoveragePercent, 50);
  assert.equal(result.audioCoveragePercent, 50);
  assert.equal(result.genreCoveragePercent, 50);
});
