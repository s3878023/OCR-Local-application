#!/bin/bash
# Builds release/Comic-Translator.dmg, the file other people download. It works on its own, without this project folder.
# The translation model isn't inside (GitHub allows 2 GB per file): the app downloads it when it is first opened.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
cd "$ROOT"
version="${1:-1.0.0}" app="Comic Translator.app" work="$ROOT/target/release"
[ -x tools/ollama/ollama ] && [ -f models/ocr/rec/inference.onnx ] || { echo "Run ./scripts/setup.sh first."; exit 1; }
rm -rf "$work"; mkdir -p "$work/input" "$work/disk" release
echo "Building version $version"
mvn_local -q -B compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
  -DincludeScope=runtime -Dmdep.outputFile=target/app-classpath.txt > data/logs/build.log 2>&1 || { tail -30 data/logs/build.log; exit 1; }
tr ':' '\n' < target/app-classpath.txt | while IFS= read -r jar || [ -n "$jar" ]; do cp "$jar" "$work/input/"; done
jar --create --file "$work/input/comic-translator.jar" -C target/classes .
jpackage "-J-Duser.home=$ROOT/data/home" "-J-Djava.io.tmpdir=$ROOT/data/tmp" -J-XX:-UsePerfData \
  --type app-image --name "Comic Translator" --app-version "$version" --mac-package-identifier io.github.s3878023.comictranslator \
  --icon src/main/icon/icon.icns --input "$work/input" --main-jar comic-translator.jar --main-class comictranslator.app.Main \
  --java-options "-Xmx3g" --java-options "-XX:-UsePerfData" --java-options '-Dcomictranslator.standalone=$APPDIR' \
  --dest "$work/disk" > data/logs/release.log 2>&1 || { tail -30 data/logs/release.log; exit 1; }
inside="$work/disk/$app/Contents"
# Ollama without the parts for other computers and other kinds of model. Its files keep their own signatures.
mkdir -p "$inside/app/ollama"
for f in tools/ollama/*; do
  case "$(basename "$f")" in mlx*|MLX*|libggml-cpu-*|llama-quantize|libllama-quantize*) ;; *) cp -a "$f" "$inside/app/ollama/";; esac
done
cp -R models/ocr "$inside/app/ocr"
cp THIRD-PARTY.md "$inside/app/"
plutil -remove NSMicrophoneUsageDescription "$inside/Info.plist"
plutil -replace LSMinimumSystemVersion -string 14.0 "$inside/Info.plist"
xattr -cr "$work/disk/$app"
codesign --force --sign - "$work/disk/$app" 2>> data/logs/release.log
codesign --verify --deep --strict "$work/disk/$app"
ln -s /Applications "$work/disk/Applications"
rm -f release/Comic-Translator.dmg
hdiutil create -quiet -volname "Comic Translator" -srcfolder "$work/disk" -fs HFS+ -format ULFO release/Comic-Translator.dmg
rm -rf "$work"
( cd release && shasum -a 256 Comic-Translator.dmg | tee Comic-Translator.dmg.sha256 && du -h Comic-Translator.dmg | cut -f1 )
