"use client";

import { useEffect, useState } from "react";
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer } from "recharts";
import { getSupabaseBrowserClient } from "@/lib/supabase";

interface DailyRow {
  date_iso: string;
  total_transitions: number;
  total_duration_ms: number;
}

export default function DashboardPage() {
  const [daily, setDaily] = useState<DailyRow[]>([]);
  const [message, setMessage] = useState<string>("Loading...");

  useEffect(() => {
    const supabase = getSupabaseBrowserClient();
    if (!supabase) {
      setMessage("Supabase environment variables are not configured. Connect Supabase to view synced cloud stats.");
      return;
    }
    supabase
      .from("daily_stats")
      .select("date_iso,total_transitions,total_duration_ms")
      .order("date_iso", { ascending: true })
      .limit(14)
      .then(({ data, error }) => {
        if (error) {
          setMessage("Sign in to view your synced ReelWrapped stats.");
        } else if (!data || data.length === 0) {
          setMessage("No synced Reels data yet. Enable Cloud Sync in the Android app to see your history here.");
        } else {
          setDaily(data);
          setMessage("");
        }
      });
  }, []);

  const totalReels = daily.reduce((s, d) => s + d.total_transitions, 0);
  const totalMins = Math.floor(daily.reduce((s, d) => s + d.total_duration_ms, 0) / 60000);

  return (
    <div className="max-w-5xl mx-auto px-4 py-12 space-y-8">
      <div>
        <h1 className="text-3xl font-bold text-white">Personal Dashboard</h1>
        <p className="text-sm text-zinc-400">Real synced statistics from your Android device</p>
      </div>

      {message ? (
        <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] text-sm text-zinc-300">
          {message}
        </div>
      ) : (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="p-5 rounded-2xl bg-[#16161E] border border-[#242433]">
              <p className="text-xs text-zinc-400 uppercase">Total Reels</p>
              <p className="text-3xl font-extrabold text-white mt-1">{totalReels}</p>
            </div>
            <div className="p-5 rounded-2xl bg-[#16161E] border border-[#242433]">
              <p className="text-xs text-zinc-400 uppercase">Time in Reels</p>
              <p className="text-3xl font-extrabold text-[#EC4899] mt-1">{totalMins} min</p>
            </div>
            <div className="p-5 rounded-2xl bg-[#16161E] border border-[#242433]">
              <p className="text-xs text-zinc-400 uppercase">Tracked Days</p>
              <p className="text-3xl font-extrabold text-[#8B5CF6] mt-1">{daily.length}</p>
            </div>
          </div>

          <div className="p-6 rounded-2xl bg-[#16161E] border border-[#242433] h-80">
            <h2 className="text-sm font-semibold text-zinc-300 mb-4">Daily Reel Transitions</h2>
            <ResponsiveContainer width="100%" height="85%">
              <BarChart data={daily}>
                <XAxis dataKey="date_iso" stroke="#9CA3AF" fontSize={12} />
                <YAxis stroke="#9CA3AF" fontSize={12} />
                <Tooltip />
                <Bar dataKey="total_transitions" fill="#8B5CF6" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </>
      )}
    </div>
  );
}
