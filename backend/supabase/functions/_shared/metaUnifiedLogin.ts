// Meta Unified Login (Facebook Login for Business + Instagram API) protocol helpers.
// Strictly follows Meta Graph API docs: uses config_id, response_type=code,
// override_default_response_type=true, server-side /oauth/access_token exchange,
// and /me/assigned_instagram_accounts?fields=id,username.

import { encodeJsonBase64Url } from "./crypto.ts";

export const DEFAULT_META_GRAPH_VERSION = "v25.0";
export const DEFAULT_ANDROID_APP_REDIRECT = "wrappiz://oauth/meta/callback";

export interface AuthorizedInstagramAccount {
  id: string;
  username: string;
}

export interface MetaTokenResponse {
  access_token: string;
  token_type?: string;
  expires_in?: number;
}

export function getAllowedAppRedirectUris(extraCsv?: string | null): string[] {
  const defaults = [
    "wrappiz://oauth/meta/callback",
    "reelwrapped://oauth/meta/callback",
    "http://localhost:3000/auth/meta/callback",
  ];
  const extras = (extraCsv ?? "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);
  return Array.from(new Set([...defaults, ...extras]));
}

export function isAllowedAppRedirectUri(uri: string, extraCsv?: string | null): boolean {
  const trimmed = uri.trim();
  return getAllowedAppRedirectUris(extraCsv).some((allowed) => trimmed === allowed);
}

export function resolveCallbackRedirectUri(supabaseUrl: string, configuredRedirectUri?: string | null): string {
  const explicit = configuredRedirectUri?.trim();
  if (explicit) return explicit;
  return `${supabaseUrl.replace(/\/+$/, "")}/functions/v1/meta-oauth-callback`;
}

export function buildMetaUnifiedLoginAuthorizeUrl(params: {
  appId: string;
  configId: string;
  redirectUri: string;
  state: string;
  graphVersion?: string;
}): string {
  const version = (params.graphVersion || DEFAULT_META_GRAPH_VERSION).trim();
  const url = new URL(`https://www.facebook.com/${version}/dialog/oauth`);
  url.searchParams.set("client_id", params.appId.trim());
  url.searchParams.set("config_id", params.configId.trim());
  url.searchParams.set("redirect_uri", params.redirectUri.trim());
  url.searchParams.set("response_type", "code");
  url.searchParams.set("override_default_response_type", "true");
  url.searchParams.set("state", params.state);
  return url.toString();
}

export async function exchangeMetaCodeForToken(params: {
  appId: string;
  appSecret: string;
  redirectUri: string;
  code: string;
  graphVersion?: string;
}): Promise<MetaTokenResponse> {
  const version = (params.graphVersion || DEFAULT_META_GRAPH_VERSION).trim();
  const url = new URL(`https://graph.facebook.com/${version}/oauth/access_token`);
  url.searchParams.set("client_id", params.appId.trim());
  url.searchParams.set("client_secret", params.appSecret.trim());
  url.searchParams.set("redirect_uri", params.redirectUri.trim());
  url.searchParams.set("code", params.code.trim());

  const res = await fetch(url.toString(), { method: "GET" });
  const body = await res.json().catch(() => ({}));
  if (!res.ok || typeof body?.access_token !== "string" || !body.access_token) {
    const msg = body?.error?.message ?? `Meta token exchange failed with HTTP ${res.status}`;
    throw new Error(msg);
  }
  return {
    access_token: body.access_token,
    token_type: typeof body.token_type === "string" ? body.token_type : "bearer",
    expires_in: typeof body.expires_in === "number" ? body.expires_in : undefined,
  };
}

export async function fetchAuthorizedInstagramAccounts(params: {
  accessToken: string;
  graphVersion?: string;
}): Promise<AuthorizedInstagramAccount[]> {
  const version = (params.graphVersion || DEFAULT_META_GRAPH_VERSION).trim();
  const headers = { Authorization: `Bearer ${params.accessToken}` };

  // Primary Unified Login endpoint (Business Integration System User / Business Login)
  const primaryUrl = `https://graph.facebook.com/${version}/me/assigned_instagram_accounts?fields=id,username`;
  const primaryRes = await fetch(primaryUrl, { headers });
  const primaryBody = await primaryRes.json().catch(() => ({}));

  const deduped = new Map<string, AuthorizedInstagramAccount>();
  if (primaryRes.ok && Array.isArray(primaryBody?.data)) {
    for (const row of primaryBody.data) {
      if (typeof row?.id === "string" && typeof row?.username === "string" && row.username.trim()) {
        deduped.set(row.id, {
          id: row.id.trim(),
          username: row.username.trim().replace(/^@/, "").toLowerCase(),
        });
      }
    }
  }

  // Fallback for Page-linked Business Login configurations if assigned_instagram_accounts was empty
  if (deduped.size === 0) {
    const pagesUrl = `https://graph.facebook.com/${version}/me/accounts?fields=instagram_business_account{id,username}`;
    const pagesRes = await fetch(pagesUrl, { headers });
    const pagesBody = await pagesRes.json().catch(() => ({}));
    if (pagesRes.ok && Array.isArray(pagesBody?.data)) {
      for (const page of pagesBody.data) {
        const ig = page?.instagram_business_account;
        if (typeof ig?.id === "string" && typeof ig?.username === "string" && ig.username.trim()) {
          deduped.set(ig.id, {
            id: ig.id.trim(),
            username: ig.username.trim().replace(/^@/, "").toLowerCase(),
          });
        }
      }
    }
  }

  return Array.from(deduped.values());
}

export async function revokeMetaTokenPermissions(params: {
  accessToken: string;
  graphVersion?: string;
}): Promise<boolean> {
  const version = (params.graphVersion || DEFAULT_META_GRAPH_VERSION).trim();
  try {
    const res = await fetch(`https://graph.facebook.com/${version}/me/permissions`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${params.accessToken}` },
    });
    return res.ok;
  } catch {
    return false;
  }
}

export function buildSanitizedAppRedirectUrl(params: {
  appRedirectUri: string;
  status: "connected" | "cancelled" | "empty" | "error";
  accounts?: Array<{ id: string; username: string; profileId?: string | null }>;
  errorCode?: string;
  errorMessage?: string;
}): string {
  const url = new URL(params.appRedirectUri);
  url.searchParams.set("status", params.status);
  url.searchParams.set("oauth_provider", "META_UNIFIED_LOGIN");
  if (params.accounts && params.accounts.length > 0) {
    url.searchParams.set("accounts", encodeJsonBase64Url(params.accounts));
  }
  if (params.errorCode) {
    url.searchParams.set("error_code", params.errorCode);
  }
  if (params.errorMessage) {
    url.searchParams.set("error_message", params.errorMessage.slice(0, 180));
  }
  return url.toString();
}
