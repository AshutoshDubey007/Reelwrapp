import test from "node:test";
import assert from "node:assert/strict";
import { AppearancePreferencesSchema, DEFAULT_THEME_ID, SUPPORTED_THEME_IDS, SyncPayloadSchema } from "../src/validation.js";
import { aggregateRecapFromRecords } from "../src/recapAggregator.js";
import { isValidUuid } from "../src/server.js";

test("SyncPayloadSchema accepts UNASSIGNED (nullable profileId) records and bounds sizes", () => {
  const valid = SyncPayloadSchema.safeParse({
    deviceKey: "550e8400-e29b-41d4-a716-446655440000",
    reels: [
      {
        profileId: null,
        dataQualityFlag: "LEGACY_HISTORICAL",
        contentFingerprint: "abc12345",
        appearanceCount: 2,
        totalVisibleDurationMs: 12000,
        firstSeenMs: 1700000000000,
        lastSeenMs: 1700000012000,
      },
    ],
    dailyStats: [
      {
        profileId: null,
        dataQualityFlag: "UNASSIGNED",
        dateIso: "2026-12-10",
        totalTransitions: 5,
        recognizedVideos: 3,
        repeatedAppearances: 1,
        totalDurationMs: 60000,
        trackingGapsCount: 0,
      },
    ],
  });
  assert.equal(valid.success, true);

  const badProfileId = SyncPayloadSchema.safeParse({
    deviceKey: "550e8400-e29b-41d4-a716-446655440000",
    dailyStats: [
      {
        profileId: "not-a-uuid",
        dateIso: "2026-12-10",
        totalTransitions: 1,
        recognizedVideos: 1,
        repeatedAppearances: 0,
        totalDurationMs: 1000,
        trackingGapsCount: 0,
      },
    ],
  });
  assert.equal(badProfileId.success, false);
});

test("isValidUuid rejects malformed IDs and SQL-like strings", () => {
  assert.equal(isValidUuid("550e8400-e29b-41d4-a716-446655440000"), true);
  assert.equal(isValidUuid("UNASSIGNED"), false);
  assert.equal(isValidUuid("'; DROP TABLE users; --"), false);
  assert.equal(isValidUuid(null), false);
});

test("SyncPayloadSchema rejects oversized profile arrays under Zod v4", () => {
  const tooManyProfiles = Array.from({ length: 51 }, (_, idx) => ({
    id: `550e8400-e29b-41d4-a716-${String(idx).padStart(12, "0")}`,
    username: `user_${idx}`,
    displayName: `User ${idx}`,
    createdAtMs: 1700000000000,
    updatedAtMs: 1700000000000,
  }));
  const res = SyncPayloadSchema.safeParse({
    deviceKey: "550e8400-e29b-41d4-a716-446655440000",
    profiles: tooManyProfiles,
  });
  assert.equal(res.success, false);
});

test("aggregateRecapFromRecords combines historical profile rows and unassigned rows cleanly", () => {
  const summary = aggregateRecapFromRecords(
    [
      {
        profileId: "11111111-1111-4111-8111-111111111111",
        dataQualityFlag: "VERIFIED_LIVE",
        contentFingerprint: "fp1",
        creatorUsername: "c1",
        isOriginalAudio: false,
        detectedLanguage: "ENGLISH",
        primaryGenre: "COMEDY",
        detectionConfidence: 0.9,
        matchClassification: "NEWLY_DETECTED",
        appearanceCount: 20,
        totalVisibleDurationMs: 120000,
        firstSeenMs: 1700000000000,
        lastSeenMs: 1700000120000,
      },
      {
        profileId: null,
        dataQualityFlag: "VERIFIED_LIVE",
        contentFingerprint: "fp2",
        creatorUsername: "c2",
        isOriginalAudio: true,
        detectedLanguage: "ENGLISH",
        primaryGenre: "MUSIC",
        detectionConfidence: 0.85,
        matchClassification: "NEWLY_DETECTED",
        appearanceCount: 30,
        totalVisibleDurationMs: 180000,
        firstSeenMs: 1700000200000,
        lastSeenMs: 1700000380000,
      },
    ],
    [
      {
        profileId: "11111111-1111-4111-8111-111111111111",
        dataQualityFlag: "VERIFIED_LIVE",
        dateIso: "2026-12-10",
        totalTransitions: 20,
        recognizedVideos: 15,
        repeatedAppearances: 5,
        totalDurationMs: 120000,
        trackingGapsCount: 0,
      },
      {
        profileId: null,
        dataQualityFlag: "VERIFIED_LIVE",
        dateIso: "2026-12-10",
        totalTransitions: 30,
        recognizedVideos: 25,
        repeatedAppearances: 2,
        totalDurationMs: 180000,
        trackingGapsCount: 0,
      },
    ]
  );
  assert.equal(summary.totalTransitions, 50);
  assert.equal(summary.totalDurationMinutes, 5);
  assert.equal(summary.uniqueMetadataRecords, 2);
});

