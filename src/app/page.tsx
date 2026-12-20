import Link from "next/link";
import { ANDROID_RELEASE } from "@/lib/android-release";
import {
  ArrowRight,
  AudioLines,
  Brain,
  Code,
  Download,
  Globe,
  KeyRound,
  Mic,
  Package,
  Shield,
  Smartphone,
  Sparkles,
  Zap,
} from "lucide-react";

import { AndroidModalButton } from "@/components/AndroidModalButton";
import { DownloadAssetButton } from "@/components/DownloadAssetButton";
import { VoiceOrb } from "@/components/VoiceOrb";
import { Badge, ButtonLink, Card, Logo } from "@/components/ui";
import { getSessionUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

const features = [
  {
    icon: Mic,
    title: "Команды и интенты",
    text: "Фраза пробуждения, ключевые слова и ответ. Ассистент считает совпадения и выбирает лучший матч с процентом уверенности.",
    tone: "violet" as const,
  },
  {
    icon: Brain,
    title: "Память помощника",
    text: "Храните факты в базе памяти: имя, город, любимый плейлист. Помощник вспоминает их по запросу — и через API.",
    tone: "cyan" as const,
  },
  {
    icon: Globe,
    title: "Открытый REST API",
    text: "POST /api/v1/respond, GET /api/v1/commands и работа с памятью. Bearer-ключ, JSON и CORS — готово для любых приложений.",
    tone: "emerald" as const,
  },
  {
    icon: Smartphone,
    title: "Нативное Android-приложение",
    text: "Готовый подписанный APK на Kotlin и Compose: голосовой ввод, озвучивание, команды, память и настройки сервера.",
    tone: "amber" as const,
  },
];

const endpoints = [
  { method: "POST", path: "/api/v1/respond", note: "Распознать фразу и получить ответ" },
  { method: "GET", path: "/api/v1/commands", note: "Список активных команд" },
  { method: "GET / POST", path: "/api/v1/memory", note: "Чтение и запись памяти" },
  { method: "GET", path: "/api/v1/health", note: "Статус сервиса" },
];

const steps = [
  { n: "01", title: "Создайте аккаунт", text: "Сразу после регистрации вы получаете команды, память и API-ключ." },
  { n: "02", title: "Настройте команды", text: "Добавьте свои фразы пробуждения, ключевые слова и ответы — на отдельной странице." },
  { n: "03", title: "Установите Android APK", text: "Скачайте нативное приложение, войдите в аккаунт и говорите команды прямо с телефона." },
];

export default async function HomePage() {
  const user = await getSessionUser();

  return (
    <div className="relative min-h-screen overflow-hidden bg-ink">
      <div aria-hidden className="pointer-events-none fixed inset-0 overflow-hidden">
        <div className="absolute inset-0 grid-lines opacity-80" />
        <div className="absolute -left-40 top-[-12rem] h-[32rem] w-[32rem] rounded-full bg-violet-600/25 blur-[130px]" />
        <div className="absolute right-[-10rem] top-[18rem] h-[30rem] w-[30rem] rounded-full bg-cyan-500/12 blur-[140px]" />
        <div className="absolute bottom-[-12rem] left-1/3 h-[26rem] w-[26rem] rounded-full bg-fuchsia-600/12 blur-[140px]" />
      </div>

      <header className="sticky top-0 z-50 border-b border-white/5 bg-ink/75 backdrop-blur-xl">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-5 py-3.5">
          <Logo />
          <nav className="hidden items-center gap-7 text-sm text-mist md:flex">
            <a href="#features" className="transition hover:text-white">
              Возможности
            </a>
            <a href="#api" className="transition hover:text-white">
              API
            </a>
            <AndroidModalButton className="font-semibold text-violet-300 transition hover:text-white">
              Android APK
            </AndroidModalButton>
          </nav>
          <div className="flex items-center gap-2">
            <AndroidModalButton className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-3 py-2 text-xs font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09] sm:px-4 sm:py-2.5 sm:text-sm">
              <Smartphone size={15} className="text-violet-300" />
              <span>Android APK</span>
            </AndroidModalButton>
            {user ? (
              <ButtonLink href="/dashboard">Панель</ButtonLink>
            ) : (
              <>
                <ButtonLink href="/auth" variant="secondary" className="hidden sm:inline-flex">
                  Войти
                </ButtonLink>
                <ButtonLink href="/auth?mode=signup" className="px-3 py-2 text-xs sm:px-4 sm:py-2.5 sm:text-sm">
                  Создать аккаунт
                </ButtonLink>
              </>
            )}
          </div>
        </div>
      </header>

      <main className="relative mx-auto max-w-6xl px-5">
        {/* ANDROID DOWNLOAD BANNER */}
        <div className="pt-6">
          <Card className="flex flex-col gap-4 border-violet-400/25 bg-violet-500/[0.08] p-4 sm:flex-row sm:items-center sm:justify-between sm:p-5">
            <div className="flex items-start gap-3.5">
              <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-violet-400/30 bg-violet-500/20 text-violet-200">
                <Smartphone size={19} />
              </span>
              <div>
                <p className="text-sm font-bold text-white">
                  «Орион» 3.0 — откликается на «эй, Орион» и выполняет команды
                </p>
                <p className="mt-0.5 text-xs leading-relaxed text-mist">
                  Фоновая служба ждёт «эй, Орион» и выполняет команду без нажатий. Ставится отдельным приложением — прежние версии и их данные не затрагиваются.
                </p>
              </div>
            </div>
            <div className="flex flex-wrap items-start gap-2.5 shrink-0">
              <DownloadAssetButton
                assetKey="apk"
                filename={ANDROID_RELEASE.apkFilename}
                mimeType="application/octet-stream"
                className="inline-flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-violet-500 via-indigo-500 to-cyan-500 px-4 py-2.5 text-sm font-semibold text-white shadow-[0_10px_30px_-10px_rgba(139,92,246,0.8)] transition hover:brightness-110"
              >
                <Download size={16} />
                Скачать APK v{ANDROID_RELEASE.shortVersion}
              </DownloadAssetButton>
              <DownloadAssetButton
                assetKey="apkZip"
                filename={ANDROID_RELEASE.zipFilename}
                mimeType="application/zip"
                className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-3.5 py-2.5 text-sm font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]"
              >
                <Package size={15} className="text-cyan-300" />
                APK v{ANDROID_RELEASE.shortVersion} в .ZIP
              </DownloadAssetButton>
              <AndroidModalButton className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-3.5 py-2.5 text-sm font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]">
                Инструкция
              </AndroidModalButton>
            </div>
          </Card>
        </div>

        {/* HERO */}
        <section className="grid items-center gap-12 py-10 sm:py-16 lg:grid-cols-[1.05fr_0.95fr] lg:gap-10">
          <div>
            <Badge tone="violet">
              <Sparkles size={12} />
              Android · открытый REST API
            </Badge>
            <h1 className="mt-5 text-[2.5rem] font-extrabold leading-[1.05] tracking-tight sm:text-6xl">
              Орион — голосовой помощник, который{" "}
              <span className="text-gradient">принадлежит вам</span>
            </h1>
            <p className="mt-5 max-w-xl text-base leading-relaxed text-mist sm:text-lg">
              Настройте команды, сохраните память и вызывайте помощника из любого приложения через открытый API.
              Данные — в вашем PostgreSQL, без облаков и подписок.
            </p>
            <div className="mt-8 flex flex-wrap items-center gap-3">
              <ButtonLink href={user ? "/dashboard" : "/auth?mode=signup"}>
                {user ? "Открыть панель" : "Создать аккаунт"}
                <ArrowRight size={16} />
              </ButtonLink>
              <AndroidModalButton className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-4 py-2.5 text-sm font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]">
                <Smartphone size={16} />
                Android-приложение
              </AndroidModalButton>
              <ButtonLink href="/playground" variant="secondary">
                <AudioLines size={16} />
                Попробовать консоль
              </ButtonLink>
            </div>
            <div className="mt-9 grid max-w-lg grid-cols-3 gap-3">
              {[
                { value: "4", label: "команды" },
                { value: "3", label: "записи памяти" },
                { value: "1", label: "API-ключ" },
              ].map((stat) => (
                <div key={stat.label} className="rounded-xl border border-white/8 bg-white/[0.03] px-3 py-2.5">
                  <p className="text-lg font-extrabold text-white">{stat.value}</p>
                  <p className="text-[11px] text-white/40">{stat.label}</p>
                </div>
              ))}
            </div>
            <p className="mt-2 text-[11px] text-white/30">Так выглядит аккаунт сразу после регистрации</p>
          </div>

          {/* Voice card */}
          <div className="relative">
            <div className="glass rounded-[26px] p-5 sm:p-6">
              <div className="flex items-center justify-between gap-3">
                <Badge tone="emerald">
                  <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
                  Ассистент онлайн
                </Badge>
                <span className="font-mono text-[10px] text-white/35">/api/v1/respond</span>
              </div>

              <div className="my-4 flex justify-center">
                <VoiceOrb size={232} />
              </div>

              <div className="space-y-2.5">
                <div className="rounded-xl border border-white/10 bg-black/35 p-3">
                  <p className="text-[10px] uppercase tracking-[0.18em] text-white/35">Вы сказали</p>
                  <p className="mt-1 text-sm text-white/90">«Какая сегодня погода?»</p>
                </div>
                <div className="rounded-xl border border-violet-400/25 bg-violet-500/10 p-3">
                  <p className="text-[10px] uppercase tracking-[0.18em] text-violet-300/70">Орион ответил · 96%</p>
                  <p className="mt-1 text-sm text-white/90">
                    «Сейчас +18°, лёгкая облачность. Вечером возможен дождь…»
                  </p>
                </div>
              </div>
            </div>

            <div className="mt-3 flex items-center justify-between gap-2 rounded-xl border border-white/8 bg-white/[0.03] px-3.5 py-2.5 font-mono text-[10px] text-mist sm:text-[11px]">
              <span className="truncate">POST /api/v1/respond</span>
              <span className="flex shrink-0 items-center gap-1.5 text-emerald-300">
                <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
                200 OK
              </span>
            </div>
          </div>
        </section>

        {/* FEATURES */}
        <section id="features" className="scroll-mt-24 py-14">
          <div className="mb-8 max-w-2xl">
            <p className="text-[11px] font-bold uppercase tracking-[0.22em] text-violet-300/80">Возможности</p>
            <h2 className="mt-3 text-3xl font-extrabold tracking-tight sm:text-4xl">Всё, что нужно Android-помощнику</h2>
            <p className="mt-3 text-sm leading-relaxed text-mist sm:text-base">
              Панель управления, база памяти и открытый API — в одном приложении.
            </p>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            {features.map((feature) => (
              <Card key={feature.title} className="group p-5 transition hover:border-white/20 sm:p-6">
                <div className="flex items-start gap-4">
                  <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-white/10 bg-white/[0.05] text-violet-300 transition group-hover:text-white">
                    <feature.icon size={19} />
                  </div>
                  <div>
                    <h3 className="text-base font-bold text-white">{feature.title}</h3>
                    <p className="mt-1.5 text-sm leading-relaxed text-mist">{feature.text}</p>
                  </div>
                </div>
              </Card>
            ))}
          </div>
        </section>

        {/* API */}
        <section id="api" className="scroll-mt-24 py-14">
          <div className="grid gap-6 lg:grid-cols-2">
            <div>
              <p className="text-[11px] font-bold uppercase tracking-[0.22em] text-violet-300/80">Открытый API</p>
              <h2 className="mt-3 text-3xl font-extrabold tracking-tight sm:text-4xl">
                Один запрос — и помощник говорит
              </h2>
              <p className="mt-3 text-sm leading-relaxed text-mist sm:text-base">
                Любой Android-приложению достаточно распознать речь и отправить текст на API. Ключ передаётся в
                заголовке <code className="rounded bg-white/10 px-1.5 py-0.5 font-mono text-[12px] text-white/80">Authorization</code>,
                ответ приходит в JSON.
              </p>

              <div className="mt-6 space-y-2">
                {endpoints.map((endpoint) => (
                  <div
                    key={endpoint.path}
                    className="flex items-center gap-3 rounded-xl border border-white/8 bg-white/[0.03] px-3.5 py-2.5"
                  >
                    <span className="rounded-md border border-emerald-400/25 bg-emerald-500/10 px-2 py-0.5 font-mono text-[10px] font-semibold text-emerald-300">
                      {endpoint.method}
                    </span>
                    <code className="font-mono text-xs text-white/85">{endpoint.path}</code>
                    <span className="ml-auto hidden text-right text-[11px] text-white/35 sm:block">{endpoint.note}</span>
                  </div>
                ))}
              </div>

              <div className="mt-5 flex items-center gap-2 text-xs text-white/40">
                <Shield size={14} className="text-violet-300" />
                Ключи хранятся хешем, ответы — в вашей базе PostgreSQL.
              </div>
            </div>

            <div className="space-y-3">
              <div className="overflow-hidden rounded-2xl border border-white/10 bg-[#08080f]">
                <div className="flex items-center justify-between border-b border-white/8 px-4 py-2.5">
                  <span className="font-mono text-[11px] text-white/45">Kotlin · OkHttp</span>
                  <Code size={14} className="text-white/30" />
                </div>
                <pre className="overflow-x-auto p-4 font-mono text-[11.5px] leading-relaxed text-white/75 sm:text-xs">
                  <code>{`val client = OkHttpClient()

val body = RequestBody.create(
  "application/json; charset=utf-8",
  """{"text": "какая погода"}"""
)

val request = Request.Builder()
  .url("https://api.example.com/api/v1/respond")
  .header("Authorization", "Bearer golos_...")
  .post(body)
  .build()

client.newCall(request).execute().use { res ->
  println(res.body?.string())
}`}</code>
                </pre>
              </div>

              <div className="overflow-hidden rounded-2xl border border-white/10 bg-[#08080f]">
                <div className="flex items-center justify-between border-b border-white/8 px-4 py-2.5">
                  <span className="font-mono text-[11px] text-white/45">curl</span>
                  <Zap size={14} className="text-white/30" />
                </div>
                <pre className="overflow-x-auto p-4 font-mono text-[11.5px] leading-relaxed text-white/75 sm:text-xs">
                  <code>{`curl -X POST https://api.example.com/api/v1/respond \\
  -H "Authorization: Bearer golos_..." \\
  -H "Content-Type: application/json" \\
  -d '{"text": "включи музыку"}'`}</code>
                </pre>
              </div>
            </div>
          </div>
        </section>

        {/* STEPS */}
        <section id="android" className="scroll-mt-24 py-14">
          <h2 className="mb-8 text-3xl font-extrabold tracking-tight sm:text-4xl">Три шага до своего голоса</h2>
          <div className="grid gap-4 md:grid-cols-3">
            {steps.map((step) => (
              <Card key={step.n} className="relative p-5 sm:p-6">
                <span className="font-mono text-xs tracking-widest text-violet-300/70">{step.n}</span>
                <h3 className="mt-3 text-base font-bold text-white">{step.title}</h3>
                <p className="mt-1.5 text-sm leading-relaxed text-mist">{step.text}</p>
              </Card>
            ))}
          </div>
        </section>

        {/* CTA */}
        <section className="pb-16 pt-6">
          <div className="glass-strong relative overflow-hidden rounded-3xl px-6 py-10 text-center sm:px-12 sm:py-14">
            <div className="absolute inset-0 bg-gradient-to-br from-violet-600/25 via-transparent to-cyan-500/15" />
            <div className="relative">
              <KeyRound className="mx-auto text-violet-200" size={26} />
              <h2 className="mt-4 text-2xl font-extrabold tracking-tight sm:text-3xl">
                Дайте Android свой голос
              </h2>
              <p className="mx-auto mt-3 max-w-lg text-sm leading-relaxed text-mist sm:text-base">
                Создайте аккаунт за минуту: помощник получит команды, память и собственный API-ключ.
              </p>
              <div className="mt-7 flex flex-wrap items-center justify-center gap-3">
                <ButtonLink href={user ? "/dashboard" : "/auth?mode=signup"}>
                  {user ? "Перейти в панель" : "Создать аккаунт"}
                  <ArrowRight size={16} />
                </ButtonLink>
                <ButtonLink href={user ? "/api" : "/auth"} variant="secondary">
                  {user ? "Открытый API" : "У меня уже есть аккаунт"}
                </ButtonLink>
              </div>
            </div>
          </div>
        </section>
      </main>

      <footer className="relative border-t border-white/5">
        <div className="mx-auto flex max-w-6xl flex-col items-center justify-between gap-4 px-5 py-7 sm:flex-row">
          <Logo />
          <p className="text-xs text-white/35">Next.js · PostgreSQL · Drizzle · открытый API</p>
          <div className="flex items-center gap-4 text-xs text-mist">
            <AndroidModalButton className="font-semibold text-violet-300 transition hover:text-white">
              Android APK
            </AndroidModalButton>
            <Link href="/api" className="transition hover:text-white">
              API
            </Link>
            <Link href="/playground" className="transition hover:text-white">
              Консоль
            </Link>
            <Link href={user ? "/dashboard" : "/auth"} className="transition hover:text-white">
              {user ? "Панель" : "Войти"}
            </Link>
          </div>
        </div>
      </footer>
    </div>
  );
}
