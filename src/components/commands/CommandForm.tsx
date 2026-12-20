"use client";

import { AlertCircle, AudioLines, Mic, Save } from "lucide-react";
import { useActionState, useState } from "react";

import { Button, ButtonLink, Card, Field, inputClass } from "@/components/ui";
import { saveCommand } from "@/lib/actions";
import { initialState } from "@/lib/action-state";
import { DEFAULT_CATEGORIES } from "@/lib/constants";
import type { Command } from "@/db/schema";

export function CommandForm({
  command,
  categories = DEFAULT_CATEGORIES,
}: {
  command?: Command;
  categories?: string[];
}) {
  const [state, action, pending] = useActionState(saveCommand, initialState);
  const [wakeWord, setWakeWord] = useState(command?.wakeWord ?? "");
  const [response, setResponse] = useState(command?.response ?? "");

  return (
    <form action={action} className="grid gap-4 lg:grid-cols-[1.3fr_0.7fr]">
      <Card className="space-y-4 p-5">
        {state.error && (
          <div className="flex items-start gap-2 rounded-xl border border-rose-500/30 bg-rose-500/10 px-3.5 py-2.5 text-sm text-rose-200">
            <AlertCircle size={16} className="mt-0.5 shrink-0" />
            {state.error}
          </div>
        )}

        {command && <input type="hidden" name="id" value={command.id} />}

        <Field label="Название команды" htmlFor="name">
          <input
            id="name"
            name="name"
            className={inputClass}
            defaultValue={command?.name}
            placeholder="Например, «Погода»"
            required
            minLength={2}
          />
        </Field>

        <Field
          label="Фраза пробуждения"
          htmlFor="wakeWord"
          hint="Слово или фраза, которую произносит пользователь."
        >
          <input
            id="wakeWord"
            name="wakeWord"
            className={inputClass}
            value={wakeWord}
            onChange={(event) => setWakeWord(event.target.value)}
            placeholder="какая погода"
            required
            minLength={2}
          />
        </Field>

        <Field
          label="Ключевые слова"
          htmlFor="keywords"
          hint="Через запятую. Помогают распознавать вариации фразы."
        >
          <input
            id="keywords"
            name="keywords"
            className={inputClass}
            defaultValue={command?.keywords.join(", ") ?? ""}
            placeholder="погода, дождь, температура"
          />
        </Field>

        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Категория" htmlFor="category">
            <select
              id="category"
              name="category"
              className={inputClass}
              defaultValue={command?.category ?? categories[0]}
            >
              {categories.map((category) => (
                <option key={category} value={category} className="bg-panel text-white">
                  {category}
                </option>
              ))}
            </select>
          </Field>

          <Field label="Состояние">
            <label className="flex cursor-pointer items-center gap-3 rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2.5">
              <input
                type="checkbox"
                name="isActive"
                defaultChecked={command ? command.isActive : true}
                className="relative h-5 w-9 shrink-0 cursor-pointer appearance-none rounded-full border border-white/15 bg-white/10 transition before:absolute before:left-0.5 before:top-0.5 before:h-4 before:w-4 before:rounded-full before:bg-white/80 before:transition before:content-[''] checked:border-emerald-400/50 checked:bg-emerald-500/50 checked:before:translate-x-4 checked:before:bg-white"
              />
              <span className="text-sm text-white/80">Активна</span>
            </label>
          </Field>
        </div>

        <Field label="Ответ ассистента" htmlFor="response">
          <textarea
            id="response"
            name="response"
            rows={4}
            className={`${inputClass} resize-none`}
            value={response}
            onChange={(event) => setResponse(event.target.value)}
            placeholder="Сейчас +18°, лёгкая облачность…"
            required
            minLength={3}
          />
        </Field>

        <div className="flex flex-wrap gap-2 pt-1">
          <Button type="submit" disabled={pending}>
            <Save size={16} />
            {pending ? "Сохраняем…" : command ? "Сохранить изменения" : "Создать команду"}
          </Button>
          <ButtonLink href="/commands" variant="secondary">
            Отмена
          </ButtonLink>
        </div>
      </Card>

      <div className="space-y-4 lg:sticky lg:top-24 lg:self-start">
        <Card className="p-5">
          <p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-mist">Предпросмотр</p>

          <div className="mt-3 rounded-xl border border-white/10 bg-black/40 p-3">
            <p className="text-[10px] uppercase tracking-[0.18em] text-white/35">Вы сказали</p>
            <p className="mt-1 text-sm text-white/90">«{wakeWord || "—"}»</p>
          </div>

          <div className="mt-2 rounded-xl border border-violet-400/25 bg-violet-500/10 p-3">
            <p className="text-[10px] uppercase tracking-[0.18em] text-violet-300/70">Орион ответил</p>
            <p className="mt-1 text-sm text-white/90">«{response || "—"}»</p>
          </div>

          <div className="mt-3 flex items-center justify-between rounded-lg border border-white/10 bg-black/40 px-3 py-2 font-mono text-[10px] text-white/35">
            <span className="truncate">POST /api/v1/respond</span>
            <span className="text-emerald-300">200</span>
          </div>
        </Card>

        <Card className="p-5">
          <div className="flex items-center gap-2 text-sm font-bold text-white">
            <Mic size={15} className="text-violet-300" />
            Как это работает
          </div>
          <ol className="mt-3 list-decimal space-y-1.5 pl-4 text-xs leading-relaxed text-mist">
            <li>Android распознаёт речь и отправляет текст на API.</li>
            <li>Ассистент сравнивает фразу с командами и выбирает лучший матч.</li>
            <li>Возвращается ответ — его можно озвучить через speechSynthesis.</li>
          </ol>
          <div className="mt-4 flex items-center gap-2 rounded-lg border border-white/8 bg-white/[0.03] px-3 py-2">
            <AudioLines size={14} className="text-cyan-300" />
            <span className="text-[11px] text-white/45">Открытый API · Bearer-ключ</span>
          </div>
        </Card>
      </div>
    </form>
  );
}
