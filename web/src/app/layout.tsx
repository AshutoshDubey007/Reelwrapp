import type { Metadata } from "next";
import Link from "next/link";
import { ThemeProvider } from "@/components/ThemeProvider";
import "./globals.css";

const appUrl = process.env.NEXT_PUBLIC_APP_URL || "https://wrappiz.app";

export const metadata: Metadata = {
  metadataBase: new URL(appUrl),
  title: {
    default: "WrappiZ — Your Instagram Reels, Understood",
    template: "%s · WrappiZ",
  },
  description:
    "Privacy-first metadata intelligence for Instagram Reels on Android. Zero screen recording, zero audio capture, 14 customisable UI themes, and Wrapped recaps.",
  openGraph: {
    title: "WrappiZ — Your Instagram Reels, Understood",
    description:
      "Track your Reels Scroll DNA, top creators, Audio Era, and Algorithm Evolution privately on-device.",
    type: "website",
  },
  twitter: {
    card: "summary_large_image",
    title: "WrappiZ — Your Instagram Reels, Understood",
    description:
      "Privacy-first metadata intelligence for Instagram Reels. Zero screen recording, zero audio capture.",
  },
};

// Synchronously sets CSS custom properties from cached preference before first paint to prevent theme flash
const NO_FLASH_BOOTSTRAP = `(function(){try{var r=localStorage.getItem("wrappiz_appearance_v1");if(!r)return;var s=JSON.parse(r);var m={SUNSET_SOCIAL:["#FFF8F3","#FFFFFF","#FFDCC8","#E96649","#FFFFFF","#F47752","#B74C35","#F8EBCB","#D18D36","#30201D","#7D5F53","#ECDDD3"],ELECTRIC_LIME:["#111111","#1B1B1D","#252529","#D4FF3F","#0D0D0E","#A6FF00","#D4FF3F","#1B1B1D","#D4FF3F","#FAFAFA","#A1A1AA","#2D2D33"],NOTHING_OS:["#0B0B0B","#141416","#1D1D20","#FF4747","#FFFFFF","#E4E4E7","#FF4747","#141416","#FF4747","#F4F4F5","#8E8E98","#2B2B30"],AURORA_GLASS:["#090D1C","#121933","#1B2547","#81E9E1","#07101C","#8E7CFF","#81E9E1","#121933","#81E9E1","#ECFEFF","#8FA8C8","#25345E"],SOFT_MINIMALISM:["#F0F3F8","#FFFFFF","#E5ECF7","#6189E8","#FFFFFF","#5B8DEF","#3E63C9","#E5ECF7","#3E63C9","#192234","#64728A","#DCE4F0"]};var p=m[s.appThemeId];if(!p)return;var d=document.documentElement.style;d.setProperty("--wz-bg",p[0]);d.setProperty("--wz-surface",p[1]);d.setProperty("--wz-hero-bg",p[2]);d.setProperty("--wz-primary",p[3]);d.setProperty("--wz-on-primary",p[4]);d.setProperty("--wz-secondary",p[5]);d.setProperty("--wz-accent-text",p[6]);d.setProperty("--wz-wrapped-bg",p[7]);d.setProperty("--wz-wrapped-accent",p[8]);d.setProperty("--wz-text",p[9]);d.setProperty("--wz-muted",p[10]);d.setProperty("--wz-border",p[11]);}catch(e){}})();`;

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="en" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: NO_FLASH_BOOTSTRAP }} />
      </head>
      <body
        className="min-h-screen flex flex-col antialiased"
        style={{ backgroundColor: "var(--wz-bg)", color: "var(--wz-text)" }}
      >
        <ThemeProvider>
          <header
            className="backdrop-blur sticky top-0 z-30"
            style={{
              borderBottom: "1px solid var(--wz-border)",
              backgroundColor: "color-mix(in srgb, var(--wz-bg) 90%, transparent)",
            }}
          >
            <nav className="max-w-6xl mx-auto px-4 min-h-16 py-2 flex flex-wrap items-center justify-between gap-3">
              <Link
                href="/"
                className="text-2xl font-extrabold tracking-tighter"
                style={{
                  color: "var(--wz-text)",
                  fontFamily: '"Bricolage Grotesque", system-ui, sans-serif',
                }}
              >
                Wrappi<span style={{ color: "var(--wz-primary)" }}>Z</span>
              </Link>
              <div
                className="flex flex-wrap items-center gap-4 sm:gap-6 text-sm font-medium"
                style={{ color: "var(--wz-muted)" }}
              >
                <Link href="/dashboard" className="hover:opacity-80 transition">
                  Dashboard
                </Link>
                <Link href="/recaps" className="hover:opacity-80 transition">
                  Recaps
                </Link>
                <Link href="/wrapped" className="hover:opacity-80 transition">
                  Wrapped
                </Link>
                <Link
                  href="/auth"
                  className="px-4 py-1.5 rounded-full font-semibold hover:opacity-90 transition"
                  style={{
                    backgroundColor: "var(--wz-primary)",
                    color: "var(--wz-on-primary)",
                  }}
                >
                  Sign In
                </Link>
              </div>
            </nav>
          </header>
          <main className="flex-1">{children}</main>
          <footer
            className="py-8 text-xs"
            style={{
              borderTop: "1px solid var(--wz-border)",
              color: "var(--wz-muted)",
            }}
          >
            <div className="max-w-6xl mx-auto px-4 flex flex-wrap justify-between gap-4">
              <p>WrappiZ · Metadata-only on-device intelligence · Not affiliated with Instagram or Meta.</p>
              <div className="flex flex-wrap gap-5">
                <Link href="/privacy" className="hover:opacity-80">
                  Privacy Policy
                </Link>
                <Link href="/terms" className="hover:opacity-80">
                  Terms of Service
                </Link>
                <Link href="/account/delete" className="hover:opacity-80">
                  Delete Account
                </Link>
              </div>
            </div>
          </footer>
        </ThemeProvider>
      </body>
    </html>
  );
}
