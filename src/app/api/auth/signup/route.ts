import { eq } from "drizzle-orm";

import { db } from "@/db";
import { users } from "@/db/schema";
import { createSession, hashPassword } from "@/lib/auth";
import { apiJson } from "@/lib/http";
import { seedDefaults } from "@/lib/seed";

export async function POST(req: Request) {
  const body = await req.json().catch(() => ({}));
  const name = String(body?.name ?? "").trim();
  const email = String(body?.email ?? "").trim().toLowerCase();
  const password = String(body?.password ?? "");

  if (name.length < 2) {
    return apiJson({ error: "Введите имя (минимум 2 символа)." }, 400);
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return apiJson({ error: "Введите корректный email." }, 400);
  }
  if (password.length < 6) {
    return apiJson({ error: "Пароль должен быть не короче 6 символов." }, 400);
  }

  const existing = await db.select({ id: users.id }).from(users).where(eq(users.email, email)).limit(1);
  if (existing.length) {
    return apiJson({ error: "Пользователь с таким email уже зарегистрирован." }, 409);
  }

  const [user] = await db
    .insert(users)
    .values({ name, email, passwordHash: await hashPassword(password) })
    .returning();

  await seedDefaults(user.id, name);
  await createSession(user.id);

  return apiJson({ ok: true, user: { id: user.id, name: user.name, email: user.email } }, 201);
}
