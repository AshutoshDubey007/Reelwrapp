import http from "node:http";
import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import { SyncPayloadSchema } from "./validation.js";
import { aggregateRecapFromRecords } from "./recapAggregator.js";

const PORT = Number(process.env.PORT ?? 4000);
const SUPABASE_URL = process.env.SUPABASE_URL ?? "";
const SUPABASE_ANON_KEY = process.env.SUPABASE_ANON_KEY ?? "";

// Simple in-memory rate limiter (60 req/min per IP)
const rateBucket = new Map<string, { count: number; resetAt: number }>();

function checkRateLimit(ip: string): boolean {
  const now = Date.now();
  const entry = rateBucket.get(ip);
  if (!entry || now > entry.resetAt) {
    rateBucket.set(ip, { count: 1, resetAt: now + 60_000 });
    return true;
  }
  if (entry.count >= 60) return false;
  entry.count += 1;
  return true;
}

function createUserClient(jwt: string): SupabaseClient | null {
  if (!SUPABASE_URL || !SUPABASE_ANON_KEY) return null;
  return createClient(SUPABASE_URL, SUPABASE_ANON_KEY, {
    global: { headers: { Authorization: `Bearer ${jwt}` } },
  });
}

function sendJson(res: http.ServerResponse, status: number, body: unknown): void {
  res.writeHead(status, {
    "Content-Type": "application/json",
    "X-Content-Type-Options": "nosniff",
  });
  res.end(JSON.stringify(body));
}

async function readBody(req: http.IncomingMessage): Promise<string> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const chunk of req) {
    const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    total += buf.length;
    if (total > 1_048_576) throw new Error("Payload too large");
    chunks.push(buf);
  }
  return Buffer.concat(chunks).toString("utf8");
}

const server = http.createServer(async (req, res) => {
  const ip = req.socket.remoteAddress ?? "unknown";
  if (!checkRateLimit(ip)) {
    return sendJson(res, 429, { error: "Rate limit exceeded" });
  }

  const url = new URL(req.url ?? "/", `http://localhost:${PORT}`);
  if (req.method === "GET" && url.pathname === "/health") {
    return sendJson(res, 200, {
      status: "ok",
      supabaseConfigured: Boolean(SUPABASE_URL && SUPABASE_ANON_KEY),
    });
  }

  const authHeader = req.headers.authorization;
  const jwt = authHeader?.startsWith("Bearer ") ? authHeader.slice(7) : null;
  if (!jwt) {
    return sendJson(res, 401, { error: "Missing Bearer token" });
  }

  const supabase = createUserClient(jwt);
  if (!supabase) {
    return sendJson(res, 503, { error: "Supabase credentials not configured" });
  }

  const { data: userData, error: authErr } = await supabase.auth.getUser();
  if (authErr || !userData.user) {
    return sendJson(res, 401, { error: "Invalid or expired token" });
  }
  const userId = userData.user.id;

  try {
    if (req.method === "POST" && url.pathname === "/api/v1/sync") {
      const raw = await readBody(req);
      const parsed = SyncPayloadSchema.safeParse(JSON.parse(raw));
      if (!parsed.success) {
        return sendJson(res, 400, { error: "Invalid payload", issues: parsed.error.issues });
      }
      const payload = parsed.data;

      await supabase.from("devices").upsert(
        {
          user_id: userId,
          device_key: payload.deviceKey,
          device_model: payload.deviceModel ?? null,
          android_sdk: payload.androidSdk ?? null,
          last_sync_at: new Date().toISOString(),
        },
        { onConflict: "user_id,device_key" }
      );

      if (payload.reels.length > 0) {
        const reelRows = payload.reels.map((r) => ({
          user_id: userId,
          device_key: payload.deviceKey,
          content_fingerprint: r.contentFingerprint,
          official_reel_id: r.officialReelId ?? null,
          creator_username: r.creatorUsername ?? null,
          audio_label: r.audioLabel ?? null,
          is_original_audio: r.isOriginalAudio,
          detected_language: r.detectedLanguage,
          primary_genre: r.primaryGenre,
          detection_confidence: r.detectionConfidence,
          match_classification: r.matchClassification,
          appearance_count: r.appearanceCount,
          total_visible_duration_ms: r.totalVisibleDurationMs,
          first_seen_at: new Date(r.firstSeenMs).toISOString(),
          last_seen_at: new Date(r.lastSeenMs).toISOString(),
        }));
        await supabase
          .from("recognized_reels")
          .upsert(reelRows, { onConflict: "user_id,device_key,content_fingerprint" });
      }

      if (payload.dailyStats.length > 0) {
        const dailyRows = payload.dailyStats.map((d) => ({
          user_id: userId,
          date_iso: d.dateIso,
          total_transitions: d.totalTransitions,
          recognized_videos: d.recognizedVideos,
          repeated_appearances: d.repeatedAppearances,
          total_duration_ms: d.totalDurationMs,
          tracking_gaps_count: d.trackingGapsCount,
        }));
        await supabase
          .from("daily_stats")
          .upsert(dailyRows, { onConflict: "user_id,date_iso" });
      }

      const summary = aggregateRecapFromRecords(payload.reels, payload.dailyStats);
      return sendJson(res, 200, { synced: true, summary });
    }

    if (req.method === "GET" && url.pathname === "/api/v1/export") {
      const [reelsRes, dailyRes, sessionsRes] = await Promise.all([
        supabase.from("recognized_reels").select("*"),
        supabase.from("daily_stats").select("*"),
        supabase.from("tracking_sessions").select("*"),
      ]);
      return sendJson(res, 200, {
        exportedAt: new Date().toISOString(),
        reels: reelsRes.data ?? [],
        dailyStats: dailyRes.data ?? [],
        sessions: sessionsRes.data ?? [],
      });
    }

    if (req.method === "DELETE" && url.pathname === "/api/v1/account") {
      await Promise.all([
        supabase.from("recognized_reels").delete().eq("user_id", userId),
        supabase.from("daily_stats").delete().eq("user_id", userId),
        supabase.from("tracking_sessions").delete().eq("user_id", userId),
        supabase.from("monthly_recaps").delete().eq("user_id", userId),
        supabase.from("annual_recaps").delete().eq("user_id", userId),
        supabase.from("public_recap_shares").delete().eq("user_id", userId),
        supabase.from("devices").delete().eq("user_id", userId),
      ]);
      return sendJson(res, 200, { deleted: true });
    }

    return sendJson(res, 404, { error: "Not found" });
  } catch (err) {
    return sendJson(res, 500, {
      error: err instanceof Error ? err.message : "Internal error",
    });
  }
});

if (process.env.NODE_ENV !== "test") {
  server.listen(PORT, () => {
    console.log(`ReelWrapped backend listening on :${PORT}`);
  });
}
