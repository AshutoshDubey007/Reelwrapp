import test from "node:test";
import assert from "node:assert/strict";
import {
  buildMetaUnifiedLoginAuthorizeUrl,
  buildSanitizedAppRedirectUrl,
  isAllowedAppRedirectUri,
  parseAuthorizedInstagramAccountsPayload,
  resolveCallbackRedirectUri,
  sha256Hex,
} from "../src/metaUnifiedLogin.js";

test("buildMetaUnifiedLoginAuthorizeUrl emits Unified Login dialog parameters cleanly", () => {
  const callback = resolveCallbackRedirectUri("https://abcxyz.supabase.co");
  assert.equal(callback, "https://abcxyz.supabase.co/functions/v1/meta-oauth-callback");

  const authorize = new URL(
    buildMetaUnifiedLoginAuthorizeUrl({
      appId: "1234567890",
      configId: "9988776655",
      redirectUri: callback,
      state: "random_state_token_123",
    })
  );

  assert.equal(authorize.origin, "https://www.facebook.com");
  assert.equal(authorize.pathname, "/v25.0/dialog/oauth");
  assert.equal(authorize.searchParams.get("client_id"), "1234567890");
  assert.equal(authorize.searchParams.get("config_id"), "9988776655");
  assert.equal(authorize.searchParams.get("redirect_uri"), callback);
  assert.equal(authorize.searchParams.get("response_type"), "code");
  assert.equal(authorize.searchParams.get("override_default_response_type"), "true");
  assert.equal(authorize.searchParams.get("state"), "random_state_token_123");
});

test("redirect URI allowlist prevents open-redirect attacks", () => {
  assert.equal(isAllowedAppRedirectUri("wrappiz://oauth/meta/callback"), true);
  assert.equal(isAllowedAppRedirectUri("https://evil.example/steal"), false);
});

test("parseAuthorizedInstagramAccountsPayload handles multiple accounts and normalizes usernames", () => {
  const accounts = parseAuthorizedInstagramAccountsPayload({
    data: [
      { id: "17841400001", username: "@Wrappiz.Brand" },
      { id: "17841400002", username: "CreatorStudio" },
      { id: "17841400001", username: "wrappiz.brand" },
    ],
  });
  assert.deepEqual(accounts, [
    { id: "17841400001", username: "wrappiz.brand" },
    { id: "17841400002", username: "creatorstudio" },
  ]);
});

test("buildSanitizedAppRedirectUrl never leaks tokens or secrets in callback URI", () => {
  const appUri = buildSanitizedAppRedirectUrl({
    appRedirectUri: "wrappiz://oauth/meta/callback",
    status: "connected",
    accounts: [{ id: "17841400001", username: "wrappiz.brand", profileId: "uuid-1" }],
  });
  assert.equal(appUri.includes("access_token"), false);
  assert.equal(appUri.includes("client_secret"), false);
  assert.equal(appUri.includes("code="), false);

  const parsed = new URL(appUri);
  assert.equal(parsed.searchParams.get("status"), "connected");
  const decoded = JSON.parse(
    Buffer.from(parsed.searchParams.get("accounts")!, "base64url").toString("utf8")
  );
  assert.equal(decoded[0].id, "17841400001");
  assert.equal(decoded[0].username, "wrappiz.brand");
});

test("sha256Hex produces deterministic state hashes for single-use replay checks", () => {
  assert.equal(sha256Hex("state-abc"), sha256Hex("state-abc"));
  assert.notEqual(sha256Hex("state-abc"), sha256Hex("state-xyz"));
});
