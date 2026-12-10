"use client";

import { useState } from "react";
import Link from "next/link";
import { ShieldCheck, Sparkles, Share2, ChevronDown, Smartphone, Palette, RotateCcw } from "lucide-react";
import { useWrappizTheme } from "@/components/ThemeProvider";
import { resolveThemePalette, WRAPPIZ_THEMES, type WrappizThemeId } from "@/lib/themes";

const faqs = [
  {
    q: "Does WrappiZ record my screen or audio?",
    a: "Never. WrappiZ has zero screen capture, zero screenshots, and zero microphone or playback audio recording permissions. It uses Android Accessibility metadata strictly scoped to com.instagram.android.",
  },
  {
    q: "Does it read my Instagram DMs or passwords?",
    a: "No. Direct Messages, conversations, and password fields are explicitly excluded from metadata extraction and debug logs.",
  },
  {
    q: "Can I use WrappiZ completely offline?",
    a: "Yes. Local-Only mode stores everything in an on-device Room database and generates PNG cards, 9:16 MP4 stories, and JSON exports without any account or internet connection.",
  },
  {
    q: "Are all 14 UI themes completely free?",
    a: "Yes. All 14 WrappiZ themes — led by Sunset Social with Bricolage Grotesque typography — are unlocked for every user with zero subscriptions.",
  },
];

