"use client";

import { Bolt, Check, Download, FileArchive, Mic, Package, Smartphone, Terminal } from "lucide-react";
import { useState, type ReactNode } from "react";

import { DownloadAssetButton } from "@/components/DownloadAssetButton";
import { Modal } from "@/components/Modal";

const primaryBtnClass =
  "inline-flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-violet-500 via-indigo-500 to-cyan-500 px-4 py-2.5 text-sm font-semibold text-white shadow-[0_10px_30px_-10px_rgba(139,92,246,0.8)] transition hover:brightness-110";

const secondaryBtnClass =
  "inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-3.5 py-2.5 text-xs sm:text-sm font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]";

const COMMANDS = [
  "открой телефонную книгу",
  "открой ютуб / телеграм / настройки",
  "позвони маме / позвони +7…",
  "напиши смс маме текст …",
  "поставь будильник на 7:30",
  "поставь таймер на 5 минут",
  "включи / выключи фонарик",
  "сделай громче / тише / выключи звук",
  "найди в интернете …",
  "который час / заряд батареи",
];

export function AndroidModalButton({
  className,
  children,
}: {
  className: string;
  children: ReactNode;
}) {
  const [open, setOpen] = useState(false);

  return (
    <>
      <button type="button" onClick={() => setOpen(true)} className={className}>
        {children}
      </button>

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        wide
        title="Орион для Android v2.5 · Фоновое управление приложениями"
        description="Скажите «позвони маме» — помощник выполнит действие сам, без кнопки. Плюс приложения, звонки, SMS, будильник, фонарик."
      >
        <div className="space-y-5">
          <div className="rounded-2xl border border-violet-400/25 bg-violet-500/[0.08] p-4">
            <div className="flex flex-wrap items-center gap-2 text-xs text-violet-200">
              <span className="inline-flex items-center gap-1 font-semibold">
                <Check size={14} className="text-emerald-400" /> Версия 2.5.0
              </span>
              <span className="text-white/25">·</span>
              <span className="inline-flex items-center gap-1 text-emerald-300"><Bolt size={13} /> без кнопки</span>
              <span className="text-white/25">·</span>
              <span>10,7 МБ</span>
              <span className="text-white/25">·</span>
              <span>Без внешнего сервера</span>
            </div>

            <p className="mt-2 text-xs leading-relaxed text-mist">
              Новое в v2.5 — у каждой команды можно назначить своё приложение (например, «Музыка» → Spotify), а в Настройках закрепить приложения для быстрых фраз: «Открой карты» → Яндекс Навигатор, «Включи музыку» → Яндекс Музыка. Фоновой режим «Эй, Орион» продолжает работать со свёрнутым приложением.
            </p>

            <div className="mt-4 flex flex-wrap items-start gap-2.5">
              <DownloadAssetButton
                assetKey="apk"
                filename="orion-android-2.5.0.apk"
                mimeType="application/octet-stream"
                className={primaryBtnClass}
              >
                <Download size={16} />
                Скачать Орион 2.5
              </DownloadAssetButton>

              <DownloadAssetButton
                assetKey="apkZip"
                filename="orion-android-apk-2.5.0.zip"
                mimeType="application/zip"
                className={secondaryBtnClass}
              >
                <Package size={16} className="text-cyan-300" />
                Орион 2.5 в .ZIP
              </DownloadAssetButton>

              <DownloadAssetButton
                assetKey="source"
                filename="orion-android-source-2.5.0.zip"
                mimeType="application/zip"
                className={secondaryBtnClass}
              >
                <FileArchive size={16} className="text-violet-300" />
                Исходники Орион 2.5
              </DownloadAssetButton>
            </div>
          </div>

          <div className="rounded-xl border border-white/10 bg-white/[0.03] p-4">
            <div className="flex items-center gap-2 text-xs font-bold text-white">
              <Mic size={14} className="text-violet-300" />
              Что теперь умеет помощник (скажите или введите)
            </div>
            <div className="mt-2.5 grid gap-1.5 sm:grid-cols-2">
              {COMMANDS.map((c) => (
                <code key={c} className="rounded-md bg-black/30 px-2 py-1 font-mono text-[11px] text-emerald-200/90">
                  {c}
                </code>
              ))}
            </div>
            <p className="mt-2.5 text-[11px] leading-relaxed text-white/40">
              Для звонков и SMS приложение один раз спросит разрешения «Контакты» и «Телефон». Без разрешения «Телефон» номер откроется в звонилке для подтверждения.
            </p>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            {[
              ["1. Скачайте APK Орион", "Нажмите «Скачать Орион 2.5» прямо внутри этого окна."],
              ["2. Обновите приложение", "Версия 2.5 подписана тем же ключом, что 2.4 — установите поверх, локальные данные сохранятся."],
              ["3. Назначьте приложения", "В Командах задайте приложение для пункта; в Настройках закрепите Карты, Музыку и другие aliases."],
            ].map(([title, desc]) => (
              <div key={title} className="rounded-xl border border-white/10 bg-white/[0.03] p-3.5">
                <p className="text-xs font-bold text-white">{title}</p>
                <p className="mt-1 text-xs leading-relaxed text-mist">{desc}</p>
              </div>
            ))}
          </div>

          <div className="rounded-xl border border-white/10 bg-black/35 p-3.5">
            <div className="flex items-center gap-2 text-xs font-semibold text-white">
              <Terminal size={14} className="text-emerald-300" />
              Открытый API на телефоне для других приложений
            </div>
            <code className="mt-2 block break-all font-mono text-xs text-emerald-300">
              POST http://127.0.0.1:8765/api/v1/respond  (Authorization: Bearer orion_...)
            </code>
            <code className="mt-1 block break-all font-mono text-[11px] text-cyan-300">
              Intent(&quot;app.orion.assistant.ACTION_RESPOND&quot;)
            </code>
          </div>

          <div className="flex items-start gap-2.5 rounded-xl border border-emerald-400/20 bg-emerald-500/[0.07] px-3.5 py-2.5 text-[11px] leading-relaxed text-emerald-100/85">
            <Smartphone size={15} className="mt-0.5 shrink-0 text-emerald-300" />
            <span>
              Всё работает автономно на телефоне: SQLite-база, распознавание речи и выполнение действий. Свой сервер можно подключить в «Настройках», но он не обязателен.
            </span>
          </div>
        </div>
      </Modal>
    </>
  );
}
