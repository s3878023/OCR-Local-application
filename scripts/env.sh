# Shared settings, loaded by the other scripts. Keeps every tool inside the project folder.
[ -n "${BASH_VERSION:-}" ] || { echo "Run this with bash." >&2; return 1; }
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
export JAVA_HOME="$ROOT/tools/java/Contents/Home"
export PATH="$JAVA_HOME/bin:$ROOT/tools/maven/bin:$PATH"
mkdir -p "$ROOT/data/tmp" "$ROOT/data/home" "$ROOT/data/logs" "$ROOT/libraries"
# Java programs use these instead of the real home folder and the system temp folder.
export JDK_JAVA_OPTIONS="-XX:-UsePerfData \"-Duser.home=$ROOT/data/home\" \"-Djava.io.tmpdir=$ROOT/data/tmp\" \"-Dorg.sqlite.tmpdir=$ROOT/data/tmp\" \"-Djavafx.cachedir=$ROOT/data/tmp/javafx\""
# A private port, so this never clashes with another copy of Ollama.
export OLLAMA_HOST="127.0.0.1:11535"
export OLLAMA_MODELS="$ROOT/models/translation"
# Local models only: switches off every cloud feature.
export OLLAMA_NO_CLOUD=1

mvn_local() { ( cd "$ROOT" && mvn "-Dmaven.repo.local=$ROOT/libraries" "$@" ); }
ollama_local() { HOME="$ROOT/data/home" TMPDIR="$ROOT/data/tmp" "$ROOT/tools/ollama/ollama" "$@"; }
ollama_ready() { curl -fs -m 2 "http://$OLLAMA_HOST/api/version" >/dev/null 2>&1; }
# Starts Ollama only if needed. OLLAMA_PID is set only when we started it.
ollama_start() {
  OLLAMA_PID=""
  ollama_ready && return 0
  HOME="$ROOT/data/home" TMPDIR="$ROOT/data/tmp" "$ROOT/tools/ollama/ollama" serve >"$ROOT/data/logs/ollama.log" 2>&1 &
  OLLAMA_PID=$!
  for _ in $(seq 60); do ollama_ready && return 0; sleep 0.5; done
  echo "Ollama did not start. See data/logs/ollama.log" >&2; return 1
}
ollama_stop() { [ -n "${OLLAMA_PID:-}" ] && kill "$OLLAMA_PID" 2>/dev/null && wait "$OLLAMA_PID" 2>/dev/null; OLLAMA_PID=""; return 0; }

# VS Code's Java extension otherwise downloads its own copy of the libraries into the hidden ~/.m2 folder.
# Written on every run, so it stays right if the project folder is moved. Your own VS Code settings are left alone.
vscode_local() {
  local marker="// Written by scripts/env.sh" file="$ROOT/.vscode/settings.json"
  [ -e "$file" ] && ! grep -qF "$marker" "$file" && return 0
  mkdir -p "$ROOT/.vscode"
  printf '<settings><localRepository>%s</localRepository></settings>\n' "$ROOT/libraries" > "$ROOT/data/maven-settings.xml"
  local new; new="$(printf '%s\n{\n  "java.configuration.maven.userSettings": "%s"\n}' "$marker" "$ROOT/data/maven-settings.xml")"
  [ "$(cat "$file" 2>/dev/null)" = "$new" ] || printf '%s\n' "$new" > "$file"
}
vscode_local
