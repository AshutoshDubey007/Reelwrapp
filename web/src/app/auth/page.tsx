"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { getSupabaseBrowserClient } from "@/lib/supabase";

export default function AuthPage() {
  const supabase = getSupabaseBrowserClient();
  const [signedInEmail, setSignedInEmail] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);

  useEffect(() => {
    if (!supabase) return;
    supabase.auth.getUser().then(({ data }) => {
      setSignedInEmail(data.user?.email ?? null);
    });
  }, [supabase]);

  async function handleGoogleOAuth() {
    if (!supabase) {
      setStatus("Supabase is not configured. Add NEXT_PUBLIC_SUPABASE_URL and NEXT_PUBLIC_SUPABASE_ANON_KEY.");
      return;
    }
    const { error } = await supabase.auth.signInWithOAuth({
      provider: "google",
      options: {
        redirectTo: `${window.location.origin}/dashboard`,
      },
    });
    if (error) setStatus(error.message);
  }

  async function handleSignOut() {
    if (!supabase) return;
    await supabase.auth.signOut();
    setSignedInEmail(null);
    setStatus("Signed out of WrappiZ cloud session.");
  }

  return (
    <div className="max-w-md mx-auto px-4 py-16">
      <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] space-y-5">
        <h1 className="text-2xl font-bold text-white">Sign in to WrappiZ</h1>
        <p className="text-xs text-zinc-400 leading-relaxed">
          Sign in with the same Google account used in the Android WrappiZ app to back up, restore, and view your
          synced Reels statistics and Wrapped recaps. No Instagram login is ever required, and offline tracking on Android works without signing in.
        </p>

        {signedInEmail ? (
          <div className="p-4 rounded-xl bg-[#0D0D10] border border-[#242433] space-y-3">
            <p className="text-xs text-[#4ADE80] font-semibold">Signed in as {signedInEmail}</p>
            <div className="flex gap-3">
              <Link
                href="/dashboard"
                className="flex-1 py-2 text-center rounded-lg bg-[#A78BFA] text-[#0D0D10] text-sm font-bold"
              >
                Open Dashboard
              </Link>
              <button
                type="button"
                onClick={handleSignOut}
                className="px-4 py-2 rounded-lg bg-[#17171C] border border-[#242433] text-xs text-zinc-300"
              >
                Sign Out
              </button>
            </div>
          </div>
        ) : (
          <button
            type="button"
            onClick={handleGoogleOAuth}
            className="w-full py-3 rounded-lg bg-white text-[#0D0D10] text-sm font-bold hover:bg-zinc-200 transition"
          >
            Continue with Google
          </button>
        )}

        {status && <p className="text-xs text-[#F97316]">{status}</p>}
      </div>
    </div>
  );
}
