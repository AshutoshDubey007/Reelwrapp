import { createClient } from "npm:@supabase/supabase-js@2";
import { encryptToken, sha256Hex } from "../_shared/crypto.ts";
import {
  buildSanitizedAppRedirectUrl,
  DEFAULT_ANDROID_APP_REDIRECT,
  DEFAULT_META_GRAPH_VERSION,
  exchangeMetaCodeForToken,
  fetchAuthorizedInstagramAccounts,
  isAllowedAppRedirectUri,
  resolveCallbackRedirectUri,
} from "../_shared/metaUnifiedLogin.ts";

function renderAppReturnHtml(params: {
  redirectUrl: string;
  title: string;
  subtitle: string;
  statusOk: boolean;
}): Response {
  const safeHref = params.redirectUrl.replace(/"/g, "&quot;");
  const escapedTitle = params.title.replace(/</g, "&lt;").replace(/>/g, "&gt;");
  const escapedSubtitle = params.subtitle.replace(/</g, "&lt;").replace(/>/g, "&gt;");
  const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>WrappiZ · Instagram Connection</title>
  <style>
    body { margin:0; font-family:system-ui,-apple-system,sans-serif; background:#0D0D10; color:#F5F5F7; display:flex; align-items:center; justify-content:center; min-height:100vh; padding:24px; }
    .card { max-width:420px; width:100%; background:#16161E; border:1px solid #2A2A38; border-radius:20px; padding:24px; text-align:center; }
    .badge { display:inline-block; padding:4px 10px; border-radius:999px; font-size:12px; font-weight:700; margin-bottom:12px; background:${params.statusOk ? "#22C55E22" : "#F9731622"}; color:${params.statusOk ? "#4ADE80" : "#FB923C"}; }
    h1 { font-size:20px; margin:0 0 8px; }
    p { font-size:14px; color:#A1A1AA; line-height:1.5; margin:0 0 20px; }
    a.btn { display:inline-block; background:#A78BFA; color:#0D0D10; text-decoration:none; font-weight:700; padding:12px 20px; border-radius:999px; }
  </style>
</head>
<body>
  <div class="card">
    <div class="badge">${params.statusOk ? "WrappiZ Connected" : "WrappiZ Auth"}</div>
    <h1>${escapedTitle}</h1>
    <p>${escapedSubtitle}</p>
    <a class="btn" href="${safeHref}">Return to WrappiZ</a>
  </div>
  <script>setTimeout(function(){ window.location.replace(${JSON.stringify(params.redirectUrl)}); }, 150);</script>
</body>
</html>`;
  return new Response(html, {
    status: 200,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" },
  });
}

Deno.serve(async (req: Request) => {
  if (req.method !== "GET") {
    return new Response("Method not allowed", { status: 405 });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const supabaseServiceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  const metaAppId = Deno.env.get("META_APP_ID") ?? "";
  const metaAppSecret = Deno.env.get("META_APP_SECRET") ?? "";
  const tokenEncryptionKey = Deno.env.get("TOKEN_ENCRYPTION_KEY") ?? "";
  const metaGraphVersion = Deno.env.get("META_GRAPH_VERSION") ?? DEFAULT_META_GRAPH_VERSION;
  const allowedExtra = Deno.env.get("ALLOWED_APP_REDIRECT_URIS") ?? "";

  if (!supabaseUrl || !supabaseServiceRoleKey || !metaAppId || !metaAppSecret || !tokenEncryptionKey) {
    return new Response("Server missing required Meta Unified Login secrets.", { status: 503 });
  }

  const reqUrl = new URL(req.url);
  const code = reqUrl.searchParams.get("code")?.trim() ?? "";
  const rawState = reqUrl.searchParams.get("state")?.trim() ?? "";
  const metaError = reqUrl.searchParams.get("error")?.trim() ?? "";
  const metaErrorDesc = reqUrl.searchParams.get("error_description")?.trim() ?? "";

  if (!rawState) {
    return renderAppReturnHtml({
      redirectUrl: buildSanitizedAppRedirectUrl({
        appRedirectUri: DEFAULT_ANDROID_APP_REDIRECT,
        status: "error",
        errorCode: "missing_state",
        errorMessage: "Missing OAuth state parameter.",
      }),
      title: "Invalid Request",
      subtitle: "Missing OAuth state parameter. Please restart Instagram connection inside WrappiZ.",
      statusOk: false,
    });
  }

  const serviceClient = createClient(supabaseUrl, supabaseServiceRoleKey);
  const stateHash = await sha256Hex(rawState);
  const nowIso = new Date().toISOString();

  // Atomic single-use state claim: prevents CSRF & authorization-code replay attacks
  const { data: stateRow, error: stateErr } = await serviceClient
    .from("meta_oauth_states")
    .update({ consumed_at: nowIso })
    .eq("state_hash", stateHash)
    .is("consumed_at", null)
    .gt("expires_at", nowIso)
    .select("user_id, device_key, app_redirect_uri")
    .maybeSingle();

  if (stateErr || !stateRow) {
    return renderAppReturnHtml({
      redirectUrl: buildSanitizedAppRedirectUrl({
        appRedirectUri: DEFAULT_ANDROID_APP_REDIRECT,
        status: "error",
        errorCode: "invalid_or_replayed_state",
        errorMessage: "OAuth session expired or already used. Please try again.",
      }),
      title: "Session Expired or Already Used",
      subtitle: "For security, each Meta login state can only be used once. Return to WrappiZ and try again.",
      statusOk: false,
    });
  }

  const targetAppRedirect = isAllowedAppRedirectUri(stateRow.app_redirect_uri, allowedExtra)
    ? stateRow.app_redirect_uri
    : DEFAULT_ANDROID_APP_REDIRECT;

  if (metaError || !code) {
    const cancelledUrl = buildSanitizedAppRedirectUrl({
      appRedirectUri: targetAppRedirect,
      status: metaError === "access_denied" ? "cancelled" : "error",
      errorCode: metaError || "missing_code",
      errorMessage: metaErrorDesc || "Authorization was cancelled.",
    });
    return renderAppReturnHtml({
      redirectUrl: cancelledUrl,
      title: metaError === "access_denied" ? "Connection Cancelled" : "Authorization Incomplete",
      subtitle: metaErrorDesc || "No Instagram account was connected. Returning you to WrappiZ.",
      statusOk: false,
    });
  }

  try {
    const callbackUri = resolveCallbackRedirectUri(
      supabaseUrl,
      Deno.env.get("META_REDIRECT_URI")
    );
    const tokenRes = await exchangeMetaCodeForToken({
      appId: metaAppId,
      appSecret: metaAppSecret,
      redirectUri: callbackUri,
      code,
      graphVersion: metaGraphVersion,
    });

    const accounts = await fetchAuthorizedInstagramAccounts({
      accessToken: tokenRes.access_token,
      graphVersion: metaGraphVersion,
    });

    if (accounts.length === 0) {
      const emptyUrl = buildSanitizedAppRedirectUrl({
        appRedirectUri: targetAppRedirect,
        status: "empty",
        errorCode: "no_professional_account_shared",
        errorMessage:
          "No Instagram Business or Creator account was shared. Unified Login requires a Professional account in your Meta Business Portfolio.",
      });
      return renderAppReturnHtml({
        redirectUrl: emptyUrl,
        title: "No Instagram Professional Account Found",
        subtitle:
          "Meta Unified Login only supports Business or Creator accounts selected during login. Personal accounts are not returned by this API.",
        statusOk: false,
      });
    }

    const encrypted = await encryptToken(tokenRes.access_token, tokenEncryptionKey);
    const tokenExpiresAt =
      typeof tokenRes.expires_in === "number"
        ? new Date(Date.now() + tokenRes.expires_in * 1000).toISOString()
        : null;

    const returnedAccounts: Array<{ id: string; username: string; profileId?: string | null }> = [];

    for (const acct of accounts) {
      let profileId: string | null = null;

      if (stateRow.user_id) {
        const { data: existingProfile } = await serviceClient
          .from("instagram_profiles")
          .select("id")
          .eq("user_id", stateRow.user_id)
          .eq("ig_account_id", acct.id)
          .maybeSingle();

        profileId = existingProfile?.id ?? crypto.randomUUID();
        await serviceClient.from("instagram_profiles").upsert(
          {
            id: profileId,
            user_id: stateRow.user_id,
            username: acct.username,
            display_name: `@${acct.username}`,
            identification_method: "META_UNIFIED_LOGIN",
            ig_account_id: acct.id,
            oauth_provider: "META_UNIFIED_LOGIN",
            oauth_connected_at: nowIso,
            token_status: "CONNECTED",
            updated_at: nowIso,
            last_confirmed_at: nowIso,
            archived_at: null,
          },
          { onConflict: "id" }
        );
      }

      if (stateRow.user_id) {
        await serviceClient.from("instagram_oauth_connections").upsert(
          {
            user_id: stateRow.user_id,
            instagram_profile_id: profileId,
            device_key: stateRow.device_key,
            ig_account_id: acct.id,
            ig_username: acct.username,
            oauth_provider: "META_UNIFIED_LOGIN",
            permissions: ["instagram_basic"],
            token_ciphertext: encrypted.ciphertextB64,
            token_iv: encrypted.ivB64,
            token_type: tokenRes.token_type ?? "bearer",
            token_expires_at: tokenExpiresAt,
            revoked_at: null,
            updated_at: nowIso,
          },
          { onConflict: "user_id,ig_account_id" }
        );
      } else if (stateRow.device_key) {
        await serviceClient.from("instagram_oauth_connections").upsert(
          {
            user_id: null,
            instagram_profile_id: null,
            device_key: stateRow.device_key,
            ig_account_id: acct.id,
            ig_username: acct.username,
            oauth_provider: "META_UNIFIED_LOGIN",
            permissions: ["instagram_basic"],
            token_ciphertext: encrypted.ciphertextB64,
            token_iv: encrypted.ivB64,
            token_type: tokenRes.token_type ?? "bearer",
            token_expires_at: tokenExpiresAt,
            revoked_at: null,
            updated_at: nowIso,
          },
          { onConflict: "device_key,ig_account_id" }
        );
      }

      returnedAccounts.push({
        id: acct.id,
        username: acct.username,
        profileId,
      });
    }

    const successRedirect = buildSanitizedAppRedirectUrl({
      appRedirectUri: targetAppRedirect,
      status: "connected",
      accounts: returnedAccounts,
    });
    return renderAppReturnHtml({
      redirectUrl: successRedirect,
      title: `Connected ${returnedAccounts.map((a) => "@" + a.username).join(", ")}`,
      subtitle: "Verified via Meta Unified Login. Returning you securely to WrappiZ.",
      statusOk: true,
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "OAuth callback failed";
    const errUrl = buildSanitizedAppRedirectUrl({
      appRedirectUri: targetAppRedirect,
      status: "error",
      errorCode: "token_exchange_failed",
      errorMessage: message,
    });
    return renderAppReturnHtml({
      redirectUrl: errUrl,
      title: "Meta Connection Failed",
      subtitle: message,
      statusOk: false,
    });
  }
});
