import type { Metadata, Viewport } from "next";
import type { ReactNode } from "react";
import "./globals.css";

export const metadata: Metadata = {
  title: {
    default: "Орион — голосовой ассистент для Android",
    template: "%s · Орион",
  },
  description:
    "Голосовой помощник для Android с открытым REST API. Настройте команды, память ассистента и вызывайте его из других приложений.",
  keywords: ["Орион", "Orion", "голосовой ассистент", "Android", "API", "Next.js", "PostgreSQL"],
};

export const viewport: Viewport = {
  themeColor: "#07070c",
  width: "device-width",
  initialScale: 1,
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="ru">
      <head>
        <link rel="preconnect" href="https://fonts.googleapis.com" />
        <link rel="preconnect" href="https://fonts.gstatic.com" crossOrigin="anonymous" />
        <link
          href="https://fonts.googleapis.com/css2?family=Manrope:wght@400;500;600;700;800&family=JetBrains+Mono:wght@400;500&display=swap"
          rel="stylesheet"
        />
      </head>
      <body className="bg-ink text-white antialiased">{children}</body>
    </html>
  );
}
