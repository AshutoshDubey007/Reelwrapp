"use client";

import { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer } from "recharts";
import { getSupabaseBrowserClient } from "@/lib/supabase";
import { useWrappizTheme } from "@/components/ThemeProvider";
import { resolveThemePalette, WRAPPIZ_THEMES } from "@/lib/themes";

interface DailyRow {
  date_iso: string;
  total_transitions: number;
  total_duration_ms: number;
}

export default function DashboardPage() {
  const [daily, setDaily] = useState<DailyRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [unauthenticated, setUnauthenticated] = useState(false);
  const [message, setMessage] = useState<string>("Loading...");
  const { appearance, theme, palette, setAppThemeId, setThemeVariant, restoreDefaults } = useWrappizTheme();

  useEffect(() => {
    const supabase = getSupabaseBrowserClient();
    if (!supabase) {
      setLoading(false);
      setMessage("Supabase environment variables are not configured. Connect Supabase to view synced cloud stats.");
      return;
    }

    const loadForSession = async () => {
      const { data: userData, error: userErr } = await supabase.auth.getUser();
      if (userErr || !userData.user) {
        setDaily([]);
        setLoading(false);
        setUnauthenticated(true);
        setMessage("Sign in with Google to view your synced WrappiZ statistics.");
        return;
      }

      setUnauthenticated(false);
      const dailyRes = await supabase
        .from("daily_stats")
        .select("date_iso,total_transitions,total_duration_ms")
        .eq("user_id", userData.user.id)
        .order("date_iso", { ascending: true })
        .limit(180);

      setLoading(false);
      if (dailyRes.error) {
        setDaily([]);
        setMessage("Unable to load synced stats. Please sign in again.");
        return;
      }

      const rows = (dailyRes.data as DailyRow[]) ?? [];
      setDaily(rows);
      setMessage(
        rows.length === 0
          ? "No synced Reels data yet. Enable Cloud Sync in the Android WrappiZ app to see your history here."
          : ""
      );
    };

    void loadForSession();
    const { data: sub } = supabase.auth.onAuthStateChange(() => {
      void loadForSession();
    });
    return () => {
      sub.subscription.unsubscribe();
    };
  }, []);

  const combinedDaily = useMemo(() => {
    const grouped = new Map<string, DailyRow>();
    for (const row of daily) {
      const existing = grouped.get(row.date_iso) ?? {
        date_iso: row.date_iso,
        total_transitions: 0,
        total_duration_ms: 0,
      };
      existing.total_transitions += row.total_transitions;
      existing.total_duration_ms += row.total_duration_ms;
      grouped.set(row.date_iso, existing);
    }
    return Array.from(grouped.values()).sort((a, b) => a.date_iso.localeCompare(b.date_iso)).slice(-14);
  }, [daily]);

  const totalReels = combinedDaily.reduce((s, d) => s + d.total_transitions, 0);
  const totalMins = Math.floor(combinedDaily.reduce((s, d) => s + d.total_duration_ms, 0) / 60000);

  return (
    <div className="max-w-5xl mx-auto px-4 py-12 space-y-8">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-3xl font-extrabold" style={{ fontFamily: "var(--wz-font-display)" }}>
            Personal Dashboard
          </h1>
          <p className="text-sm" style={{ color: "var(--wz-muted)" }}>
            Combined WrappiZ Reels activity synced from your Android device · Active theme: {theme.name}
          </p>
        </div>
        <button
          type="button"
          onClick={restoreDefaults}
          className="px-3.5 py-1.5 rounded-full text-xs font-semibold"
          style={{
            backgroundColor: "var(--wz-surface)",
            color: "var(--wz-muted)",
            border: "1px solid var(--wz-border)",
          }}
        >
          Restore Sunset Social
        </button>
      </div>

      {/* 14-Theme Appearance Selector (isolated per signed-in Google user & synced to profiles.appearance_preferences) */}
      <div className="wz-card p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-sm font-bold">Dashboard Appearance (14 Themes)</h2>
            <p className="text-xs" style={{ color: "var(--wz-muted)" }}>
              All 14 WrappiZ styles persist locally and sync across devices when signed in with Google.
            </p>
          </div>
          <div className="flex gap-1.5">
            {(["SIGNATURE", "LIGHT", "DARK", "FOLLOW_SYSTEM"] as const).map((v) => {
              const active = appearance.themeVariant === v;
              return (
                <button
                  key={v}
                  type="button"
                  onClick={() => setThemeVariant(v)}
                  className="px-2.5 py-1 rounded-full text-[11px] font-semibold"
                  style={{
                    backgroundColor: active ? "var(--wz-primary)" : "var(--wz-surface-alt)",
                    color: active ? "var(--wz-on-primary)" : "var(--wz-text)",
                  }}
                >
                  {v === "FOLLOW_SYSTEM" ? "System" : v.charAt(0) + v.slice(1).toLowerCase()}
                </button>
              );
            })}
          </div>
        </div>
        <div className="flex gap-2 overflow-x-auto pb-1">
          {WRAPPIZ_THEMES.map((item) => {
            const pal = resolveThemePalette(item, appearance.themeVariant, palette.isDark);
            const active = appearance.appThemeId === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setAppThemeId(item.id)}
                className="shrink-0 px-3 py-2 flex items-center gap-2 text-xs font-semibold transition"
                style={{
                  backgroundColor: item.id === "SUNSET_SOCIAL" ? pal.heroBg : pal.surface,
                  color: pal.text,
                  fontFamily: item.displayFont,
                  borderRadius: `${Math.min(item.cardRadiusPx, 14)}px`,
                  border: active ? `2px solid ${pal.primary}` : `1px solid ${pal.border}`,
                }}
              >
                <span className="w-2.5 h-2.5 rounded-full" style={{ backgroundColor: pal.primary }} />
                {item.name}
              </button>
            );
          })}
        </div>
      </div>

      {message || loading ? (
        <div className="wz-card p-6 text-sm space-y-4">
          <p style={{ color: "var(--wz-muted)" }}>{message || "Loading..."}</p>
          {unauthenticated && (
            <Link
              href="/auth"
              className="inline-block px-5 py-2 rounded-full text-xs font-semibold"
              style={{ backgroundColor: "var(--wz-primary)", color: "var(--wz-on-primary)" }}
            >
              Sign In with Google
            </Link>
          )}
        </div>
      ) : (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="wz-card p-5" style={{ backgroundColor: "var(--wz-hero-bg)" }}>
              <p className="text-xs uppercase font-medium" style={{ color: "var(--wz-accent-text)" }}>
                Total Reels (Last 14d)
              </p>
              <p className="text-4xl font-extrabold mt-1 tabular-nums" style={{ fontFamily: "var(--wz-font-stats)" }}>
                {totalReels}
              </p>
            </div>
            <div className="wz-card p-5">
              <p className="text-xs uppercase font-medium" style={{ color: "var(--wz-muted)" }}>
                Est. Time in Reels
              </p>
              <p
                className="text-3xl font-extrabold mt-1 tabular-nums"
                style={{ color: "var(--wz-secondary)", fontFamily: "var(--wz-font-stats)" }}
              >
                {totalMins} min
              </p>
            </div>
            <div className="wz-card p-5">
              <p className="text-xs uppercase font-medium" style={{ color: "var(--wz-muted)" }}>
                Tracked Days
              </p>
              <p
                className="text-3xl font-extrabold mt-1 tabular-nums"
                style={{ color: "var(--wz-primary)", fontFamily: "var(--wz-font-stats)" }}
              >
                {combinedDaily.length}
              </p>
            </div>
          </div>

          <div className="wz-card p-6 h-80">
            <h2 className="text-sm font-semibold mb-4" style={{ color: "var(--wz-muted)" }}>
              Daily Reel Transitions
            </h2>
            <ResponsiveContainer width="100%" height="85%">
              <BarChart data={combinedDaily}>
                <XAxis dataKey="date_iso" stroke={palette.muted} fontSize={12} />
                <YAxis stroke={palette.muted} fontSize={12} />
                <Tooltip />
                <Bar dataKey="total_transitions" fill={palette.primary} radius={[8, 8, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </>
      )}
    </div>
  );
}
