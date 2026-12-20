"use client";

import { useActionState } from "react";

import { toggleCommand } from "@/lib/actions";
import { initialState } from "@/lib/action-state";

export function ToggleCommand({ id, isActive }: { id: string; isActive: boolean }) {
  const [, action, pending] = useActionState(toggleCommand, initialState);

  return (
    <form action={action}>
      <input type="hidden" name="id" value={id} />
      <input type="hidden" name="isActive" value={isActive ? "off" : "on"} />
      <button
        type="submit"
        disabled={pending}
        title={isActive ? "Отключить команду" : "Включить команду"}
        className={`relative h-6 w-11 shrink-0 rounded-full border transition disabled:opacity-50 ${
          isActive ? "border-emerald-400/40 bg-emerald-500/25" : "border-white/12 bg-white/[0.06]"
        }`}
      >
        <span
          className={`absolute top-0.5 h-4 w-4 rounded-full transition-all ${
            isActive ? "left-6 bg-emerald-300" : "left-0.5 bg-white/50"
          }`}
        />
      </button>
    </form>
  );
}
