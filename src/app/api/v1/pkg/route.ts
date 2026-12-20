import { getAndroidArtifactInfo, readAndroidArtifactChunk, resolveArtifactKind } from "@/lib/android-artifacts";
import { apiJson, apiOptions } from "@/lib/http";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

export async function OPTIONS() {
  return apiOptions();
}

export async function GET(req: Request) {
  const url = new URL(req.url);
  const rawKey = url.searchParams.get("k") ?? "app";
  const kind = resolveArtifactKind(rawKey);
  if (!kind) {
    return apiJson({ ok: false, error: "unknown_package" }, 404);
  }

  const rawPart = url.searchParams.get("i");
  if (rawPart === null) {
    try {
      const info = await getAndroidArtifactInfo(kind);
      return apiJson({ ok: true, k: rawKey, ...info });
    } catch {
      return apiJson({ ok: false, error: "unavailable" }, 404);
    }
  }

  const partIndex = Number(rawPart);
  try {
    const chunk = await readAndroidArtifactChunk(kind, partIndex);
    if (!chunk) {
      return apiJson({ ok: false, error: "out_of_range" }, 400);
    }
    return apiJson({
      ok: true,
      k: rawKey,
      i: chunk.partIndex,
      n: chunk.totalParts,
      totalBytes: chunk.totalBytes,
      filename: chunk.filename,
      d: chunk.base64,
    });
  } catch {
    return apiJson({ ok: false, error: "unavailable" }, 404);
  }
}
