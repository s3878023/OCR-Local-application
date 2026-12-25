#!/bin/bash
# Installs everything the app needs inside this project folder (about 10.6 GB). Safe to run again:
# finished items are skipped and interrupted downloads continue.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
[ "$(uname -sm)" = "Darwin arm64" ] || { echo "This setup is for Apple Silicon Macs only."; exit 1; }
DL="$ROOT/data/downloads"; mkdir -p "$DL" "$ROOT/tools" "$ROOT/models/ocr/det" "$ROOT/models/ocr/rec"

# fetch <url> <file> <256|512> <checksum>
fetch() {
  local ok; ok() { [ -f "$2" ] && [ "$(shasum -a "$3" "$2" | cut -d' ' -f1)" = "$4" ]; }
  ok "$@" && { echo "already have  $(basename "$2")"; return 0; }
  curl -fsSL --retry 5 --retry-delay 3 -C - -o "$2.part" "$1"
  mv "$2.part" "$2"
  ok "$@" || { rm -f "$2"; echo "CHECKSUM MISMATCH: $1" >&2; return 1; }
  echo "verified      $(basename "$2")"
}
# unpack <archive> <folder> <levels to strip>
unpack() { rm -rf "$2.new"; mkdir -p "$2.new"; tar -xzf "$1" -C "$2.new" --strip-components "$3"; rm -rf "$2"; mv "$2.new" "$2"; rm -f "$1"; }

java_()   { [ -x "$JAVA_HOME/bin/java" ] && return 0
  fetch "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.13.1%2B2/OpenJDK21U-jdk_aarch64_mac_hotspot_21.0.13.1_2.tar.gz" "$DL/java.tgz" 256 48067f2b7c958ed104a9d8a5749be7d25220b0a356b4d2d1bcfaab3e16ad0b14
  unpack "$DL/java.tgz" "$ROOT/tools/java" 1; }
maven_()  { [ -x "$ROOT/tools/maven/bin/mvn" ] && return 0
  fetch "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.tar.gz" "$DL/maven.tgz" 512 831a8591fe20c8243b1dbe7d71e3244f31d1665b0804b2e825e38cbbe5ce0cafb8338851f90780735568773e0a6cd07bbec107cda0b896b008b861075358b6f6
  unpack "$DL/maven.tgz" "$ROOT/tools/maven" 1; }
ollama_() { [ -x "$ROOT/tools/ollama/ollama" ] && return 0
  fetch "https://github.com/ollama/ollama/releases/download/v0.40.26/ollama-darwin.tgz" "$DL/ollama.tgz" 256 9398294c675959cbe0e01aa87682dc01efd36a38d307eaa7ce1ba4bae040ab3c
  unpack "$DL/ollama.tgz" "$ROOT/tools/ollama" 0; }
HF="https://huggingface.co/PaddlePaddle"
det_() { local u="$HF/PP-OCRv6_medium_det_onnx/resolve/61323801669c338b7891481ec7bac61ce31b576a" d="$ROOT/models/ocr/det"
  fetch "$u/inference.onnx" "$d/inference.onnx" 256 eb13b44b25bb36f89528b68720af8a61d9cf381176107f465db1757b65d086e1
  curl -fsSL --retry 5 -o "$d/inference.yml" "$u/inference.yml"; }
rec_() { local u="$HF/PP-OCRv6_medium_rec_onnx/resolve/50c7eacafc52fa7bcf4194e8cd08e46f8558504b" d="$ROOT/models/ocr/rec"
  fetch "$u/inference.onnx" "$d/inference.onnx" 256 9c09abf0957f7968c7586464b7397b84ad2387a0497a351af40e9acc71b673ba
  curl -fsSL --retry 5 -o "$d/inference.yml" "$u/inference.yml"; }

# run_all <function>...  runs them side by side and fails if any fails
run_all() { local p=() n=("$@") i bad=0
  for i in "$@"; do ( set -e; "$i" ) & p+=($!); done
  for i in "${!p[@]}"; do wait "${p[$i]}" || { echo "FAILED: ${n[$i]}" >&2; bad=1; }; done; return $bad; }

echo "1/3 Java, Maven, Ollama and text-reading models"
run_all java_ maven_ ollama_ det_ rec_
echo "2/3 App libraries, and translation models (about 10 GB, the slow part)"
libs_()  { mvn_local -q -B test-compile > "$ROOT/data/logs/maven-setup.log" 2>&1 || { tail -30 "$ROOT/data/logs/maven-setup.log"; return 1; }; echo "ready         app libraries"; }
pull() { local n; for n in 1 2 3 4 5; do ollama_local pull "$1" > "$ROOT/data/logs/pull-$2.log" 2>&1 && { echo "ready         $1"; return 0; }; sleep 5; done; echo "could not download $1, see data/logs/pull-$2.log" >&2; return 1; }
qwen_()  { pull qwen3.5:9b-q4_K_M qwen; }
gemma_() { pull translategemma:4b gemma; }
trap ollama_stop EXIT
# An interruption can leave an empty progress file that blocks resuming. Restart only that download.
ollama_ready || find "$OLLAMA_MODELS/blobs" -name "*-partial-*" -size 0 2>/dev/null | while read -r f; do rm -f "${f%-partial-*}"-partial*; done
ollama_start
run_all libs_ qwen_ gemma_
echo "3/3 The app"
"$ROOT/scripts/package.sh"
echo "Setup finished. Run scripts/check.sh to check that each item works."
