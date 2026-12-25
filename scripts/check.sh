#!/bin/bash
# Checks that every installed item works, using only this computer.
set -uo pipefail
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
trap ollama_stop EXIT
bad=0
mvn_local -B test > "$ROOT/data/logs/check-tests.log" 2>&1 & tests=$!

ollama_start || exit 1
# ask <model> <prompt>: prints the reply, how long it took and the memory used
ask() {
  python3 - "$OLLAMA_HOST" "$1" "$2" <<'PY'
import json, sys, urllib.request
host, model, prompt = sys.argv[1:]
def call(path, body=None):
    data = json.dumps(body).encode() if body else None
    return json.load(urllib.request.urlopen(urllib.request.Request(f"http://{host}{path}", data), timeout=240))
body = {"model": model, "prompt": prompt, "stream": False, "options": {"temperature": 0, "num_ctx": 4096, "num_predict": 200}}
if model.startswith("qwen"): body["think"] = False
r = call("/api/generate", body)
loaded = next(m for m in call("/api/ps")["models"] if m["model"] == model)
gpu = 100 * loaded["size_vram"] // loaded["size"]
print(f"  {model}: {r['response'].strip()!r}")
print(f"    load {r['load_duration']/1e9:.1f}s, {r['eval_count']/(r['eval_duration']/1e9):.0f} tokens/s, memory {loaded['size']/1e9:.1f} GB, {gpu}% on graphics chip")
call("/api/generate", {"model": model, "keep_alive": 0})  # free the memory before the next model
sys.exit(0 if r["response"].strip() else 1)
PY
}
P='You are a professional Chinese (zh) to English (en) translator. Produce only the English translation, without any additional explanations or commentary. Please translate the following Chinese text into English:


你终于来了！我等你很久了。'
echo "Translation models:"
ask translategemma:4b "$P" || { echo "  FAILED: translategemma:4b"; bad=1; }
# One large model at a time, so the computer never runs short of memory.
wait $tests || bad=1
ask qwen3.5:9b-q4_K_M "$P" || { echo "  FAILED: qwen3.5:9b-q4_K_M"; bad=1; }
echo "Java, libraries and text-reading models:"
grep -E '^CHECK|CHECK |Tests run:|ERROR|BUILD' "$ROOT/data/logs/check-tests.log" | sort -u | head -30
[ $bad = 0 ] && echo "ALL CHECKS PASSED" || echo "SOMETHING FAILED (see data/logs)"
exit $bad
