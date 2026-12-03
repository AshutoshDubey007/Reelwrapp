import { z } from "zod";

export const SyncReelSchema = z.object({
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
  reels: z.array(SyncReelSchema).max(500).default([]),
  dailyStats: z.array(SyncDailyStatSchema).max(90).default([]),
});

export type SyncPayload = z.infer<typeof SyncPayloadSchema>;
