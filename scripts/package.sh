#!/bin/bash
# Builds "Comic Translator.app" in the project folder. The app must stay in this folder: it uses tools, models and data.
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
cd "$ROOT"
[ -x tools/java/Contents/Home/bin/jpackage ] || { echo "Run ./scripts/setup.sh first."; exit 1; }
app="Comic Translator.app"
if pgrep -f "$ROOT/$app/Contents/MacOS" >/dev/null; then echo "Close Comic Translator first, then run this again."; exit 1; fi
work="$ROOT/target/package"
rm -rf "$work"; mkdir -p "$work/input"
echo "Building $app"
mvn_local -q -B compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
  -DincludeScope=runtime -Dmdep.outputFile=target/app-classpath.txt > data/logs/build.log 2>&1 || { tail -30 data/logs/build.log; exit 1; }
tr ':' '\n' < target/app-classpath.txt | while IFS= read -r jar || [ -n "$jar" ]; do cp "$jar" "$work/input/"; done
jar --create --file "$work/input/comic-translator.jar" -C target/classes .
# $APPDIR is filled in when the app starts, so the project folder can be moved or renamed.
home='$APPDIR/../../..'
jpackage "-J-Duser.home=$ROOT/data/home" "-J-Djava.io.tmpdir=$ROOT/data/tmp" -J-XX:-UsePerfData \
  --type app-image --name "Comic Translator" --app-version 1.0.0 --mac-package-identifier comictranslator.app \
  --icon src/main/icon/icon.icns --input "$work/input" --main-jar comic-translator.jar --main-class comictranslator.app.Main \
  --java-options "-Xmx3g" --java-options "-XX:-UsePerfData" \
  --java-options "-Dcomictranslator.home=$home" --java-options "-Duser.home=$home/data/home" \
  --java-options "-Djava.io.tmpdir=$home/data/tmp" \
  --dest "$work/out" > data/logs/package.log 2>&1 || { tail -30 data/logs/package.log; exit 1; }
# macOS would keep caches, settings and window positions for the app in ~/Library. A small starter sends them to data/home.
built="$work/out/$app/Contents"
cat > "$built/MacOS/start" <<'START'
#!/bin/bash
here="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
project="$(cd "$here/../../.." && pwd)"
if [ -d "$project/models/ocr" ]; then
  mkdir -p "$project/data/home/Library/Preferences" "$project/data/home/Library/Caches" "$project/data/tmp"
  export COMIC_REAL_HOME="$HOME"
  export HOME="$project/data/home" CFFIXED_USER_HOME="$project/data/home" TMPDIR="$project/data/tmp"
fi
exec "$here/Comic Translator" "$@"
START
chmod +x "$built/MacOS/start"
plutil -replace CFBundleExecutable -string start "$built/Info.plist"
plutil -replace NSSupportsAutomaticTermination -bool false "$built/Info.plist"
codesign --force --sign - --identifier comictranslator.launcher "$built/MacOS/Comic Translator" 2>> data/logs/package.log
codesign --force --sign - "$work/out/$app" 2>> data/logs/package.log
codesign --verify --deep --strict "$work/out/$app"
rm -rf "${ROOT:?}/$app"
mv "$work/out/$app" "$ROOT/$app"
rm -rf "$work"
echo "Done. Double-click \"$app\" in the project folder."
