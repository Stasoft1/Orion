import { randomBytes, createHash } from "node:crypto";
import { and, eq, gt } from "drizzle-orm";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { compare, hash } from "bcryptjs";

import { db } from "@/db";
import { apiKeys, sessions, users, type User } from "@/db/schema";

export const SESSION_COOKIE = "golos_session";
const SESSION_TTL_MS = 1000 * 60 * 60 * 24 * 30;

export async function hashPassword(password: string) {
  return hash(password, 10);
}

export async function checkPassword(password: string, passwordHash: string) {
  return compare(password, passwordHash);
}

export function sha256(value: string) {
  return createHash("sha256").update(value).digest("hex");
}

export function newApiKeySecret() {
  return `golos_${randomBytes(24).toString("base64url")}`;
}

export async function createSession(userId: string) {
  const token = randomBytes(32).toString("hex");
  const expiresAt = new Date(Date.now() + SESSION_TTL_MS);
  await db.insert(sessions).values({ id: token, userId, expiresAt });

  const store = await cookies();
  store.set(SESSION_COOKIE, token, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    expires: expiresAt,
  });
}

export async function destroySession() {
  const store = await cookies();
  const token = store.get(SESSION_COOKIE)?.value;
  if (token) {
    await db.delete(sessions).where(eq(sessions.id, token));
  }
  store.delete(SESSION_COOKIE);
}

export async function getSessionUser(): Promise<User | null> {
  const store = await cookies();
  const token = store.get(SESSION_COOKIE)?.value;
  if (!token) return null;

  const rows = await db
    .select({ user: users })
    .from(sessions)
    .innerJoin(users, eq(sessions.userId, users.id))
    .where(and(eq(sessions.id, token), gt(sessions.expiresAt, new Date())))
    .limit(1);

  return rows[0]?.user ?? null;
}

export async function requireUser(): Promise<User> {
  const user = await getSessionUser();
  if (!user) redirect("/auth");
  return user;
}

export async function resolveApiCaller(req: Request): Promise<{ userId: string; via: "key" | "session" } | null> {
  const authHeader = req.headers.get("authorization") ?? "";
  const rawKey = req.headers.get("x-api-key") ?? (authHeader.toLowerCase().startsWith("bearer ") ? authHeader.slice(7).trim() : null);

  if (rawKey) {
    const secret = rawKey.trim();
    const rows = await db.select().from(apiKeys).where(eq(apiKeys.keyHash, sha256(secret))).limit(1);
    const key = rows[0];
    if (!key) return null;
    await db.update(apiKeys).set({ lastUsedAt: new Date() }).where(eq(apiKeys.id, key.id));
    return { userId: key.userId, via: "key" };
  }

  // Same-origin fallback: the playground uses the web session cookie.
  const user = await getSessionUser();
  if (!user) return null;
  return { userId: user.id, via: "session" };
}
