"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { motion, AnimatePresence } from "framer-motion";
import { getSupabaseBrowserClient } from "@/lib/supabase";

interface DailyRow {
  date_iso: string;
  total_transitions: number;
  total_duration_ms: number;
}

interface ReelRow {
  creator_username: string | null;
  audio_label: string | null;
  primary_genre: string;
  appearance_count: number;
}

export default function WrappedPage() {
  const [index, setIndex] = useState(0);
  const [daily, setDaily] = useState<DailyRow[]>([]);
  const [reels, setReels] = useState<ReelRow[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [signedIn, setSignedIn] = useState(false);

  useEffect(() => {
    const supabase = getSupabaseBrowserClient();
    if (!supabase) {
      setLoaded(true);
      return;
    }

    supabase.auth.getUser().then(async ({ data: userData }) => {
      if (!userData.user) {
        setLoaded(true);
        return;
      }
      setSignedIn(true);
      const [dailyRes, reelsRes] = await Promise.all([
        supabase.from("daily_stats").select("date_iso,total_transitions,total_duration_ms"),
        supabase
          .from("recognized_reels")
          .select("creator_username,audio_label,primary_genre,appearance_count")
          .limit(300),
      ]);
      setDaily((dailyRes.data as DailyRow[]) ?? []);
      setReels((reelsRes.data as ReelRow[]) ?? []);
      setLoaded(true);
    });
  }, []);

  const slides = useMemo(() => {
    if (!signedIn || (daily.length === 0 && reels.length === 0)) {
      return [
        {
          title: "Your Annual WrappiZ",
          accent: "#8B5CF6",
          body: signedIn
            ? "No synced Reels found yet. Enable Cloud Sync in the Android WrappiZ app to populate your story."
            : "Sign in with Google to view your synced totals, Scroll DNA, Audio Era, and Algorithm Evolution—or view your full 9:16 Wrapped directly on Android offline.",
        },
        {
          title: "Zero Instagram Login Needed",
          accent: "#EC4899",
          body: "WrappiZ automatically counts Reels across whatever Instagram account you watch on your device without connecting any Instagram credentials.",
        },
        {
          title: "Metadata Coverage Transparency",
          accent: "#F97316",
          body: "Every WrappiZ recap reports exact Creator, Caption, Audio, and Genre coverage percentages without fabricating missing fields.",
        },
      ];
    }

    const uniqueDates = new Set(daily.map((d) => d.date_iso)).size;
    const totalReels =
      daily.reduce((s, d) => s + d.total_transitions, 0) ||
      reels.reduce((s, r) => s + r.appearance_count, 0);
    const totalMins = Math.floor(daily.reduce((s, d) => s + d.total_duration_ms, 0) / 60000);

    const creatorCounts = new Map<string, number>();
    const genreCounts = new Map<string, number>();
    for (const r of reels) {
      if (r.creator_username) {
        creatorCounts.set(r.creator_username, (creatorCounts.get(r.creator_username) ?? 0) + r.appearance_count);
      }
      if (r.primary_genre && r.primary_genre !== "UNKNOWN") {
        genreCounts.set(r.primary_genre, (genreCounts.get(r.primary_genre) ?? 0) + r.appearance_count);
      }
    }
    const topCreator = Array.from(creatorCounts.entries()).sort((a, b) => b[1] - a[1])[0]?.[0];
    const topGenre = Array.from(genreCounts.entries()).sort((a, b) => b[1] - a[1])[0]?.[0];
    const creatorCov = reels.length
      ? Math.round((reels.filter((r) => Boolean(r.creator_username)).length / reels.length) * 100)
      : 0;

    return [
      {
        title: `${totalReels} Reels Tracked`,
        accent: "#8B5CF6",
        body: `You spent ${totalMins} minutes across ${uniqueDates} tracked days under your WrappiZ account.`,
      },
      {
        title: topGenre ? `Top Genre: ${topGenre}` : "Genre Calibrating",
        accent: "#EC4899",
        body: topCreator
          ? `Most-seen creator in synced records: @${topCreator}.`
          : "Creator metadata appears automatically as visible handles are extracted.",
      },
      {
        title: `${creatorCov}% Creator Coverage`,
        accent: "#F97316",
        body: `Computed strictly from ${reels.length} synced Reel metadata records—zero fabricated insights.`,
      },
    ];
  }, [daily, reels, signedIn]);

  const slide = slides[Math.min(index, slides.length - 1)];

  return (
    <div className="max-w-md mx-auto px-4 py-12 space-y-6">
      <AnimatePresence mode="wait">
        <motion.div
          key={`${index}-${loaded}`}
          initial={{ opacity: 0, scale: 0.96, y: 12 }}
          animate={{ opacity: 1, scale: 1, y: 0 }}
          exit={{ opacity: 0, scale: 0.96, y: -12 }}
          transition={{ duration: 0.25 }}
          className="p-8 rounded-3xl bg-[#16161E] border border-[#242433] min-h-[420px] flex flex-col justify-between"
        >
          <div className="space-y-4">
            <div className="h-1.5 w-20 rounded-full" style={{ backgroundColor: slide.accent }} />
            <h1 className="text-2xl font-extrabold text-white">{slide.title}</h1>
            <p className="text-sm text-zinc-300 leading-relaxed">{slide.body}</p>
            {loaded && !signedIn && (
              <Link
                href="/auth"
                className="inline-block mt-2 px-4 py-2 rounded-full bg-[#A78BFA] text-[#0D0D10] text-xs font-bold"
              >
                Sign In with Google
              </Link>
            )}
          </div>
          <div className="flex justify-between items-center pt-6">
            <button
              onClick={() => setIndex((i) => Math.max(0, i - 1))}
              disabled={index === 0}
              className="px-4 py-2 rounded-full bg-[#0E0E12] text-xs text-zinc-300 disabled:opacity-40"
            >
              Previous
            </button>
            <span className="text-xs text-zinc-500">
              {index + 1} / {slides.length}
            </span>
            <button
              onClick={() => setIndex((i) => Math.min(slides.length - 1, i + 1))}
              disabled={index === slides.length - 1}
              className="px-4 py-2 rounded-full bg-[#8B5CF6] text-xs font-semibold text-white disabled:opacity-40"
            >
              Next
            </button>
          </div>
        </motion.div>
      </AnimatePresence>
    </div>
  );
}
