#!/usr/bin/env bash
set -euo pipefail

OUT_SO="app/src/main/jniLibs/arm64-v8a/libsmboard_llama.so"
if [ -f "$OUT_SO" ] && [ "$(stat -c%s "$OUT_SO")" -gt 200000 ]; then
  echo "libsmboard_llama.so already present, skipping rebuild."
  ls -lh "$OUT_SO"
  exit 0
fi

SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"

NDK_DIR=""
for cand in \
  "${ANDROID_NDK_LATEST_HOME:-}" \
  "${ANDROID_NDK_HOME:-}" \
  "${ANDROID_NDK_ROOT:-}" \
  "$SDK_ROOT/ndk/28.0.13004108" \
  "$SDK_ROOT"/ndk/* \
  /usr/local/lib/android/sdk/ndk/*; do
  if [ -n "$cand" ] && [ -f "$cand/build/cmake/android.toolchain.cmake" ]; then
    NDK_DIR="$cand"
    break
  fi
done

if [ -z "$NDK_DIR" ]; then
  echo "Installing Android NDK 28.0.13004108 via sdkmanager..."
  SDKMGR=""
  for m in \
    "$(command -v sdkmanager 2>/dev/null || true)" \
    "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" \
    "$SDK_ROOT"/cmdline-tools/*/bin/sdkmanager \
    "$SDK_ROOT/tools/bin/sdkmanager"; do
    if [ -n "$m" ] && [ -x "$m" ]; then
      SDKMGR="$m"
      break
    fi
  done
  if [ -z "$SDKMGR" ]; then
    echo "ERROR: sdkmanager not found under $SDK_ROOT"
    exit 1
  fi
  set +o pipefail
  yes 2>/dev/null | "$SDKMGR" --sdk_root="$SDK_ROOT" --licenses >/dev/null 2>&1 || true
  yes 2>/dev/null | "$SDKMGR" --sdk_root="$SDK_ROOT" "ndk;28.0.13004108"
  set -o pipefail
  NDK_DIR="$SDK_ROOT/ndk/28.0.13004108"
fi

TOOLCHAIN="$NDK_DIR/build/cmake/android.toolchain.cmake"
if [ ! -f "$TOOLCHAIN" ]; then
  echo "ERROR: Android NDK cmake toolchain missing at $TOOLCHAIN"
  exit 1
fi
echo "Using Android NDK: $NDK_DIR"

WORK_DIR="${RUNNER_TEMP:-/tmp}/smboard-llama-build"
LLAMA_DIR="$WORK_DIR/llama.cpp"
BUILD_DIR="$WORK_DIR/build-arm64"
rm -rf "$BUILD_DIR"
mkdir -p "$WORK_DIR"

if [ ! -d "$LLAMA_DIR/.git" ]; then
  git clone --depth 1 https://github.com/ggml-org/llama.cpp.git "$LLAMA_DIR"
fi

MEM_MODE=0
if grep -q "llama_memory_clear" "$LLAMA_DIR/include/llama.h"; then
  MEM_MODE=1
elif grep -q "llama_kv_self_clear" "$LLAMA_DIR/include/llama.h"; then
  MEM_MODE=2
elif grep -q "llama_kv_cache_clear" "$LLAMA_DIR/include/llama.h"; then
  MEM_MODE=3
fi

MODEL_V2=0
if grep -q "llama_model_load_from_file" "$LLAMA_DIR/include/llama.h"; then
  MODEL_V2=1
fi
echo "Detected llama.cpp API flags: SM_MEM_CLEAR_MODE=$MEM_MODE SM_MODEL_API_V2=$MODEL_V2"

cmake -S "app/src/main/jni/smboard_llama" -B "$BUILD_DIR" \
  -G "Unix Makefiles" \
  -DCMAKE_TOOLCHAIN_FILE="$TOOLCHAIN" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-24 \
  -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
  -DGGML_CPU_KLEIDIAI=OFF \
  -DLLAMA_CPP_DIR="$LLAMA_DIR" \
  -DCMAKE_CXX_FLAGS="-O3 -DSM_MEM_CLEAR_MODE=$MEM_MODE -DSM_MODEL_API_V2=$MODEL_V2" \
  -DCMAKE_C_FLAGS="-O3"

cmake --build "$BUILD_DIR" --target smboard_llama -j"$(nproc)"

mkdir -p "$(dirname "$OUT_SO")"
cp "$BUILD_DIR/libsmboard_llama.so" "$OUT_SO"

STRIP_BIN="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
if [ -x "$STRIP_BIN" ]; then
  "$STRIP_BIN" --strip-unneeded "$OUT_SO"
fi
ls -lh "$OUT_SO"
