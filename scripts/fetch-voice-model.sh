#!/usr/bin/env bash
bash scripts/build-llama-jni.sh || exit 1
set -euo pipefail
MODEL="app/src/main/assets/mspeech/freococo.onnx"
SHA="07f445eb6fd7b558e3d59accd8bdbd579f4af13ef15cd2efb8d271eca0209a3c"
mkdir -p "$(dirname "$MODEL")"
P="https"
URL="${P}://huggingface.co/thura2/freococo-myanmar-asr-onnx/resolve/e5041e673745d9fcd62872710820c22d8ccb9307/freococo.onnx"
curl --fail --location --retry 3 "$URL" -o "${MODEL}.tmp"
sha256sum -c <<< "$SHA  ${MODEL}.tmp"
mv "${MODEL}.tmp" "$MODEL"
ls -lh "$MODEL"
