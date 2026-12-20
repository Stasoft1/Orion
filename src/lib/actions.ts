"use server";

import { and, eq } from "drizzle-orm";
import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";

import { db } from "@/db";
import { apiKeys, commands, memories } from "@/db/schema";
import { newApiKeySecret, requireUser, sha256 } from "@/lib/auth";
import { DEFAULT_CATEGORIES } from "@/lib/constants";
import type { ActionState } from "@/lib/action-state";

const CATEGORIES = DEFAULT_CATEGORIES;

function text(value: FormDataEntryValue | null) {
  return String(value ?? "").trim();
}

export async function saveCommand(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();

  const id = text(formData.get("id"));
  const name = text(formData.get("name"));
  const wakeWord = text(formData.get("wakeWord"));
  const response = text(formData.get("response"));
  const category = text(formData.get("category"));
  const isActive = formData.get("isActive") === "on";

  const keywords = Array.from(
    new Set(
      text(formData.get("keywords"))
        .split(",")
        .map((item) => item.trim())
        .filter(Boolean),
    ),
  );

  if (name.length < 2) return { status: "error", error: "Введите название команды (минимум 2 символа)." };
  if (wakeWord.length < 2) return { status: "error", error: "Укажите фразу пробуждения." };
  if (response.length < 3) return { status: "error", error: "Добавьте ответ ассистента." };

  const values = {
    name,
    wakeWord,
    keywords: keywords.length ? keywords : [wakeWord],
    category: CATEGORIES.includes(category) ? category : "Другое",
    response,
    isActive,
    updatedAt: new Date(),
  };

  if (id) {
    await db.update(commands).set(values).where(and(eq(commands.id, id), eq(commands.userId, user.id)));
  } else {
    await db.insert(commands).values({ ...values, userId: user.id });
  }

  revalidatePath("/commands");
  revalidatePath("/dashboard");
  redirect("/commands");
}

export async function removeCommand(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();
  const id = text(formData.get("id"));
  if (!id) return { status: "error", error: "Команда не найдена." };

  await db.delete(commands).where(and(eq(commands.id, id), eq(commands.userId, user.id)));
  revalidatePath("/commands");
  revalidatePath("/dashboard");
  redirect("/commands");
}

export async function toggleCommand(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();
  const id = text(formData.get("id"));
  const active = formData.get("isActive") === "on";
  if (!id) return { status: "error", error: "Команда не найдена." };

  await db
    .update(commands)
    .set({ isActive: active, updatedAt: new Date() })
    .where(and(eq(commands.id, id), eq(commands.userId, user.id)));

  revalidatePath("/commands");
  revalidatePath("/dashboard");
  return { status: "success" };
}

export async function saveMemory(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();

  const id = text(formData.get("id"));
  const key = text(formData.get("key")).toLowerCase();
  const value = text(formData.get("value"));
  const note = text(formData.get("note"));

  if (key.length < 1) return { status: "error", error: "Укажите ключ памяти." };
  if (value.length < 1) return { status: "error", error: "Укажите значение, которое запомнит ассистент." };

  if (id) {
    await db
      .update(memories)
      .set({ key, value, note, updatedAt: new Date() })
      .where(and(eq(memories.id, id), eq(memories.userId, user.id)));
  } else {
    await db
      .insert(memories)
      .values({ userId: user.id, key, value, note })
      .onConflictDoUpdate({
        target: [memories.userId, memories.key],
        set: { value, note, updatedAt: new Date() },
      });
  }

  revalidatePath("/memory");
  revalidatePath("/dashboard");
  return { status: "success" };
}

export async function removeMemory(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();
  const id = text(formData.get("id"));
  if (!id) return { status: "error", error: "Запись не найдена." };

  await db.delete(memories).where(and(eq(memories.id, id), eq(memories.userId, user.id)));
  revalidatePath("/memory");
  revalidatePath("/dashboard");
  return { status: "success" };
}

export async function createApiKey(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();
  const name = text(formData.get("name")) || "Новый ключ";

  const secret = newApiKeySecret();
  await db.insert(apiKeys).values({
    userId: user.id,
    name,
    keyPrefix: secret.slice(0, 14),
    keyHash: sha256(secret),
    keySecret: secret,
  });

  revalidatePath("/api");
  return { status: "success", secret };
}

export async function revokeApiKey(prev: ActionState, formData: FormData): Promise<ActionState> {
  void prev;
  const user = await requireUser();
  const id = text(formData.get("id"));
  if (!id) return { status: "error", error: "Ключ не найден." };

  await db.delete(apiKeys).where(and(eq(apiKeys.id, id), eq(apiKeys.userId, user.id)));
  revalidatePath("/api");
  return { status: "success" };
}
