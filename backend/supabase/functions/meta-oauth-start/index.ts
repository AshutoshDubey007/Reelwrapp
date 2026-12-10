const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }
  return new Response(
    JSON.stringify({
      error: "Instagram OAuth / Meta Unified Login has been retired in WrappiZ. Use Google Sign-In instead.",
      code: "meta_oauth_retired",
    }),
    {
      status: 410,
      headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
    }
  );
});
