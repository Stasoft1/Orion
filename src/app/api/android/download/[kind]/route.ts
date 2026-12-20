import { isAndroidArtifactKind, readAndroidArtifact } from "@/lib/android-artifacts";

export const dynamic = "force-dynamic";
export const runtime = "nodejs";

export async function GET(_req: Request, { params }: { params: Promise<{ kind: string }> }) {
  const { kind } = await params;
  if (!isAndroidArtifactKind(kind)) {
    return Response.json({ error: "Неизвестный тип файла." }, { status: 404 });
  }

  try {
    const { data, meta } = await readAndroidArtifact(kind);
    return new Response(new Uint8Array(data), {
      status: 200,
      headers: {
        "Content-Type": meta.contentType,
        "Content-Length": String(data.byteLength),
        "Content-Disposition": `attachment; filename="${meta.downloadName}"`,
        "Cache-Control": "public, max-age=3600",
        "X-Content-Type-Options": "nosniff",
      },
    });
  } catch {
    return Response.json({ error: "Файл временно недоступен." }, { status: 404 });
  }
}
