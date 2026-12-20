"use client";

import { Check, Download, FileArchive, Package, ShieldCheck, Timer } from "lucide-react";
import { useState, type ReactNode } from "react";
import { DownloadAssetButton } from "@/components/DownloadAssetButton";
import { Modal } from "@/components/Modal";
import { ANDROID_RELEASE } from "@/lib/android-release";

const primary = "inline-flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-violet-500 via-indigo-500 to-cyan-500 px-4 py-2.5 text-sm font-semibold text-white transition hover:brightness-110";
const secondary = "inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-white/[0.09]";

export function AndroidModalButton({ className, children }: { className: string; children: ReactNode }) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button type="button" onClick={() => setOpen(true)} className={className}>{children}</button>
      <Modal
        open={open} onClose={() => setOpen(false)} wide
        title={`${ANDROID_RELEASE.appName} ${ANDROID_RELEASE.version} · «Эй, Орион» в фоне`}
        description="Дежурный режим без сессий распознавателя: только локальный VAD, поэтому в паузах тишина. Сессия открывается, когда вы начали говорить."
      >
        <div className="space-y-5">
          <div className="rounded-2xl border border-violet-400/25 bg-violet-500/[0.08] p-4">
            <div className="flex items-center gap-2 text-sm font-bold text-violet-200"><Timer size={18} /> Новое: «Выполнять после паузы»</div>
            <p className="mt-2 text-sm leading-relaxed text-mist">
              Переключатель в настройках, пауза <b className="text-white">1 / 1,5 / 2 / 3 с</b>, обратный отсчёт и «Отмена».
              По умолчанию функция выключена. Включённая настройка сохраняется на телефоне.
            </p>
            <div className="mt-4 flex flex-wrap items-start gap-2.5">
              <DownloadAssetButton assetKey="apk" filename={ANDROID_RELEASE.apkFilename} mimeType="application/octet-stream" className={primary}>
                <Download size={16} /> Скачать APK v{ANDROID_RELEASE.shortVersion}
              </DownloadAssetButton>
              <DownloadAssetButton assetKey="apkZip" filename={ANDROID_RELEASE.zipFilename} mimeType="application/zip" className={secondary}>
                <Package size={16} /> APK в ZIP
              </DownloadAssetButton>
              <DownloadAssetButton assetKey="source" filename={ANDROID_RELEASE.sourceFilename} mimeType="application/zip" className={secondary}>
                <FileArchive size={16} /> Исходники
              </DownloadAssetButton>
            </div>
          </div>
          <ol className="space-y-3 text-sm text-mist">
            {[
              ["Отдельное приложение «Орион»", `Пакет ${ANDROID_RELEASE.applicationId}. Ставится рядом с прежней «Голос Авто» 2.2, не обновляя её: записи старого приложения остаются в нём, автоматического переноса нет.`],
              ["Включите фоновую службу", "Настройки → «Слушать «эй, Орион» в фоне» → включить и разрешить микрофон с уведомлениями."],
              ["Выберите приложения", "Вкладка «Приложения»: музыка → Spotify или Яндекс Музыку, карты → навигатор, напоминания → календарь."],
              ["Скажите команду", "Нажмите микрофон, произнесите «позвони маме», закончите фразу. После финального распознавания начнётся отсчёт — действие выполнится само."],
            ].map(([title, text], index) => (
              <li key={title} className="flex gap-3 rounded-xl border border-white/8 bg-white/[0.03] p-3.5">
                <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-violet-500/20 text-xs font-bold text-violet-200">{index + 1}</span>
                <div><p className="font-bold text-white">{title}</p><p className="mt-1 text-xs leading-relaxed">{text}</p></div>
              </li>
            ))}
          </ol>
          <div className="rounded-xl border border-emerald-400/20 bg-emerald-500/[0.07] p-3.5 text-xs leading-relaxed text-emerald-100/85">
            <p className="flex items-center gap-2 font-semibold"><ShieldCheck size={15} /> Контроль остаётся у вас</p>
            <p className="mt-2">Отмена во время отсчёта, ручное изменение текста, новая запись или уход с экрана снимают ожидающее действие. Промежуточные слова не исполняются, повторный callback не дублирует команду.</p>
          </div>
          <div className="rounded-xl border border-amber-400/20 bg-amber-500/[0.07] p-3.5 text-xs leading-relaxed text-amber-100/85">
            <p className="font-semibold">Звонки начнутся автоматически, если разрешено «Телефон».</p>
            <p className="mt-1">Микрофон всё ещё нужно включить нажатием. Постоянного фонового прослушивания нет. Ввод с клавиатуры и быстрые фразы отправляются вручную; распознавание зависит от сервиса Android.</p>
          </div>
          <p className="flex items-center gap-2 text-[11px] text-white/40"><Check size={13} className="text-emerald-400" /> Android 8.0+ · команды и память на телефоне · без внешнего сервера</p>
        </div>
      </Modal>
    </>
  );
}
