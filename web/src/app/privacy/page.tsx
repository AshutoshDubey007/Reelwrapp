export default function PrivacyPolicyPage() {
  return (
    <div className="max-w-3xl mx-auto px-4 py-12 space-y-6 text-sm text-zinc-300 leading-relaxed">
      <h1 className="text-3xl font-bold text-white">Privacy Policy — ReelWrapped</h1>
      <p>Effective Date: December 3, 2026</p>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">1. What ReelWrapped Collects</h2>
        <p>
          With your explicit consent, ReelWrapped uses Android AccessibilityService strictly on{" "}
          <code>com.instagram.android</code> to detect Reels transitions and extract visible Reel metadata
          (creator handle, caption, hashtags, audio title/artist, and accessible descriptions).
        </p>
      </section>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">2. What ReelWrapped Never Collects</h2>
        <p>
          ReelWrapped never captures screenshots, screen recordings, video frames, microphone audio,
          playback audio, Instagram passwords, session cookies, private messages (DMs), or content from other apps.
        </p>
      </section>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">3. Local-Only Mode & Deletion</h2>
        <p>
          All processing happens on-device by default. Cloud sync is strictly opt-in. You may export
          your data as JSON or delete all local and cloud records at any time.
        </p>
      </section>
    </div>
  );
}
