"use client";

import { useState } from "react";
import Link from "next/link";
import { motion } from "framer-motion";
import { ShieldCheck, Sparkles, Share2, ChevronDown, Smartphone } from "lucide-react";

const faqs = [
  {
    q: "Does ReelWrapped record my screen or audio?",
    a: "Never. ReelWrapped has zero screen capture, zero screenshots, and zero microphone or playback audio recording permissions. It uses Android Accessibility metadata strictly on com.instagram.android.",
  },
  {
    q: "Does it read my Instagram DMs or passwords?",
    a: "No. Direct Messages, conversations, and password fields are explicitly excluded from metadata extraction and debug logs.",
  },
  {
    q: "Can I use ReelWrapped completely offline?",
    a: "Yes. Local-Only mode stores everything in an on-device Room database and generates PNG cards, MP4 stories, and JSON exports without any account or internet connection.",
  },
];

export default function LandingPage() {
  const [openFaq, setOpenFaq] = useState<number | null>(0);

  return (
    <div className="max-w-6xl mx-auto px-4 py-14 space-y-24">
      {/* Hero + Android Preview */}
      <section className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-center">
        <div className="lg:col-span-7 space-y-6">
          <div className="inline-flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-[#17171C] text-xs font-semibold text-[#A78BFA]">
            <span className="w-2 h-2 rounded-full bg-[#4ADE80]" />
            Metadata-Only · Zero Screen Recording
          </div>
          <motion.h1
            initial={{ opacity: 0, y: 14 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45 }}
            className="text-4xl sm:text-6xl font-black tracking-tight leading-[1.05] text-[#F5F5F7]"
          >
            Your Instagram Reels,{" "}
            <span className="text-[#EC4899]">Wrapped.</span>
          </motion.h1>
          <p className="text-base sm:text-lg text-[#92929F] max-w-xl leading-relaxed">
            Discover your Scroll DNA, top creators, Audio Era, and Algorithm Evolution automatically—powered by on-device multilingual NLP without ever recording your screen.
          </p>
          <div className="flex flex-wrap gap-4 pt-2">
            <Link
              href="/dashboard"
              className="px-6 py-3 rounded-full bg-[#A78BFA] text-[#0D0D10] font-bold hover:opacity-90 transition"
            >
              Open Dashboard
            </Link>
            <Link
              href="/wrapped"
              className="px-6 py-3 rounded-full bg-[#17171C] text-[#F5F5F7] font-semibold hover:bg-[#202028] transition"
            >
              Preview 9:16 Wrapped
            </Link>
          </div>
        </div>

        {/* Illustrative Android Preview */}
        <div className="lg:col-span-5 flex justify-center">
          <div className="w-72 rounded-[36px] bg-[#17171C] p-6 border border-[#24242E] space-y-6 shadow-2xl">
            <div className="flex items-center justify-between text-xs text-[#92929F]">
              <span className="font-bold text-[#F5F5F7]">
                Reel<span className="text-[#A78BFA]">Wrapped</span>
              </span>
              <span className="px-2 py-0.5 rounded-full bg-[#0D0D10] text-[#4ADE80] font-semibold">
                Illustrative
              </span>
            </div>
            <div>
              <p className="text-[10px] tracking-widest text-[#92929F] uppercase">Today&apos;s Reels</p>
              <p className="text-5xl font-black text-[#F5F5F7] mt-1">42</p>
              <p className="text-xs font-semibold text-[#EC4899] mt-1">18m 10s scrolling</p>
            </div>
            <div className="h-16 flex items-end gap-2">
              {[35, 55, 40, 80, 65, 95, 70].map((h, idx) => (
                <div
                  key={idx}
                  style={{ height: `${h}%` }}
                  className={`flex-1 rounded-t-md ${idx === 6 ? "bg-[#A78BFA]" : "bg-[#24242E]"}`}
                />
              ))}
            </div>
            <div className="p-3 rounded-2xl bg-[#0D0D10] flex items-center justify-between text-xs">
              <span className="text-[#92929F]">Floating Pill</span>
              <span className="text-[#F5F5F7] font-semibold">● 42 Reels · 18m</span>
            </div>
          </div>
        </div>
      </section>

      {/* Core Pillars */}
      <section className="grid grid-cols-1 md:grid-cols-3 gap-8 border-t border-[#24242E] pt-14">
        <div className="space-y-2">
          <Sparkles className="w-5 h-5 text-[#A78BFA]" />
          <h2 className="text-lg font-bold text-[#F5F5F7]">Scroll DNA &amp; Personality</h2>
          <p className="text-sm text-[#92929F] leading-relaxed">
            Tracks peak hours, session cadence, repeat rates, and multilingual genre shifts across English, Hindi, and Hinglish.
          </p>
        </div>
        <div className="space-y-2">
          <Share2 className="w-5 h-5 text-[#EC4899]" />
          <h2 className="text-lg font-bold text-[#F5F5F7]">9:16 Stories &amp; MP4 Export</h2>
          <p className="text-sm text-[#92929F] leading-relaxed">
            Export high-resolution PNG cards or animated H.264 MP4 stories ready for Instagram Stories, WhatsApp, and Snapchat.
          </p>
        </div>
        <div className="space-y-2">
          <ShieldCheck className="w-5 h-5 text-[#FB923C]" />
          <h2 className="text-lg font-bold text-[#F5F5F7]">Strict Privacy Guardrails</h2>
          <p className="text-sm text-[#92929F] leading-relaxed">
            No screen capture, no audio recording, no unofficial Instagram APIs, and one-tap creator handle hiding on shared cards.
          </p>
        </div>
      </section>

      {/* Install / Android Info */}
      <section className="p-8 rounded-3xl bg-[#17171C] flex flex-col sm:flex-row items-start sm:items-center justify-between gap-6">
        <div className="space-y-2">
          <div className="flex items-center gap-2 text-xs font-semibold text-[#A78BFA] uppercase tracking-wider">
            <Smartphone className="w-4 h-4" /> Android 10+ (API 29+)
          </div>
          <h2 className="text-2xl font-bold text-[#F5F5F7]">Ready for your phone</h2>
          <p className="text-sm text-[#92929F]">
            Build or install <code className="text-[#F5F5F7]">app-debug.apk</code> from the repository&apos;s Android module and enable Accessibility tracking in one tap.
          </p>
        </div>
        <Link
          href="/privacy"
          className="px-5 py-2.5 rounded-full bg-[#0D0D10] text-sm font-semibold text-[#F5F5F7] hover:bg-[#202028] transition shrink-0"
        >
          Read Privacy Guarantee
        </Link>
      </section>

      {/* FAQ */}
      <section className="max-w-3xl space-y-4">
        <h2 className="text-2xl font-bold text-[#F5F5F7]">Frequently Asked Questions</h2>
        <div className="divide-y divide-[#24242E]">
          {faqs.map((item, idx) => (
            <div key={item.q} className="py-4">
              <button
                onClick={() => setOpenFaq(openFaq === idx ? null : idx)}
                className="w-full flex items-center justify-between text-left font-semibold text-[#F5F5F7] text-sm sm:text-base"
              >
                <span>{item.q}</span>
                <ChevronDown
                  className={`w-4 h-4 text-[#92929F] transition-transform ${openFaq === idx ? "rotate-180" : ""}`}
                />
              </button>
              {openFaq === idx && (
                <p className="mt-2 text-sm text-[#92929F] leading-relaxed">{item.a}</p>
              )}
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
