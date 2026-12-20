"use client";

import { AudioLines, Brain, KeyRound, LayoutDashboard, LogOut, Mic, Smartphone } from "lucide-react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useState, type ReactNode } from "react";

import { AndroidModalButton } from "@/components/AndroidModalButton";
import { Logo, PageBackground } from "@/components/ui";

const nav = [
  { href: "/dashboard", label: "Обзор", icon: LayoutDashboard },
  { href: "/android", label: "Android", icon: Smartphone },
  { href: "/commands", label: "Команды", icon: Mic },
  { href: "/memory", label: "Память", icon: Brain },
  { href: "/playground", label: "Консоль", icon: AudioLines },
  { href: "/api", label: "API", icon: KeyRound },
];

const mobileNav = nav.filter((item) => item.href !== "/api");

export function AppShell({ user, children }: { user: { name: string; email: string }; children: ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const [loading, setLoading] = useState(false);

  async function logout() {
    setLoading(true);
    try {
      await fetch("/api/auth/logout", { method: "POST" });
      router.push("/");
      router.refresh();
    } finally {
      setLoading(false);
    }
  }

  function isActive(href: string) {
    return pathname === href || pathname.startsWith(`${href}/`);
  }

  return (
    <div className="relative min-h-screen bg-ink text-white">
      <PageBackground />

      <aside className="fixed inset-y-0 left-0 z-40 hidden w-64 flex-col border-r border-white/8 bg-ink-soft/70 px-4 py-6 backdrop-blur-xl lg:flex">
        <div className="px-2">
          <Logo />
        </div>

        <nav className="mt-8 space-y-1">
          {nav.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className={`flex items-center gap-3 rounded-xl border px-3 py-2.5 text-sm font-semibold transition ${
                isActive(item.href)
                  ? "border-white/12 bg-white/[0.08] text-white"
                  : "border-transparent text-mist hover:bg-white/[0.05] hover:text-white"
              }`}
            >
              <item.icon size={17} className={isActive(item.href) ? "text-violet-300" : "text-white/40"} />
              <span>{item.label}</span>
              {item.href === "/android" && (
                <span className="ml-auto rounded-full border border-violet-400/30 bg-violet-500/15 px-2 py-0.5 text-[10px] font-bold text-violet-200">
                  APK
                </span>
              )}
            </Link>
          ))}
        </nav>

        <div className="mt-auto space-y-2">
          <div className="rounded-xl border border-white/8 bg-white/[0.03] px-3 py-2.5">
            <p className="truncate text-xs font-semibold text-white">{user.name}</p>
            <p className="truncate text-[11px] text-white/35">{user.email}</p>
          </div>
          <button
            type="button"
            onClick={logout}
            disabled={loading}
            className="flex w-full items-center gap-3 rounded-xl border border-transparent px-3 py-2.5 text-sm font-semibold text-mist transition hover:bg-white/[0.05] hover:text-white disabled:opacity-50"
          >
            <LogOut size={17} className="text-white/40" />
            {loading ? "Выходим…" : "Выйти"}
          </button>
        </div>
      </aside>

      <header className="sticky top-0 z-40 flex items-center justify-between border-b border-white/8 bg-ink/85 px-4 py-3 backdrop-blur-xl lg:hidden">
        <Logo />
        <div className="flex items-center gap-2">
          <AndroidModalButton className="inline-flex items-center gap-1.5 rounded-lg border border-violet-400/30 bg-violet-500/15 px-2.5 py-1.5 text-xs font-semibold text-violet-100 transition hover:bg-violet-500/25">
            <Smartphone size={14} />
            APK
          </AndroidModalButton>
          <span className="hidden text-xs text-mist sm:block">{user.name}</span>
          <button
            type="button"
            onClick={logout}
            disabled={loading}
            className="rounded-lg border border-white/10 bg-white/[0.04] p-2 text-mist transition hover:text-white disabled:opacity-50"
            aria-label="Выйти"
          >
            <LogOut size={16} />
          </button>
        </div>
      </header>

      <main className="relative px-4 pb-28 pt-6 sm:px-6 lg:pb-12 lg:pl-72 lg:pr-8 lg:pt-8">
        <div className="mx-auto max-w-5xl">{children}</div>
      </main>

      <nav className="fixed inset-x-0 bottom-0 z-50 border-t border-white/8 bg-ink-soft/95 backdrop-blur-xl lg:hidden">
        <div className="mx-auto flex max-w-md items-stretch justify-between px-1 pb-[env(safe-area-inset-bottom)]">
          {mobileNav.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className={`flex flex-1 flex-col items-center gap-1 py-2.5 text-[10px] font-semibold transition ${
                isActive(item.href) ? "text-violet-300" : "text-white/40 hover:text-white/70"
              }`}
            >
              <item.icon size={19} />
              {item.label}
            </Link>
          ))}
        </div>
      </nav>
    </div>
  );
}
