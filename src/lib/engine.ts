import type { Command, Memory } from "@/db/schema";

export type Entity = { type: "number" | "date" | "phrase" | "place"; value: string };

export function normalize(value: string): string {
  return value
    .toLowerCase()
    .replaceAll("ё", "е")
    .replace(/[^\p{L}\p{N}\s]/gu, " ")
    .replace(/\s+/g, " ")
    .trim();
}

function tokenize(value: string): string[] {
  return normalize(value).split(" ").filter(Boolean);
}

function scoreKeyword(input: string, keyword: string): number {
  const phrase = normalize(keyword);
  if (!phrase || phrase.length < 2) return 0;
  if (input === phrase) return 96;
  if (input.includes(phrase)) return 80 + Math.min(phrase.length, 18) * 0.4;
  if (phrase.includes(input) && input.length >= 4) return 62;

  const inputTokens = new Set(tokenize(input));
  const phraseTokens = tokenize(phrase);
  if (!phraseTokens.length) return 0;
  const hits = phraseTokens.filter((token) => inputTokens.has(token)).length;
  return (hits / phraseTokens.length) * 44;
}

export function matchCommand(text: string, commands: Command[]) {
  const input = normalize(text);
  if (!input) return null;

  let best: { command: Command; confidence: number } | null = null;

  for (const command of commands) {
    const phrases = [command.wakeWord, ...command.keywords, command.name];
    let score = 0;
    let hits = 0;
    for (const phrase of phrases) {
      const value = scoreKeyword(input, phrase);
      if (value > 0) hits += 1;
      score = Math.max(score, value);
    }
    if (hits > 1) score += 6;

    const confidence = Math.round(Math.max(0, Math.min(99, score)));
    if (confidence >= 34 && (!best || confidence > best.confidence)) {
      best = { command, confidence };
    }
  }

  return best;
}

export function findMemory(text: string, memories: Memory[]): Memory | null {
  const input = normalize(text);
  if (!input) return null;

  let best: { memory: Memory; score: number } | null = null;
  for (const memory of memories) {
    const key = normalize(memory.key);
    if (!key) continue;
    if (!input.includes(key)) continue;
    const score = key.length;
    if (!best || score > best.score) best = { memory, score };
  }
  return best?.memory ?? null;
}

export function extractEntities(text: string): Entity[] {
  const entities: Entity[] = [];
  const numbers = text.match(/\d+(?:[.,]\d+)?/g) ?? [];
  for (const value of numbers) entities.push({ type: "number", value });

  const dateWords = ["сегодня", "завтра", "вчера", "послезавтра", "каждый день", "каждое утро"];
  const lower = text.toLowerCase();
  for (const word of dateWords) {
    if (lower.includes(word)) entities.push({ type: "date", value: word });
  }

  const quoted = text.match(/["«“][^"»”]+["»”]/g) ?? [];
  for (const value of quoted) entities.push({ type: "phrase", value: value.replace(/["«»“”]/g, "") });

  return entities.slice(0, 6);
}

export function fallbackResponse(text: string, commands: Command[]): string {
  const active = commands.filter((command) => command.isActive).slice(0, 3);
  if (!active.length) {
    return "Я пока ничего не знаю. Создайте первую команду в панели управления — и я начну помогать.";
  }
  const examples = active.map((command) => `«${command.wakeWord}»`).join(", ");
  return `Я не нашёл подходящей команды для «${text.slice(0, 60)}». Попробуйте ${examples}.`;
}
