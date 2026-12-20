import { desc, eq } from "drizzle-orm";
import {
  ArrowRight,
  AudioLines,
  Brain,
  ChevronRight,
  Download,
  KeyRound,
  Mic,
  Package,
  Plus,
  Shield,
  Smartphone,
} from "lucide-react";
import Link from "next/link";
import { ANDROID_RELEASE } from "@/lib/android-release";

import { AndroidModalButton } from "@/components/AndroidModalButton";
import { CopyButton } from "@/components/CopyButton";
import { DownloadAssetButton } from "@/components/DownloadAssetButton";
import { VoiceOrb } from "@/components/VoiceOrb";
import { Badge, ButtonLink, Card, StatCard } from "@/components/ui";
import { db } from "@/db";
import { apiKeys, commands, memories } from "@/db/schema";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

function maskKey(secret: string) {
  if (secret.length < 16) return secret;
  return `${secret.slice(0, 12)}••••••${secret.slice(-4)}`;
}

export default async function DashboardPage() {
  const user = await requireUser();

  const [commandRows, memoryRows, keyRows] = await Promise.all([
    db.select().from(commands).where(eq(commands.userId, user.id)).orderBy(desc(commands.createdAt)),
    db.select().from(memories).where(eq(memories.userId, user.id)).orderBy(memories.createdAt),
    db.select().from(apiKeys).where(eq(apiKeys.userId, user.id)).orderBy(desc(apiKeys.createdAt)).limit(1),
  ]);

  const activeCommands = commandRows.filter((command) => command.isActive);
  const mainKey = keyRows[0];
  const curl = mainKey
    ? `curl -X POST https://api.example.com/api/v1/respond \\
  -H "Authorization: Bearer ${mainKey.keySecret}" \\
  -H "Content-Type: application/json" \\
  -d '{"text": "какая погода"}'`
    : "";

  return (
    <div className="space-y-6">
      <Card className="relative overflow-hidden p-5 sm:p-7">
        <div className="absolute inset-0 bg-gradient-to-br from-violet-600/25 via-transparent to-cyan-500/10" />
        <div className="relative flex flex-col gap-6 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <Badge tone="emerald">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
              Ассистент онлайн
            </Badge>
            <h1 className="mt-3 text-2xl font-extrabold tracking-tight sm:text-3xl">Привет, {user.name}</h1>
            <p className="mt-2 max-w-lg text-sm leading-relaxed text-mist">
              У вас {commandRows.length} команд и {memoryRows.length} записей памяти. Отправьте фразу в консоль или
              вызовите помощника из другого приложения через API.
            </p>
            <div className="mt-5 flex flex-wrap items-start gap-2.5">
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
                <Package size={16} className="text-cyan-300" />
                APK v{ANDROID_RELEASE.shortVersion} в .ZIP
              </DownloadAssetButton>
              <AndroidModalButton className="inline-flex items-center justify-center gap-2 rounded-xl border border-white/12 bg-white/[0.05] px-4 py-2.5 text-sm font-semibold text-white transition hover:border-white/25 hover:bg-white/[0.09]">
                <Smartphone size={16} />
                Инструкция Android
              </AndroidModalButton>
              <ButtonLink href="/commands/new" variant="secondary">
                <Plus size={16} />
                Новая команда
              </ButtonLink>
              <ButtonLink href="/playground" variant="secondary">
                <AudioLines size={16} />
                Консоль
              </ButtonLink>
            </div>
          </div>
          <div className="hidden shrink-0 sm:block">
            <VoiceOrb size={172} />
          </div>
        </div>
      </Card>

      <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Команды" value={commandRows.length} hint="всего" icon={<Mic size={16} />} />
        <StatCard label="Активные" value={activeCommands.length} hint="для API" icon={<AudioLines size={16} />} />
        <StatCard label="Память" value={memoryRows.length} hint="записей" icon={<Brain size={16} />} />
        <StatCard label="API-ключи" value={keyRows.length} hint="в обращении" icon={<KeyRound size={16} />} />
      </div>

      <div className="grid gap-4 lg:grid-cols-[1.35fr_1fr]">
        <Card className="p-5">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-sm font-bold text-white">Последние команды</h2>
            <Link href="/commands" className="text-xs font-semibold text-violet-300 transition hover:text-violet-200">
              Все команды
            </Link>
          </div>

          {commandRows.length === 0 ? (
            <div className="rounded-xl border border-dashed border-white/12 px-4 py-8 text-center">
              <p className="text-sm text-mist">Пока нет команд.</p>
              <ButtonLink href="/commands/new" variant="secondary" className="mt-3">
                Создать первую
              </ButtonLink>
            </div>
          ) : (
            <div className="divide-y divide-white/5">
              {commandRows.slice(0, 4).map((command) => (
                <Link
                  key={command.id}
                  href={`/commands/${command.id}/edit`}
                  className="group flex items-center gap-3 py-3 transition hover:opacity-90"
                >
                  <span
                    className={`h-2 w-2 shrink-0 rounded-full ${command.isActive ? "bg-emerald-400" : "bg-white/25"}`}
                  />
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-semibold text-white">{command.name}</p>
                    <p className="truncate font-mono text-[11px] text-white/35">{command.wakeWord}</p>
                  </div>
                  <Badge tone={command.isActive ? "emerald" : "neutral"} className="hidden sm:inline-flex">
                    {command.isActive ? "активна" : "выкл"}
                  </Badge>
                  <ChevronRight size={15} className="text-white/20 transition group-hover:text-white/60" />
                </Link>
              ))}
            </div>
          )}
        </Card>

        <Card className="p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-bold text-white">API-ключ</h2>
            <KeyRound size={15} className="text-violet-300/70" />
          </div>
          {mainKey ? (
            <div className="mt-3 space-y-3">
              <code className="block break-all rounded-lg border border-white/10 bg-black/40 px-3 py-2 font-mono text-[11px] text-white/70">
                {maskKey(mainKey.keySecret)}
              </code>
              <div className="flex flex-wrap items-center gap-2">
                <CopyButton value={mainKey.keySecret} label="Скопировать ключ" />
                <Link href="/api" className="text-xs font-semibold text-violet-300 hover:text-violet-200">
                  Управлять ключами
                </Link>
              </div>
            </div>
          ) : (
            <div className="mt-3">
              <p className="text-sm text-mist">Ключ ещё не создан.</p>
              <ButtonLink href="/api" variant="secondary" className="mt-3">
                Создать ключ
              </ButtonLink>
            </div>
          )}

          <div className="mt-4 flex items-start gap-2 rounded-lg border border-white/8 bg-white/[0.03] px-3 py-2">
            <Shield size={14} className="mt-0.5 shrink-0 text-emerald-300/80" />
            <p className="text-[11px] leading-relaxed text-white/40">
              Ключ передаётся в заголовке <code className="font-mono text-white/60">Authorization: Bearer</code>.
            </p>
          </div>
        </Card>
      </div>

      <div className="grid gap-4 lg:grid-cols-[1.35fr_1fr]">
        <Card className="p-5">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-sm font-bold text-white">Память ассистента</h2>
            <Link href="/memory" className="text-xs font-semibold text-violet-300 transition hover:text-violet-200">
              Все записи
            </Link>
          </div>
          {memoryRows.length === 0 ? (
            <p className="rounded-xl border border-dashed border-white/12 px-4 py-6 text-center text-sm text-mist">
              Память пуста — добавьте первую запись.
            </p>
          ) : (
            <div className="grid gap-2 sm:grid-cols-2">
              {memoryRows.slice(0, 4).map((memory) => (
                <div key={memory.id} className="rounded-xl border border-white/8 bg-white/[0.03] px-3 py-2.5">
                  <p className="font-mono text-[10px] uppercase tracking-wider text-violet-300/70">{memory.key}</p>
                  <p className="mt-1 truncate text-sm font-semibold text-white">{memory.value}</p>
                </div>
              ))}
            </div>
          )}
        </Card>

        <Card className="p-5">
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-sm font-bold text-white">Быстрая проверка API</h2>
            <Link href="/api" className="text-xs font-semibold text-violet-300 transition hover:text-violet-200">
              Документация
            </Link>
          </div>
          {mainKey ? (
            <div>
              <pre className="max-h-40 overflow-auto rounded-lg border border-white/10 bg-black/40 p-3 font-mono text-[10.5px] leading-relaxed text-white/60">
                <code>{curl}</code>
              </pre>
              <div className="mt-2 flex items-center justify-between gap-2">
                <CopyButton value={curl} label="Скопировать curl" />
                <Link
                  href="/playground"
                  className="inline-flex items-center gap-1 text-xs font-semibold text-violet-300 hover:text-violet-200"
                >
                  Открыть консоль
                  <ArrowRight size={13} />
                </Link>
              </div>
            </div>
          ) : (
            <p className="text-sm text-mist">Создайте API-ключ, чтобы увидеть запрос.</p>
          )}
        </Card>
      </div>

      <Card className="flex flex-col gap-4 border-violet-400/20 bg-violet-500/[0.07] p-5 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-3">
          <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-violet-400/25 bg-violet-500/15 text-violet-200">
            <AudioLines size={18} />
          </span>
          <div>
            <p className="text-sm font-bold text-white">Голосовой ввод доступен в браузере</p>
            <p className="mt-1 text-xs leading-relaxed text-mist">
              На Android откройте консоль и нажмите на микрофон: Chrome распознаёт речь, а помощник ответит и озвучит
              результат.
            </p>
          </div>
        </div>
        <ButtonLink href="/playground" variant="secondary" className="shrink-0">
          Консоль
        </ButtonLink>
      </Card>
    </div>
  );
}
