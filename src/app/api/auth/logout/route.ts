import { destroySession } from "@/lib/auth";
import { apiJson } from "@/lib/http";

export async function POST() {
  await destroySession();
  return apiJson({ ok: true });
}