test("AppearancePreferencesSchema validates 14-theme sync payloads, Sunset Social default, and safe unknown fallback", () => {
  assert.equal(SUPPORTED_THEME_IDS.length, 14);
  assert.equal(DEFAULT_THEME_ID, "SUNSET_SOCIAL");

  const valid = AppearancePreferencesSchema.safeParse({
    appThemeId: "SUNSET_SOCIAL",
    themeVariant: "SIGNATURE",
    decorativeAnimationsEnabled: true,
    scrollIslandInheritTheme: false,
    scrollIslandCustomThemeId: "NOTHING_OS",
    wrappedExportInheritTheme: false,
    wrappedExportThemeId: "SOFT_MINIMALISM",
    updatedAtMs: 1700000000000,
  });
  assert.equal(valid.success, true);
  if (valid.success) {
    assert.equal(valid.data.appThemeId, "SUNSET_SOCIAL");
    assert.equal(valid.data.wrappedExportThemeId, "SOFT_MINIMALISM");
  }

  const unknownFallback = AppearancePreferencesSchema.safeParse({
    appThemeId: "NON_EXISTENT_THEME",
  });
  assert.equal(unknownFallback.success, true);
  if (unknownFallback.success) {
    assert.equal(unknownFallback.data.appThemeId, "SUNSET_SOCIAL");
  }

  const invalidVariant = AppearancePreferencesSchema.safeParse({
    appThemeId: "SOFT_MINIMALISM",
    themeVariant: "INVALID_MODE",
  });
  assert.equal(invalidVariant.success, false);

  const syncWithAppearance = SyncPayloadSchema.safeParse({
    deviceKey: "550e8400-e29b-41d4-a716-446655440000",
    appearance: {
      appThemeId: "SUNSET_SOCIAL",
      themeVariant: "SIGNATURE",
    },
  });
  assert.equal(syncWithAppearance.success, true);
});

test("aggregateRecapFromRecords excludes SPONSORED_AD records from organic counts, genres, and creators", () => {
  const summary = aggregateRecapFromRecords(
    [
      {
        profileId: null,
        dataQualityFlag: "VERIFIED_LIVE",
        contentFingerprint: "org-1",
        creatorUsername: "coach_max",
        isOriginalAudio: false,
        detectedLanguage: "EN",
        primaryGenre: "FITNESS",
        detectionConfidence: 0.9,
        matchClassification: "NEWLY_DETECTED",
        contentType: "ORGANIC_REEL",
        appearanceCount: 5,
        totalVisibleDurationMs: 60000,
        firstSeenMs: 1700000000000,
        lastSeenMs: 1700000060000,
      },
      {
        profileId: null,
        dataQualityFlag: "VERIFIED_LIVE",
        contentFingerprint: "ad-1",
        creatorUsername: "ad_brand",
        isOriginalAudio: false,
        detectedLanguage: "EN",
        primaryGenre: "FASHION",
        detectionConfidence: 0.9,
        matchClassification: "UNIDENTIFIED",
        contentType: "SPONSORED_AD",
        appearanceCount: 3,
        totalVisibleDurationMs: 30000,
        firstSeenMs: 1700000100000,
        lastSeenMs: 1700000130000,
      },
    ],
    []
  );
  assert.equal(summary.totalTransitions, 5);
  assert.equal(summary.uniqueMetadataRecords, 1);
  assert.deepEqual(summary.topCreators.map((c) => c.name), ["coach_max"]);
  assert.deepEqual(summary.topGenres.map((g) => g.name), ["FITNESS"]);
});
