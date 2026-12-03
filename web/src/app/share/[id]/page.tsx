"use client";

import { useEffect, useState } from "react";
import { useParams } from "next/navigation";
import { getSupabaseBrowserClient } from "@/lib/supabase";

export default function SharedRecapPage() {
  const params = useParams<{ id: string }>();
  const [summary, setSummary] = useState<Record<string, unknown> | null>(null);
  const [errorMsg, setErrorMsg] = useState<string>("Loading shared recap...");

  useEffect(() => {
    const supabase = getSupabaseBrowserClient();
    if (!supabase || !params?.id) {
      setErrorMsg("Shared recap unavailable (Supabase not configured).");
      return;
    }
    supabase
      .from("public_recap_shares")
      .select("recap_type,summary_payload")
      .eq("share_slug", params.id)
      .single()
      .then(({ data, error }) => {
        if (error || !data) {
          setErrorMsg("Shared recap not found or removed by owner.");
        } else {
          setSummary(data.summary_payload as Record<string, unknown>);
          setErrorMsg("");
        }
      });
  }, [params?.id]);

  return (
    <div className="max-w-lg mx-auto px-4 py-16">
      <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] space-y-4">
        <h1 className="text-2xl font-bold text-white">Shared ReelWrapped</h1>
        {errorMsg ? (
          <p className="text-sm text-zinc-400">{errorMsg}</p>
        ) : (
          <pre className="text-xs text-zinc-200 overflow-auto">{JSON.stringify(summary, null, 2)}</pre>
        )}
      </div>
    </div>
  );
}
