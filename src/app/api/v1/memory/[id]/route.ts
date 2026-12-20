import { and, eq } from "drizzle-orm";

import { db } from "@/db";
import { memories } from "@/db/schema";
import { resolveApiCaller } from "@/lib/auth";
import { apiJson, apiOptions } from "@/lib/http";

export const dynamic = "force-dynamic";

export async function OPTIONS() {
  return apiOptions();
}

export async function PATCH(req: Request, { params }: { params: Promise<{ id: string }> }) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const { id } = await params;
  const [existing] = await db
    .select()
    .from(memories)
    .where(and(eq(memories.id, id), eq(memories.userId, caller.userId)))
    .limit(1);
  if (!existing) return apiJson({ error: "not_found", message: "Запись не найдена." }, 404);

  const body = await req.json().catch(() => ({}));
  const key = body?.key === undefined ? existing.key : String(body.key).trim().toLowerCase();
  const value = body?.value === undefined ? existing.value : String(body.value).trim();
  const note = body?.note === undefined ? existing.note ?? "" : String(body.note ?? "").trim();

  if (!key || !value) {
    return apiJson({ error: "bad_request", message: "Поля key и value обязательны." }, 400);
  }

  const [updated] = await db
    .update(memories)
    .set({ key, value, note: note ?? "", updatedAt: new Date() })
    .where(and(eq(memories.id, id), eq(memories.userId, caller.userId)))
    .returning();

  return apiJson({ ok: true, memory: updated });
}

export async function DELETE(req: Request, { params }: { params: Promise<{ id: string }> }) {
  const caller = await resolveApiCaller(req);
  if (!caller) return apiJson({ error: "unauthorized" }, 401);

  const { id } = await params;
  const deleted = await db
    .delete(memories)
    .where(and(eq(memories.id, id), eq(memories.userId, caller.userId)))
    .returning({ id: memories.id });

  if (!deleted.length) return apiJson({ error: "not_found", message: "Запись не найдена." }, 404);
  return apiJson({ ok: true });
}
