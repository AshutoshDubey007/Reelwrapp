"use client";

import { useState } from "react";
import { getSupabaseBrowserClient } from "@/lib/supabase";

export default function AuthPage() {
  const supabase = getSupabaseBrowserClient();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [status, setStatus] = useState<string | null>(null);

  async function handleSignIn(e: React.FormEvent) {
    e.preventDefault();
    if (!supabase) {
      setStatus("Supabase is not configured. Add NEXT_PUBLIC_SUPABASE_URL and NEXT_PUBLIC_SUPABASE_ANON_KEY.");
      return;
    }
    const { error } = await supabase.auth.signInWithPassword({ email, password });
    setStatus(error ? error.message : "Signed in! Open Dashboard to view synced stats.");
  }

  async function handleSignUp() {
    if (!supabase) {
      setStatus("Supabase is not configured.");
      return;
    }
    const { error } = await supabase.auth.signUp({ email, password });
    setStatus(error ? error.message : "Account created. Check your email for verification.");
  }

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

  return (
    <div className="max-w-md mx-auto px-4 py-16">
      <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] space-y-5">
        <h1 className="text-2xl font-bold text-white">Sign in to ReelWrapped</h1>
        <p className="text-xs text-zinc-400">
          One ReelWrapped account supports multiple Instagram profiles, separate Wrapped recaps, and optional cloud sync. Local-only tracking on Android never requires sign-in.
        </p>
        <button
          type="button"
          onClick={handleGoogleOAuth}
          className="w-full py-2.5 rounded-lg bg-white text-[#0D0D10] text-sm font-bold hover:bg-zinc-200 transition"
        >
          Continue with Google
        </button>
        <div className="flex items-center gap-3 text-xs text-zinc-500">
          <div className="h-px flex-1 bg-[#242433]" />
          <span>or email</span>
          <div className="h-px flex-1 bg-[#242433]" />
        </div>
        <form onSubmit={handleSignIn} className="space-y-4">
          <input
            type="email"
            required
            placeholder="Email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            className="w-full px-3.5 py-2.5 rounded-lg bg-[#0E0E12] border border-[#242433] text-sm text-white"
          />
          <input
            type="password"
            required
            placeholder="Password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className="w-full px-3.5 py-2.5 rounded-lg bg-[#0E0E12] border border-[#242433] text-sm text-white"
          />
          <div className="flex gap-3">
            <button
              type="submit"
              className="flex-1 py-2.5 rounded-lg bg-[#8B5CF6] text-white text-sm font-semibold hover:bg-[#7C3AED]"
            >
              Sign In
            </button>
            <button
              type="button"
              onClick={handleSignUp}
              className="flex-1 py-2.5 rounded-lg bg-[#0E0E12] border border-[#242433] text-zinc-200 text-sm font-semibold"
            >
              Create Account
            </button>
          </div>
        </form>
        {status && <p className="text-xs text-[#F97316]">{status}</p>}
      </div>
    </div>
  );
}
