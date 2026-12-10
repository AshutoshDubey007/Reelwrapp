"use client";

import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import {
  DEFAULT_THEME_ID,
  resolveThemeDefinition,
  resolveThemePalette,
  type ThemePalette,
  type WebThemeDefinition,
  type WrappizThemeId,
  type WrappizThemeVariant,
} from "@/lib/themes";
import { getSupabaseBrowserClient } from "@/lib/supabase";

const STORAGE_KEY = "wrappiz_appearance_v1";
const OWNER_KEY = "wrappiz_appearance_owner_v1";

export interface AppearanceState {
  appThemeId: WrappizThemeId;
  themeVariant: WrappizThemeVariant;
  decorativeAnimationsEnabled: boolean;
  updatedAtMs: number;
}

const DEFAULT_STATE: AppearanceState = {
  appThemeId: DEFAULT_THEME_ID,
  themeVariant: "SIGNATURE",
  decorativeAnimationsEnabled: true,
  updatedAtMs: 0,
};

interface ThemeContextValue {
  appearance: AppearanceState;
  theme: WebThemeDefinition;
  palette: ThemePalette;
  setAppThemeId: (id: WrappizThemeId) => void;
  setThemeVariant: (variant: WrappizThemeVariant) => void;
  setDecorativeAnimationsEnabled: (enabled: boolean) => void;
  restoreDefaults: () => void;
}

