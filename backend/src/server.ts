import http from "node:http";
import { pathToFileURL } from "node:url";
import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import { AppearancePreferencesSchema, SyncPayloadSchema } from "./validation.js";
import { aggregateRecapFromRecords } from "./recapAggregator.js";

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

export function isValidUuid(value: string | null | undefined): boolean {
  return Boolean(value && UUID_REGEX.test(value.trim()));
}

function assertDbOk(error: { message: string } | null | undefined, context: string): void {
  if (error) {
    throw new Error(`${context}: ${error.message}`);
  }
}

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

      const { error: devErr } = await supabase.from("devices").upsert(
        {
          user_id: userId,
          device_key: payload.deviceKey,
          device_model: payload.deviceModel ?? null,
          android_sdk: payload.androidSdk ?? null,
          last_sync_at: new Date().toISOString(),
        },
        { onConflict: "user_id,device_key" }
      );
      assertDbOk(devErr, "Device sync failed");

      if (payload.profiles.length > 0) {
        const profileRows = payload.profiles.map((p) => ({
          id: p.id,
          user_id: userId,
          username: p.username,
          display_name: p.displayName,
          avatar_colour: p.avatarColour,
          identification_method: p.identificationMethod,
          ig_account_id: p.igAccountId ?? null,
          oauth_provider: p.oauthProvider ?? null,
          oauth_connected_at: p.oauthConnectedAtMs ? new Date(p.oauthConnectedAtMs).toISOString() : null,
          is_preferred: p.isPreferred,
          created_at: new Date(p.createdAtMs).toISOString(),
          updated_at: new Date(p.updatedAtMs).toISOString(),
          last_confirmed_at: p.lastConfirmedAtMs ? new Date(p.lastConfirmedAtMs).toISOString() : null,
          archived_at: p.archivedAtMs ? new Date(p.archivedAtMs).toISOString() : null,
        }));
        const { error: profErr } = await supabase.from("instagram_profiles").upsert(profileRows, { onConflict: "id" });
        assertDbOk(profErr, "Profile sync failed");
      }

      if (payload.reels.length > 0) {
        const reelRows = payload.reels.map((r) => ({
          user_id: userId,
          device_key: payload.deviceKey,
          instagram_profile_id: r.profileId ?? null,
          data_quality_flag: r.dataQualityFlag,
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
        const { error: reelErr } = await supabase
          .from("recognized_reels")
          .upsert(reelRows, { onConflict: "user_id,device_key,profile_scope,content_fingerprint" });
        assertDbOk(reelErr, "Reels sync failed");
      }

      if (payload.dailyStats.length > 0) {
        const dailyRows = payload.dailyStats.map((d) => ({
          user_id: userId,
          instagram_profile_id: d.profileId ?? null,
          data_quality_flag: d.dataQualityFlag,
          date_iso: d.dateIso,
          total_transitions: d.totalTransitions,
          recognized_videos: d.recognizedVideos,
          repeated_appearances: d.repeatedAppearances,
          total_duration_ms: d.totalDurationMs,
          tracking_gaps_count: d.trackingGapsCount,
        }));
        const { error: dailyErr } = await supabase
          .from("daily_stats")
          .upsert(dailyRows, { onConflict: "user_id,profile_scope,date_iso" });
        assertDbOk(dailyErr, "Daily stats sync failed");
      }

      if (payload.appearance) {
        const { error: prefErr } = await supabase
          .from("profiles")
          .upsert(
            {
              id: userId,
              appearance_preferences: payload.appearance,
              updated_at: new Date().toISOString(),
            },
            { onConflict: "id" }
          );
        assertDbOk(prefErr, "Appearance sync failed");
      }

      const summary = aggregateRecapFromRecords(payload.reels, payload.dailyStats);
      return sendJson(res, 200, { synced: true, summary });
    }

    if (req.method === "GET" && url.pathname === "/api/v1/preferences") {
      const { data, error } = await supabase
        .from("profiles")
        .select("appearance_preferences")
        .eq("id", userId)
        .maybeSingle();
      assertDbOk(error, "Preferences query failed");
      return sendJson(res, 200, {
        appearance: data?.appearance_preferences ?? null,
      });
    }

    if (req.method === "PUT" && url.pathname === "/api/v1/preferences") {
      const raw = await readBody(req);
      let json: unknown;
      try {
        json = JSON.parse(raw);
      } catch {
        return sendJson(res, 400, { error: "Invalid JSON body" });
      }
      const parsed = AppearancePreferencesSchema.safeParse(json);
      if (!parsed.success) {
        return sendJson(res, 400, {
          error: "Validation failed",
          details: parsed.error.flatten(),
        });
      }
      const { error } = await supabase
        .from("profiles")
        .upsert(
          {
            id: userId,
            appearance_preferences: parsed.data,
            updated_at: new Date().toISOString(),
          },
          { onConflict: "id" }
        );
      assertDbOk(error, "Preferences update failed");
      return sendJson(res, 200, { appearance: parsed.data });
    }

    if (req.method === "GET" && url.pathname === "/api/v1/export") {
      const profileId = url.searchParams.get("profileId")?.trim() ?? null;
      let reelsQ = supabase.from("recognized_reels").select("*").eq("user_id", userId);
      let dailyQ = supabase.from("daily_stats").select("*").eq("user_id", userId);
      let sessionsQ = supabase.from("tracking_sessions").select("*").eq("user_id", userId);
      if (profileId === "UNASSIGNED") {
        reelsQ = reelsQ.is("instagram_profile_id", null);
        dailyQ = dailyQ.is("instagram_profile_id", null);
        sessionsQ = sessionsQ.is("instagram_profile_id", null);
      } else if (profileId) {
        if (!isValidUuid(profileId)) {
          return sendJson(res, 400, { error: "Invalid profileId filter" });
        }
        reelsQ = reelsQ.eq("instagram_profile_id", profileId);
        dailyQ = dailyQ.eq("instagram_profile_id", profileId);
        sessionsQ = sessionsQ.eq("instagram_profile_id", profileId);
      }
      const [profilesRes, reelsRes, dailyRes, sessionsRes] = await Promise.all([
        supabase.from("instagram_profiles").select("*").eq("user_id", userId),
        reelsQ,
        dailyQ,
        sessionsQ,
      ]);
      assertDbOk(profilesRes.error, "Export profiles query failed");
      assertDbOk(reelsRes.error, "Export reels query failed");
      assertDbOk(dailyRes.error, "Export daily stats query failed");
      assertDbOk(sessionsRes.error, "Export sessions query failed");
      return sendJson(res, 200, {
        exportedAt: new Date().toISOString(),
        profileFilter: profileId ?? "ALL",
        profiles: profilesRes.data ?? [],
        reels: reelsRes.data ?? [],
        dailyStats: dailyRes.data ?? [],
        sessions: sessionsRes.data ?? [],
      });
    }

    if (req.method === "DELETE" && url.pathname.startsWith("/api/v1/profiles/")) {
      const profileId = url.pathname.replace("/api/v1/profiles/", "").trim();
      if (!isValidUuid(profileId)) return sendJson(res, 400, { error: "Invalid profile id" });
      const [oauthConnsRes, oauthStatesRes] = await Promise.all([
        supabase.from("instagram_oauth_connections").delete().eq("user_id", userId),
        supabase.from("meta_oauth_states").delete().eq("user_id", userId),
      ]);
      // Only enforce errors on tables accessible to user RLS; server-only OAuth tables have REVOKE ALL on client JWTs.
      void oauthConnsRes;
      void oauthStatesRes;

      const results = await Promise.all([
        supabase.from("recognized_reels").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        supabase.from("daily_stats").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        supabase.from("tracking_sessions").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        supabase.from("monthly_recaps").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        supabase.from("annual_recaps").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        supabase.from("public_recap_shares").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        supabase.from("instagram_profiles").delete().eq("user_id", userId).eq("id", profileId),
      ]);
      for (const r of results) assertDbOk(r.error, "Profile deletion failed");
      return sendJson(res, 200, { deletedProfileId: profileId });
    }

    if (req.method === "DELETE" && url.pathname === "/api/v1/account") {
      const [oauthConnsRes, oauthStatesRes] = await Promise.all([
        supabase.from("instagram_oauth_connections").delete().eq("user_id", userId),
        supabase.from("meta_oauth_states").delete().eq("user_id", userId),
      ]);
      // Only enforce errors on tables accessible to user RLS; server-only OAuth tables have REVOKE ALL on client JWTs.
      void oauthConnsRes;
      void oauthStatesRes;

      const results = await Promise.all([
        supabase.from("recognized_reels").delete().eq("user_id", userId),
        supabase.from("daily_stats").delete().eq("user_id", userId),
        supabase.from("tracking_sessions").delete().eq("user_id", userId),
        supabase.from("monthly_recaps").delete().eq("user_id", userId),
        supabase.from("annual_recaps").delete().eq("user_id", userId),
        supabase.from("public_recap_shares").delete().eq("user_id", userId),
        supabase.from("consent_records").delete().eq("user_id", userId),
        supabase.from("instagram_profiles").delete().eq("user_id", userId),
        supabase.from("devices").delete().eq("user_id", userId),
      ]);
      for (const r of results) assertDbOk(r.error, "Account deletion failed");
      return sendJson(res, 200, { deleted: true });
    }

    if (req.method === "GET" && url.pathname === "/api/v1/summary") {
      const [reelsRes, dailyRes] = await Promise.all([
        supabase.from("recognized_reels").select("*").eq("user_id", userId).limit(500),
        supabase.from("daily_stats").select("*").eq("user_id", userId).order("date_iso", { ascending: false }).limit(365),
      ]);
      assertDbOk(reelsRes.error, "Summary reels query failed");
      assertDbOk(dailyRes.error, "Summary daily stats query failed");
      const mappedReels = (reelsRes.data ?? []).map((r: Record<string, unknown>) => ({
        profileId: (r.instagram_profile_id as string | null) ?? null,
        dataQualityFlag: String(r.data_quality_flag ?? "VERIFIED_LIVE"),
        contentFingerprint: String(r.content_fingerprint ?? ""),
        officialReelId: (r.official_reel_id as string | null) ?? null,
        creatorUsername: (r.creator_username as string | null) ?? null,
        audioLabel: (r.audio_label as string | null) ?? null,
        isOriginalAudio: Boolean(r.is_original_audio),
        detectedLanguage: String(r.detected_language ?? "UNKNOWN"),
        primaryGenre: String(r.primary_genre ?? "UNKNOWN"),
        detectionConfidence: Number(r.detection_confidence ?? 0),
        matchClassification: String(r.match_classification ?? "NEWLY_DETECTED"),
        appearanceCount: Number(r.appearance_count ?? 1),
        totalVisibleDurationMs: Number(r.total_visible_duration_ms ?? 0),
        firstSeenMs: Number(r.first_seen_at ? Date.parse(String(r.first_seen_at)) : Date.now()),
        lastSeenMs: Number(r.last_seen_at ? Date.parse(String(r.last_seen_at)) : Date.now()),
      }));
      const mappedDaily = (dailyRes.data ?? []).map((d: Record<string, unknown>) => ({
        profileId: (d.instagram_profile_id as string | null) ?? null,
        dataQualityFlag: String(d.data_quality_flag ?? "VERIFIED_LIVE"),
        dateIso: String(d.date_iso),
        totalTransitions: Number(d.total_transitions ?? 0),
        recognizedVideos: Number(d.recognized_videos ?? 0),
        repeatedAppearances: Number(d.repeated_appearances ?? 0),
        totalDurationMs: Number(d.total_duration_ms ?? 0),
        trackingGapsCount: Number(d.tracking_gaps_count ?? 0),
      }));
      return sendJson(res, 200, { summary: aggregateRecapFromRecords(mappedReels, mappedDaily) });
    }

    return sendJson(res, 404, { error: "Not found" });
  } catch (err) {
    return sendJson(res, 500, {
      error: err instanceof Error ? err.message : "Internal error",
    });
  }
});

const isMainModule =
  Boolean(process.argv[1]) && import.meta.url === pathToFileURL(process.argv[1]).href;

if (process.env.NODE_ENV !== "test" && isMainModule) {
  server.listen(PORT, () => {
    console.log(`WrappiZ backend listening on :${PORT}`);
  });
}
