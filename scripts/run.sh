#!/bin/bash
# Opens the app. You can add a comic: ./scripts/run.sh "/path/to/comic.cbz"
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
files=(); for f in "$@"; do case "$f" in /*) files+=("$f");; *) files+=("$PWD/$f");; esac; done
cd "$ROOT"
[ -x tools/java/Contents/Home/bin/java ] || { echo "Run ./scripts/setup.sh first."; exit 1; }
mvn_local -q -B compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
  -DincludeScope=runtime -Dmdep.outputFile=target/app-classpath.txt > data/logs/build.log 2>&1 || { tail -30 data/logs/build.log; exit 1; }
exec java -Xmx3g "-Dcomictranslator.home=$ROOT" -Xdock:name="Comic Translator" \
  -cp "target/classes:$(cat target/app-classpath.txt)" comictranslator.app.Main ${files[@]+"${files[@]}"} 2> data/logs/app.log
