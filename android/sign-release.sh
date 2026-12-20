#!/usr/bin/env bash
set -euo pipefail

: "${ANDROID_HOME:=${ANDROID_SDK_ROOT:-}}"
: "${ORION_KEYSTORE:?Set ORION_KEYSTORE to your private release keystore path}"
: "${ORION_KEY_ALIAS:?Set ORION_KEY_ALIAS to your private key alias}"
: "${ORION_KEYSTORE_PASSWORD:?Set ORION_KEYSTORE_PASSWORD in your shell or secret manager}"
: "${ORION_KEY_PASSWORD:?Set ORION_KEY_PASSWORD in your shell or secret manager}"

if [[ -z "${ANDROID_HOME}" ]]; then
  echo "Set ANDROID_HOME (or ANDROID_SDK_ROOT) to your Android SDK." >&2
  exit 1
fi

cd "$(dirname "$0")"
./gradlew :app:assembleRelease

BUILD_TOOLS_DIR="$(find "${ANDROID_HOME}/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
APKSIGNER="${BUILD_TOOLS_DIR}/apksigner"
UNSIGNED="app/build/outputs/apk/release/app-release-unsigned.apk"
SIGNED="app/build/outputs/apk/release/orion-android.apk"

"${APKSIGNER}" sign \
  --ks "${ORION_KEYSTORE}" \
  --ks-key-alias "${ORION_KEY_ALIAS}" \
  --ks-pass env:ORION_KEYSTORE_PASSWORD \
  --key-pass env:ORION_KEY_PASSWORD \
  --out "${SIGNED}" \
  "${UNSIGNED}"

"${APKSIGNER}" verify --verbose "${SIGNED}"
echo "Signed APK: ${SIGNED}"
