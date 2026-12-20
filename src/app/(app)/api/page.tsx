import { desc, eq } from "drizzle-orm";
import { AudioLines, Code, Globe, KeyRound, Shield, Smartphone } from "lucide-react";
import { headers } from "next/headers";

import { ApiKeyManager } from "@/components/api/ApiKeyManager";
import { CopyButton } from "@/components/CopyButton";
import { Badge, ButtonLink, Card, SectionHeading } from "@/components/ui";
import { db } from "@/db";
import { apiKeys } from "@/db/schema";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

const endpoints = [
  { method: "POST", path: "/api/v1/android/session", note: "Вход Android-приложения и получение ключа", auth: "email + пароль" },
  { method: "POST", path: "/api/v1/respond", note: "Распознать фразу и получить ответ", auth: "Bearer" },
  { method: "GET / POST", path: "/api/v1/commands", note: "Список команд (?all=1) и создание", auth: "Bearer" },
  { method: "PATCH / DELETE", path: "/api/v1/commands/{id}", note: "Изменить или удалить команду", auth: "Bearer" },
  { method: "GET / POST", path: "/api/v1/memory", note: "Прочитать или сохранить память", auth: "Bearer" },
  { method: "PATCH / DELETE", path: "/api/v1/memory/{id}", note: "Изменить или удалить запись", auth: "Bearer" },
  { method: "GET", path: "/api/v1/health", note: "Статус сервиса и счётчики", auth: "публичный" },
];

