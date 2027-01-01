#!/usr/bin/env bash
set -euo pipefail

APK="${1:-}"
if [[ -z "$APK" || ! -f "$APK" ]]; then
  echo "Usage: $0 path/to/ZMINER.apk" >&2
  exit 1
fi

echo "== SHA-256 =="
sha256sum "$APK"

echo
echo "== Signature =="
if command -v apksigner >/dev/null 2>&1; then
  apksigner verify --print-certs "$APK"
elif [[ -n "${ANDROID_HOME:-}" ]]; then
  APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -n 1)"
  "$APKSIGNER" verify --print-certs "$APK"
else
  echo "apksigner not found; install Android build-tools to verify the signature."
fi

echo
echo "== Packaged XMRig binaries =="
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
unzip -q "$APK" -d "$TMP"
find "$TMP/lib" -name 'libxmrig.so' -print -exec sha256sum {} \;
