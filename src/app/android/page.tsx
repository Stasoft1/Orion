import type { Metadata } from "next";
import Link from "next/link";
import { ArrowRight, Check, Download, FileArchive, Hand, Mic, Package, Settings2, ShieldCheck, Smartphone, Timer } from "lucide-react";
import { DownloadAssetButton } from "@/components/DownloadAssetButton";
import { Badge, ButtonLink, Card, Logo } from "@/components/ui";
import { getAndroidArtifactInfo } from "@/lib/android-artifacts";
import { ANDROID_RELEASE } from "@/lib/android-release";

export const dynamic = "force-dynamic";
export const metadata: Metadata = {
  title: "Орион — выполнение после паузы",
  description: "APK 2.2: сохраняемый переключатель автовыполнения голосовых команд, выбор паузы, отсчёт и отмена. Автономно на Android.",
};

const primary = "inline-flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-violet-500 via-indigo-500 to-cyan-500 px-5 py-3 text-sm font-semibold text-white shadow-[0_10px_30px_-10px_rgba(139,92,246,0.8)] transition hover:brightness-110";
const secondary = "inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-5 py-3 text-sm font-semibold text-white transition hover:bg-white/[0.09]";

function formatSize(bytes: number) {
  return bytes < 1024 * 1024 ? `${Math.round(bytes / 1024)} КБ` : `${(bytes / (1024 * 1024)).toFixed(1).replace(".", ",")} МБ`;
}

function SettingsPreview() {
  return (
    <div className="relative mx-auto w-full max-w-[304px] rounded-[42px] border border-white/15 bg-[#050509] p-2 shadow-[0_35px_90px_-25px_rgba(139,92,246,0.45)]">
      <div className="absolute left-1/2 top-3 z-20 h-5 w-24 -translate-x-1/2 rounded-full bg-black" />
      <div className="relative overflow-hidden rounded-[34px] border border-white/8 bg-ink px-4 pb-5 pt-10">
        <div aria-hidden className="absolute -left-20 -top-20 h-56 w-56 rounded-full bg-violet-600/20 blur-[70px]" />
        <div className="relative">
          <p className="font-mono text-[9px] uppercase tracking-widest text-white/35">Предпросмотр Android</p>
          <h2 className="mt-4 text-xl font-extrabold text-white">Настройки</h2>
          <p className="mt-1 text-[11px] text-mist">Голосовой ввод и выполнение</p>
          <div className="mt-5 rounded-2xl border border-violet-400/25 bg-violet-500/[0.08] p-3.5">
            <div className="flex items-center gap-2">
              <Timer className="shrink-0 text-violet-300" size={17} />
              <p className="text-[12px] font-bold text-white">Выполнять после паузы</p>
              <span aria-hidden className="relative ml-auto h-5 w-9 shrink-0 rounded-full bg-violet-500"><span className="absolute right-0.5 top-0.5 h-4 w-4 rounded-full bg-white" /></span>
            </div>
            <p className="mt-3 text-[11px] leading-relaxed text-mist">Скажите команду и закончите фразу. Отправлять кнопкой не нужно.</p>
            <p className="mt-4 text-[10px] font-semibold text-white">Пауза перед выполнением</p>
            <div className="mt-2 flex gap-1.5">
              {["1 с", "1,5 с", "2 с", "3 с"].map((delay) => <span key={delay} className={`rounded-lg border px-2.5 py-1.5 text-[10px] ${delay === "1,5 с" ? "border-violet-400/40 bg-violet-500/25 text-violet-100" : "border-white/10 text-mist"}`}>{delay}</span>)}
            </div>
          </div>
          <div className="mt-4 rounded-2xl border border-white/10 bg-white/[0.04] p-3.5">
            <p className="text-[9px] uppercase tracking-wider text-white/35">Вы сказали</p>
            <p className="mt-2 text-sm font-semibold text-white">«Позвони маме»</p>
          </div>
          <div className="mt-3 rounded-2xl border border-violet-400/25 bg-violet-500/15 p-3.5">
            <div className="flex items-center justify-between gap-2"><p className="text-[12px] font-bold text-white">Выполню через 1,5 с</p><span className="text-[11px] font-bold text-rose-300">Отмена</span></div>
            <div className="mt-3 h-1.5 rounded-full bg-white/10"><div className="h-full w-3/4 rounded-full bg-gradient-to-r from-violet-400 to-cyan-300" /></div>
          </div>
          <p className="mt-4 text-center text-[10px] leading-relaxed text-white/35">Микрофон — по нажатию.<br />Автовыполнение по умолчанию выключено.</p>
        </div>
      </div>
    </div>
  );
}

