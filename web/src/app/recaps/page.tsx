"use client";

import { useEffect, useState } from "react";
import { getSupabaseBrowserClient } from "@/lib/supabase";

interface MonthlyRecapRow {
  year_month: string;
  payload: {
    totalTransitions?: number;
    totalDurationMinutes?: number;
    topCreators?: Array<{ name: string; count: number }>;
    topGenres?: Array<{ name: string; count: number }>;
    creatorCoveragePercent?: number;
  };
}

export default function RecapsPage() {
  const [recaps, setRecaps] = useState<MonthlyRecapRow[]>([]);
  const [status, setStatus] = useState("Loading monthly recaps...");

  useEffect(() => {
    const supabase = getSupabaseBrowserClient();
    if (!supabase) {
      setStatus("Supabase is not configured. Configure environment variables to view synced monthly recaps.");
      return;
    }
    supabase
      .from("monthly_recaps")
      .select("year_month,payload")
      .order("year_month", { ascending: false })
      .then(({ data, error }) => {
        if (error) {
          setStatus("Sign in to view your monthly recaps.");
        } else if (!data || data.length === 0) {
          setStatus("No monthly recaps generated yet.");
        } else {
          setRecaps(data as MonthlyRecapRow[]);
          setStatus("");
        }
      });
  }, []);

  return (
    <div className="max-w-4xl mx-auto px-4 py-12 space-y-6">
      <h1 className="text-3xl font-bold text-white">Monthly Recaps</h1>
      {status ? (
        <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] text-sm text-zinc-400">
          {status}
        </div>
      ) : (
        <div className="space-y-4">
          {recaps.map((r) => (
            <div key={r.year_month} className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] space-y-2">
              <div className="flex justify-between items-center">
                <h2 className="text-xl font-bold text-white">{r.year_month}</h2>
                <span className="text-xs text-[#8B5CF6]">
                  Creator coverage: {r.payload.creatorCoveragePercent ?? 0}%
                </span>
              </div>
              <p className="text-sm text-zinc-300">
                {r.payload.totalTransitions ?? 0} Reels · {r.payload.totalDurationMinutes ?? 0} minutes
              </p>
              <p className="text-xs text-zinc-400">
                Top Creator: {r.payload.topCreators?.[0]?.name ?? "Unavailable"} · Top Genre: {r.payload.topGenres?.[0]?.name ?? "Unknown"}
              </p>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
