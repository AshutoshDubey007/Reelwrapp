"use client";

import { useState } from "react";
import { motion, AnimatePresence } from "framer-motion";

const slideTemplates = [
  {
    title: "Your Annual ReelWrapped",
    accent: "#8B5CF6",
    body: "Connect your synced Supabase account to animate your real annual Reels totals, Scroll DNA, Reel Personality, Audio Era, and Algorithm Evolution.",
  },
  {
    title: "Scroll DNA",
    accent: "#EC4899",
    body: "Displays your real peak scrolling hour, peak weekday, and session cadence from tracked Android sessions.",
  },
  {
    title: "Metadata Coverage Transparency",
    accent: "#F97316",
    body: "Every card displays exact Creator, Caption, Audio, and Genre coverage percentages alongside your top rankings.",
  },
];

export default function WrappedPage() {
  const [index, setIndex] = useState(0);
  const slide = slideTemplates[index];

  return (
    <div className="max-w-md mx-auto px-4 py-12 space-y-6">
      <AnimatePresence mode="wait">
        <motion.div
          key={index}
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
              {index + 1} / {slideTemplates.length}
            </span>
            <button
              onClick={() => setIndex((i) => Math.min(slideTemplates.length - 1, i + 1))}
              disabled={index === slideTemplates.length - 1}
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
