import { createClient } from "npm:@supabase/supabase-js@2";
import { decryptToken } from "../_shared/crypto.ts";
import { DEFAULT_META_GRAPH_VERSION, revokeMetaTokenPermissions } from "../_shared/metaUnifiedLogin.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, DELETE, OPTIONS",
};

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  if (req.method !== "POST" && req.method !== "DELETE") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const supabaseServiceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const tokenEncryptionKey =
    Deno.env.get("OAUTH_TOKEN_ENCRYPTION_KEY") ??
    Deno.env.get("TOKEN_ENCRYPTION_KEY") ??
    "";
  const metaGraphVersion = Deno.env.get("META_GRAPH_VERSION") ?? DEFAULT_META_GRAPH_VERSION;

  if (!supabaseUrl || !supabaseServiceRoleKey) {
    return jsonResponse({ error: "Missing Supabase configuration" }, 503);
  }

  const body = await req.json().catch(() => ({}));
  const profileId = typeof body?.profileId === "string" ? body.profileId.trim() : null;
  const igAccountId = typeof body?.igAccountId === "string" ? body.igAccountId.trim() : null;
  const deviceKey = typeof body?.deviceKey === "string" ? body.deviceKey.trim() : null;
  const deleteData = body?.deleteData === true;

  let userId: string | null = null;
  const authHeader = req.headers.get("Authorization");
  if (authHeader?.startsWith("Bearer ") && supabaseAnonKey) {
    const jwt = authHeader.slice(7).trim();
    if (jwt && jwt !== supabaseAnonKey) {
      const userClient = createClient(supabaseUrl, supabaseAnonKey, {
        global: { headers: { Authorization: `Bearer ${jwt}` } },
      });
      const { data: userData, error: authErr } = await userClient.auth.getUser();
      if (authErr || !userData?.user) {
        return jsonResponse({ error: "Invalid Supabase session" }, 401);
      }
      userId = userData.user.id;
    }
  }

  if (!userId && (!deviceKey || deviceKey.length < 24)) {
    return jsonResponse({ error: "Unauthorized disconnect request" }, 401);
  }
  if (!profileId && !igAccountId) {
    return jsonResponse({ error: "Specify profileId or igAccountId" }, 400);
  }

  const serviceClient = createClient(supabaseUrl, supabaseServiceRoleKey);

  let connQuery = serviceClient
    .from("instagram_oauth_connections")
    .select("id, instagram_profile_id, ig_account_id, token_ciphertext, token_iv");

  if (userId) {
    connQuery = connQuery.eq("user_id", userId);
  } else {
    connQuery = connQuery.is("user_id", null).eq("device_key", deviceKey!);
  }
  if (igAccountId) {
    connQuery = connQuery.eq("ig_account_id", igAccountId);
  } else if (profileId) {
    connQuery = connQuery.eq("instagram_profile_id", profileId);
  }

  const { data: conns } = await connQuery;
  let revokedRemote = false;

  if (conns && conns.length > 0) {
    for (const c of conns) {
      if (tokenEncryptionKey && c.token_ciphertext && c.token_iv && c.token_ciphertext !== "REVOKED") {
        try {
          const accessToken = await decryptToken(c.token_ciphertext, c.token_iv, tokenEncryptionKey);
          revokedRemote = await revokeMetaTokenPermissions({
            accessToken,
            graphVersion: metaGraphVersion,
          });
        } catch {
          // Proceed with local token deletion even if Meta token was already expired
        }
      }
      await serviceClient.from("instagram_oauth_connections").delete().eq("id", c.id);
    }
  }

  if (userId && profileId) {
    if (deleteData) {
      await Promise.all([
        serviceClient.from("recognized_reels").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        serviceClient.from("daily_stats").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        serviceClient.from("tracking_sessions").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        serviceClient.from("monthly_recaps").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        serviceClient.from("annual_recaps").delete().eq("user_id", userId).eq("instagram_profile_id", profileId),
        serviceClient.from("instagram_profiles").delete().eq("user_id", userId).eq("id", profileId),
      ]);
    } else {
      await serviceClient
        .from("instagram_profiles")
        .update({
          oauth_provider: null,
          token_status: "DISCONNECTED",
          updated_at: new Date().toISOString(),
        })
        .eq("user_id", userId)
        .eq("id", profileId);
    }
  }

  return jsonResponse({
    disconnected: true,
    deletedData: deleteData,
    revokedRemote,
  });
});
