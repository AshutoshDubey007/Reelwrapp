export default function PrivacyPolicyPage() {
  return (
    <div className="max-w-3xl mx-auto px-4 py-12 space-y-6 text-sm text-zinc-300 leading-relaxed">
      <h1 className="text-3xl font-bold text-white">Privacy Policy — WrappiZ</h1>
      <p>Effective Date: December 10, 2026</p>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">1. What WrappiZ Collects (Metadata-Only)</h2>
        <p>
          With your prominent disclosure and affirmative consent, WrappiZ uses Android{" "}
          <code>AccessibilityService</code> strictly scoped to <code>com.instagram.android</code> to detect
          Reels transitions and extract visible Reel metadata (creator handle, caption, hashtags,
          audio title/artist, and accessible descriptions).
        </p>
      </section>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">2. What WrappiZ Never Collects</h2>
        <p>
          WrappiZ never captures screenshots, screen recordings, video frames, microphone audio,
          playback audio, Instagram passwords, session cookies, private messages (DMs), payment apps,
          or content from unrelated applications.
        </p>
      </section>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">3. Google Sign-In &amp; Cloud Sync (No Instagram Login)</h2>
        <p>
          Local-only tracking works completely offline without an account. If you opt into cloud backup and
          multi-device Wrapped recaps via Google Sign-In, only metadata summaries are stored under Row Level
          Security. WrappiZ never asks for Instagram login, Meta OAuth tokens, or session cookies.
        </p>
      </section>
      <section className="space-y-2">
        <h2 className="text-lg font-semibold text-white">4. Export &amp; Deletion</h2>
        <p>
          You may export your data as JSON or delete all local records inside the Android app, and delete
          all cloud-synced records at any time from the{" "}
          <a href="/account/delete" className="text-[#A78BFA] underline">
            Account Deletion
          </a>{" "}
          page.
        </p>
      </section>
    </div>
  );
}