export default async function ApiPage() {
  const user = await requireUser();
  const keys = await db.select().from(apiKeys).where(eq(apiKeys.userId, user.id)).orderBy(desc(apiKeys.createdAt));

  const headerList = await headers();
  const host = headerList.get("x-forwarded-host") ?? headerList.get("host") ?? "localhost:3000";
  const proto = headerList.get("x-forwarded-proto") ?? "https";
  const baseUrl = `${proto}://${host}`;

  const requestExample = `POST ${baseUrl}/api/v1/respond
Authorization: Bearer golos_...
Content-Type: application/json

{ "text": "какая погода" }`;

  const responseExample = `{
  "ok": true,
  "via": "key",
  "input": "какая погода",
  "response": "Сейчас +18°, лёгкая облачность. Вечером возможен дождь.",
  "matchedCommand": {
    "name": "Погода",
    "wakeWord": "какая погода",
    "category": "Информатор"
  },
  "confidence": 96,
  "entities": [{ "type": "date", "value": "сегодня" }],
  "memory": null,
  "suggestions": ["напомни", "погода", "включи музыку"],
  "timestamp": "2026-01-01T12:00:00.000Z"
}`;

  const kotlinExample = `import okhttp3.*

val client = OkHttpClient()

val body = RequestBody.create(
    "application/json; charset=utf-8",
    """{"text": "какая погода"}"""
)

val request = Request.Builder()
    .url("${baseUrl}/api/v1/respond")
    .header("Authorization", "Bearer golos_...")
    .post(body)
    .build()

client.newCall(request).execute().use { response ->
    println(response.body?.string())
}`;

  return (
    <div className="space-y-6">
      <SectionHeading
        eyebrow="Открытый API"
        title="Вызывайте помощника из любого приложения"
        description="Один HTTP-запрос с Bearer-ключом — и другой Android-приложению возвращает ответ голосового ассистента в JSON."
        action={
          <div className="flex flex-wrap gap-2">
            <ButtonLink href="/android" variant="secondary">
              <Smartphone size={16} />
              Android APK
            </ButtonLink>
            <ButtonLink href="/playground" variant="secondary">
              <AudioLines size={16} />
              Консоль
            </ButtonLink>
          </div>
        }
      />

      <div className="grid gap-3 sm:grid-cols-2">
        <Card className="p-5">
          <div className="flex items-center gap-2 text-[11px] font-bold uppercase tracking-[0.14em] text-mist">
            <Globe size={14} className="text-violet-300" />
            Базовый URL
          </div>
          <code className="mt-3 block break-all rounded-lg border border-white/10 bg-black/40 px-3 py-2 font-mono text-[12px] text-white/75">
            {baseUrl}
          </code>
          <div className="mt-3">
            <CopyButton value={baseUrl} label="Скопировать URL" />
          </div>
        </Card>

        <Card className="p-5">
          <div className="flex items-center gap-2 text-[11px] font-bold uppercase tracking-[0.14em] text-mist">
            <Shield size={14} className="text-emerald-300" />
            Аутентификация
          </div>
          <p className="mt-3 text-xs leading-relaxed text-mist">
            Передавайте ключ в заголовке. Без ключа API вернёт <span className="text-rose-300">401</span>.
          </p>
          <code className="mt-2 block break-all rounded-lg border border-white/10 bg-black/40 px-3 py-2 font-mono text-[11px] text-white/70">
            Authorization: Bearer golos_…
          </code>
        </Card>
      </div>

      <Card className="p-5">
        <div className="flex items-center justify-between gap-3">
          <h2 className="text-sm font-bold text-white">Endpoints</h2>
          <Badge tone="neutral">CORS открыт</Badge>
        </div>
        <div className="mt-3 space-y-2">
          {endpoints.map((endpoint) => (
            <div
              key={`${endpoint.method}-${endpoint.path}`}
              className="flex flex-wrap items-center gap-2 rounded-xl border border-white/8 bg-white/[0.03] px-3 py-2.5"
            >
              <span className="rounded-md border border-emerald-400/25 bg-emerald-500/10 px-2 py-0.5 font-mono text-[10px] font-semibold text-emerald-300">
                {endpoint.method}
              </span>
              <code className="font-mono text-xs text-white/85">{endpoint.path}</code>
              <span className="ml-auto text-right text-[11px] text-white/35">{endpoint.note}</span>
              <Badge tone={endpoint.auth === "Bearer" ? "violet" : "neutral"}>{endpoint.auth}</Badge>
            </div>
          ))}
        </div>
      </Card>

      <div className="grid gap-3 lg:grid-cols-2">
        <Card className="overflow-hidden p-0">
          <div className="flex items-center justify-between border-b border-white/8 px-4 py-2.5">
            <span className="font-mono text-[11px] text-white/45">Запрос</span>
            <CopyButton value={requestExample} label="" className="px-2" />
          </div>
          <pre className="overflow-x-auto p-4 font-mono text-[11px] leading-relaxed text-white/70">
            <code>{requestExample}</code>
          </pre>
        </Card>

        <Card className="overflow-hidden p-0">
          <div className="flex items-center justify-between border-b border-white/8 px-4 py-2.5">
            <span className="font-mono text-[11px] text-white/45">Ответ · JSON</span>
            <CopyButton value={responseExample} label="" className="px-2" />
          </div>
          <pre className="max-h-64 overflow-auto p-4 font-mono text-[11px] leading-relaxed text-white/70">
            <code>{responseExample}</code>
          </pre>
        </Card>
      </div>

      <Card className="overflow-hidden p-0">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/8 px-4 py-2.5">
          <div className="flex items-center gap-2">
            <Smartphone size={14} className="text-violet-300" />
            <span className="font-mono text-[11px] text-white/45">Kotlin · OkHttp · Android</span>
          </div>
          <CopyButton value={kotlinExample} label="Скопировать код" />
        </div>
        <pre className="overflow-x-auto p-4 font-mono text-[11px] leading-relaxed text-white/70">
          <code>{kotlinExample}</code>
        </pre>
      </Card>

      <div className="space-y-3">
        <div className="flex items-center justify-between gap-3">
          <div>
            <h2 className="flex items-center gap-2 text-lg font-extrabold text-white">
              <KeyRound size={18} className="text-violet-300" />
              API-ключи
            </h2>
            <p className="mt-1 text-xs text-mist">Ключи создаются в панели и отзываются в один клик.</p>
          </div>
          <Code size={18} className="hidden text-white/20 sm:block" />
        </div>
        <ApiKeyManager keys={keys} />
      </div>
    </div>
  );
}
