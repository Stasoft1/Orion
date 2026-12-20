import { and, eq } from "drizzle-orm";

import { db } from "@/db";
import { commands } from "@/db/schema";
import { resolveApiCaller } from "@/lib/auth";
import { apiJson, apiOptions } from "@/lib/http";

export const dynamic = "force-dynamic";

export async function OPTIONS() {
  return apiOptions();
}

function cleanKeywords(value: unknown, fallback: string[]): string[] {
  const list = Array.isArray(value)
    ? value.map((item) => String(item).trim())
    : String(value ?? "").split(",").map((item) => item.trim());
  const cleaned = Array.from(new Set(list.filter(Boolean)));
  return cleaned.length ? cleaned : fallback;
}

export async function PATCH(req: Request, { params }: { params: Promise<{ id: string }> }) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const { id } = await params;
  const [existing] = await db
    .select()
    .from(commands)
    .where(and(eq(commands.id, id), eq(commands.userId, caller.userId)))
    .limit(1);
  if (!existing) return apiJson({ error: "not_found", message: "Команда не найдена." }, 404);

  const body = await req.json().catch(() => ({}));
  const name = body?.name === undefined ? existing.name : String(body.name).trim();
  const wakeWord = body?.wakeWord === undefined ? existing.wakeWord : String(body.wakeWord).trim();
  const responseText = body?.response === undefined ? existing.response : String(body.response).trim();
  const category = body?.category === undefined ? existing.category : String(body.category).trim() || "Другое";
  const isActive = body?.isActive === undefined ? existing.isActive : Boolean(body.isActive);
  const keywords = body?.keywords === undefined
    ? existing.keywords
    : cleanKeywords(body.keywords, existing.keywords);

  if (name.length < 2 || wakeWord.length < 2 || responseText.length < 3) {
    return apiJson({ error: "bad_request", message: "Заполните название, фразу и ответ." }, 400);
  }

  const [updated] = await db
    .update(commands)
    .set({ name, wakeWord, response: responseText, category, isActive, keywords, updatedAt: new Date() })
    .where(and(eq(commands.id, id), eq(commands.userId, caller.userId)))
    .returning();

  return apiJson({ ok: true, command: updated });
}

export async function DELETE(req: Request, { params }: { params: Promise<{ id: string }> }) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const { id } = await params;
  const deleted = await db
    .delete(commands)
    .where(and(eq(commands.id, id), eq(commands.userId, caller.userId)))
    .returning({ id: commands.id });

  if (!deleted.length) return apiJson({ error: "not_found", message: "Команда не найдена." }, 404);
  return apiJson({ ok: true });
}
