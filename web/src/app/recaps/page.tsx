"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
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
  const [unauthenticated, setUnauthenticated] = useState(false);
  const [status, setStatus] = useState("Loading monthly recaps...");

  useEffect(() => {
    const supabase = getSupabaseBrowserClient();
    if (!supabase) {
      setStatus("Supabase is not configured. Configure environment variables to view synced monthly recaps.");
      return;
    }

    supabase.auth.getUser().then(async ({ data: userData, error: userErr }) => {
      if (userErr || !userData.user) {
        setUnauthenticated(true);
        setStatus("Sign in with Google to view your synced monthly WrappiZ recaps.");
        return;
      }

      const recapRes = await supabase
        .from("monthly_recaps")
        .select("year_month,payload")
        .order("year_month", { ascending: false });

      if (recapRes.error) {
        setStatus("Unable to load monthly recaps. Please sign in again.");
      } else if (!recapRes.data || recapRes.data.length === 0) {
        setStatus("No monthly recaps generated yet.");
      } else {
        setRecaps(recapRes.data as MonthlyRecapRow[]);
        setStatus("");
      }
    });
  }, []);

  const combinedRecaps = useMemo(() => {
    const grouped = new Map<string, MonthlyRecapRow>();
    for (const row of recaps) {
      const cur = grouped.get(row.year_month);
      if (!cur) {
        grouped.set(row.year_month, {
          year_month: row.year_month,
          payload: { ...row.payload },
        });
      } else {
        cur.payload.totalTransitions = (cur.payload.totalTransitions ?? 0) + (row.payload.totalTransitions ?? 0);
        cur.payload.totalDurationMinutes =
          (cur.payload.totalDurationMinutes ?? 0) + (row.payload.totalDurationMinutes ?? 0);
      }
    }
    return Array.from(grouped.values()).sort((a, b) => b.year_month.localeCompare(a.year_month));
  }, [recaps]);

  return (
    <div className="max-w-4xl mx-auto px-4 py-12 space-y-6">
      <h1 className="text-3xl font-bold text-white">Monthly Recaps</h1>

      {status ? (
        <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] text-sm text-zinc-400 space-y-4">
          <p>{status}</p>
          {unauthenticated && (
            <Link
              href="/auth"
              className="inline-block px-5 py-2 rounded-full bg-[#A78BFA] text-[#0D0D10] text-xs font-bold"
            >
              Sign In with Google
            </Link>
          )}
        </div>
      ) : (
        <div className="space-y-4">
          {combinedRecaps.map((r) => (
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
