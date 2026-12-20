import { db } from "@/db";
import { apiKeys, commands, memories } from "@/db/schema";
import { newApiKeySecret, sha256 } from "@/lib/auth";

/**
 * Gives a brand new account a working assistant out of the box:
 * a few voice commands, memory entries and one API key.
 */
export async function seedDefaults(userId: string, name: string) {
  await db.insert(commands).values([
    {
      userId,
      name: "Напоминание",
      wakeWord: "напомни",
      keywords: ["напомни", "напомнить", "напомни о", "срочно"],
      category: "Планировщик",
      response: "Записал напоминание. Дам знать, когда подойдёт время.",
      isActive: true,
    },
    {
      userId,
      name: "Погода",
      wakeWord: "какая погода",
      keywords: ["погода", "дождь", "температура", "солнечный"],
      category: "Информатор",
      response: "Сейчас +18°, лёгкая облачность. Вечером возможен дождь — возьмите зонт.",
      isActive: true,
    },
    {
      userId,
      name: "Музыка",
      wakeWord: "включи музыку",
      keywords: ["музыка", "музыку", "плейлист", "трек", "включи"],
      category: "Развлечения",
      response: "Включаю расслабляющий джаз. Уровень громкости 30%.",
      isActive: true,
    },
    {
      userId,
      name: "Заметка",
      wakeWord: "запиши заметку",
      keywords: ["заметка", "записать", "вспомни", "список"],
      category: "Планировщик",
      response: "Заметка сохранена в памяти ассистента. Я о ней помню.",
      isActive: true,
    },
  ]);

  await db.insert(memories).values([
    { userId, key: "имя", value: name, note: "Как обращаться к пользователю" },
    { userId, key: "город", value: "Москва", note: "Регион для прогноза погоды" },
    { userId, key: "любимый цвет", value: "фиолетовый", note: "" },
  ]);

  const secret = newApiKeySecret();
  await db.insert(apiKeys).values({
    userId,
    name: "Основной ключ",
    keyPrefix: secret.slice(0, 14),
    keyHash: sha256(secret),
    keySecret: secret,
  });
}
