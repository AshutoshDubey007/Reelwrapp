import { createClient } from "npm:@supabase/supabase-js@2";
import { randomStateToken, sha256Hex } from "../_shared/crypto.ts";
import {
  buildMetaUnifiedLoginAuthorizeUrl,
  DEFAULT_ANDROID_APP_REDIRECT,
  DEFAULT_META_GRAPH_VERSION,
  isAllowedAppRedirectUri,
  resolveCallbackRedirectUri,
} from "../_shared/metaUnifiedLogin.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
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
  if (req.method !== "GET" && req.method !== "POST") {
    return jsonResponse({ error: "Method not allowed" }, 405);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const supabaseServiceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const metaAppId = Deno.env.get("META_APP_ID") ?? "";
  const metaConfigId = Deno.env.get("META_LOGIN_CONFIG_ID") ?? "";
  const metaGraphVersion = Deno.env.get("META_GRAPH_VERSION") ?? DEFAULT_META_GRAPH_VERSION;
  const allowedExtra = Deno.env.get("ALLOWED_APP_REDIRECT_URIS") ?? "";

  if (!supabaseUrl || !supabaseServiceRoleKey || !metaAppId || !metaConfigId) {
    return jsonResponse(
      { error: "Server missing required Supabase or Meta Unified Login configuration." },
      503
    );
  }

  const reqUrl = new URL(req.url);
  let body: Record<string, unknown> = {};
  if (req.method === "POST") {
    body = await req.json().catch(() => ({}));
  }

  const appRedirectUri = String(
    body.app_redirect_uri ??
      reqUrl.searchParams.get("app_redirect_uri") ??
      DEFAULT_ANDROID_APP_REDIRECT
  ).trim();
  const deviceKey = String(
    body.device_key ?? reqUrl.searchParams.get("device_key") ?? ""
  ).trim() || null;
  const shouldRedirect =
    req.method === "GET" && reqUrl.searchParams.get("redirect") === "true";

  if (!isAllowedAppRedirectUri(appRedirectUri, allowedExtra)) {
    return jsonResponse({ error: "Invalid app_redirect_uri" }, 400);
  }

  // Optional Supabase user auth binding (preserves Google OAuth + cloud attribution when signed in)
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
        return jsonResponse({ error: "Invalid Supabase user session" }, 401);
      }
      userId = userData.user.id;
    }
  }

  if (!userId && (!deviceKey || deviceKey.length < 8)) {
    return jsonResponse(
      { error: "Provide an authenticated Supabase session or valid device_key" },
      401
    );
  }

  const rawState = randomStateToken(32);
  const stateHash = await sha256Hex(rawState);
  const expiresAtIso = new Date(Date.now() + 10 * 60 * 1000).toISOString();

  const serviceClient = createClient(supabaseUrl, supabaseServiceRoleKey);
  const { error: insertErr } = await serviceClient.from("meta_oauth_states").insert({
    state_hash: stateHash,
    user_id: userId,
    device_key: deviceKey,
    app_redirect_uri: appRedirectUri,
    expires_at: expiresAtIso,
  });
  if (insertErr) {
    return jsonResponse({ error: "Failed to initialize OAuth state" }, 500);
  }

  const callbackUrl = resolveCallbackRedirectUri(
    supabaseUrl,
    Deno.env.get("META_REDIRECT_URI")
  );
  const authorizeUrl = buildMetaUnifiedLoginAuthorizeUrl({
    appId: metaAppId,
    configId: metaConfigId,
    redirectUri: callbackUrl,
    state: rawState,
    graphVersion: metaGraphVersion,
  });

  if (shouldRedirect) {
    return Response.redirect(authorizeUrl, 302);
  }
  return jsonResponse({
    authorizeUrl,
    expiresAt: expiresAtIso,
    callbackRedirectUri: callbackUrl,
  });
});
