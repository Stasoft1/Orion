import { and, eq } from "drizzle-orm";

import { Playground } from "@/components/playground/Playground";
import { SectionHeading } from "@/components/ui";
import { db } from "@/db";
import { commands } from "@/db/schema";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

export default async function PlaygroundPage() {
  const user = await requireUser();

  const rows = await db
    .select({ wakeWord: commands.wakeWord })
    .from(commands)
    .where(and(eq(commands.userId, user.id), eq(commands.isActive, true)));

  const phrases = rows.map((row) => row.wakeWord);

  return (
    <div className="space-y-5">
      <SectionHeading
        eyebrow="Консоль"
        title="Голосовая консоль"
        description="Проверьте помощника как на телефоне: нажмите на микрофон, скажите фразу и послушайте ответ."
      />
      <Playground phrases={phrases} />
    </div>
  );
}
