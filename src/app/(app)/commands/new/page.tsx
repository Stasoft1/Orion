import { ButtonLink, SectionHeading } from "@/components/ui";
import { CommandForm } from "@/components/commands/CommandForm";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

export default async function NewCommandPage() {
  await requireUser();

  return (
    <div className="space-y-5">
      <SectionHeading
        eyebrow="Команды"
        title="Новая команда"
        description="Задайте фразу пробуждения, ключевые слова и ответ — помощник начнёт её распознавать сразу после сохранения."
        action={
          <ButtonLink href="/commands" variant="secondary">
            Все команды
          </ButtonLink>
        }
      />
      <CommandForm />
    </div>
  );
}
