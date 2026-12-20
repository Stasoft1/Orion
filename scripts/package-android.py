#!/usr/bin/env python3
"""Package Android sources and a signed APK without including private signing material."""
import argparse
import base64
import hashlib
import json
import re
import shutil
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ANDROID = ROOT / "android"
DOWNLOADS = ROOT / "downloads"
PACKAGE_DIR = ROOT / "public" / "pkg"
CHUNK_SIZE = 512 * 1024

parser = argparse.ArgumentParser(description="Package Orion Android downloads")
parser.add_argument(
    "--reuse-published-apk", action="store_true",
    help="Keep the previously signed published APK byte-for-byte; update sources and wrappers only.",
)
args = parser.parse_args()

build_file = (ANDROID / "app/build.gradle.kts").read_text()
version = re.search(r'versionName\s*=\s*"([0-9.]+)"', build_file).group(1)
DOWNLOADS.mkdir(exist_ok=True)
# Legacy on-disk names keep existing route handlers and integrations compatible.
apk = DOWNLOADS / "golos-android.apk"
if not args.reuse_published_apk:
    signed_apk = ANDROID / "app/build/outputs/apk/release/app-release.apk"
    if not signed_apk.is_file():
        raise SystemExit("Build a signed :app:assembleRelease first, or explicitly --reuse-published-apk.")
    shutil.copyfile(signed_apk, apk)
if not apk.is_file():
    raise SystemExit("Published APK not found.")

published_name = "Голос Авто" if args.reuse_published_apk else "Орион"
source = DOWNLOADS / "golos-android-source.zip"
with zipfile.ZipFile(source, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
    for file in sorted(ANDROID.rglob("*")):
        relative = file.relative_to(ANDROID)
        if not file.is_file() or any(p in {".gradle", "build", ".idea"} for p in relative.parts):
            continue
        if file.name in {"local.properties", ".DS_Store"} or file.suffix in {".jks", ".keystore"}:
            continue
        archive.write(file, Path("orion-android") / relative)

wrapped_apk = DOWNLOADS / "golos-android-apk.zip"
instructions = (
    f"Орион — автономный голосовой помощник для Android. Версия APK: {version}.\n"
    f"Пакет приложения: app.orion.mobile. Системное имя: «{published_name}».\n\n"
    "Устанавливается отдельно от прежних сборок «Голос»: их данные остаются в них,\n"
    "автоматического переноса нет. В «Орионе» доступен «Быстрый старт».\n\n"
    "Фоновый отклик:\n"
    "  Настройки → «Слушать «эй, Орион» в фоне» → включить; разрешите микрофон\n"
    "  и уведомления. Скажите «эй, Орион» и команду или одной фразой:\n"
    "  «эй, Орион, позвони маме». В уведомлениях видно «Орион слушает» с кнопкой\n"
    "  «Остановить». Нужен интернет для системного распознавания речи.\n\n"
    "Кнопочный режим:\n"
    "  Настройки → «Выполнять после паузы» → пауза 1 / 1,5 / 2 / 3 с, отсчёт и отмена.\n"
)
with zipfile.ZipFile(wrapped_apk, "w", zipfile.ZIP_STORED) as archive:
    archive.write(apk, f"orion-android-{version}.apk")
    archive.writestr("USTANOVKA.txt", instructions)

PACKAGE_DIR.mkdir(parents=True, exist_ok=True)
for previous in PACKAGE_DIR.glob("*.json"):
    if previous.name == "manifest.json" or re.fullmatch(r"(app|zip|src)-\d+\.json", previous.name):
        previous.unlink()

manifest = {}
for key, file, filename, mime in [
    ("app", apk, f"orion-android-{version}.apk", "application/octet-stream"),
    ("zip", wrapped_apk, f"orion-android-apk-{version}.zip", "application/zip"),
    ("src", source, f"orion-android-source-{version}.zip", "application/zip"),
]:
    data = file.read_bytes()
    count = (len(data) + CHUNK_SIZE - 1) // CHUNK_SIZE
    for index in range(count):
        part = data[index * CHUNK_SIZE:(index + 1) * CHUNK_SIZE]
        payload = {"ok": True, "k": key, "i": index, "n": count, "d": base64.b64encode(part).decode("ascii")}
        (PACKAGE_DIR / f"{key}-{index}.json").write_text(json.dumps(payload, separators=(",", ":")), encoding="ascii")
    manifest[key] = {
        "size": len(data), "sha256": hashlib.sha256(data).hexdigest(), "parts": count,
        "chunkSize": CHUNK_SIZE, "filename": filename, "mime": mime, "version": version,
        "projectName": "Орион", "publishedAppName": published_name,
    }

(PACKAGE_DIR / "manifest.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False), encoding="utf-8")
print(json.dumps({k: {"filename": v["filename"], "size": v["size"], "parts": v["parts"]} for k, v in manifest.items()}, indent=2))
