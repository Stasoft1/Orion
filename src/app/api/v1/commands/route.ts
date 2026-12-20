import { and, eq } from "drizzle-orm";

import { db } from "@/db";
import { commands } from "@/db/schema";
import { resolveApiCaller } from "@/lib/auth";
import { apiJson, apiOptions } from "@/lib/http";

export const dynamic = "force-dynamic";

export async function OPTIONS() {
  return apiOptions();
}

/**
 * GET /api/v1/commands — активные команды ассистента пользователя.
 * ?all=1 — вернуть все команды, включая отключённые.
 */
export async function GET(req: Request) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const includeInactive = new URL(req.url).searchParams.get("all") === "1";
  const rows = await db
    .select()
    .from(commands)
    .where(
      includeInactive
        ? eq(commands.userId, caller.userId)
        : and(eq(commands.userId, caller.userId), eq(commands.isActive, true)),
    )
    .orderBy(commands.createdAt);

  return apiJson({
    ok: true,
    count: rows.length,
    commands: rows.map((row) => ({
      id: row.id,
      name: row.name,
      wakeWord: row.wakeWord,
      keywords: row.keywords,
      category: row.category,
      response: row.response,
      isActive: row.isActive,
    })),
  });
}

/** POST /api/v1/commands — создать команду из Android-приложения. */
export async function POST(req: Request) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const body = await req.json().catch(() => ({}));
  const name = String(body?.name ?? "").trim();
  const wakeWord = String(body?.wakeWord ?? "").trim();
  const responseText = String(body?.response ?? "").trim();
  const category = String(body?.category ?? "").trim() || "Другое";
  const isActive = body?.isActive === undefined ? true : Boolean(body.isActive);
  const keywordInput: unknown[] = Array.isArray(body?.keywords)
    ? (body.keywords as unknown[])
    : String(body?.keywords ?? "").split(",");
  const keywords: string[] = Array.from(
    new Set(keywordInput.map((item) => String(item).trim()).filter((item) => item.length > 0)),
  );

  if (name.length < 2 || wakeWord.length < 2 || responseText.length < 3) {
    return apiJson({ error: "bad_request", message: "Заполните название, фразу и ответ." }, 400);
  }

  const [created] = await db
    .insert(commands)
    .values({
      userId: caller.userId,
      name,
      wakeWord,
      response: responseText,
      category,
      isActive,
      keywords: keywords.length ? keywords : [wakeWord],
    })
    .returning();

  return apiJson({ ok: true, command: created }, 201);
}
