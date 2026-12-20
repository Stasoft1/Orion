"use client";

import { Pencil, Plus, Search } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";

import type { Command } from "@/db/schema";
import { DeleteCommand } from "@/components/commands/DeleteCommand";
import { ToggleCommand } from "@/components/commands/ToggleCommand";
import { Badge, ButtonLink, Card, EmptyState } from "@/components/ui";

export function CommandsManager({ commands }: { commands: Command[] }) {
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("Все");

  const categories = useMemo(() => {
    const set = new Set(commands.map((command) => command.category));
    return ["Все", ...Array.from(set)];
  }, [commands]);

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    return commands.filter((command) => {
      const matchesCategory = category === "Все" || command.category === category;
      const haystack = [command.name, command.wakeWord, command.response, command.category, ...command.keywords]
        .join(" ")
        .toLowerCase();
      return matchesCategory && (!needle || haystack.includes(needle));
    });
  }, [commands, query, category]);

  return (
    <div className="space-y-4">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <div className="relative flex-1">
          <Search size={16} className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-white/30" />
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Поиск по названию, фразе или ответу"
            className="w-full rounded-xl border border-white/10 bg-white/[0.04] py-2.5 pl-10 pr-3.5 text-sm text-white outline-none transition placeholder:text-white/30 focus:border-violet-400/60 focus:bg-white/[0.06]"
          />
        </div>
        <ButtonLink href="/commands/new">
          <Plus size={16} />
          Новая команда
        </ButtonLink>
      </div>

      <div className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
        {categories.map((item) => (
          <button
            key={item}
            type="button"
            onClick={() => setCategory(item)}
            className={`shrink-0 rounded-full border px-3 py-1.5 text-xs font-semibold transition ${
              category === item
                ? "border-violet-400/40 bg-violet-500/20 text-violet-100"
                : "border-white/10 bg-white/[0.03] text-mist hover:text-white"
            }`}
          >
            {item}
          </button>
        ))}
      </div>

      {filtered.length === 0 ? (
        <EmptyState
          icon={<Search size={20} />}
          title="Ничего не найдено"
          description="Попробуйте изменить запрос или категорию. Либо создайте новую команду."
          action={<ButtonLink href="/commands/new">Создать команду</ButtonLink>}
        />
      ) : (
        <div className="grid gap-4 lg:grid-cols-2">
          {filtered.map((command) => (
            <Card key={command.id} className="flex flex-col p-4 sm:p-5">
              <div className="flex items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge tone={command.isActive ? "emerald" : "neutral"}>
                    {command.isActive ? "активна" : "выключена"}
                  </Badge>
                  <span className="text-[11px] uppercase tracking-wider text-white/35">{command.category}</span>
                </div>
                <ToggleCommand id={command.id} isActive={command.isActive} />
              </div>

              <h2 className="mt-3 text-base font-bold text-white">{command.name}</h2>
              <div className="mt-2">
                <span className="inline-flex items-center rounded-lg border border-violet-400/25 bg-violet-500/10 px-2.5 py-1 font-mono text-[11px] text-violet-200">
                  «{command.wakeWord}»
                </span>
              </div>

              <div className="mt-2.5 flex flex-wrap gap-1.5">
                {command.keywords.slice(0, 5).map((keyword) => (
                  <span
                    key={keyword}
                    className="rounded-md bg-white/[0.06] px-2 py-0.5 font-mono text-[10px] text-white/45"
                  >
                    {keyword}
                  </span>
                ))}
              </div>

              <p className="mt-3 line-clamp-2 text-sm leading-relaxed text-mist">«{command.response}»</p>

              <div className="mt-auto flex items-center gap-2 border-t border-white/5 pt-3">
                <Link
                  href={`/commands/${command.id}/edit`}
                  className="inline-flex items-center gap-1.5 rounded-lg px-2 py-1.5 text-xs font-semibold text-mist transition hover:bg-white/[0.06] hover:text-white"
                >
                  <Pencil size={14} />
                  Редактировать
                </Link>
                <DeleteCommand id={command.id} name={command.name} />
                <span className="ml-auto font-mono text-[10px] text-white/25">
                  {new Date(command.createdAt).toLocaleDateString("ru-RU")}
                </span>
              </div>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
}
