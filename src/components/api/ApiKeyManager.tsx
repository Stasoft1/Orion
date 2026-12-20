"use client";

import { Eye, EyeOff, KeyRound, Plus, Trash2 } from "lucide-react";
import { useActionState, useState } from "react";

import type { ApiKey } from "@/db/schema";
import { Modal } from "@/components/Modal";
import { CopyButton } from "@/components/CopyButton";
import { Badge, Button, Card, Field, inputClass } from "@/components/ui";
import { createApiKey, revokeApiKey } from "@/lib/actions";
import { initialState } from "@/lib/action-state";

function mask(secret: string) {
  if (secret.length < 16) return secret;
  return `${secret.slice(0, 12)}••••••${secret.slice(-4)}`;
}

function CreateKeyModal({ onClose }: { onClose: () => void }) {
  const [state, action, pending] = useActionState(createApiKey, initialState);

  return (
    <Modal
      open
      onClose={onClose}
      title="Новый API-ключ"
      description="Ключ понадобится Android-приложению для обращения к помощнику."
    >
      {state.secret ? (
        <div className="space-y-4">
          <div className="rounded-xl border border-emerald-400/30 bg-emerald-500/10 px-3.5 py-3 text-sm text-emerald-200">
            Ключ создан. Сохраните его — он понадобится в Android-приложении.
          </div>
          <code className="block break-all rounded-xl border border-white/12 bg-black/40 px-3.5 py-3 font-mono text-xs text-white/80">
            {state.secret}
          </code>
          <div className="flex flex-wrap gap-2">
            <CopyButton value={state.secret} label="Скопировать ключ" />
            <Button type="button" variant="secondary" className="ml-auto" onClick={onClose}>
              Готово
            </Button>
          </div>
        </div>
      ) : (
        <form action={action} className="space-y-4">
          <Field label="Название" htmlFor="key-name" hint="Например: «Приложение погоды» или «Тестовый ключ».">
            <input id="key-name" name="name" className={inputClass} placeholder="Новый ключ" />
          </Field>
          <div className="rounded-xl border border-white/10 bg-black/30 px-3.5 py-3">
            <p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-mist">Как вызывать</p>
            <p className="mt-1.5 font-mono text-[11px] leading-relaxed text-white/55">
              Authorization: Bearer golos_…
            </p>
          </div>
          {state.error && <p className="text-xs text-rose-300">{state.error}</p>}
          <div className="flex gap-2">
            <Button type="button" variant="secondary" className="flex-1" onClick={onClose}>
              Отмена
            </Button>
            <Button type="submit" className="flex-1" disabled={pending}>
              {pending ? "Создаём…" : "Создать ключ"}
            </Button>
          </div>
        </form>
      )}
    </Modal>
  );
}

function KeyCard({ apiKey }: { apiKey: ApiKey }) {
  const [open, setOpen] = useState(false);
  const [revealed, setRevealed] = useState(false);
  const [state, action, pending] = useActionState(revokeApiKey, initialState);

  return (
    <Card className="p-4">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <div className="flex items-center gap-2">
            <KeyRound size={14} className="text-violet-300" />
            <p className="truncate text-sm font-bold text-white">{apiKey.name}</p>
          </div>
          <code className="mt-1.5 block truncate font-mono text-[11px] text-white/45">
            {revealed ? apiKey.keySecret : mask(apiKey.keySecret)}
          </code>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          <button
            type="button"
            onClick={() => setRevealed((value) => !value)}
            className="rounded-lg border border-transparent p-1.5 text-white/35 transition hover:border-white/15 hover:bg-white/[0.06] hover:text-white"
            aria-label={revealed ? "Скрыть ключ" : "Показать ключ"}
          >
            {revealed ? <EyeOff size={14} /> : <Eye size={14} />}
          </button>
          <CopyButton value={apiKey.keySecret} label="" className="px-2" />
        </div>
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-2">
        <Badge tone="neutral">
          создан {new Date(apiKey.createdAt).toLocaleDateString("ru-RU")}
        </Badge>
        <Badge tone={apiKey.lastUsedAt ? "emerald" : "neutral"}>
          {apiKey.lastUsedAt
            ? `использован ${new Date(apiKey.lastUsedAt).toLocaleDateString("ru-RU")}`
            : "ещё не используется"}
        </Badge>
        <button
          type="button"
          onClick={() => setOpen(true)}
          className="ml-auto inline-flex items-center gap-1 rounded-lg border border-transparent px-2 py-1 text-[11px] font-semibold text-white/40 transition hover:border-rose-500/30 hover:bg-rose-500/10 hover:text-rose-200"
        >
          <Trash2 size={13} />
          Отозвать
        </button>
      </div>

      {open && (
        <Modal
          open
          onClose={() => setOpen(false)}
          title="Отозвать API-ключ?"
          description="Приложения с этим ключом больше не смогут обращаться к помощнику."
        >
          <p className="rounded-xl border border-white/10 bg-black/30 px-3.5 py-3 text-sm text-white/80">
            {apiKey.name}
          </p>
          {state.error && <p className="mt-3 text-xs text-rose-300">{state.error}</p>}
          <form action={action} className="mt-5 flex gap-2">
            <input type="hidden" name="id" value={apiKey.id} />
            <Button type="button" variant="secondary" className="flex-1" onClick={() => setOpen(false)}>
              Отмена
            </Button>
            <Button type="submit" variant="danger" className="flex-1" disabled={pending}>
              {pending ? "Отзываем…" : "Отозвать"}
            </Button>
          </form>
        </Modal>
      )}
    </Card>
  );
}

export function ApiKeyManager({ keys }: { keys: ApiKey[] }) {
  const [creating, setCreating] = useState(false);

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-mist">
          {keys.length} ключей · ключ передаётся в заголовке Authorization
        </p>
        <Button type="button" onClick={() => setCreating(true)}>
          <Plus size={16} />
          Создать ключ
        </Button>
      </div>

      {keys.length === 0 ? (
        <Card className="flex flex-col items-center gap-2 px-5 py-10 text-center">
          <KeyRound size={22} className="text-violet-300" />
          <p className="text-sm font-bold text-white">Ключей пока нет</p>
          <p className="max-w-sm text-xs text-mist">
            Создайте ключ, чтобы Android-приложение могло вызывать API помощника.
          </p>
        </Card>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          {keys.map((apiKey) => (
            <KeyCard key={apiKey.id} apiKey={apiKey} />
          ))}
        </div>
      )}

      {creating && <CreateKeyModal onClose={() => setCreating(false)} />}
    </div>
  );
}
