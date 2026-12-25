#!/bin/bash
# Translates the test pages with both models and writes data/translation-comparison.html
set -euo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
cd "$ROOT"; trap ollama_stop EXIT
mvn_local -q -B test-compile org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
  -DincludeScope=test -Dmdep.outputFile=target/classpath.txt > data/logs/build.log 2>&1 || { tail -30 data/logs/build.log; exit 1; }
export OLLAMA_MAX_LOADED_MODELS=1   # never two large models in memory at once
ollama_start
java -Djava.awt.headless=true -cp "target/classes:target/test-classes:$(cat target/classpath.txt)" \
  comictranslator.translate.CompareModels "http://$OLLAMA_HOST" data/translation-comparison.html \
  qwen3.5:9b-q4_K_M translategemma:4b 2>&1 | grep -v JDK_JAVA_OPTIONS