export default function LandingPage() {
  const [openFaq, setOpenFaq] = useState<number | null>(0);
  const [toneFilter, setToneFilter] = useState<"ALL" | "LIGHT" | "DARK">("ALL");
  const { appearance, theme, palette, setAppThemeId, setThemeVariant, restoreDefaults } = useWrappizTheme();
  const [previewThemeId, setPreviewThemeId] = useState<WrappizThemeId | null>(null);

  const mockupDef = previewThemeId
    ? WRAPPIZ_THEMES.find((t) => t.id === previewThemeId) ?? theme
    : theme;
  const mockupPalette = previewThemeId
    ? resolveThemePalette(mockupDef, appearance.themeVariant, palette.isDark)
    : palette;

  const visibleThemes = WRAPPIZ_THEMES.filter((item) => {
    if (toneFilter === "LIGHT") return !item.defaultDark;
    if (toneFilter === "DARK") return item.defaultDark;
    return true;
  });

  return (
    <div className="max-w-6xl mx-auto px-4 py-14 space-y-20">
      {/* Sunset Social Hero + Interactive Application Preview */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-center">
        <div className="lg:col-span-7 space-y-6">
          <div
            className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full text-xs font-medium"
            style={{
              backgroundColor: "var(--wz-surface)",
              border: "1px solid var(--wz-border)",
              color: "var(--wz-accent-text)",
            }}
          >
            <span className="w-2 h-2 rounded-full bg-emerald-600" />
            Metadata-Only · Zero Screen Recording · {theme.name}
          </div>
          <h1
            className="text-4xl sm:text-6xl font-extrabold tracking-tight leading-[1.04]"
            style={{ color: "var(--wz-text)", fontFamily: "var(--wz-font-display)" }}
          >
            Your Instagram Reels,{" "}
            <span style={{ color: "var(--wz-primary)" }}>Wrapped.</span>
          </h1>
          <p className="text-base sm:text-lg max-w-xl leading-relaxed" style={{ color: "var(--wz-muted)" }}>
            Automatic Reels tracking on Android paired with personalised Wrapped storytelling, Scroll Island, and 14
            customisable visual themes led by Sunset Social.
          </p>
          <div className="flex flex-wrap gap-4 pt-2">
            <Link
              href="/dashboard"
              className="px-6 py-3 rounded-full font-semibold hover:opacity-90 transition"
              style={{
                backgroundColor: "var(--wz-primary)",
                color: "var(--wz-on-primary)",
              }}
            >
              Open Dashboard
            </Link>
            <Link
              href="/wrapped"
              className="px-6 py-3 rounded-full font-semibold hover:opacity-85 transition"
              style={{
                backgroundColor: "var(--wz-wrapped-bg)",
                color: "var(--wz-text)",
                border: "1px solid var(--wz-border)",
              }}
            >
              That&apos;s so you. · Wrapped Preview
            </Link>
          </div>
        </div>

        {/* Live Theme-Responsive App Mockup (Illustrative Preview Data) */}
        <div className="lg:col-span-5 flex justify-center">
          <div
            className="w-80 p-5 space-y-4 transition-all duration-300"
            style={{
              backgroundColor: mockupPalette.bg,
              color: mockupPalette.text,
              borderRadius: `${mockupDef.cardRadiusPx + 6}px`,
              border: `${mockupDef.borderWidthPx}px solid ${mockupPalette.border}`,
              boxShadow: mockupDef.offsetShadow
                ? `6px 6px 0px ${mockupPalette.border}`
                : "0 20px 50px -20px rgba(48, 32, 29, 0.2)",
              fontFamily: mockupDef.bodyFont,
            }}
          >
            <div className="flex items-center justify-between text-xs">
              <span
                className="text-base font-extrabold tracking-tight"
                style={{ fontFamily: '"Bricolage Grotesque", sans-serif' }}
              >
                Wrappi<span style={{ color: mockupPalette.primary }}>Z</span>
              </span>
              <span
                className="px-2.5 py-0.5 rounded-full text-[10px] font-semibold"
                style={{
                  backgroundColor: mockupPalette.surface,
                  color: mockupPalette.accentText,
                  border: `1px solid ${mockupPalette.border}`,
                }}
              >
                {mockupDef.name}
              </span>
            </div>

            {/* Layered Peach Hero Container */}
            <div
              className="relative overflow-hidden p-4 space-y-1.5"
              style={{
                backgroundColor: mockupPalette.heroBg,
                borderRadius: `${mockupDef.cardRadiusPx}px`,
                border: `1px solid ${mockupPalette.border}`,
              }}
            >
              <div
                className="absolute -right-6 -bottom-6 w-28 h-28 rounded-full opacity-55 pointer-events-none"
                style={{ backgroundColor: mockupPalette.secondary }}
              />
              <p className="text-[10px] tracking-widest uppercase font-medium" style={{ color: mockupPalette.accentText }}>
                Sample Today · Preview
              </p>
              <p
                className="text-5xl font-extrabold tabular-nums relative z-10"
                style={{ fontFamily: mockupDef.statsFont, color: mockupPalette.text }}
              >
                42
              </p>
              <p className="text-xs font-semibold relative z-10" style={{ color: mockupPalette.accentText }}>
                18m est. scrolling · Sample view
              </p>
            </div>

            {/* Scroll Island Capsule */}
            <div
              className="px-3.5 py-2 rounded-full flex items-center justify-between text-xs"
              style={{
                backgroundColor: mockupPalette.surface,
                border: `1px solid ${mockupPalette.border}`,
              }}
            >
              <span style={{ color: mockupPalette.muted }}>Scroll Island</span>
              <span className="font-semibold" style={{ color: mockupPalette.primary }}>
                ● 42 Reels · 18m
              </span>
            </div>

            {/* Warm Yellow Wrapped Snippet */}
            <div
              className="p-3.5 space-y-1"
              style={{
                backgroundColor: mockupPalette.wrappedBg,
                borderRadius: `${Math.max(mockupDef.cardRadiusPx - 6, 10)}px`,
                border: `1px solid ${mockupPalette.border}`,
              }}
            >
              <p className="text-[10px] font-semibold uppercase tracking-wider" style={{ color: mockupPalette.wrappedAccent }}>
                Wrapped Preview
              </p>
              <p className="text-sm font-extrabold" style={{ fontFamily: mockupDef.displayFont }}>
                That&apos;s so you.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* 14 Themes Interactive Showcase */}
      <section className="space-y-6 border-t pt-14" style={{ borderColor: "var(--wz-border)" }}>
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="space-y-1.5">
            <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider" style={{ color: "var(--wz-accent-text)" }}>
              <Palette className="w-4 h-4" />
              Make it yours
            </div>
            <h2 className="text-2xl sm:text-3xl font-extrabold" style={{ fontFamily: "var(--wz-font-display)" }}>
              14 styles. One WrappiZ.
            </h2>
            <p className="text-sm" style={{ color: "var(--wz-muted)" }}>
              Sunset Social is the signature default. Preview or switch across all 14 typography-distinct themes—every single one is free.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {(["ALL", "LIGHT", "DARK"] as const).map((f) => {
              const active = toneFilter === f;
              return (
                <button
                  key={f}
                  type="button"
                  onClick={() => setToneFilter(f)}
                  className="px-3 py-1.5 rounded-full text-xs font-semibold transition"
                  style={{
                    backgroundColor: active ? "var(--wz-text)" : "var(--wz-surface)",
                    color: active ? "var(--wz-surface)" : "var(--wz-muted)",
                    border: "1px solid var(--wz-border)",
                  }}
                >
                  {f === "ALL" ? "All 14" : f === "LIGHT" ? "Light Styles" : "Dark Styles"}
                </button>
              );
            })}
            {(["SIGNATURE", "LIGHT", "DARK"] as const).map((variant) => {
              const active = appearance.themeVariant === variant;
              return (
                <button
                  key={variant}
                  type="button"
                  onClick={() => setThemeVariant(variant)}
                  className="px-3 py-1.5 rounded-full text-xs font-semibold transition"
                  style={{
                    backgroundColor: active ? "var(--wz-primary)" : "var(--wz-surface)",
                    color: active ? "var(--wz-on-primary)" : "var(--wz-muted)",
                    border: "1px solid var(--wz-border)",
                  }}
                >
                  {variant === "SIGNATURE" ? "Signature" : variant === "LIGHT" ? "Light" : "Dark"}
                </button>
              );
            })}
            <button
              type="button"
              onClick={() => {
                setPreviewThemeId(null);
                restoreDefaults();
              }}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-semibold"
              style={{
                backgroundColor: "var(--wz-surface)",
                color: "var(--wz-muted)",
                border: "1px solid var(--wz-border)",
              }}
            >
              <RotateCcw className="w-3.5 h-3.5" />
              Restore Sunset Social
            </button>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-3.5">
          {visibleThemes.map((item) => {
            const pal = resolveThemePalette(item, appearance.themeVariant, palette.isDark);
            const selected = appearance.appThemeId === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onMouseEnter={() => setPreviewThemeId(item.id)}
                onMouseLeave={() => setPreviewThemeId(null)}
                onClick={() => setAppThemeId(item.id)}
                className="text-left p-4 transition-transform hover:-translate-y-0.5"
                style={{
                  backgroundColor: item.id === "SUNSET_SOCIAL" ? pal.heroBg : pal.surface,
                  color: pal.text,
                  fontFamily: item.displayFont,
                  borderRadius: `${item.cardRadiusPx}px`,
                  border: selected
                    ? `2px solid ${pal.primary}`
                    : `${item.borderWidthPx}px solid ${pal.border}`,
                  boxShadow: item.offsetShadow ? `3px 3px 0px ${pal.border}` : "none",
                }}
              >
                <div className="flex items-center justify-between mb-2">
                  <div className="flex items-center gap-1.5">
                    <span className="w-3 h-3 rounded-full" style={{ backgroundColor: pal.bg, border: `1px solid ${pal.border}` }} />
                    <span className="w-3 h-3 rounded-full" style={{ backgroundColor: pal.primary }} />
                    <span className="w-3 h-3 rounded-full" style={{ backgroundColor: pal.secondary }} />
                  </div>
                  <div className="flex items-center gap-1">
                    {item.id === "SUNSET_SOCIAL" && (
                      <span
                        className="px-2 py-0.5 rounded-full text-[10px] font-bold"
                        style={{ backgroundColor: pal.surface, color: pal.accentText }}
                      >
                        Default
                      </span>
                    )}
                    {selected && (
                      <span
                        className="px-2 py-0.5 rounded-full text-[10px] font-bold"
                        style={{ backgroundColor: pal.primary, color: pal.onPrimary }}
                      >
                        Active
                      </span>
                    )}
                  </div>
                </div>
                <p className="text-sm font-bold">{item.name}</p>
                <p className="text-xs mt-0.5" style={{ color: pal.muted, fontFamily: item.bodyFont }}>
                  {item.identity}
                </p>
              </button>
            );
          })}
        </div>
      </section>

      {/* Core Pillars */}
      <section className="grid grid-cols-1 md:grid-cols-3 gap-8 border-t pt-14" style={{ borderColor: "var(--wz-border)" }}>
        <div className="space-y-2">
          <Sparkles className="w-5 h-5" style={{ color: "var(--wz-primary)" }} />
          <h2 className="text-lg font-bold">Automatic Reels Intelligence</h2>
          <p className="text-sm leading-relaxed" style={{ color: "var(--wz-muted)" }}>
            Detects confirmed Reels transitions on Android with offline multilingual NLP across English, Hindi, and Hinglish.
          </p>
        </div>
        <div className="space-y-2">
          <Share2 className="w-5 h-5" style={{ color: "var(--wz-wrapped-accent)" }} />
          <h2 className="text-lg font-bold">9:16 Stories &amp; MP4 Export</h2>
          <p className="text-sm leading-relaxed" style={{ color: "var(--wz-muted)" }}>
            Export crisp PNG cards, 9:16 Stories, or animated H.264 MP4 recaps with custom typography baked right onto Canvas.
          </p>
        </div>
        <div className="space-y-2">
          <ShieldCheck className="w-5 h-5" style={{ color: "var(--wz-accent-text)" }} />
          <h2 className="text-lg font-bold">Strict Privacy Guardrails</h2>
          <p className="text-sm leading-relaxed" style={{ color: "var(--wz-muted)" }}>
            No screen recording, no audio capture, no Instagram login, no payment-app inspection, and creator handles hidden by default.
          </p>
        </div>
      </section>

      {/* Android Callout */}
      <section
        className="p-8 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-6"
        style={{
          backgroundColor: "var(--wz-hero-bg)",
          borderRadius: "var(--wz-radius)",
          border: "1px solid var(--wz-border)",
        }}
      >
        <div className="space-y-2">
          <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider" style={{ color: "var(--wz-accent-text)" }}>
            <Smartphone className="w-4 h-4" />
            Android-First Architecture
          </div>
          <h2 className="text-2xl font-bold" style={{ fontFamily: "var(--wz-font-display)" }}>
            Private on-device tracking with optional Google cloud sync
          </h2>
          <p className="text-sm max-w-xl" style={{ color: "var(--wz-text)" }}>
            Your Reels history and theme preferences stay on-device by default and only synchronise via Supabase Row Level Security if you explicitly sign in with Google.
          </p>
        </div>
        <Link
          href="/privacy"
          className="px-5 py-2.5 rounded-full text-sm font-semibold transition whitespace-nowrap"
          style={{
            backgroundColor: "var(--wz-surface)",
            color: "var(--wz-text)",
            border: "1px solid var(--wz-border)",
          }}
        >
          Read Privacy Policy
        </Link>
      </section>

      {/* FAQ Accordion */}
      <section className="space-y-4">
        <h2 className="text-2xl font-bold" style={{ fontFamily: "var(--wz-font-display)" }}>
          Frequently Asked Questions
        </h2>
        <div className="space-y-3">
          {faqs.map((item, idx) => {
            const open = openFaq === idx;
            return (
              <div key={item.q} className="wz-card overflow-hidden">
                <button
                  type="button"
                  onClick={() => setOpenFaq(open ? null : idx)}
                  className="w-full px-5 py-4 flex items-center justify-between text-left text-sm font-semibold"
                >
                  <span>{item.q}</span>
                  <ChevronDown
                    className={`w-4 h-4 transition-transform ${open ? "rotate-180" : ""}`}
                    style={{ color: "var(--wz-muted)" }}
                  />
                </button>
                {open && (
                  <p className="px-5 pb-4 text-sm leading-relaxed" style={{ color: "var(--wz-muted)" }}>
                    {item.a}
                  </p>
                )}
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}
