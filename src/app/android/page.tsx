import type { Metadata } from "next";
import { headers } from "next/headers";
import Link from "next/link";
import {
  ArrowRight,
  AudioLines,
  Brain,
  Check,
  Code,
  Download,
  FileArchive,
  KeyRound,
  ListChecks,
  Mic,
  Package,
  Settings,
  Shield,
  Smartphone,
  Terminal,
  Wifi,
} from "lucide-react";
import type { ReactNode } from "react";

import { CopyButton } from "@/components/CopyButton";
import { DownloadAssetButton } from "@/components/DownloadAssetButton";
import { VoiceOrb } from "@/components/VoiceOrb";
import { Badge, ButtonLink, Card, Logo } from "@/components/ui";
import { getAndroidArtifactInfo } from "@/lib/android-artifacts";

export const dynamic = "force-dynamic";

export const metadata: Metadata = {
  title: "Android-приложение",
  description: "Скачайте нативное Android-приложение Орион: голосовой ввод, команды, память и открытый API.",
};

const downloadClass =
  "inline-flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-violet-500 via-indigo-500 to-cyan-500 px-5 py-3 text-sm font-semibold text-white shadow-[0_10px_30px_-10px_rgba(139,92,246,0.8)] transition hover:brightness-110";

const secondaryDownloadClass =
  "inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-5 py-3 text-sm font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]";

function formatSize(bytes: number) {
  return `${(bytes / (1024 * 1024)).toFixed(1).replace(".", ",")} МБ`;
}

function PhoneMockup() {
  return (
    <div className="relative mx-auto w-[290px] rounded-[42px] border border-white/15 bg-[#050509] p-2 shadow-[0_35px_90px_-25px_rgba(139,92,246,0.45)]">
      <div className="absolute left-1/2 top-3 z-20 h-5 w-24 -translate-x-1/2 rounded-full bg-black" />
      <div className="relative h-[578px] overflow-hidden rounded-[34px] border border-white/8 bg-ink">
        <div className="absolute inset-0 grid-lines opacity-60" />
        <div className="absolute -left-20 -top-20 h-56 w-56 rounded-full bg-violet-600/25 blur-[70px]" />
        <div className="relative flex h-full flex-col px-4 pb-3 pt-10">
          <div className="flex items-center justify-between">
            <div>
              <p className="text-lg font-extrabold text-white">Привет, Алина</p>
              <p className="text-[11px] text-mist">Чем помочь?</p>
            </div>
            <Badge tone="emerald">онлайн</Badge>
          </div>

          <div className="my-1 flex justify-center">
            <VoiceOrb size={176} />
          </div>
          <p className="text-center text-sm font-bold text-white">Нажмите и скажите команду</p>
          <p className="mt-1 text-center text-[9px] text-white/35">Русский язык · распознавание Android</p>

          <div className="mt-4 rounded-xl border border-white/10 bg-white/[0.04] p-3">
            <p className="text-[9px] text-white/35">Или введите фразу</p>
            <p className="mt-1 text-xs text-white/75">«Какая сегодня погода?»</p>
          </div>
          <div className="mt-2 rounded-xl bg-gradient-to-r from-violet-500 to-indigo-500 py-2.5 text-center text-xs font-bold text-white">
            Отправить помощнику
          </div>

          <div className="mt-3 rounded-xl border border-violet-400/25 bg-violet-500/10 p-3">
            <div className="flex items-center justify-between">
              <span className="text-[8px] font-bold uppercase tracking-wider text-emerald-300">команда найдена</span>
              <span className="font-mono text-[9px] text-violet-300">96%</span>
            </div>
            <p className="mt-2 text-[11px] font-semibold leading-relaxed text-white">
              Сейчас +18°, лёгкая облачность. Вечером возможен дождь…
            </p>
            <div className="mt-2 h-1 overflow-hidden rounded-full bg-white/10">
              <div className="h-full w-[96%] rounded-full bg-gradient-to-r from-violet-400 to-cyan-300" />
            </div>
          </div>

          <div className="mt-auto flex items-center justify-around border-t border-white/8 pt-3 text-white/35">
            <AudioLines size={17} className="text-violet-300" />
            <Mic size={17} />
            <Brain size={17} />
            <Settings size={17} />
          </div>
        </div>
      </div>
    </div>
  );
}

function Feature({ icon, title, text }: { icon: ReactNode; title: string; text: string }) {
  return (
    <Card className="p-5">
      <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-violet-400/20 bg-violet-500/10 text-violet-300">
        {icon}
      </div>
      <h3 className="mt-4 text-base font-bold text-white">{title}</h3>
      <p className="mt-2 text-sm leading-relaxed text-mist">{text}</p>
    </Card>
  );
}

