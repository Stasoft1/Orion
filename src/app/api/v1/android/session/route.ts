import { desc, eq } from "drizzle-orm";

import { db } from "@/db";
import { apiKeys, users } from "@/db/schema";
import { checkPassword, hashPassword, newApiKeySecret, sha256 } from "@/lib/auth";
import { apiJson, apiOptions } from "@/lib/http";
import { seedDefaults } from "@/lib/seed";

export const dynamic = "force-dynamic";

export async function OPTIONS() {
  return apiOptions();
}

/**
 * Мобильная сессия для нативного Android-приложения.
 * После проверки email/пароля возвращает пользователя и его API-ключ.
 * POST { mode: "login" | "signup", name?, email, password }
 */
export async function POST(req: Request) {
  const body = await req.json().catch(() => ({}));
  const mode = body?.mode === "signup" ? "signup" : "login";
  const name = String(body?.name ?? "").trim();
  const email = String(body?.email ?? "").trim().toLowerCase();
  const password = String(body?.password ?? "");

  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return apiJson({ error: "Введите корректный email." }, 400);
  }
  if (password.length < 6) {
    return apiJson({ error: "Пароль должен быть не короче 6 символов." }, 400);
  }

  let userId: string;
  let userName: string;

  if (mode === "signup") {
    if (name.length < 2) return apiJson({ error: "Введите имя (минимум 2 символа)." }, 400);
    const existing = await db.select({ id: users.id }).from(users).where(eq(users.email, email)).limit(1);
    if (existing.length) return apiJson({ error: "Пользователь с таким email уже зарегистрирован." }, 409);

    const [created] = await db
      .insert(users)
      .values({ name, email, passwordHash: await hashPassword(password) })
      .returning();
    userId = created.id;
    userName = created.name;
    await seedDefaults(userId, userName);
  } else {
    const [existing] = await db.select().from(users).where(eq(users.email, email)).limit(1);
    if (!existing || !(await checkPassword(password, existing.passwordHash))) {
      return apiJson({ error: "Неверный email или пароль." }, 401);
    }
    userId = existing.id;
    userName = existing.name;
  }

  const [existingKey] = await db
    .select()
    .from(apiKeys)
    .where(eq(apiKeys.userId, userId))
    .orderBy(desc(apiKeys.createdAt))
    .limit(1);

  const secret = existingKey?.keySecret ?? newApiKeySecret();
  if (!existingKey) {
    await db.insert(apiKeys).values({
      userId,
      name: "Android-приложение",
      keyPrefix: secret.slice(0, 14),
      keyHash: sha256(secret),
      keySecret: secret,
    });
  }

  const response = apiJson({
    ok: true,
    user: { id: userId, name: userName, email },
    apiKey: secret,
    tokenType: "Bearer",
  });
  response.headers.set("Cache-Control", "no-store");
  return response;
}
