import { createHash } from "node:crypto";
import { open, readFile, stat } from "node:fs/promises";
import path from "node:path";
import { ANDROID_RELEASE } from "@/lib/android-release";

export const PACKAGE_CHUNK_BYTES = 512 * 1024;

const artifacts = {
  apk: {
    file: "golos-android.apk",
    downloadName: ANDROID_RELEASE.apkFilename,
    contentType: "application/vnd.android.package-archive",
  },
  apkZip: {
    file: "golos-android-apk.zip",
    downloadName: ANDROID_RELEASE.zipFilename,
    contentType: "application/zip",
  },
  source: {
    file: "golos-android-source.zip",
    downloadName: ANDROID_RELEASE.sourceFilename,
    contentType: "application/zip",
  },
} as const;

export type AndroidArtifactKind = keyof typeof artifacts;

export function isAndroidArtifactKind(value: string): value is AndroidArtifactKind {
  return value === "apk" || value === "apkZip" || value === "source";
}

const shortKeyMap: Record<string, AndroidArtifactKind> = {
  app: "apk",
  apk: "apk",
  zip: "apkZip",
  apkZip: "apkZip",
  src: "source",
  source: "source",
};

export function resolveArtifactKind(raw: string): AndroidArtifactKind | null {
  return shortKeyMap[raw] ?? null;
}

function artifactPath(kind: AndroidArtifactKind) {
  return path.join(process.cwd(), "downloads", artifacts[kind].file);
}

export async function readAndroidArtifact(kind: AndroidArtifactKind) {
  const data = await readFile(artifactPath(kind));
  return { data, meta: artifacts[kind] };
}

export async function getAndroidArtifactInfo(kind: AndroidArtifactKind) {
  const data = await readFile(artifactPath(kind));
  return {
    filename: artifacts[kind].downloadName,
    version: ANDROID_RELEASE.version,
    applicationId: ANDROID_RELEASE.applicationId,
    projectName: ANDROID_RELEASE.appName,
    publishedAppName: ANDROID_RELEASE.publishedAppName,
    size: data.byteLength,
    parts: Math.ceil(data.byteLength / PACKAGE_CHUNK_BYTES),
    sha256: createHash("sha256").update(data).digest("hex"),
  };
}

export async function readAndroidArtifactChunk(kind: AndroidArtifactKind, partIndex: number) {
  const target = artifactPath(kind);
  const info = await stat(target);
  const totalBytes = info.size;
  const totalParts = Math.max(1, Math.ceil(totalBytes / PACKAGE_CHUNK_BYTES));

  if (!Number.isInteger(partIndex) || partIndex < 0 || partIndex >= totalParts) {
    return null;
  }

  const offset = partIndex * PACKAGE_CHUNK_BYTES;
  const length = Math.min(PACKAGE_CHUNK_BYTES, totalBytes - offset);
  const buffer = Buffer.allocUnsafe(length);
  const handle = await open(target, "r");
  try {
    await handle.read(buffer, 0, length, offset);
  } finally {
    await handle.close();
  }

  return {
    partIndex,
    totalParts,
    totalBytes,
    filename: artifacts[kind].downloadName,
    base64: buffer.toString("base64"),
  };
}
