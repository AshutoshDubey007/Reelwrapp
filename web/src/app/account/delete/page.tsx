"use client";

import { useState } from "react";
import { getSupabaseBrowserClient } from "@/lib/supabase";

export default function DeleteAccountPage() {
  const [status, setStatus] = useState<string | null>(null);

  async function handleDeleteCloudData() {
    const supabase = getSupabaseBrowserClient();
    if (!supabase) {
      setStatus("Supabase is not configured.");
      return;
    }
    const { data } = await supabase.auth.getSession();
    const token = data.session?.access_token;
    if (!token) {
      setStatus("Please sign in first to delete cloud-synced data.");
      return;
    }
    const apiBase = process.env.NEXT_PUBLIC_BACKEND_URL ?? "";
    if (!apiBase) {
      setStatus("Backend URL not configured. Use the Android app's Clear All Data or contact support.");
      return;
    }
    const res = await fetch(`${apiBase}/api/v1/account`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${token}` },
    });
    setStatus(res.ok ? "All cloud-synced ReelWrapped data deleted." : "Deletion failed.");
  }

  return (
    <div className="max-w-md mx-auto px-4 py-16">
      <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] space-y-4">
        <h1 className="text-2xl font-bold text-white">Account & Data Deletion</h1>
        <p className="text-xs text-zinc-400">
          Deleting your cloud account permanently removes all synced Reels, sessions, daily stats, and recaps.
          Local Android data can be cleared independently inside the ReelWrapped app.
        </p>
        <button
          onClick={handleDeleteCloudData}
          className="w-full py-2.5 rounded-lg bg-[#EC4899] text-white text-sm font-semibold hover:opacity-90"
        >
          Delete My Cloud Data
        </button>
        {status && <p className="text-xs text-[#F97316]">{status}</p>}
      </div>
    </div>
  );
}