export default async function AndroidPage() {
  const [apkInfo, sourceInfo] = await Promise.all([
    getAndroidArtifactInfo("apk").catch(() => null),
    getAndroidArtifactInfo("source").catch(() => null),
  ]);

  return (
    <div className="relative min-h-screen overflow-hidden bg-ink">
      <div aria-hidden className="pointer-events-none fixed inset-0 overflow-hidden"><div className="absolute inset-0 grid-lines opacity-60" /><div className="absolute -left-40 top-[-10rem] h-[32rem] w-[32rem] rounded-full bg-violet-600/25 blur-[130px]" /><div className="absolute right-[-10rem] top-1/3 h-[28rem] w-[28rem] rounded-full bg-cyan-500/10 blur-[140px]" /></div>
      <header className="sticky top-0 z-50 border-b border-white/5 bg-ink/80 backdrop-blur-xl">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-5 py-3.5">
          <Logo /><nav className="hidden gap-6 text-sm text-mist md:flex"><a href="#how-to" className="hover:text-white">Как включить</a><a href="#safety" className="hover:text-white">Контроль и отмена</a><a href="#source" className="hover:text-white">Исходники</a></nav><ButtonLink href="/dashboard" variant="secondary">Веб-панель</ButtonLink>
        </div>
      </header>
      <main className="relative mx-auto max-w-6xl px-5">
        <section className="grid items-center gap-12 py-14 lg:grid-cols-[1.15fr_0.85fr] lg:py-20">
          <div>
            <Badge tone="violet"><Smartphone size={12} /> {ANDROID_RELEASE.appName} · {ANDROID_RELEASE.version} · Android</Badge>
            <h1 className="mt-5 text-[2.5rem] font-extrabold leading-[1.06] tracking-tight sm:text-6xl">«Эй, Орион» —<br /><span className="text-gradient">и команда выполнена.</span></h1>
            <p className="mt-5 max-w-xl text-base leading-relaxed text-mist sm:text-lg">Фоновая служба слушает активацию и выполняет команду без кнопки «Отправить»: «эй, Орион, позвони маме». Плюс выбор приложения для частых команд — «открой карты» запустит ваш навигатор.</p>
            <div className="mt-8 flex flex-wrap items-start gap-3">
              <DownloadAssetButton assetKey="apk" filename={ANDROID_RELEASE.apkFilename} mimeType="application/octet-stream" className={primary}><Download size={17} /> Скачать APK v{ANDROID_RELEASE.shortVersion}{apkInfo && <span className="text-white/60">· {formatSize(apkInfo.size)}</span>}</DownloadAssetButton>
              <DownloadAssetButton assetKey="apkZip" filename={ANDROID_RELEASE.zipFilename} mimeType="application/zip" className={secondary}><Package size={17} /> APK в ZIP</DownloadAssetButton>
            </div>
            <div className="mt-6 flex flex-wrap gap-x-4 gap-y-2 text-xs text-white/45">{["Без внешнего сервера", "Android 8.0+", "Подписанный APK"].map((label) => <span key={label} className="inline-flex items-center gap-1.5"><Check size={12} className="text-emerald-400" />{label}</span>)}</div>
            <div className="mt-5 rounded-xl border border-white/10 bg-white/[0.03] p-3.5 text-xs leading-relaxed text-mist">Приложение {ANDROID_RELEASE.version} называется <b className="text-white">«Орион»</b> и ставится как отдельное приложение (пакет <code className="font-mono">{ANDROID_RELEASE.applicationId}</code>). Прежняя «Голос Авто» 2.2 не обновляется и не удаляется — её записи остаются в ней. Автоматического переноса данных между приложениями нет: в «Орионе» доступен «Быстрый старт».</div>
            {apkInfo && <details className="mt-3 text-[11px] text-white/35"><summary className="cursor-pointer">Контрольная сумма APK · SHA-256</summary><code className="mt-2 block break-all font-mono">{apkInfo.sha256}</code></details>}
          </div>
          <SettingsPreview />
        </section>
        <section id="how-to" className="scroll-mt-24 py-12">
          <p className="text-[11px] font-bold uppercase tracking-[0.2em] text-violet-300">Настройте один раз</p>
          <h2 className="mt-3 text-3xl font-extrabold tracking-tight">Без лишнего «Отправить»</h2>
          <div className="mt-7 grid gap-4 md:grid-cols-3">
            {[
              { Icon: Settings2, title: "Включите фоновую службу", text: "Настройки → «Слушать «эй, Орион» в фоне». Разрешите микрофон и уведомления. Служба запускается при открытии Ориона и остаётся активной." },
              { Icon: Mic, title: "Скажите активацию", text: "«Эй, Орион» — помощник ответит «Слушаю» и выполнит следующую фразу. Работает и коротко: «эй, Орион, позвони маме»." },
              { Icon: Timer, title: "Кнопочный режим тоже остался", text: "«Выполнять после паузы» — пауза 1 / 1,5 / 2 / 3 с, отсчёт и «Отмена». Фоновое прослушивание и этот режим включаются независимо." },
            ].map(({ Icon, title, text }) => <Card key={title} className="p-5"><Icon className="text-violet-300" size={22} /><h3 className="mt-4 text-base font-bold text-white">{title}</h3><p className="mt-2 text-sm leading-relaxed text-mist">{text}</p></Card>)}
          </div>
        </section>
        <section id="apps" className="scroll-mt-24 py-12">
          <p className="text-[11px] font-bold uppercase tracking-[0.2em] text-violet-300">Приложения для команд</p>
          <h2 className="mt-3 text-3xl font-extrabold tracking-tight">Своё приложение на каждый частый запрос</h2>
          <p className="mt-3 max-w-2xl text-sm leading-relaxed text-mist">Вкладка «Приложения» — выберите, чем выполнять частые команды, и привяжите приложение к любой своей команде. После этого достаточно сказать короткую фразу.</p>
          <div className="mt-7 grid gap-4 md:grid-cols-2">
            {[
              ["Музыка → Spotify или Яндекс Музыку", "Скажите «включи музыку» — откроется выбранный плеер."],
              ["Карты → Яндекс Навигатор или 2ГИС", "Скажите «открой карты» или «маршрут домой» — откроется выбранный навигатор."],
              ["Напоминания → ваш календарь", "«напомни» и «календарь» открывают выбранный календарь."],
              ["Заметки → выбранные заметки", "«запиши заметку» запускает выбранное приложение заметок."],
              ["Погода, браузер, сообщения", "Тот же принцип для погодного приложения, браузера и мессенджера."],
              ["Привязка к любой команде", "В списке команд кнопка «Привязать приложение» — команда открывает его вместо текстового ответа."],
            ].map(([title, text]) => (
              <Card key={title} className="p-5"><h3 className="text-base font-bold text-white">{title}</h3><p className="mt-2 text-sm leading-relaxed text-mist">{text}</p></Card>
            ))}
          </div>
          <p className="mt-4 rounded-xl border border-white/10 bg-white/[0.03] p-3.5 text-xs leading-relaxed text-mist">Список приложений берётся с телефона и не покидает устройство. Если привязанное приложение удалено, Орион предложит выбрать другое. Привязанные команды имеют приоритет над слотами, поэтому «запиши заметку» откроет именно то, что вы выбрали для этой команды.</p>
        </section>

        <section id="safety" className="scroll-mt-24 grid gap-4 py-12 md:grid-cols-2">
          <Card className="p-6"><ShieldCheck size={24} className="text-emerald-300" /><h2 className="mt-4 text-xl font-extrabold text-white">Одна фраза — одно действие</h2><p className="mt-2 text-sm leading-relaxed text-mist">Во время отсчёта доступна «Отмена». Исправление текста, новая запись, ручная отправка, ошибка распознавания или уход с экрана отменяют ожидающую команду. Повторные события распознавателя не вызывают второй звонок.</p></Card>
          <Card className="p-6"><Hand size={24} className="text-violet-300" /><h2 className="mt-4 text-xl font-extrabold text-white">Слушание всегда видно</h2><p className="mt-2 text-sm leading-relaxed text-mist">Пока фоновая служба работает, Android показывает индикатор микрофона, а Орион — уведомление «Орион слушает» с кнопкой «Остановить». Клавиатурный ввод и быстрые фразы остаются ручными. Выключите переключатель — микрофон снова включается только нажатием.</p></Card>
          <div className="rounded-xl border border-amber-400/20 bg-amber-500/[0.07] p-4 text-sm leading-relaxed text-amber-100/80 md:col-span-2">Активация распознаётся системным сервисом речи (для русского часто онлайн), поэтому нужен интернет и возможны ошибки распознавания. Микрофон службы активен всё время её работы — батарея расходуется быстрее. На Android 14+ система может приостановить микрофон, когда Орион убран из последних задач. Звонки из фона работают через системный сервис вызовов при разрешении «Телефон»; открытие приложений из фона Android ограничивает.</div>
        </section>
        <section id="source" className="scroll-mt-24 pb-16 pt-10">
          <Card className="flex flex-col gap-5 p-6 sm:flex-row sm:items-center sm:justify-between"><div><FileArchive size={23} className="text-violet-300" /><h2 className="mt-3 text-xl font-extrabold text-white">Исходники и проверка логики</h2><p className="mt-2 max-w-xl text-sm leading-relaxed text-mist">Kotlin + Compose. В архиве Gradle wrapper, инструкция и 12 unit-тестов: задержки, отмена, повторные результаты и смена записи. Секретов подписи в архиве нет.</p></div><div className="shrink-0"><DownloadAssetButton assetKey="source" filename={ANDROID_RELEASE.sourceFilename} mimeType="application/zip" className={secondary}><FileArchive size={16} /> Скачать ZIP{sourceInfo ? ` · ${formatSize(sourceInfo.size)}` : ""}</DownloadAssetButton><Link href="/api" className="mt-3 flex items-center gap-1 text-xs font-semibold text-violet-300 hover:text-white">Открытый API <ArrowRight size={13} /></Link></div></Card>
        </section>
      </main>
    </div>
  );
}
