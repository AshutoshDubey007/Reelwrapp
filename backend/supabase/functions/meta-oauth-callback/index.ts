import { DEFAULT_ANDROID_APP_REDIRECT } from "../_shared/metaUnifiedLogin.ts";

Deno.serve(async () => {
  const redirect = `${DEFAULT_ANDROID_APP_REDIRECT}?status=error&error_code=meta_oauth_retired&error_message=${encodeURIComponent(
    "Instagram OAuth has been retired in WrappiZ. Sign in with Google instead."
  )}`;
  return Response.redirect(redirect, 302);
});
