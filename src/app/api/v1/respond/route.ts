import { resolveApiCaller } from "@/lib/auth";
import { runAssistant } from "@/lib/assistant";
import { apiJson, apiOptions } from "@/lib/http";

export const dynamic = "force-dynamic";

export async function OPTIONS() {
  return apiOptions();
}

/**
 * Открытый API голосового ассистента.
 * POST /api/v1/respond  { "text": "какая погода" }
 * Headers: Authorization: Bearer golos_...
 */
export async function POST(req: Request) {
  const caller = await resolveApiCaller(req);
  if (!caller) {
    return apiJson(
      {
        error: "unauthorized",
        message: "Передайте API-ключ в заголовке Authorization: Bearer golos_...",
      },
      401,
    );
  }

  const body = await req.json().catch(() => ({}));
  const text = String(body?.text ?? "").trim();

  if (!text) {
    return apiJson({ error: "bad_request", message: "Поле text обязательно." }, 400);
  }
  if (text.length > 500) {
    return apiJson({ error: "bad_request", message: "Фраза слишком длинная (максимум 500 символов)." }, 400);
  }

  const result = await runAssistant(caller.userId, text);
  return apiJson({ ok: true, via: caller.via, ...result });
}
