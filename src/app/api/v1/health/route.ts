import { db } from "@/db";
import { apiKeys, commands, memories } from "@/db/schema";
import { apiJson } from "@/lib/http";

export const dynamic = "force-dynamic";

export async function GET() {
  const [commandCount, memoryCount, keyCount] = await Promise.all([
    db.select({ id: commands.id }).from(commands),
    db.select({ id: memories.id }).from(memories),
    db.select({ id: apiKeys.id }).from(apiKeys),
  ]);

  return apiJson({
    ok: true,
    service: "orion-assistant",
    version: "v1",
    time: new Date().toISOString(),
    stats: { commands: commandCount.length, memories: memoryCount.length, apiKeys: keyCount.length },
  });
}
