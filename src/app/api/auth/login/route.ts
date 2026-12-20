import { eq } from "drizzle-orm";

import { db } from "@/db";
import { users } from "@/db/schema";
import { checkPassword, createSession } from "@/lib/auth";
import { apiJson } from "@/lib/http";

export async function POST(req: Request) {
  const body = await req.json().catch(() => ({}));
  const email = String(body?.email ?? "").trim().toLowerCase();
  const password = String(body?.password ?? "");

  const [user] = await db.select().from(users).where(eq(users.email, email)).limit(1);
  if (!user || !(await checkPassword(password, user.passwordHash))) {
    return apiJson({ error: "Неверный email или пароль." }, 401);
  }

  await createSession(user.id);
  return apiJson({ ok: true, user: { id: user.id, name: user.name, email: user.email } });
}
