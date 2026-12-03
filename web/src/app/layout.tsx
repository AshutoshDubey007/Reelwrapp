import type { Metadata } from "next";
import Link from "next/link";
import "./globals.css";

export const metadata: Metadata = {
  title: "ReelWrapped — Your Instagram Reels, Understood",
  description:
    "Privacy-first metadata intelligence for Instagram Reels. Zero screen recording, zero audio capture.",
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" className="dark">
      <body className="min-h-screen flex flex-col antialiased bg-[#0D0D10] text-[#F5F5F7]">
        <header className="border-b border-[#24242E] bg-[#0D0D10]/90 backdrop-blur sticky top-0 z-30">
          <nav className="max-w-6xl mx-auto px-4 h-16 flex items-center justify-between">
            <Link href="/" className="text-xl font-extrabold tracking-tight text-[#F5F5F7]">
              Reel<span className="text-[#A78BFA]">Wrapped</span>
            </Link>
            <div className="flex items-center gap-6 text-sm text-[#92929F]">
              <Link href="/dashboard" className="hover:text-[#F5F5F7] transition">Dashboard</Link>
              <Link href="/recaps" className="hover:text-[#F5F5F7] transition">Recaps</Link>
              <Link href="/wrapped" className="hover:text-[#F5F5F7] transition">Wrapped</Link>
              <Link
                href="/auth"
                className="px-4 py-1.5 rounded-full bg-[#A78BFA] text-[#0D0D10] font-bold hover:opacity-90 transition"
              >
                Sign In
              </Link>
            </div>
          </nav>
        </header>
        <main className="flex-1">{children}</main>
        <footer className="border-t border-[#24242E] py-8 text-xs text-[#92929F]">
          <div className="max-w-6xl mx-auto px-4 flex flex-wrap justify-between gap-4">
            <p>ReelWrapped · Metadata-only on-device intelligence · Not affiliated with Instagram or Meta.</p>
            <div className="flex gap-5">
              <Link href="/privacy" className="hover:text-[#F5F5F7]">Privacy Policy</Link>
              <Link href="/terms" className="hover:text-[#F5F5F7]">Terms of Service</Link>
              <Link href="/account/delete" className="hover:text-[#F5F5F7]">Delete Account</Link>
            </div>
          </div>
        </footer>
      </body>
    </html>
  );
}
