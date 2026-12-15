#!/usr/bin/env bash
set -euo pipefail

OUT_SO="app/src/main/jniLibs/arm64-v8a/libsmboard_llama.so"
if [ -f "$OUT_SO" ] && [ "$(stat -c%s "$OUT_SO")" -gt 200000 ]; then
  echo "libsmboard_llama.so already present, skipping rebuild."
  ls -lh "$OUT_SO"
  exit 0
fi

NDK_DIR=""
for cand in \
  "${ANDROID_NDK_HOME:-}" \
  "${ANDROID_NDK_ROOT:-}" \
  "${ANDROID_HOME:-/usr/local/lib/android/sdk}/ndk/28.0.13004108" \
  /usr/local/lib/android/sdk/ndk/* \
  "${ANDROID_HOME:-/usr/local/lib/android/sdk}/ndk/"*; do
  if [ -n "$cand" ] && [ -f "$cand/build/cmake/android.cmake" ]; then
    NDK_DIR="$cand"
    break
  fi
done

if [ -z "$NDK_DIR" ]; then
  echo "Installing Android NDK 28.0.13004108 via sdkmanager..."
  SDK_ROOT="${ANDROID_HOME:-/usr/local/lib/android/sdk}"
  yes | "$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" "ndk;28.0.13004108" >/dev/null
  NDK_DIR="$SDK_ROOT/ndk/28.0.13004108"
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
  -DCMAKE_TOOLCHAIN_FILE="$NDK_DIR/build/cmake/android.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-24 \
  -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release \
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
