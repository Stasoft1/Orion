"use client";

import { Check, Download, Share2, ShieldCheck } from "lucide-react";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { ANDROID_RELEASE } from "@/lib/android-release";

export type DownloadAssetKey = "apk" | "apkZip" | "source";

const SHORT_KEYS: Record<DownloadAssetKey, "app" | "zip" | "src"> = {
  apk: "app",
  apkZip: "zip",
  source: "src",
};

const KNOWN_ROUTES = ["/dashboard", "/commands", "/memory", "/playground", "/api", "/auth", "/android"];

function resolveAppBasePath(): string {
  if (typeof window === "undefined") return "";
  const pathname = window.location.pathname || "/";
  for (const route of KNOWN_ROUTES) {
    const idx = pathname.indexOf(route);
    if (idx > 0) {
      return pathname.slice(0, idx);
    }
  }
  return "";
}

function buildUrl(relativePath: string, extraParams?: Record<string, string>): string {
  const basePath = resolveAppBasePath();
  const cleanRel = relativePath.startsWith("/") ? relativePath : `/${relativePath}`;
  const url = new URL(`${basePath}${cleanRel}`, window.location.origin);

  const currentParams = new URLSearchParams(window.location.search);
  currentParams.forEach((value, key) => {
    if (key !== "k" && key !== "i" && key !== "mode") {
      url.searchParams.set(key, value);
    }
  });

  if (extraParams) {
    for (const [key, value] of Object.entries(extraParams)) {
      url.searchParams.set(key, value);
    }
  }
  url.searchParams.set("v", ANDROID_RELEASE.version);
  return url.toString();
}

function decodeBase64Chunk(base64: string): Uint8Array {
  const binary = window.atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index += 1) {
    bytes[index] = binary.charCodeAt(index);
  }
  return bytes;
}

async function computeSha256Hex(bytes: Uint8Array): Promise<string | null> {
  try {
    if (!window.crypto?.subtle) return null;
    const copy = new Uint8Array(bytes.byteLength);
    copy.set(bytes);
    const digest = await window.crypto.subtle.digest("SHA-256", copy.buffer);
    return Array.from(new Uint8Array(digest))
      .map((byte) => byte.toString(16).padStart(2, "0"))
      .join("");
  } catch {
    return null;
  }
}

type ChunkMeta = {
  parts: number;
  size: number;
  sha256?: string;
};

async function fetchManifest(shortKey: "app" | "zip" | "src"): Promise<ChunkMeta> {
  try {
    const apiRes = await fetch(buildUrl("/api/v1/pkg", { k: shortKey }), {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: { Accept: "application/json" },
    });
    if (apiRes.ok) {
      const json = (await apiRes.json()) as { ok?: boolean; parts?: number; size?: number; sha256?: string };
      if (json?.ok && typeof json.parts === "number" && typeof json.size === "number") {
        return { parts: json.parts, size: json.size, sha256: json.sha256 };
      }
    }
  } catch {
    // Fall through to static manifest
  }

  const staticRes = await fetch(buildUrl("/pkg/manifest.json"), {
    method: "GET",
    credentials: "include",
      cache: "no-store",
    headers: { Accept: "application/json" },
  });
  if (!staticRes.ok) {
    throw new Error(`Manifest HTTP ${staticRes.status}`);
  }
  const all = (await staticRes.json()) as Record<string, { parts: number; size: number; sha256?: string }>;
  const entry = all?.[shortKey];
  if (!entry) {
    throw new Error("Описание пакета не найдено");
  }
  return entry;
}

async function fetchSingleChunk(shortKey: "app" | "zip" | "src", partIndex: number): Promise<Uint8Array> {
  try {
    const apiRes = await fetch(buildUrl("/api/v1/pkg", { k: shortKey, i: String(partIndex) }), {
      method: "GET",
      credentials: "include",
      cache: "no-store",
      headers: { Accept: "application/json" },
    });
    if (apiRes.ok) {
      const json = (await apiRes.json()) as { d?: string };
      if (typeof json?.d === "string") {
        return decodeBase64Chunk(json.d);
      }
    }
  } catch {
    // Fall through to static JSON chunk
  }

  const staticRes = await fetch(buildUrl(`/pkg/${shortKey}-${partIndex}.json`), {
    method: "GET",
    credentials: "include",
      cache: "no-store",
    headers: { Accept: "application/json" },
  });
  if (!staticRes.ok) {
    throw new Error(`Chunk ${partIndex} HTTP ${staticRes.status}`);
  }
  const json = (await staticRes.json()) as { d?: string };
  if (typeof json?.d !== "string") {
    throw new Error(`Поврежден блок ${partIndex}`);
  }
  return decodeBase64Chunk(json.d);
}

function triggerBrowserSave(url: string, filename: string) {
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = filename;
  anchor.rel = "noopener";
  anchor.style.display = "none";
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
}

