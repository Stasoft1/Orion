import { and, eq } from "drizzle-orm";

import { db } from "@/db";
import { memories } from "@/db/schema";
import { resolveApiCaller } from "@/lib/auth";
import { apiJson, apiOptions } from "@/lib/http";

export const dynamic = "force-dynamic";

export async function OPTIONS() {
  return apiOptions();
}

/** GET /api/v1/memory — прочитать базу памяти ассистента. */
export async function GET(req: Request) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const rows = await db.select().from(memories).where(eq(memories.userId, caller.userId)).orderBy(memories.createdAt);

  return apiJson({
    ok: true,
    count: rows.length,
    memory: rows.map((row) => ({ id: row.id, key: row.key, value: row.value, note: row.note })),
  });
}

/** POST /api/v1/memory — сохранить данные через API (ключ + значение). */
export async function POST(req: Request) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const body = await req.json().catch(() => ({}));
  const key = String(body?.key ?? "").trim().toLowerCase();
  const value = String(body?.value ?? "").trim();
  const note = String(body?.note ?? "").trim();

  if (!key || !value) {
    return apiJson({ error: "bad_request", message: "Поля key и value обязательны." }, 400);
  }

  const [row] = await db
    .insert(memories)
    .values({ userId: caller.userId, key, value, note })
    .onConflictDoUpdate({
      target: [memories.userId, memories.key],
      set: { value, note, updatedAt: new Date() },
    })
    .returning();

  return apiJson({ ok: true, memory: { id: row.id, key: row.key, value: row.value } }, 201);
}

/** DELETE /api/v1/memory?id=... — удалить запись памяти. */
export async function DELETE(req: Request) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const id = new URL(req.url).searchParams.get("id");
  if (!id) return apiJson({ error: "bad_request", message: "Укажите параметр id." }, 400);

  const deleted = await db
    .delete(memories)
    .where(and(eq(memories.id, id), eq(memories.userId, caller.userId)))
    .returning({ id: memories.id });
  if (!deleted.length) return apiJson({ error: "not_found", message: "Запись не найдена." }, 404);
  return apiJson({ ok: true });
}
