import crypto from "node:crypto";

export const DEFAULT_META_GRAPH_VERSION = "v25.0";
export const DEFAULT_ANDROID_APP_REDIRECT = "wrappiz://oauth/meta/callback";

export interface AuthorizedInstagramAccount {
  id: string;
  username: string;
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

export function parseAuthorizedInstagramAccountsPayload(
  assignedPayload: unknown,
  pagesFallbackPayload?: unknown
): AuthorizedInstagramAccount[] {
  const deduped = new Map<string, AuthorizedInstagramAccount>();
  const primaryList = (assignedPayload as { data?: Array<{ id?: unknown; username?: unknown }> })?.data;
  if (Array.isArray(primaryList)) {
    for (const row of primaryList) {
      if (typeof row?.id === "string" && typeof row?.username === "string" && row.username.trim()) {
        deduped.set(row.id.trim(), {
          id: row.id.trim(),
          username: row.username.trim().replace(/^@/, "").toLowerCase(),
        });
      }
    }
  }
  if (deduped.size === 0) {
    const pages = (
      pagesFallbackPayload as { data?: Array<{ instagram_business_account?: { id?: unknown; username?: unknown } }> }
    )?.data;
    if (Array.isArray(pages)) {
      for (const page of pages) {
        const ig = page?.instagram_business_account;
        if (typeof ig?.id === "string" && typeof ig?.username === "string" && ig.username.trim()) {
          deduped.set(ig.id.trim(), {
            id: ig.id.trim(),
            username: ig.username.trim().replace(/^@/, "").toLowerCase(),
          });
        }
      }
    }
  }
  return Array.from(deduped.values());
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
    const json = JSON.stringify(params.accounts);
    const encoded = Buffer.from(json, "utf8").toString("base64url");
    url.searchParams.set("accounts", encoded);
  }
  if (params.errorCode) {
    url.searchParams.set("error_code", params.errorCode);
  }
  if (params.errorMessage) {
    url.searchParams.set("error_message", params.errorMessage.slice(0, 180));
  }
  return url.toString();
}

export function sha256Hex(raw: string): string {
  return crypto.createHash("sha256").update(raw, "utf8").digest("hex");
}