export function DownloadAssetButton({
  id,
  assetKey,
  filename,
  mimeType = "application/octet-stream",
  className,
  children,
}: {
  id?: string;
  assetKey: DownloadAssetKey;
  filename: string;
  mimeType?: string;
  className: string;
  children: ReactNode;
}) {
  const [loading, setLoading] = useState(false);
  const [progress, setProgress] = useState(0);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [objectUrl, setObjectUrl] = useState<string | null>(null);
  const [verifiedHash, setVerifiedHash] = useState(false);
  const [canShareFile, setCanShareFile] = useState(false);
  const bytesRef = useRef<Uint8Array | null>(null);

  useEffect(() => {
    return () => {
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [objectUrl]);

  async function handleDownload() {
    if (loading) return;

    if (objectUrl) {
      triggerBrowserSave(objectUrl, filename);
      return;
    }

    setLoading(true);
    setErrorMsg(null);
    setProgress(2);

    try {
      const shortKey = SHORT_KEYS[assetKey];
      const meta = await fetchManifest(shortKey);
      const chunks = new Array<Uint8Array>(meta.parts);
      let completed = 0;
      let cursor = 0;
      const concurrency = Math.min(3, meta.parts);

      async function worker() {
        while (cursor < meta.parts) {
          const current = cursor;
          cursor += 1;
          chunks[current] = await fetchSingleChunk(shortKey, current);
          completed += 1;
          setProgress(Math.min(98, Math.round((completed / meta.parts) * 96) + 2));
        }
      }

      await Promise.all(Array.from({ length: concurrency }, () => worker()));

      const totalLength = chunks.reduce((sum, part) => sum + part.byteLength, 0);
      if (totalLength !== meta.size) throw new Error("Размер пакета не совпал. Повторите загрузку.");
      const assembled = new Uint8Array(totalLength);
      let offset = 0;
      for (const part of chunks) {
        assembled.set(part, offset);
        offset += part.byteLength;
      }

      if (meta.sha256) {
        const digest = await computeSha256Hex(assembled);
        if (digest && digest !== meta.sha256) {
          throw new Error("Контрольная сумма SHA-256 не совпала");
        }
        if (digest === meta.sha256) {
          setVerifiedHash(true);
        }
      }

      bytesRef.current = assembled;
      const safeMime = assetKey === "apk" ? "application/octet-stream" : mimeType;
      const blobBuffer = new ArrayBuffer(assembled.byteLength);
      new Uint8Array(blobBuffer).set(assembled);
      const blob = new Blob([blobBuffer], { type: safeMime });
      const url = URL.createObjectURL(blob);
      setObjectUrl(url);
      setProgress(100);

      try {
        const testFile = new File([blobBuffer], filename, { type: safeMime });
        if (typeof navigator !== "undefined" && typeof navigator.canShare === "function" && navigator.canShare({ files: [testFile] })) {
          setCanShareFile(true);
        }
      } catch {
        setCanShareFile(false);
      }

      triggerBrowserSave(url, filename);
    } catch (caught) {
      const text = caught instanceof Error ? caught.message : "Ошибка загрузки";
      setErrorMsg(text);
    } finally {
      setLoading(false);
    }
  }

  async function handleNativeShare() {
    if (!bytesRef.current || typeof navigator.share !== "function") return;
    try {
      const shareBuffer = new ArrayBuffer(bytesRef.current.byteLength);
      new Uint8Array(shareBuffer).set(bytesRef.current);
      const file = new File([shareBuffer], filename, { type: "application/octet-stream" });
      await navigator.share({ title: filename, files: [file] });
    } catch {
      // User cancelled share sheet
    }
  }

  return (
    <span className="inline-flex flex-col items-start gap-1.5">
      <span className="inline-flex flex-wrap items-center gap-2">
        {objectUrl ? (
          <a id={id} href={objectUrl} download={filename} className={className}>
            <Check size={17} className="text-emerald-200" />
            Сохранить {filename}
          </a>
        ) : (
          <button
            id={id}
            type="button"
            onClick={handleDownload}
            className={className}
            disabled={loading}
            aria-busy={loading}
          >
            {loading ? (
              <>
                <span className="h-4 w-4 animate-spin rounded-full border-2 border-white/30 border-t-white" />
                Сборка файла… {progress}%
              </>
            ) : errorMsg ? (
              <>
                <Download size={17} />
                Повторить скачивание
              </>
            ) : (
              children
            )}
          </button>
        )}

        {objectUrl && canShareFile && (
          <button
            type="button"
            onClick={handleNativeShare}
            className="inline-flex items-center gap-1.5 rounded-xl border border-white/15 bg-white/[0.06] px-3 py-2.5 text-xs font-semibold text-white transition hover:bg-white/[0.12]"
          >
            <Share2 size={14} />
            Отправить на телефон
          </button>
        )}
      </span>

      {loading && (
        <span className="h-1.5 w-full min-w-[180px] overflow-hidden rounded-full bg-white/10">
          <span
            className="block h-full rounded-full bg-gradient-to-r from-violet-400 to-cyan-300 transition-all duration-150"
            style={{ width: `${progress}%` }}
          />
        </span>
      )}

      {objectUrl && (
        <span className="inline-flex items-center gap-1.5 px-1 text-[11px] text-emerald-300">
          {verifiedHash && <ShieldCheck size={13} className="shrink-0" />}
          Файл собран в памяти браузера{verifiedHash ? " (SHA-256 проверен)" : ""}. Если сохранение не началось само — нажмите зелёную кнопку выше.
        </span>
      )}

      {errorMsg && !objectUrl && (
        <span role="alert" className="px-1 text-[11px] text-rose-300">
          Не удалось загрузить ({errorMsg}). Нажмите кнопку ещё раз внутри окна превью (не открывая в новой вкладке).
        </span>
      )}
    </span>
  );
}
