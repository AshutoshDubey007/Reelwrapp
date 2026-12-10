import { z } from "zod";

export const InstagramProfileSyncSchema = z.object({
  id: z.string().uuid(),
  username: z.string().min(1).max(64),
  displayName: z.string().min(1).max(64),
  avatarColour: z.string().max(16).default("#A78BFA"),
  identificationMethod: z.string().max(32).default("USER_LINKED"),
  igAccountId: z.string().max(64).nullable().optional(),
  oauthProvider: z.string().max(32).nullable().optional(),
  oauthConnectedAtMs: z.number().int().positive().nullable().optional(),
  isPreferred: z.boolean().default(false),
  createdAtMs: z.number().int().positive(),
  updatedAtMs: z.number().int().positive(),
  lastConfirmedAtMs: z.number().int().positive().nullable().optional(),
  archivedAtMs: z.number().int().positive().nullable().optional(),
});

export const SyncReelSchema = z.object({
  profileId: z.string().uuid().nullable().optional(),
  dataQualityFlag: z.string().max(32).default("VERIFIED_LIVE"),
  contentFingerprint: z.string().min(4).max(128),
  officialReelId: z.string().max(64).nullable().optional(),
  creatorUsername: z.string().max(64).nullable().optional(),
  audioLabel: z.string().max(160).nullable().optional(),
  isOriginalAudio: z.boolean().default(false),
  detectedLanguage: z.string().max(24).default("UNKNOWN"),
  primaryGenre: z.string().max(48).default("UNKNOWN"),
  detectionConfidence: z.number().min(0).max(1).default(0),
  matchClassification: z.string().max(48).default("NEWLY_DETECTED"),
  appearanceCount: z.number().int().min(1).max(10000),
  totalVisibleDurationMs: z.number().int().min(0).max(86_400_000),
  firstSeenMs: z.number().int().positive(),
  lastSeenMs: z.number().int().positive(),
});

export const SyncDailyStatSchema = z.object({
  profileId: z.string().uuid().nullable().optional(),
  dataQualityFlag: z.string().max(32).default("VERIFIED_LIVE"),
  dateIso: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  totalTransitions: z.number().int().min(0),
  recognizedVideos: z.number().int().min(0),
  repeatedAppearances: z.number().int().min(0),
  totalDurationMs: z.number().int().min(0),
  trackingGapsCount: z.number().int().min(0),
});

export const SyncPayloadSchema = z.object({
  deviceKey: z.string().min(4).max(128),
  deviceModel: z.string().max(128).optional(),
  androidSdk: z.number().int().min(21).max(60).optional(),
  profiles: z.array(InstagramProfileSyncSchema).max(50).default([]),
  reels: z.array(SyncReelSchema).max(500).default([]),
  dailyStats: z.array(SyncDailyStatSchema).max(365).default([]),
});

export type SyncPayload = z.infer<typeof SyncPayloadSchema>;
