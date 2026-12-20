"use client";

import { Brain, Database, Pencil, Plus, Trash2 } from "lucide-react";
import { useActionState, useCallback, useEffect, useState } from "react";

import type { Memory } from "@/db/schema";
import { Modal } from "@/components/Modal";
import { CopyButton } from "@/components/CopyButton";
import { Button, ButtonLink, Card, EmptyState, Field, inputClass } from "@/components/ui";
import { removeMemory, saveMemory } from "@/lib/actions";
import { initialState } from "@/lib/action-state";

function MemoryEditor({ memory, onClose }: { memory?: Memory; onClose: () => void }) {
  const [state, action, pending] = useActionState(saveMemory, initialState);

  useEffect(() => {
    if (state.status === "success") onClose();
  }, [state.status, onClose]);

  return (
    <Modal
      open
      onClose={onClose}
      title={memory ? "Редактировать запись" : "Новая запись памяти"}
      description="Ключ — фраза, по которой ассистент вспомнит запись."
    >
      <form action={action} className="space-y-4">
        {memory && <input type="hidden" name="id" value={memory.id} />}
        <Field label="Ключ" htmlFor="memory-key" hint="Например: город, имя, любимый трек.">
          <input
            id="memory-key"
            name="key"
            className={inputClass}
            defaultValue={memory?.key}
            placeholder="город"
            required
          />
        </Field>
        <Field label="Значение" htmlFor="memory-value">
          <input
            id="memory-value"
            name="value"
            className={inputClass}
            defaultValue={memory?.value}
            placeholder="Москва"
            required
          />
        </Field>
        <Field label="Заметка" htmlFor="memory-note" hint="Необязательно — для вас.">
          <input
            id="memory-note"
            name="note"
            className={inputClass}
            defaultValue={memory?.note ?? ""}
            placeholder="Регион для прогноза погоды"
          />
        </Field>

        {state.error && <p className="text-xs text-rose-300">{state.error}</p>}

        <div className="flex gap-2 pt-1">
          <Button type="button" variant="secondary" className="flex-1" onClick={onClose}>
            Отмена
          </Button>
          <Button type="submit" className="flex-1" disabled={pending}>
            {pending ? "Сохраняем…" : "Сохранить"}
          </Button>
        </div>
      </form>
    </Modal>
  );
}

function DeleteMemory({ memory }: { memory: Memory }) {
  const [open, setOpen] = useState(false);
  const [state, action, pending] = useActionState(removeMemory, initialState);

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="rounded-lg border border-transparent p-1.5 text-white/35 transition hover:border-rose-500/30 hover:bg-rose-500/10 hover:text-rose-200"
        aria-label="Удалить запись"
      >
        <Trash2 size={14} />
      </button>

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title="Удалить запись памяти?"
        description="Ассистент перестанет вспоминать эту запись."
      >
        <p className="rounded-xl border border-white/10 bg-black/30 px-3.5 py-3 text-sm text-white/80">
          <span className="font-mono text-xs text-violet-300/80">{memory.key}</span>
          <span className="mx-2 text-white/25">:</span>
          {memory.value}
        </p>
        {state.error && <p className="mt-3 text-xs text-rose-300">{state.error}</p>}
        <form action={action} className="mt-5 flex gap-2">
          <input type="hidden" name="id" value={memory.id} />
          <Button type="button" variant="secondary" className="flex-1" onClick={() => setOpen(false)}>
            Отмена
          </Button>
          <Button type="submit" variant="danger" className="flex-1" disabled={pending}>
            {pending ? "Удаляем…" : "Удалить"}
          </Button>
        </form>
      </Modal>
    </>
  );
}

export function MemoryManager({ memories }: { memories: Memory[] }) {
  const [editor, setEditor] = useState<{ open: boolean; memory?: Memory }>({ open: false });

  return (
    <div className="space-y-4">
      <Card className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center">
        <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border border-cyan-400/20 bg-cyan-500/10 text-cyan-300">
          <Database size={18} />
        </span>
        <div className="min-w-0 flex-1">
          <p className="text-sm font-bold text-white">Память доступна через API</p>
          <p className="mt-1 font-mono text-[11px] text-white/40">
            GET /api/v1/memory · POST /api/v1/memory {"{key, value}"}
          </p>
        </div>
        <div className="flex shrink-0 gap-2">
          <CopyButton
            value={`curl -X POST /api/v1/memory -H "Authorization: Bearer orion_..." -d '{"key":"город","value":"Москва"}'`}
            label="Пример запроса"
          />
          <ButtonLink href="/api" variant="secondary">
            Документация
          </ButtonLink>
        </div>
      </Card>

      <div className="flex items-center justify-between gap-3">
        <div className="flex items-center gap-2 text-xs text-mist">
          <Brain size={15} className="text-violet-300" />
          {memories.length} записей · ассистент вспоминает их по ключу
        </div>
        <Button type="button" onClick={() => setEditor({ open: true })}>
          <Plus size={16} />
          Добавить запись
        </Button>
      </div>

      {memories.length === 0 ? (
        <EmptyState
          icon={<Brain size={20} />}
          title="Память пуста"
          description="Сохраните факт, который ассистент должен помнить: город, имя или любимый трек."
          action={
            <Button type="button" onClick={() => setEditor({ open: true })}>
              <Plus size={16} />
              Добавить запись
            </Button>
          }
        />
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          {memories.map((memory) => (
            <Card key={memory.id} className="p-4">
              <div className="flex items-start justify-between gap-2">
                <span className="font-mono text-[10px] uppercase tracking-[0.14em] text-violet-300/80">
                  {memory.key}
                </span>
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    onClick={() => setEditor({ open: true, memory })}
                    className="rounded-lg border border-transparent p-1.5 text-white/35 transition hover:border-white/15 hover:bg-white/[0.06] hover:text-white"
                    aria-label="Редактировать запись"
                  >
                    <Pencil size={14} />
                  </button>
                  <DeleteMemory memory={memory} />
                </div>
              </div>
              <p className="mt-2 break-words text-base font-bold text-white">{memory.value}</p>
              {memory.note && <p className="mt-1 text-xs text-white/35">{memory.note}</p>}
            </Card>
          ))}
        </div>
      )}

      {editor.open && (
        <MemoryEditor memory={editor.memory} onClose={() => setEditor({ open: false })} />
      )}
    </div>
  );
}
