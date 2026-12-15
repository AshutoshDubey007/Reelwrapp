import type { SyncPayload } from "./validation.js";

export interface RecapAggregationResult {
  totalTransitions: number;
  uniqueMetadataRecords: number;
  repeatedAppearances: number;
  totalDurationMinutes: number;
  topCreators: Array<{ name: string; count: number }>;
  topAudio: Array<{ name: string; count: number }>;
  topGenres: Array<{ name: string; count: number }>;
  creatorCoveragePercent: number;
  audioCoveragePercent: number;
  genreCoveragePercent: number;
}

export function aggregateRecapFromRecords(
  reels: SyncPayload["reels"],
  dailyStats: SyncPayload["dailyStats"]
): RecapAggregationResult {
  const organicReels = reels.filter((r) => r.contentType !== "SPONSORED_AD");
  const totalTransitions =
    dailyStats.reduce((sum, d) => sum + d.totalTransitions, 0) ||
    organicReels.reduce((sum, r) => sum + r.appearanceCount, 0);

  const uniqueMetadataRecords = organicReels.length;
  const repeatedAppearances = organicReels.reduce(
    (sum, r) => sum + Math.max(0, r.appearanceCount - 1),
    0
  );
  const totalDurationMs =
    dailyStats.reduce((sum, d) => sum + d.totalDurationMs, 0) ||
    organicReels.reduce((sum, r) => sum + r.totalVisibleDurationMs, 0);

  const creatorMap = new Map<string, number>();
  const audioMap = new Map<string, number>();
  const genreMap = new Map<string, number>();

  for (const r of organicReels) {
    if (r.creatorUsername) {
      creatorMap.set(
        r.creatorUsername,
        (creatorMap.get(r.creatorUsername) ?? 0) + r.appearanceCount
      );
    }
    if (r.audioLabel) {
      audioMap.set(
        r.audioLabel,
        (audioMap.get(r.audioLabel) ?? 0) + r.appearanceCount
      );
    }
    if (r.primaryGenre && r.primaryGenre !== "UNKNOWN") {
      genreMap.set(
        r.primaryGenre,
        (genreMap.get(r.primaryGenre) ?? 0) + r.appearanceCount
      );
    }
  }

  const sortTop = (map: Map<string, number>) =>
    Array.from(map.entries())
      .map(([name, count]) => ({ name, count }))
      .sort((a, b) => b.count - a.count)
      .slice(0, 5);

  const pct = (num: number, den: number) =>
    den > 0 ? Math.round((num / den) * 100) : 0;

  return {
    totalTransitions,
    uniqueMetadataRecords,
    repeatedAppearances,
    totalDurationMinutes: Math.floor(totalDurationMs / 60000),
    topCreators: sortTop(creatorMap),
    topAudio: sortTop(audioMap),
    topGenres: sortTop(genreMap),
    creatorCoveragePercent: pct(
      reels.filter((r) => Boolean(r.creatorUsername)).length,
      uniqueMetadataRecords
    ),
    audioCoveragePercent: pct(
      reels.filter((r) => Boolean(r.audioLabel)).length,
      uniqueMetadataRecords
    ),
    genreCoveragePercent: pct(
      reels.filter((r) => r.primaryGenre !== "UNKNOWN").length,
      uniqueMetadataRecords
    ),
  };
}
