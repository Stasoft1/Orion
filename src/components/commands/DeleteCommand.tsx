"use client";

import { Trash2 } from "lucide-react";
import { useActionState, useState } from "react";

import { Modal } from "@/components/Modal";
import { Button } from "@/components/ui";
import { removeCommand } from "@/lib/actions";
import { initialState } from "@/lib/action-state";

export function DeleteCommand({ id, name }: { id: string; name: string }) {
  const [open, setOpen] = useState(false);
  const [state, action, pending] = useActionState(removeCommand, initialState);

  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="inline-flex items-center gap-1.5 rounded-lg border border-transparent px-2 py-1.5 text-xs font-semibold text-white/40 transition hover:border-rose-500/30 hover:bg-rose-500/10 hover:text-rose-200"
      >
        <Trash2 size={14} />
        Удалить
      </button>

      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title="Удалить команду?"
        description="Она исчезнет из панели и больше не будет доступна через API."
      >
        <p className="rounded-xl border border-white/10 bg-black/30 px-3.5 py-3 text-sm text-white/80">
          «{name}»
        </p>
        {state.error && <p className="mt-3 text-xs text-rose-300">{state.error}</p>}
        <form action={action} className="mt-5 flex gap-2">
          <input type="hidden" name="id" value={id} />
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
