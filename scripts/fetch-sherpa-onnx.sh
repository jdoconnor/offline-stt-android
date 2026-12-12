#!/usr/bin/env bash
# Downloads the official sherpa-onnx Android AAR (Kotlin API + native libs for all ABIs).
set -euo pipefail
VERSION="${SHERPA_ONNX_VERSION:-2.0.4}"
DEST="$(cd "$(dirname "$0")/.." && pwd)/app/libs/sherpa-onnx-${VERSION}.aar"
if [[ -s "$DEST" ]]; then
  echo "Already present: $DEST"
  exit 0
fi
mkdir -p "$(dirname "$DEST")"
URL="https://github.com/k2-fsa/sherpa-onnx/releases/download/v${VERSION}/sherpa-onnx-${VERSION}.aar"
echo "Downloading $URL"
curl -fL --retry 4 -o "$DEST.part" "$URL"
mv "$DEST.part" "$DEST"
echo "Saved $DEST"
