import { desc, eq } from "drizzle-orm";
import { Plus } from "lucide-react";

import { CommandsManager } from "@/components/commands/CommandsManager";
import { ButtonLink, SectionHeading } from "@/components/ui";
import { db } from "@/db";
import { commands } from "@/db/schema";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

export default async function CommandsPage() {
  const user = await requireUser();
  const rows = await db
    .select()
    .from(commands)
    .where(eq(commands.userId, user.id))
    .orderBy(desc(commands.createdAt));

  const active = rows.filter((command) => command.isActive).length;

  return (
    <div className="space-y-5">
      <SectionHeading
        eyebrow="Команды"
        title="Голосовые команды"
        description={`${rows.length} команд · ${active} активны. Ассистент выбирает лучший матч по фразе пробуждения и ключевым словам.`}
        action={
          <ButtonLink href="/commands/new">
            <Plus size={16} />
            Новая команда
          </ButtonLink>
        }
      />
      <CommandsManager commands={rows} />
    </div>
  );
}
