import { Brain, Database, KeyRound, Shield, Smartphone } from "lucide-react";
import { redirect } from "next/navigation";

import { AndroidModalButton } from "@/components/AndroidModalButton";
import { AuthForm } from "@/components/AuthForm";
import { VoiceOrb } from "@/components/VoiceOrb";
import { Logo } from "@/components/ui";
import { getSessionUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

export default async function AuthPage({
  searchParams,
}: {
  searchParams: Promise<{ mode?: string }>;
}) {
  const user = await getSessionUser();
  if (user) redirect("/dashboard");

  const params = await searchParams;
  const initialMode = params.mode === "signup" ? "signup" : "login";

  return (
    <div className="relative min-h-screen overflow-hidden bg-ink">
      <div aria-hidden className="pointer-events-none fixed inset-0 overflow-hidden">
        <div className="absolute inset-0 grid-lines opacity-70" />
        <div className="absolute -left-32 top-[-8rem] h-[30rem] w-[30rem] rounded-full bg-violet-600/25 blur-[130px]" />
        <div className="absolute bottom-[-10rem] right-[-6rem] h-[26rem] w-[26rem] rounded-full bg-cyan-500/15 blur-[130px]" />
      </div>

      <div className="relative mx-auto grid min-h-screen max-w-6xl lg:grid-cols-[1.05fr_0.95fr]">
        <div className="hidden flex-col justify-between py-10 pr-10 lg:flex">
          <div className="flex items-center justify-between gap-4">
            <Logo />
            <AndroidModalButton className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-3.5 py-2 text-xs font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]">
              <Smartphone size={15} className="text-violet-300" />
              Скачать Android APK
            </AndroidModalButton>
          </div>
          <div>
            <div className="flex justify-start">
              <VoiceOrb size={200} />
            </div>
            <h2 className="mt-6 max-w-md text-3xl font-extrabold leading-tight tracking-tight">
              Ваш помощник. <span className="text-gradient">Ваши данные.</span>
            </h2>
            <p className="mt-3 max-w-md text-sm leading-relaxed text-mist">
              Голосовой помощник для Android с открытым API: настраивайте команды и память, а другие приложения
              вызывают его через Bearer-ключ.
            </p>
            <ul className="mt-7 space-y-3">
              {[
                { icon: Shield, text: "Пароль хешируется bcrypt, сессия — httpOnly-cookie" },
                { icon: Database, text: "Команды и память хранятся в PostgreSQL" },
                { icon: KeyRound, text: "API-ключ создаётся сразу при регистрации" },
                { icon: Brain, text: "Память доступна через GET /api/v1/memory" },
              ].map((item) => (
                <li key={item.text} className="flex items-center gap-3 text-sm text-mist">
                  <span className="flex h-8 w-8 items-center justify-center rounded-lg border border-white/10 bg-white/[0.04] text-violet-300">
                    <item.icon size={15} />
                  </span>
                  {item.text}
                </li>
              ))}
            </ul>
          </div>
          <p className="text-[11px] text-white/25">Орион · голосовой помощник для Android</p>
        </div>

        <div className="flex flex-col items-center justify-center px-5 py-10 sm:px-8">
          <div className="mb-8 flex w-full max-w-md items-center justify-between gap-3 lg:hidden">
            <Logo />
            <AndroidModalButton className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-3 py-2 text-xs font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]">
              <Smartphone size={14} className="text-violet-300" />
              Android APK
            </AndroidModalButton>
          </div>
          <AuthForm initialMode={initialMode} />
        </div>
      </div>
    </div>
  );
}
