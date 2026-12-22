#!/usr/bin/env bash
# Builds the llama JNI library for local AI.
# The offline voice model (freococo.onnx, 78 MB) is deliberately NOT bundled
# into the APK anymore; the app downloads it once from the GitHub Release
# (see SMBoardVoiceModelDownloader) to keep the APK small.
bash scripts/build-llama-jni.sh || exit 1
