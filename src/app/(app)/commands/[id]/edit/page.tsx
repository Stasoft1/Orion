import { and, eq } from "drizzle-orm";
import { notFound } from "next/navigation";

import { CommandForm } from "@/components/commands/CommandForm";
import { ButtonLink, SectionHeading } from "@/components/ui";
import { db } from "@/db";
import { commands } from "@/db/schema";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

export default async function EditCommandPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireUser();
  const { id } = await params;

  const [command] = await db
    .select()
    .from(commands)
    .where(and(eq(commands.id, id), eq(commands.userId, user.id)))
    .limit(1);

  if (!command) notFound();

  return (
    <div className="space-y-5">
      <SectionHeading
        eyebrow="Команды"
        title={`Редактирование: ${command.name}`}
        description="Изменения применяются к API сразу после сохранения."
        action={
          <ButtonLink href="/commands" variant="secondary">
            Все команды
          </ButtonLink>
        }
      />
      <CommandForm command={command} />
    </div>
  );
}
