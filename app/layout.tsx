import type { Metadata, Viewport } from "next";
import "@fontsource/noto-sans-devanagari/400.css";
import "@fontsource/noto-sans-devanagari/500.css";
import "@fontsource/noto-sans-devanagari/600.css";
import "@fontsource/noto-sans-devanagari/700.css";
import "./globals.css";

export const metadata: Metadata = {
  title: "Dharti360",
  description: "Dharti360 — The khata that can't lie. Agricultural equipment rental operations.",
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#714B67",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className="h-full antialiased">
      <body className="min-h-full bg-[var(--dharti-surface-muted)] text-[var(--dharti-text)]">
        {children}
      </body>
    </html>
  );
}
