#!/bin/bash
# Reads every JPG, PNG or WEBP page in a folder and prints the text it finds.
# Copies with numbered boxes are saved in data/test-pages/results.
#   ./scripts/read-pages.sh [folder]        (default: data/test-pages/pepper-carrot)
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
FOLDER="${1:-$ROOT/data/test-pages/pepper-carrot}"
[ -d "$FOLDER" ] || { echo "Folder not found: $FOLDER"; exit 1; }
FOLDER="$(cd "$FOLDER" && pwd)"; cd "$ROOT"
mvn_local -q -B test-compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
  -DincludeScope=test -Dmdep.outputFile=target/classpath.txt > data/logs/build.log 2>&1 || { tail -30 data/logs/build.log; exit 1; }
java -Djava.awt.headless=true -cp "target/classes:target/test-classes:$(cat target/classpath.txt)" \
  comictranslator.ocr.ReadPages "$FOLDER" "$ROOT/data/test-pages/results" 2>&1 | grep -v JDK_JAVA_OPTIONS