export default async function AndroidPage() {
  const headerList = await headers();
  const host = headerList.get("x-forwarded-host") ?? headerList.get("host") ?? "localhost:3000";
  const proto = headerList.get("x-forwarded-proto") ?? "https";
  const baseUrl = `${proto}://${host}`;

  let apkInfo: { size: number; sha256: string } | null = null;
  let sourceInfo: { size: number; sha256: string } | null = null;
  try {
    apkInfo = await getAndroidArtifactInfo("apk");
  } catch {
    apkInfo = null;
  }
  try {
    sourceInfo = await getAndroidArtifactInfo("source");
  } catch {
    sourceInfo = null;
  }

  return (
    <div className="relative min-h-screen overflow-hidden bg-ink">
      <div aria-hidden className="pointer-events-none fixed inset-0 overflow-hidden">
        <div className="absolute inset-0 grid-lines opacity-70" />
        <div className="absolute -left-40 top-[-10rem] h-[32rem] w-[32rem] rounded-full bg-violet-600/25 blur-[130px]" />
        <div className="absolute right-[-10rem] top-1/3 h-[28rem] w-[28rem] rounded-full bg-cyan-500/12 blur-[140px]" />
      </div>

      <header className="sticky top-0 z-50 border-b border-white/5 bg-ink/80 backdrop-blur-xl">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-5 py-3.5">
          <Logo />
          <nav className="hidden items-center gap-6 text-sm text-mist md:flex">
            <a href="#features" className="transition hover:text-white">Возможности</a>
            <a href="#install" className="transition hover:text-white">Установка</a>
            <a href="#source" className="transition hover:text-white">Исходники</a>
          </nav>
          <ButtonLink href="/dashboard" variant="secondary">Веб-панель</ButtonLink>
        </div>
      </header>

      <main className="relative mx-auto max-w-6xl px-5">
        <section className="grid items-center gap-12 py-14 lg:grid-cols-[1.1fr_0.9fr] lg:py-20">
          <div>
            <Badge tone="violet"><Smartphone size={12} /> Нативное Android · Kotlin + Compose</Badge>
            <h1 className="mt-5 text-[2.6rem] font-extrabold leading-[1.04] tracking-tight sm:text-6xl">
              Орион теперь <span className="text-gradient">в вашем кармане</span>
            </h1>
            <p className="mt-5 max-w-xl text-base leading-relaxed text-mist sm:text-lg">
              Настоящее Android-приложение, а не веб-обёртка. Говорите командой, управляйте интентами и памятью,
              синхронизируйтесь с той же PostgreSQL-базой и открытым API.
            </p>

            <div className="mt-8 flex flex-wrap gap-3">
              <DownloadAssetButton
                id="apk-download"
                assetKey="apk"
                filename="orion-android-2.5.0.apk"
                mimeType="application/octet-stream"
                className={downloadClass}
              >
                <Download size={18} />
                Скачать Орион 2.3
                {apkInfo && <span className="text-white/70">· {formatSize(apkInfo.size)}</span>}
              </DownloadAssetButton>
              <DownloadAssetButton
                assetKey="apkZip"
                filename="orion-android-apk-2.5.0.zip"
                mimeType="application/zip"
                className={secondaryDownloadClass}
              >
                <Package size={17} className="text-cyan-300" />
                Орион 2.3 в .ZIP
              </DownloadAssetButton>
              <DownloadAssetButton
                assetKey="source"
                filename="orion-android-source-2.5.0.zip"
                mimeType="application/zip"
                className={secondaryDownloadClass}
              >
                <FileArchive size={17} />
                Исходники Орион 2.3
              </DownloadAssetButton>
            </div>

            <div className="mt-6 flex flex-wrap gap-x-5 gap-y-2 text-xs text-white/45">
              <span className="inline-flex items-center gap-1.5"><Check size={13} className="text-emerald-400" /> Версия 2.5.0 · Фоновое пробуждение</span>
              <span className="inline-flex items-center gap-1.5"><Check size={13} className="text-emerald-400" /> Android 8.0+</span>
              <span className="inline-flex items-center gap-1.5"><Check size={13} className="text-emerald-400" /> Release APK подписан</span>
            </div>
            {apkInfo && (
              <p className="mt-3 font-mono text-[10px] text-white/25">SHA-256: {apkInfo.sha256}</p>
            )}
          </div>

          <PhoneMockup />
        </section>

        <section id="features" className="scroll-mt-24 py-14">
          <div className="mb-8 max-w-2xl">
            <p className="text-[11px] font-bold uppercase tracking-[0.22em] text-violet-300/80">Возможности приложения</p>
            <h2 className="mt-3 text-3xl font-extrabold tracking-tight sm:text-4xl">Всё управление — с телефона</h2>
          </div>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Feature icon={<Mic size={19} />} title="Живой голос" text="Системное распознавание русской речи, анимированный микрофон и озвучивание ответа через Text-to-Speech." />
            <Feature icon={<ListChecks size={19} />} title="CRUD команд" text="Создавайте, редактируйте, включайте и удаляйте команды. Изменения сразу видны в веб-панели и API." />
            <Feature icon={<Brain size={19} />} title="Общая память" text="Факты хранятся в PostgreSQL. Добавляйте и изменяйте записи на телефоне или в браузере." />
            <Feature icon={<KeyRound size={19} />} title="Свой API-ключ" text="Вход по email и паролю выдаёт ключ. Адрес сервера и соединение настраиваются в приложении." />
          </div>
        </section>

        <section id="install" className="scroll-mt-24 py-14">
          <div className="grid gap-6 lg:grid-cols-[0.9fr_1.1fr]">
            <div>
              <p className="text-[11px] font-bold uppercase tracking-[0.22em] text-violet-300/80">Установка</p>
              <h2 className="mt-3 text-3xl font-extrabold tracking-tight">Три шага на телефоне</h2>
              <div className="mt-7 space-y-5">
                {[
                  ["Скачайте APK", "Откройте эту страницу на Android и нажмите «Скачать APK»."],
                  ["Разрешите установку", "Android спросит разрешение для браузера — включите его в настройках."],
                  ["Войдите в аккаунт", "Укажите адрес сервера ниже, затем email и пароль от веб-панели."],
                ].map(([title, text], index) => (
                  <div key={title} className="flex gap-4">
                    <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-violet-400/30 bg-violet-500/10 font-mono text-xs text-violet-300">
                      {index + 1}
                    </span>
                    <div>
                      <h3 className="text-sm font-bold text-white">{title}</h3>
                      <p className="mt-1 text-sm leading-relaxed text-mist">{text}</p>
                    </div>
                  </div>
                ))}
              </div>
            </div>

            <Card className="p-5 sm:p-6">
              <div className="flex items-center gap-2 text-sm font-bold text-white">
                <Wifi size={17} className="text-cyan-300" />
                Адрес сервера для приложения
              </div>
              <p className="mt-2 text-sm leading-relaxed text-mist">
                Скопируйте этот адрес в поле «Адрес сервера» при первом запуске. Для локальной разработки на эмуляторе используйте{" "}
                <code className="font-mono text-xs text-white/70">http://10.0.2.2:3000</code>.
              </p>
              <code className="mt-4 block break-all rounded-xl border border-white/10 bg-black/40 px-4 py-3 font-mono text-xs text-white/75">
                {baseUrl}
              </code>
              <div className="mt-3 flex flex-wrap items-center gap-2">
                <CopyButton value={baseUrl} label="Скопировать адрес" />
                <span className="text-[11px] text-white/35">Используйте HTTPS на реальном телефоне.</span>
              </div>
              <div className="mt-5 rounded-xl border border-amber-400/20 bg-amber-500/[0.07] px-4 py-3 text-xs leading-relaxed text-amber-100/70">
                APK подписан локальным сертификатом разработки. Он подходит для установки и тестирования, но не опубликован в Google Play.
              </div>
            </Card>
          </div>
        </section>

        <section id="source" className="scroll-mt-24 py-14">
          <div className="grid gap-4 lg:grid-cols-2">
            <Card className="p-6">
              <Code className="text-violet-300" size={24} />
              <h2 className="mt-4 text-2xl font-extrabold text-white">Открытый исходный код</h2>
              <p className="mt-2 text-sm leading-relaxed text-mist">
                Kotlin, Jetpack Compose, Material 3 и OkHttp. В архиве есть Gradle wrapper, манифест, ресурсы и README со сборкой.
              </p>
              <div className="mt-5 flex flex-wrap items-center gap-3">
                <DownloadAssetButton
                  assetKey="source"
                  filename="orion-android-source-2.5.0.zip"
                  mimeType="application/zip"
                  className={secondaryDownloadClass}
                >
                  <FileArchive size={17} />
                  Скачать ZIP{sourceInfo ? ` · ${formatSize(sourceInfo.size)}` : ""}
                </DownloadAssetButton>
                <Link href="/api" className="inline-flex items-center gap-1 text-sm font-semibold text-violet-300 hover:text-violet-200">
                  Документация API <ArrowRight size={14} />
                </Link>
              </div>
            </Card>

            <Card className="overflow-hidden p-0">
              <div className="flex items-center gap-2 border-b border-white/8 px-4 py-3 text-xs text-mist">
                <Terminal size={15} /> Сборка из исходников
              </div>
              <pre className="overflow-x-auto p-5 font-mono text-xs leading-relaxed text-white/70">
                <code>{`cd android
./gradlew :app:assembleRelease

# APK:
app/build/outputs/apk/release/
app-release-unsigned.apk`}</code>
              </pre>
              <div className="flex items-center gap-2 border-t border-white/8 px-4 py-3 text-[11px] text-white/35">
                <Shield size={14} className="text-emerald-300" />
                Для публикации подпишите APK своим release-ключом.
              </div>
            </Card>
          </div>
        </section>

        <section className="pb-16 pt-4 text-center">
          <Smartphone className="mx-auto text-violet-300" size={28} />
          <h2 className="mt-4 text-2xl font-extrabold sm:text-3xl">Ваш помощник готов к установке</h2>
          <p className="mx-auto mt-2 max-w-lg text-sm text-mist">Один APK — помощник, команды, память и настройки. Данные остаются на вашем сервере.</p>
          <a href="#apk-download" className={`${downloadClass} mt-6`}>
            <Download size={18} /> Перейти к скачиванию APK
          </a>
        </section>
      </main>
    </div>
  );
}
