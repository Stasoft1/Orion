import { eq } from "drizzle-orm";

import { db } from "@/db";
import { commands, memories } from "@/db/schema";
import { extractEntities, fallbackResponse, findMemory, matchCommand } from "@/lib/engine";

export async function runAssistant(userId: string, text: string) {
  const [commandRows, memoryRows] = await Promise.all([
    db.select().from(commands).where(eq(commands.userId, userId)),
    db.select().from(memories).where(eq(memories.userId, userId)),
  ]);

  const active = commandRows.filter((command) => command.isActive);
  const match = matchCommand(text, active);
  const memory = findMemory(text, memoryRows);

  // Exact command matches win, but a stored fact is preferred over a loose match.
  const memoryWins = Boolean(memory) && (!match || match.confidence < 90);

  let response: string;
  let matchedCommand: { id: string; name: string; wakeWord: string; category: string } | null = null;
  let confidence = 0;

  if (memoryWins && memory) {
    response = `В моей памяти: «${memory.key}» — ${memory.value}.`;
    confidence = 76;
  } else if (match) {
    response = match.command.response;
    matchedCommand = {
      id: match.command.id,
      name: match.command.name,
      wakeWord: match.command.wakeWord,
      category: match.command.category,
    };
    confidence = match.confidence;
  } else {
    response = fallbackResponse(text, active);
  }

  return {
    id: crypto.randomUUID(),
    input: text,
    response,
    matchedCommand,
    confidence,
    entities: extractEntities(text),
    memory: memory ? { key: memory.key, value: memory.value } : null,
    suggestions: active.slice(0, 3).map((command) => command.wakeWord),
    timestamp: new Date().toISOString(),
  };
}