const ThemeContext = createContext<ThemeContextValue | null>(null);

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [appearance, setAppearance] = useState<AppearanceState>(DEFAULT_STATE);
  const [systemDark, setSystemDark] = useState(false);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const mq = window.matchMedia("(prefers-color-scheme: dark)");
    setSystemDark(mq.matches);
    const handler = (e: MediaQueryListEvent) => setSystemDark(e.matches);
    mq.addEventListener("change", handler);
    return () => mq.removeEventListener("change", handler);
  }, []);

  useEffect(() => {
    if (typeof window === "undefined") return;
    let localUpdatedAt = 0;
    try {
      const raw = window.localStorage.getItem(STORAGE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw) as Partial<AppearanceState>;
        const def = resolveThemeDefinition(parsed.appThemeId);
        localUpdatedAt = Number(parsed.updatedAtMs ?? 0);
        setAppearance({
          appThemeId: def.id,
          themeVariant: parsed.themeVariant ?? "SIGNATURE",
          decorativeAnimationsEnabled: parsed.decorativeAnimationsEnabled ?? true,
          updatedAtMs: localUpdatedAt,
        });
      }
    } catch {
      // Ignore malformed local cache
    }

    const supabase = getSupabaseBrowserClient();
    if (!supabase) return;

    const syncForUser = async (userId: string) => {
      const prevOwner = window.localStorage.getItem(OWNER_KEY);
      // Account switch isolation: never carry another user's cached appearance across Google accounts
      if (prevOwner && prevOwner !== userId) {
        window.localStorage.removeItem(STORAGE_KEY);
        localUpdatedAt = 0;
        setAppearance(DEFAULT_STATE);
      }
      window.localStorage.setItem(OWNER_KEY, userId);

      const res = await supabase
        .from("profiles")
        .select("appearance_preferences")
        .eq("id", userId)
        .maybeSingle();
      const remote = res.data?.appearance_preferences as Partial<AppearanceState> | null | undefined;
      if (remote && Number(remote.updatedAtMs ?? 0) >= localUpdatedAt) {
        const def = resolveThemeDefinition(remote.appThemeId);
        const next: AppearanceState = {
          appThemeId: def.id,
          themeVariant: remote.themeVariant ?? "SIGNATURE",
          decorativeAnimationsEnabled: remote.decorativeAnimationsEnabled ?? true,
          updatedAtMs: Number(remote.updatedAtMs ?? Date.now()),
        };
        setAppearance(next);
        try {
          window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
        } catch {
          // Ignore quota errors
        }
      }
    };

    supabase.auth.getUser().then(({ data }) => {
      if (data.user) {
        void syncForUser(data.user.id);
      }
    });

    const { data: sub } = supabase.auth.onAuthStateChange((_event, session) => {
      if (session?.user) {
        void syncForUser(session.user.id);
      } else {
        window.localStorage.removeItem(OWNER_KEY);
      }
    });

    return () => {
      sub.subscription.unsubscribe();
    };
  }, []);

  const persistAppearance = useCallback((next: AppearanceState) => {
    setAppearance(next);
    if (typeof window !== "undefined") {
      try {
        window.localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore quota errors
      }
    }
    const supabase = getSupabaseBrowserClient();
    if (supabase) {
      supabase.auth.getUser().then(async ({ data }) => {
        if (!data.user) return;
        window.localStorage.setItem(OWNER_KEY, data.user.id);
        await supabase.from("profiles").upsert(
          {
            id: data.user.id,
            appearance_preferences: {
              ...next,
              scrollIslandInheritTheme: true,
              scrollIslandCustomThemeId: next.appThemeId,
              wrappedExportInheritTheme: true,
              wrappedExportThemeId: next.appThemeId,
            },
            updated_at: new Date().toISOString(),
          },
          { onConflict: "id" }
        );
      });
    }
  }, []);

  const setAppThemeId = useCallback(
    (appThemeId: WrappizThemeId) => {
      persistAppearance({ ...appearance, appThemeId, updatedAtMs: Date.now() });
    },
    [appearance, persistAppearance]
  );

  const setThemeVariant = useCallback(
    (themeVariant: WrappizThemeVariant) => {
      persistAppearance({ ...appearance, themeVariant, updatedAtMs: Date.now() });
    },
    [appearance, persistAppearance]
  );

  const setDecorativeAnimationsEnabled = useCallback(
    (decorativeAnimationsEnabled: boolean) => {
      persistAppearance({ ...appearance, decorativeAnimationsEnabled, updatedAtMs: Date.now() });
    },
    [appearance, persistAppearance]
  );

  const restoreDefaults = useCallback(() => {
    persistAppearance({ ...DEFAULT_STATE, updatedAtMs: Date.now() });
  }, [persistAppearance]);

  const theme = useMemo(() => resolveThemeDefinition(appearance.appThemeId), [appearance.appThemeId]);
  const palette = useMemo(
    () => resolveThemePalette(theme, appearance.themeVariant, systemDark),
    [theme, appearance.themeVariant, systemDark]
  );

  useEffect(() => {
    if (typeof document === "undefined") return;
    const root = document.documentElement;
    root.style.setProperty("--wz-bg", palette.bg);
    root.style.setProperty("--wz-surface", palette.surface);
    root.style.setProperty("--wz-surface-alt", palette.surfaceAlt);
    root.style.setProperty("--wz-hero-bg", palette.heroBg);
    root.style.setProperty("--wz-primary", palette.primary);
    root.style.setProperty("--wz-on-primary", palette.onPrimary);
    root.style.setProperty("--wz-secondary", palette.secondary);
    root.style.setProperty("--wz-accent-text", palette.accentText);
    root.style.setProperty("--wz-wrapped-bg", palette.wrappedBg);
    root.style.setProperty("--wz-wrapped-accent", palette.wrappedAccent);
    root.style.setProperty("--wz-text", palette.text);
    root.style.setProperty("--wz-muted", palette.muted);
    root.style.setProperty("--wz-border", palette.border);
    root.style.setProperty("--wz-radius", `${theme.cardRadiusPx}px`);
    root.style.setProperty("--wz-border-width", `${theme.borderWidthPx}px`);
    root.style.setProperty("--wz-font-display", theme.displayFont);
    root.style.setProperty("--wz-font-body", theme.bodyFont);
    root.style.setProperty("--wz-font-stats", theme.statsFont);
    root.style.setProperty(
      "--wz-shadow",
      theme.offsetShadow ? `4px 4px 0px ${palette.border}` : "0 12px 32px -12px rgba(0, 0, 0, 0.14)"
    );
    root.classList.toggle("dark", palette.isDark);
  }, [palette, theme]);

  const value = useMemo<ThemeContextValue>(
    () => ({
      appearance,
      theme,
      palette,
      setAppThemeId,
      setThemeVariant,
      setDecorativeAnimationsEnabled,
      restoreDefaults,
    }),
    [appearance, theme, palette, setAppThemeId, setThemeVariant, setDecorativeAnimationsEnabled, restoreDefaults]
  );

  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export function useWrappizTheme(): ThemeContextValue {
  const ctx = useContext(ThemeContext);
  if (!ctx) {
    const def = resolveThemeDefinition(DEFAULT_THEME_ID);
    const pal = resolveThemePalette(def, "SIGNATURE", false);
    return {
      appearance: DEFAULT_STATE,
      theme: def,
      palette: pal,
      setAppThemeId: () => {},
      setThemeVariant: () => {},
      setDecorativeAnimationsEnabled: () => {},
      restoreDefaults: () => {},
    };
  }
  return ctx;
}
