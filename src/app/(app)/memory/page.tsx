import { desc, eq } from "drizzle-orm";

import { MemoryManager } from "@/components/memory/MemoryManager";
import { ButtonLink, SectionHeading } from "@/components/ui";
import { db } from "@/db";
import { memories } from "@/db/schema";
import { requireUser } from "@/lib/auth";

export const dynamic = "force-dynamic";

export default async function MemoryPage() {
  const user = await requireUser();

  const rows = await db
    .select()
    .from(memories)
    .where(eq(memories.userId, user.id))
    .orderBy(desc(memories.createdAt));

  return (
    <div className="space-y-5">
      <SectionHeading
        eyebrow="Память"
        title="База памяти ассистента"
        description="Здесь хранятся факты, которые помощник помнит и может вспомнить по запросу или через GET /api/v1/memory."
        action={
          <ButtonLink href="/api" variant="secondary">
            API памяти
          </ButtonLink>
        }
      />
      <MemoryManager memories={rows} />
    </div>
  );
}
